"""One call = one report analysed. Framework-free so it can be tested and reused from scripts."""
from __future__ import annotations

import os
from datetime import datetime, timezone
from functools import lru_cache
from pathlib import Path
from time import perf_counter

from . import llm
from .extract import PROMPT_VERSION, extract_flags, understand, unsure_flags
from .rules import load_config, score_flags

MAX_REPORT_LENGTH = 4000
LANGUAGES = ("en", "ar-EG")


def config_dir() -> Path:
    return Path(os.environ.get("EMERGENCY_CONFIG_DIR") or Path(__file__).resolve().parents[2] / "config")


@lru_cache(maxsize=4)
def _rules(directory: str):
    return load_config(directory)


def rules():
    """Validated rules + recommendation text (cached). Raises if the YAML is invalid."""
    return _rules(str(config_dir()))


def analyze_report(report: str, language: str, request_id: str | None = None) -> dict:
    started = perf_counter()
    config, recommendations = rules()
    cleaned: list[str] = []
    replies: list[dict] = []
    notes = understand(report)                     # pass 1: what does each phrase mean?
    flags = extract_flags(report, on_cleanup=cleaned.extend, on_reply=replies.append, notes=notes)   # pass 2
    unsure = unsure_flags(replies[-1]) if replies else ()
    result = score_flags(report, flags, config, recommendations, language=language, uncertain=unsure)
    if cleaned:
        result.cleared_flags = list(dict.fromkeys((*cleaned, *result.cleared_flags)))
        result.needs_human_review = True
        result.review_reasons.append("Extractor cleared unsupported flags: " + ", ".join(cleaned))
    return {
        **result.model_dump(mode="json"),
        "request_id": request_id,
        "timestamp": datetime.now(timezone.utc).isoformat(),
        "language": language,
        "understanding": notes,
        "model": {"name": llm.DEFAULT_MODEL, "provider": llm.provider(), "prompt_version": PROMPT_VERSION,
                  "rules_version": config.version, "fallback_used": False},
        "latency_ms": round((perf_counter() - started) * 1000),
        # The report text is deliberately NOT echoed back: the caller already has it, and responses may be logged.
    }
