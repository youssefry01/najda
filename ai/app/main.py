"""HTTP layer for the Najda AI service. Auth: X-Api-Key (shared secret with the backend)."""
# Test comment: verifying push to the ai branch.
import logging
import os
import secrets
import threading
from contextlib import asynccontextmanager
from typing import Literal

import yaml
from fastapi import Depends, FastAPI, Header, HTTPException
from fastapi.responses import JSONResponse
from pydantic import BaseModel, ConfigDict, Field, field_validator

from .emergency import llm, service
from .emergency.extract import PROMPT_VERSION, ExtractionError

log = logging.getLogger("najda.ai")
# One analysis = 2 sequential LLM calls. Cap parallelism so a burst cannot exhaust a GPU / API quota.
_slots = threading.BoundedSemaphore(int(os.getenv("LLM_MAX_CONCURRENCY", "2")))
_queue_wait = float(os.getenv("LLM_QUEUE_TIMEOUT_SECONDS", "5"))
_startup_errors: list[str] = []


@asynccontextmanager
async def lifespan(_: FastAPI):
    _startup_errors.clear()
    _startup_errors.extend(llm.config_problems())
    try:
        service.rules()                          # fail early (and visibly on /health) on an invalid rules file
    except (OSError, ValueError, yaml.YAMLError) as error:
        _startup_errors.append(f"rules configuration invalid: {error}")
    for problem in _startup_errors:
        log.error(problem)
    yield


app = FastAPI(title="Najda AI service", lifespan=lifespan)


def require_key(x_api_key: str | None = Header(default=None)) -> None:
    expected = os.environ.get("AI_API_KEY")
    if not expected:
        raise HTTPException(503, "AI_API_KEY is not configured on the AI service")
    if not x_api_key or not secrets.compare_digest(x_api_key, expected):
        raise HTTPException(401, "invalid api key")


class AnalyzeRequest(BaseModel):
    model_config = ConfigDict(extra="forbid")
    report: str = Field(min_length=1, max_length=service.MAX_REPORT_LENGTH)
    language: Literal["en", "ar-EG"]          # language of the follow-up questions
    request_id: str | None = Field(default=None, max_length=64)   # echoed back, for correlating async results

    @field_validator("report")
    @classmethod
    def not_blank(cls, value: str) -> str:
        if not value.strip():
            raise ValueError("report must not be blank")
        return value


@app.get("/health")
def health():
    """Config-only check (never calls the LLM). 503 blocks a bad rollout on hosts like Render."""
    ok = not _startup_errors
    body = {"status": "ok" if ok else "degraded", "problems": _startup_errors,
            "llm": {"provider": llm.provider(), "model": llm.DEFAULT_MODEL}, "prompt_version": PROMPT_VERSION}
    return JSONResponse(body, status_code=200 if ok else 503)


@app.get("/v1/emergency/status", dependencies=[Depends(require_key)])
def emergency_status():
    config, _ = service.rules()
    return {"llm": llm.status(), "prompt_version": PROMPT_VERSION, "rules_version": config.version,
            "rules_status": config.status, "ambulance_threshold": config.ambulance_send_threshold,
            "max_report_length": service.MAX_REPORT_LENGTH, "languages": list(service.LANGUAGES)}


def _error(status: int, code: str, message: str) -> HTTPException:
    return HTTPException(status, {"error_code": code, "error": message + " No recommendation was produced."})


@app.post("/v1/emergency/analyze", dependencies=[Depends(require_key)])
def analyze(req: AnalyzeRequest):
    if _startup_errors:
        raise _error(503, "misconfigured", "The AI service is misconfigured.")
    if not _slots.acquire(timeout=_queue_wait):
        raise _error(429, "busy", "Too many reports are being analysed right now; retry shortly.")
    try:
        return service.analyze_report(req.report, req.language, req.request_id)
    except ExtractionError:
        raise _error(503, "extraction_failed", "The model's reply failed the fact-format or quote checks.")
    except TimeoutError:
        raise _error(504, "model_timeout", "The model took too long to respond.")
    except (OSError, RuntimeError):            # ExtractionError (a RuntimeError) is handled above
        raise _error(503, "model_unavailable", "The model request failed.")
    except (ValueError, yaml.YAMLError):
        raise _error(503, "validation_failed", "The report or rules could not be validated.")
    except Exception as error:
        log.error("analysis failed unexpectedly: %s", type(error).__name__)   # never log report text
        raise _error(500, "internal_error", "Analysis failed unexpectedly.")
    finally:
        _slots.release()
