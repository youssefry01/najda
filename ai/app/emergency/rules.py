"""Configurable, deterministic advisory scoring; never dispatches or assigns units."""

import re
from pathlib import Path
from typing import Literal, get_args

from pydantic import BaseModel, ConfigDict, Field, model_validator
import yaml

from .extract import verify_evidence
from .levels import Level
from .schema import BinaryValue, CATEGORICAL_VALUES, FLAG_DEFINITIONS, Flags


Service = Literal["ambulance", "fire", "police"]
SERVICES = get_args(Service)
RANK = {level: index for index, level in enumerate(Level)}
INTENTIONAL_HARM_FLAGS = ("violence_in_progress", "threat_to_kill", "threat_to_harm", "arson_attempt", "weapon_assault")
# Safety net for unmistakable Egyptian Arabic crime words the 4B model drops in long sentences.
# Fills only unknown flags, quotes the caller's exact word, and skips negated mentions.
# shortcut: keyword lists, not grammar; replace once a fine-tuned extractor handles these reliably.
STREET_WEAPON = re.compile(r"مطو[ةه]|سنج[ةه]|شوم[ةه]|ساطور|مسدس|خرطوش|سلاح")
ATTACK_WOUND = re.compile(r"\S*(?:عوّر|عور|طعن)\S*")
BURN_THREAT = re.compile(r"(?:ه(?:ا)?ي(?:ولع|حرق)|(?:عا[وي]ز|ناوي|بيحاول) ي(?:ولع|حرق))\S*(?: (?:في|فى) \S+)?")
# The caller saying "I passed out" is the patient and is awake on the call now.
SELF_FAINT = re.compile(r"[اأإ]غم[يى] عليا|فقدت الوعي|I (?:passed out|fainted|blacked out)", re.IGNORECASE)
NEGATION = re.compile(r"(?:مش|مفيش|مافيش|محدش|ماحدش|مكانش|ماكانش|معهوش|مامعهوش|بدون|من غير|ولا|no|not|nobody)\s+\S*\s*$")


def caller_said(pattern, report):
    """First non-negated match of pattern in the report, or None."""
    for match in pattern.finditer(report):
        if not NEGATION.search(report[max(0, match.start() - 20):match.start()]):
            return match
    return None


def crime_backstop(report, flags, notes):
    def fill(name, quote, why):
        nonlocal flags
        if getattr(flags, name).value == "unknown":
            flags = flags.model_copy()
            setattr(flags, name, type(getattr(flags, name))(value="yes", evidence=quote, said_by_caller=True))
            notes.append(f"{name} inferred from the caller's words ({why}): {quote}")
    weapon, wound, burn, faint = (caller_said(p, report) for p in (STREET_WEAPON, ATTACK_WOUND, BURN_THREAT, SELF_FAINT))
    if faint:
        fill("caller_is_patient", faint.group(), "first-person fainting")
    if weapon:
        fill("weapon_present", weapon.group(), "street weapon")
    if wound and (weapon or "yes" in (flags.weapon_assault.value, flags.violence_in_progress.value)):
        if weapon:
            fill("weapon_assault", weapon.group(), "street weapon with a wound")
        fill("gunshot_or_stab", wound.group(), "wound word in an attack")
    if burn:
        fill("arson_attempt", burn.group(), "threat to set fire")
    return flags


# A reported injury or symptom means someone is hurt or unwell (patient_present's own definition).
PATIENT_SIGNS = {name: "yes" for name in ("breathing_absent", "breathing_difficulty", "lost_consciousness", "severe_bleeding",
                 "minor_bleeding", "chest_pain", "seizure_or_stiffness", "sudden_weakness_or_speech_change", "choking",
                 "severe_pain", "burn_or_scald", "gunshot_or_stab", "fracture", "head_injury", "caller_is_patient")} | {"responds_to_voice": "no"}


class ConfigModel(BaseModel):
    model_config = ConfigDict(extra="forbid")


