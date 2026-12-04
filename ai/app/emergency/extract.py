"""Extract flags from one emergency report with an LLM (ported from emergency-LLM; Ollama or OpenAI-compatible)."""

from collections.abc import Callable
from functools import lru_cache
import json
import os
import re
from pathlib import Path
from typing import Literal

from pydantic import BaseModel, ConfigDict, TypeAdapter, ValidationError

from .schema import (
    AgeValue, BinaryValue, CountValue, FLAG_DEFINITIONS, Flags, LocationValue,
)
from .llm import DEFAULT_MODEL, request


PROMPT_VERSION = "v11"
CONTEXT_TOKENS = 8192


def _keep_alive():
    """How long Ollama keeps the model in RAM after a request. LLM_KEEP_ALIVE: a duration ("5m", "1h") or a number of
    seconds; -1 keeps it loaded for good (no ~30 s reload before the next report on a CPU server)."""
    value = os.environ.get("LLM_KEEP_ALIVE", "5m").strip()
    try:
        return int(value)
    except ValueError:
        return value


class ExtractedFlag(BaseModel):
    model_config = ConfigDict(extra="forbid", strict=True)
    # Copy evidence before selecting its meaning in constrained generation.
    evidence: str
    flag: Literal[tuple(FLAG_DEFINITIONS)]
    value: BinaryValue | AgeValue | CountValue | LocationValue
    said_by_caller: bool


# A list avoids ordered object-key constraints while restricting flag names.
OUTPUT_ADAPTER = TypeAdapter(list[ExtractedFlag])
OUTPUT_SCHEMA = OUTPUT_ADAPTER.json_schema()


class ExtractionError(RuntimeError):
    """Extraction could not produce usable validated observations."""


class EvidenceMismatch(ValueError):
    """A known observation did not quote the original report."""


class DuplicateObservation(ValueError):
    """The model assigned conflicting values to a validated flag name."""


@lru_cache(maxsize=1)
def system_prompt():
    prompt = (Path(__file__).parent / f"prompt_{PROMPT_VERSION}.md").read_text(encoding="utf-8")
    definitions = "\n".join(f"- {flag}: {definition}" for flag, definition in FLAG_DEFINITIONS.items())
    return f"{prompt}\n\nFlags\n{definitions}"


STATUSES = ("happening_now", "already_happened", "denied", "uncertain", "threat_or_intent", "hypothetical", "background")


class Note(BaseModel):
    model_config = ConfigDict(extra="forbid", strict=True)
    quote: str
    meaning: str
    about: str
    status: Literal[STATUSES]


NOTES_ADAPTER = TypeAdapter(list[Note])
UNDERSTAND_PROMPT = """You read emergency call reports in English or Egyptian Arabic. Do not classify anything yet: first explain what the caller is saying.
Split the report into its meaningful phrases and return one note per phrase:
- quote: the phrase copied exactly from the report, in its original language and spelling. Never translate, fix spelling or rewrite.
- meaning: what the phrase means in THIS report, in one short English sentence. Resolve slang, dialect and pronouns (who is "he"/"هو"?) and the relation to other phrases (who did what to whom, with what).
- about: who or what it concerns (caller, patient, attacker, bystander, place, object).
- status: happening_now, already_happened, denied (the caller says it is NOT so: not, no, nobody, مش, مفيش, محدش, ما...ش), uncertain (the caller does not know), threat_or_intent, hypothetical, or background.
Include every phrase that carries a fact, denial or uncertainty. Add nothing the caller did not say."""


def understand(report: str) -> list[dict]:
    """First pass: annotate what each phrase means. Returns [] if the model fails; flagging still runs."""
    payload = {
        "model": DEFAULT_MODEL,
        "messages": [{"role": "system", "content": UNDERSTAND_PROMPT}, {"role": "user", "content": report}],
        "format": NOTES_ADAPTER.json_schema(), "stream": False, "keep_alive": _keep_alive(), "think": False,
        "options": {"num_ctx": CONTEXT_TOKENS, "num_predict": 1024, "temperature": 0, "seed": 42},
    }
    try:
        reply = request("POST", "/api/chat", payload)
        if reply["done"] is not True or reply.get("done_reason") == "length":
            return []
        notes = NOTES_ADAPTER.validate_json(reply["message"]["content"])
    except (KeyError, TypeError, ValueError):
        return []
    return [note.model_dump() for note in notes if note.quote.strip() and note.quote in report]


