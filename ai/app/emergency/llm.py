"""LLM transport (stdlib only).

extract.py was written against Ollama's /api/chat. Rather than rewrite the extractor, this module keeps that
dialect and delivers it to one of two backends, always returning an Ollama-shaped reply:

    {"done": bool, "done_reason": "stop" | "length", "message": {"content": str}}

LLM_PROVIDER=ollama   local / GPU box:  OLLAMA_URL (default http://127.0.0.1:11434), LLM_MODEL (default qwen3.5:4b)
LLM_PROVIDER=openai   any OpenAI-compatible chat API (OpenRouter, vLLM, ...): LLM_BASE_URL, LLM_API_KEY, LLM_MODEL
                      optional: LLM_JSON_MODE=json_schema|json_object, LLM_STRICT_SCHEMA=0|1, LLM_EXTRA_BODY='{"...": ...}'
Common: LLM_TIMEOUT_SECONDS (default 120).
"""
from __future__ import annotations

import json
import os
import socket
import urllib.error
import urllib.request

DEFAULT_MODEL = os.environ.get("LLM_MODEL", "qwen3.5:4b")
PROVIDERS = ("ollama", "openai")


def provider() -> str:
    return os.environ.get("LLM_PROVIDER", "ollama").strip().lower()


def _timeout() -> float:
    return float(os.environ.get("LLM_TIMEOUT_SECONDS", "120"))


def config_problems() -> list[str]:
    """Human-readable configuration errors; empty when the service can try to call a model."""
    problems = []
    if provider() not in PROVIDERS:
        problems.append(f"LLM_PROVIDER must be one of {PROVIDERS}")
    elif provider() == "openai":
        if not os.environ.get("LLM_BASE_URL"):
            problems.append("LLM_BASE_URL is required when LLM_PROVIDER=openai")
        if not os.environ.get("LLM_API_KEY"):
            problems.append("LLM_API_KEY is required when LLM_PROVIDER=openai")
    if os.environ.get("LLM_JSON_MODE", "json_schema") not in ("json_schema", "json_object"):
        problems.append("LLM_JSON_MODE must be json_schema or json_object")
    try:
        extra = os.environ.get("LLM_EXTRA_BODY")
        if extra and not isinstance(json.loads(extra), dict):
            problems.append("LLM_EXTRA_BODY must be a JSON object")
    except ValueError:
        problems.append("LLM_EXTRA_BODY is not valid JSON")
    return problems


def _http(method: str, url: str, headers: dict, payload, timeout: float) -> dict:
    if not url.startswith(("http://", "https://")):
        raise RuntimeError("LLM URL must start with http:// or https://")
    data = json.dumps(payload, ensure_ascii=False).encode("utf-8") if payload is not None else None
    req = urllib.request.Request(url, data=data, method=method,
                                 headers={"Content-Type": "application/json", **headers})
    try:
        with urllib.request.urlopen(req, timeout=timeout) as response:  # noqa: S310 (scheme checked above)
            return json.loads(response.read())
    except urllib.error.HTTPError as error:
        detail = error.read(300).decode("utf-8", errors="replace")   # provider's error text, never the report
        raise RuntimeError(f"LLM HTTP {error.code}: {detail}") from error
    except (TimeoutError, socket.timeout) as error:
        raise TimeoutError("LLM request timed out") from error
    except urllib.error.URLError as error:
        if isinstance(error.reason, (TimeoutError, socket.timeout)):
            raise TimeoutError("LLM request timed out") from error
        raise  # URLError is an OSError: the caller reports "model unavailable"
    except ValueError as error:
        raise RuntimeError("LLM returned a response that is not valid JSON") from error


# ---------------------------------------------------------------- ollama
def _ollama(method: str, path: str, payload) -> dict:
    base = os.environ.get("OLLAMA_URL", "http://127.0.0.1:11434").rstrip("/")
    return _http(method, base + path, {}, payload, _timeout())