class Clause(ConfigModel):
    # Known facts are required even for the plan's explicit uncertainty rules.
    all: dict[str, str] = Field(min_length=1)
    unknown: list[str] = Field(default_factory=list)

    @model_validator(mode="after")
    def valid_conditions(self):
        # Pydantic after validators operate on parsed fields:
        # https://docs.pydantic.dev/latest/concepts/validators/#model-validators
        for flag, value in self.all.items():
            if flag not in FLAG_DEFINITIONS:
                raise ValueError(f"Unknown flag: {flag}")
            allowed = get_args(CATEGORICAL_VALUES.get(flag, BinaryValue))
            if value == "unknown" or value not in allowed:
                raise ValueError(f"Invalid known value for {flag}: {value}")
        if any(flag not in FLAG_DEFINITIONS for flag in self.unknown):
            raise ValueError("Unknown flag in uncertainty condition")
        if set(self.all).intersection(self.unknown):
            raise ValueError("A flag cannot be both known and unknown")
        return self

    def matches(self, flags: Flags) -> bool:
        return all(getattr(flags, key).value == value for key, value in self.all.items()) and all(
            getattr(flags, key).value == "unknown" for key in self.unknown
        )


class Rule(ConfigModel):
    id: str = Field(min_length=1)
    service: Service
    level: Level
    description: str = Field(min_length=1)
    when: list[Clause] = Field(min_length=1)
    uncertainty_reason: str | None = None

    @model_validator(mode="after")
    def explain_uncertainty(self):
        if any(clause.unknown for clause in self.when) and not self.uncertainty_reason:
            raise ValueError("Uncertainty rules need an explicit review reason")
        if self.level == Level.NONE:
            raise ValueError("NONE is the default, not a scoring rule")
        return self


class ReviewAlert(ConfigModel):
    flag: str
    reason: str = Field(min_length=1)
    question: dict[Literal["en", "ar-EG"], str]

    @model_validator(mode="after")
    def valid_alert(self):
        if self.flag not in FLAG_DEFINITIONS or self.flag in CATEGORICAL_VALUES:
            raise ValueError("Review alerts require a known binary flag")
        if set(self.question) != {"en", "ar-EG"} or any(not q.strip() for q in self.question.values()):
            raise ValueError("Review alerts need questions in both languages")
        return self


class RuleConfig(ConfigModel):
    version: str = Field(min_length=1)
    status: Literal["draft", "approved"]
    source: str = Field(min_length=1)
    ambulance_send_threshold: Literal["HIGH", "CRITICAL"]
    rules: list[Rule] = Field(min_length=1)
    review_alerts: list[ReviewAlert] = Field(default_factory=list)

    @model_validator(mode="after")
    def unique_ids(self):
        ids = [rule.id for rule in self.rules]
        if len(ids) != len(set(ids)) or any(key.startswith("OVR-") for key in ids):
            raise ValueError("Rule IDs must be unique and cannot use the reserved OVR- prefix")
        if len({alert.flag for alert in self.review_alerts}) != len(self.review_alerts):
            raise ValueError("Review alert flags must be unique")
        return self


class RecommendationConfig(ConfigModel):
    services: dict[Service, dict[Level, str]]
    ambulance_below_threshold: str = Field(min_length=1)

    @model_validator(mode="after")
    def complete_table(self):
        if set(self.services) != set(SERVICES):
            raise ValueError("Recommendations must cover all three services")
        for levels in self.services.values():
            if set(levels) != set(Level) or any(not text.strip() for text in levels.values()):
                raise ValueError("Each service needs nonempty text for every level")
        return self


class ServiceScore(ConfigModel):
    level: Level
    recommendation: str
    rules_fired: list[str]
    evidence: dict[str, str]


class ScoreResult(ConfigModel):
    advisory_only: Literal[True] = True
    services: dict[Service, ServiceScore]
    overall_level: Level
    rules_version: str
    rules_status: Literal["draft", "approved"]
    ambulance_send_recommended: bool
    flags: dict[str, dict]
    questions_to_ask: list[str]
    notes: list[str]
    needs_human_review: bool
    review_reasons: list[str]
    cleared_flags: list[str]


class UniqueSafeLoader(yaml.SafeLoader):
    """Reject duplicate mapping keys instead of silently changing a policy."""