def unsure_flags(reply: dict) -> tuple[str, ...]:
    """Flags a flag-step reply marked unknown because the caller said they were unsure."""
    try:
        return tuple(o["flag"] for o in json.loads(reply["message"]["content"]) if o.get("value") == "unknown")
    except (KeyError, TypeError, ValueError, AttributeError):
        return ()


def with_notes(report: str, notes: list[dict] | None) -> str:
    if not notes:
        return report
    lines = "\n".join(f'- "{n["quote"]}" = {n["meaning"]} ({n["status"]}; about {n["about"]})' for n in notes)
    return (f"{report}\n\n[Reading notes from a first pass. Use them to understand the report; "
            f"copy evidence ONLY from the report text above, never from these notes. "
            f"A denied phrase gives value no for the flag it denies.]\n{lines}")


def validation_details(error):
    if isinstance(error, (EvidenceMismatch, DuplicateObservation)):
        return str(error)
    if not isinstance(error, ValidationError):
        return "incomplete or malformed Ollama response"

    issues = error.errors(include_input=False, include_context=False, include_url=False)
    known_parts = {*FLAG_DEFINITIONS, "value", "evidence", "said_by_caller"}
    details = []
    for issue in issues[:3]:
        field = ".".join(part if part in known_parts else "<unrecognized>" for part in issue["loc"])
        details.append(f"{field or 'response'}: {issue['msg']} [{issue['type']}]")
    if len(issues) > len(details):
        details.append(f"{len(issues) - len(details)} additional issue(s)")
    return "; ".join(details)


def parse_flags(content: str, *, allow_unsupported: bool) -> tuple[Flags, tuple[str, ...]]:
    observations = json.loads(content)
    if isinstance(observations, list):
        entries = OUTPUT_ADAPTER.validate_python(observations)
        unique = {}
        for entry in entries:
            if entry.flag in unique:
                # Unknown entries are discarded below, so they cannot contradict a known value.
                if unique[entry.flag].value == "unknown":
                    unique[entry.flag] = entry
                    continue
                if entry.value == "unknown":
                    continue
                if entry.value != unique[entry.flag].value:
                    raise DuplicateObservation("Conflicting observations for: " + entry.flag + ". Return one supported value, or unknown if contradictory.")
                continue  # Repeated agreement adds no fact; keep the first quote for verification.
            unique[entry.flag] = entry
        # Unknown wire observations may explain uncertainty, but cannot assert facts.
        content = json.dumps({entry.flag: entry.model_dump(exclude={"flag"})
                              for entry in unique.values() if entry.value != "unknown"})
    try:
        return Flags.model_validate_json(content), ()
    except ValidationError as error:
        cleared = []
        unknown_fields = []
        for issue in error.errors(include_context=False, include_url=False):
            location = issue["loc"]
            if issue["type"] != "value_error" or len(location) != 1 or location[0] not in FLAG_DEFINITIONS:
                raise
            observation = issue["input"]
            if not isinstance(observation, dict):
                raise
            if observation.get("value") != "unknown":
                has_evidence = observation["evidence"].strip() and observation["said_by_caller"]
                if not allow_unsupported or has_evidence:
                    raise
                cleared.append(location[0])
            else:
                unknown_fields.append(location[0])

        observations = json.loads(content)
        for name in (*cleared, *unknown_fields):
            del observations[name]  # Omitted observations default to unknown.
        return Flags.model_validate(observations), tuple(cleared)


# Body-part flags must quote the body part; the 4B model otherwise attaches them to unrelated sentences.
BODY_PART = {
    "head_injury": re.compile(r"دماغ|راس|رأس|راسه|head", re.IGNORECASE),
}
# The 4B model reads an armed person standing somewhere ("واحد مسلح قدام الباب") as an attack in progress.
ARMED = re.compile(r"مسلح|\barmed\b", re.IGNORECASE)
ATTACK = re.compile(r"ضرب|طعن|عور|خانق|هجم|بيعتدي|\b(attack|beat|hit|stab|shoot|punch|kick|fight|assault)", re.IGNORECASE)