# ---------------------------------------------------------------- openai-compatible
def _wrap_array(schema: dict) -> tuple[dict, bool]:
    """Chat APIs want a JSON *object* at the root; extract.py's schemas are arrays, so nest them under "items"."""
    if schema.get("type") != "array":
        return schema, False
    inner = dict(schema)
    defs = inner.pop("$defs", None)          # keep "#/$defs/..." references resolvable at the new root
    wrapper = {"type": "object", "properties": {"items": inner}, "required": ["items"], "additionalProperties": False}
    if defs:
        wrapper["$defs"] = defs
    return wrapper, True


def _clean_content(content: str, wrapped: bool) -> str:
    text = content.strip()
    if text.startswith("```"):                # some providers fence JSON even in JSON mode
        text = text.split("\n", 1)[1] if "\n" in text else ""
        text = text.rsplit("```", 1)[0].strip()
    if wrapped:
        try:
            obj = json.loads(text)
        except ValueError:
            return text                       # let extract.py's validation + retry handle it
        if isinstance(obj, dict) and isinstance(obj.get("items"), list):
            return json.dumps(obj["items"], ensure_ascii=False)
    return text


def _openai_chat(payload: dict) -> dict:
    base = os.environ.get("LLM_BASE_URL", "").rstrip("/")
    if not base:
        raise RuntimeError("LLM_BASE_URL is not set")
    options = payload.get("options", {})
    messages = [dict(m) for m in payload["messages"]]
    body = {"model": payload["model"], "temperature": options.get("temperature", 0),
            "max_tokens": options.get("num_predict", 1024), "stream": False}
    if "seed" in options:
        body["seed"] = options["seed"]

    wrapped = False
    if payload.get("format") is not None:
        schema, wrapped = _wrap_array(payload["format"])
        if os.environ.get("LLM_JSON_MODE", "json_schema") == "json_schema":
            body["response_format"] = {"type": "json_schema", "json_schema": {
                "name": "najda_output", "strict": os.environ.get("LLM_STRICT_SCHEMA", "0") == "1", "schema": schema}}
        else:
            body["response_format"] = {"type": "json_object"}
            messages[0]["content"] += "\n\nReturn ONLY a JSON object that matches this JSON Schema:\n" + json.dumps(schema)
    body["messages"] = messages
    extra = os.environ.get("LLM_EXTRA_BODY")
    if extra:
        body.update(json.loads(extra))        # e.g. provider-specific "reasoning" switches; replaces Ollama's think=false

    data = _http("POST", base + "/chat/completions",
                 {"Authorization": "Bearer " + os.environ.get("LLM_API_KEY", "")}, body, _timeout())
    try:
        choice = data["choices"][0]
        content = (choice.get("message") or {}).get("content") or ""
        finished = choice.get("finish_reason")
    except (KeyError, IndexError, TypeError, AttributeError) as error:
        raise RuntimeError("Unexpected response shape from the LLM provider") from error
    return {"done": True, "done_reason": "length" if finished == "length" else "stop",
            "message": {"content": _clean_content(content, wrapped)}}


# ---------------------------------------------------------------- public API used by extract.py
def request(method: str, path: str, payload=None) -> dict:
    if provider() == "ollama":
        return _ollama(method, path, payload)
    if provider() == "openai" and (method, path) == ("POST", "/api/chat"):
        return _openai_chat(payload)
    raise RuntimeError(f"Unsupported LLM request {method} {path} for provider {provider()!r}")


def status() -> dict:
    """Reachability check for /v1/emergency/status. Never raises, never sends report text."""
    info = {"provider": provider(), "model": DEFAULT_MODEL}
    problems = config_problems()
    if problems:
        return {**info, "ready": False, "message": "; ".join(problems)}
    try:
        if provider() == "ollama":
            models = _ollama("GET", "/api/tags", None)["models"]
            ready = any(m.get("name") == DEFAULT_MODEL for m in models)
            return {**info, "ready": ready, "message": "Ollama connected" if ready else "Model not installed in Ollama"}
        base = os.environ["LLM_BASE_URL"].rstrip("/")
        _http("GET", base + "/models", {"Authorization": "Bearer " + os.environ.get("LLM_API_KEY", "")}, None, 5)
        return {**info, "ready": True, "message": "LLM API reachable"}
    except Exception as error:   # status must not fail the caller
        return {**info, "ready": False, "message": f"{type(error).__name__}: {str(error)[:120]}"}