def unique_mapping(loader, node):
    pairs = loader.construct_pairs(node, deep=True)
    result = {}
    for key, value in pairs:
        if not isinstance(key, str) or key in result:
            raise ValueError("YAML mapping keys must be unique strings")
        result[key] = value
    return result


# SafeLoader only constructs standard data types, not arbitrary Python objects.
# https://pyyaml.org/wiki/PyYAMLDocumentation#loading-yaml
UniqueSafeLoader.add_constructor(yaml.resolver.BaseResolver.DEFAULT_MAPPING_TAG, unique_mapping)


def load_config(directory: str | Path) -> tuple[RuleConfig, RecommendationConfig]:
    directory = Path(directory)
    def read(name):
        return yaml.load((directory / name).read_text(encoding="utf-8"), Loader=UniqueSafeLoader)
    return (
        RuleConfig.model_validate(read("rules.yaml")),
        RecommendationConfig.model_validate(read("recommendations.yaml")),
    )


BLEEDING = re.compile(r"نزيف|بينزف|بتنزف|بينزفوا|bleed", re.IGNORECASE)
QUESTIONS = {
    "location_given": {"en": "Where exactly is the incident?", "ar-EG": "الحادثة فين بالظبط؟"},
    "has_usable_detail": {"en": "What happened?", "ar-EG": "إيه اللي حصل؟"},
    "patient_present": {"en": "Is anyone hurt or unwell?", "ar-EG": "في حد مصاب أو تعبان؟"},
    "everyone_out": {"en": "Is everyone out of the affected place?", "ar-EG": "كل الناس خرجت من المكان؟"},
    "responds_to_voice": {"en": "Does the person respond when spoken to now?", "ar-EG": "الشخص بيرد لما بتكلموه دلوقتي؟"},
    "severe_bleeding": {"en": "Is the bleeding heavy or not stopping?", "ar-EG": "النزيف جامد أو مش بيقف؟"},
    "breathing_absent": {"en": "Is the person breathing?", "ar-EG": "الشخص بيتنفس؟"},
    "lost_consciousness": {"en": "Is the person awake?", "ar-EG": "الشخص فايق؟"},
    "weapon_present": {"en": "Does anyone have a weapon?", "ar-EG": "في حد معاه سلاح؟"},
    "people_inside_or_trapped": {"en": "Is anyone still inside or trapped?", "ar-EG": "في حد لسه جوه أو محبوس؟"},
}