def armed_without_attack(name: str, observation: dict) -> bool:
    evidence = observation["evidence"]
    return (name == "violence_in_progress" and observation["value"] == "yes"
            and bool(ARMED.search(evidence)) and not ATTACK.search(evidence))


def verify_evidence(report: str, flags: Flags) -> tuple[Flags, tuple[str, ...]]:
    """Clear known observations without an exact, consecutive quote in the original.

    Do not normalise case, whitespace, spelling or Unicode for this comparison.
    A matching quote proves text provenance, not that the flag interprets it correctly.
    """
    observations = flags.model_dump(exclude_unset=True)
    cleared = tuple(
        name for name, observation in observations.items()
        if observation["value"] != "unknown" and (
            observation["evidence"] not in report
            or (observation["value"] == "yes" and name in BODY_PART and not BODY_PART[name].search(observation["evidence"]))
            or armed_without_attack(name, observation))
    )
    for name in cleared:
        del observations[name]
    return Flags.model_validate(observations), cleared


def extract_flags(
    report: str,
    *,
    model: str = DEFAULT_MODEL,
    on_cleanup: Callable[[tuple[str, ...]], None] | None = None,
    on_reply: Callable[[dict], None] | None = None,
    notes: list[dict] | None = None,
) -> Flags:
    if not report.strip():
        raise ValueError("Report text is empty")

    payload = {
        "model": model,
        "messages": [
            {"role": "system", "content": system_prompt()},
            {"role": "user", "content": with_notes(report, notes)},
        ],
        "format": OUTPUT_SCHEMA,
        "stream": False,
        "keep_alive": _keep_alive(),
        # Keep the full instructions/definitions plus room for the reply and retry.
        "options": {"num_ctx": CONTEXT_TOKENS, "num_predict": 1024, "temperature": 0, "seed": 42},
    }
    if model == DEFAULT_MODEL:
        payload["think"] = False  # Reasoning ran past the token budget and took minutes per report.

    first_issue = None
    for attempt in range(2):
        try:
            reply = request("POST", "/api/chat", payload)
            if on_reply is not None:
                on_reply(reply)
            if reply["done"] is not True or reply.get("done_reason") == "length":
                raise ValueError("incomplete response")
            flags, cleared = parse_flags(reply["message"]["content"], allow_unsupported=attempt == 1)
            flags, missing_quotes = verify_evidence(report, flags)
            if missing_quotes and attempt == 0:
                raise EvidenceMismatch("Evidence is not verbatim for: " + ", ".join(missing_quotes))
            cleared = tuple(dict.fromkeys((*cleared, *missing_quotes)))
        except (KeyError, TypeError, ValueError) as error:
            detail = validation_details(error)
            if attempt == 1:
                if first_issue != detail:
                    detail = f"first reply: {first_issue}; retry: {detail}"
                raise ExtractionError(f"No schema-valid reply after two attempts ({detail})") from error
            first_issue = detail
            correction = (
                f"\n\nValidation feedback: {detail}\n"
                "Start again from the caller report. Return ONLY a short JSON array of supported facts. "
                "Use one observation per flag and copy the shortest meaningful exact quote for each fact, "
                "including negation and original spelling. Do not copy the whole report for every flag. "
                "Do not copy these instructions or flag definitions into evidence. Omit unstated facts. "
                "Close the JSON array and stop."
            )
            payload = {
                **payload,
                "messages": [
                    {"role": "system", "content": system_prompt() + correction},
                    {"role": "user", "content": with_notes(report, notes)},
                ],
            }
        else:
            if cleared and on_cleanup is not None:
                on_cleanup(cleared)
            if cleared and not any(getattr(flags, name).value != "unknown" for name in FLAG_DEFINITIONS):
                raise ExtractionError("No supported facts remain after evidence cleanup; human review required")
            return flags