def score_flags(report: str, flags: Flags, config: RuleConfig,
                recommendations: RecommendationConfig, *, language: str = "en", uncertain: tuple[str, ...] = ()) -> ScoreResult:
    """Score evidence-checked flags. No report text leaves this process here.

    uncertain: flags the caller was unsure about or that the notes linked; each still-unknown one with a question is asked.
    """
    if language not in ("en", "ar-EG"):
        raise ValueError("language must be en or ar-EG")
    if not report.strip():
        raise ValueError("Report text is empty")
    flags, cleared = verify_evidence(report, flags)
    reviews = []
    notes = ["Advisory research prototype; a human dispatcher decides. NONE means no rule matched, not confirmed safety."]
    flags = crime_backstop(report, flags, notes)
    if flags.caller_is_patient.value == "yes" and flags.responds_to_voice.value == "unknown":
        # The patient is talking on the call, so they respond to voice now.
        flags = flags.model_copy()
        flags.responds_to_voice = type(flags.responds_to_voice)(value="yes", evidence=flags.caller_is_patient.evidence, said_by_caller=True)
        notes.append("responds_to_voice inferred: the caller is the patient and is talking.")
    sign = next((name for name, value in PATIENT_SIGNS.items() if getattr(flags, name).value == value), None)
    if sign and flags.patient_present.value == "unknown":
        flags = flags.model_copy()
        flags.patient_present = type(flags.patient_present)(value="yes", evidence=getattr(flags, sign).evidence, said_by_caller=True)
        notes.append(f"patient_present inferred from reported {sign}.")
    if flags.suspect_name_given.value == "yes":
        notes.append(f"Caller named the person causing harm: {flags.suspect_name_given.evidence}")
    if config.status == "draft":
        reviews.append("Rules are provisional: the source rubric is still marked draft.")
    if cleared:
        reviews.append("Evidence quotes missing from the report or not supporting the flag: " + ", ".join(cleared))
    questions = []
    for name in ("location_given", "has_usable_detail"):
        if getattr(flags, name).value in ("unknown", "no"):
            reviews.append(f"Missing or unconfirmed {name}; urgency is not lowered.")
            questions.append(QUESTIONS[name][language])

    services = {}
    uncertain_questions = []
    for service in SERVICES:
        fired = []
        evidence = {}
        level = Level.NONE
        for rule in config.rules:
            if rule.service != service:
                continue
            matches = [clause for clause in rule.when if clause.matches(flags)]
            if not matches:
                continue
            fired.append(rule.id)
            level = max(level, rule.level, key=RANK.__getitem__)
            for clause in matches:
                evidence.update({key: getattr(flags, key).evidence for key in clause.all})
            if all(clause.unknown for clause in matches):
                reviews.append(f"{rule.id}: {rule.uncertainty_reason}")
                for clause in matches:
                    uncertain_questions.extend(QUESTIONS[key][language] for key in clause.unknown if key in QUESTIONS)
        services[service] = ServiceScore(level=level, recommendation="", rules_fired=fired, evidence=evidence)

    intentional_harm = any(getattr(flags, name).value == "yes" for name in INTENTIONAL_HARM_FLAGS)
    if flags.not_an_emergency.value == "yes" and intentional_harm:
        reviews.append("Non-emergency claim conflicts with reported intentional harm; matched urgency levels retained for dispatcher review.")
    elif flags.not_an_emergency.value == "yes":
        if any(result.level != Level.NONE for result in services.values()):
            reviews.append("Non-emergency statement conflicts with other matched rules; human review required.")
        for result in services.values():
            result.level = Level.NONE
            result.rules_fired = ["OVR-NON-EMERGENCY"]
            result.evidence = {"not_an_emergency": flags.not_an_emergency.evidence}
        notes.append("Caller explicitly describes a non-emergency; all service levels overridden to NONE (build plan section 6).")
    if services["police"].level == Level.CRITICAL and any(
        getattr(flags, name).value == "yes"
        for name in (*INTENTIONAL_HARM_FLAGS, "weapon_present")
    ):
        notes.append("Ambulance to wait nearby until the scene is safe.")

    for service, result in services.items():
        result.recommendation = recommendations.services[service][result.level]
    ambulance = services["ambulance"]
    send = RANK[ambulance.level] >= RANK[Level(config.ambulance_send_threshold)]
    if ambulance.level == Level.HIGH and not send:
        ambulance.recommendation = recommendations.ambulance_below_threshold
    if all(result.level == Level.NONE for result in services.values()) and flags.not_an_emergency.value != "yes":
        reviews.append("No scoring rule matched; determine whether additional facts or an uncovered rubric case apply.")
    for alert in config.review_alerts:
        if getattr(flags, alert.flag).value == "yes":
            reviews.append(f"{alert.flag}: {alert.reason}")
            uncertain_questions.append(alert.question[language])
    location = [q for q in questions if q == QUESTIONS["location_given"][language]]
    if BLEEDING.search(report) and flags.minor_bleeding.value == "unknown":
        uncertain = (*uncertain, "severe_bleeding")  # Bleeding mentioned, amount not established: ask how heavy.
    caller_unsure = [QUESTIONS[name][language] for name in uncertain if name in QUESTIONS and getattr(flags, name).value == "unknown"]
    # Where it is comes first, then what the caller said they did not know.
    questions = list(dict.fromkeys((*location, *caller_unsure, *questions, *uncertain_questions)))[:2]
    return ScoreResult(
        services=services, overall_level=max((s.level for s in services.values()), key=RANK.__getitem__),
        rules_version=config.version, rules_status=config.status, ambulance_send_recommended=send,
        flags={key: value for key, value in flags.model_dump(exclude_unset=True).items() if value["value"] != "unknown"},
        questions_to_ask=questions, notes=notes, needs_human_review=bool(reviews),
        review_reasons=list(dict.fromkeys(reviews)), cleared_flags=list(cleared),
    )
