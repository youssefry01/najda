import json
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch

from pydantic import ValidationError
import yaml

from app.emergency.levels import Level
from app.emergency.rules import Clause, RuleConfig, load_config, score_flags
from app.emergency.schema import Flags


CONFIG_DIR = Path(__file__).resolve().parents[1] / "config"


def flags_for(**values):
    """Synthetic evidence for isolated policy tests, not extractor accuracy tests."""
    observations = {key: {"value": value, "evidence": f"{key}={value}", "said_by_caller": True}
                    for key, value in values.items()}
    return "; ".join(item["evidence"] for item in observations.values()) or "Please help.", Flags.model_validate(observations)


def singles(names):
    return [{name: "yes"} for name in names.split()]


# Independent business examples, including each alternative within every rule.
CASES = {
    "AMB-16": ("ambulance", "HIGH", singles("digit_amputation")),
    "AMB-14": ("ambulance", "HIGH", singles("machinery_entrapment")),
    "AMB-15": ("ambulance", "HIGH", [{"chemical_exposure": "yes", "patient_present": "yes"}]),
    "FIRE-07": ("fire", "HIGH", singles("machinery_entrapment chemical_spill confined_space_incident electrical_hazard")),
    "AMB-01": ("ambulance", "CRITICAL", [{"breathing_absent": "yes"}]),
    "AMB-02": ("ambulance", "CRITICAL", [{"responds_to_voice": "no"}]),
    "AMB-03": ("ambulance", "CRITICAL", [{"choking": "yes", "lost_consciousness": "yes"}]),
    "AMB-04": ("ambulance", "CRITICAL", singles("severe_bleeding gunshot_or_stab")),
    "AMB-05": ("ambulance", "CRITICAL", [{"pedestrian_struck": "yes", "high_speed_or_highway": "yes"}]),
    "AMB-06": ("ambulance", "CRITICAL", [dict(people_inside_or_trapped="yes", **item) for item in singles("flames_visible structure_collapse")]),
    "AMB-07": ("ambulance", "CRITICAL", [dict(person_inside_not_answering="yes", **item) for item in singles("flames_visible smoke_visible")]),
    "AMB-08": ("ambulance", "HIGH", singles("chest_pain breathing_difficulty sudden_weakness_or_speech_change poison_or_overdose caustic_or_battery_swallowed submersion fall_from_height lost_consciousness seizure_or_stiffness choking")),
    "AMB-17": ("ambulance", "HIGH", [dict(patient_present="yes", **item) for item in singles("road_crash pedestrian_struck violence_in_progress weapon_assault")]),
    "AMB-09": ("ambulance", "HIGH", singles("road_crash pedestrian_struck")),
    "AMB-10": ("ambulance", "HIGH", [dict(age_group="infant", **item) for item in singles("road_crash pedestrian_struck high_speed_or_highway fall fall_from_height burn_or_scald poison_or_overdose caustic_or_battery_swallowed submersion electric_shock labour gunshot_or_stab fracture head_injury")]),
    "AMB-11": ("ambulance", "MEDIUM", singles("burn_or_scald fall severe_pain minor_bleeding electric_shock labour animal_bite heat_exposure diabetes_related_problem fracture head_injury")),
    "AMB-20": ("ambulance", "HIGH", [{flag: "yes", **at_risk} for flag in ("weapon_assault", "violence_in_progress", "arson_attempt", "threat_to_harm", "threat_to_kill") for at_risk in ({"victim_count": "several"}, {"victim_count": "many"}, {"large_crowd": "yes"})]),
    "AMB-18": ("ambulance", "HIGH", [*singles("explosion structure_collapse pregnancy_bleeding"), *[dict(patient_present="yes", **item) for item in singles("explosion structure_collapse")]]),
    "AMB-19": ("ambulance", "CRITICAL", [{cause: "yes", "victim_count": count, **hurt} for cause in ("road_crash", "pedestrian_struck") for count in ("several", "many") for hurt in ({}, {"patient_present": "yes"})]),
    "FIRE-08": ("fire", "HIGH", [*[dict(location_type="outdoors", **item) for item in singles("submersion electric_shock")], {"submersion": "yes", "road_crash": "yes"}]),
    "FIRE-09": ("fire", "MEDIUM", singles("suspicious_package arson_attempt lift_entrapment water_flooding")),
    "POL-07": ("police", "HIGH", [*singles("pedestrian_struck structure_collapse suspicious_package"), {"road_crash": "yes", "large_crowd": "yes"}, {"road_crash": "yes", "victim_count": "several"}, {"road_crash": "yes", "victim_count": "many"}]),
    "POL-08": ("police", "MEDIUM", [*singles("explosion stalking_or_harassment"), {"submersion": "yes", "location_type": "outdoors"}]),
    "AMB-12": ("ambulance", "HIGH", [{"electric_shock": "yes", "lost_consciousness": "yes"}]),
    "AMB-13": ("ambulance", "HIGH", [{"smoke_visible": "yes", "people_inside_or_trapped": "yes"}]),
    "FIRE-01": ("fire", "CRITICAL", [{hazard: "yes", people: "yes"} for hazard in ("flames_visible", "smoke_visible") for people in ("people_inside_or_trapped", "person_inside_not_answering")]),
    "FIRE-02": ("fire", "CRITICAL", [dict(location_type="building", **item, **evacuation) for item in singles("flames_visible smoke_visible") for evacuation in ({}, {"everyone_out": "no"})]),
    "FIRE-03": ("fire", "CRITICAL", [{"road_crash": "yes", "flames_visible": "yes"}, {"in_tunnel": "yes", "flames_visible": "yes"}, {"in_tunnel": "yes", "smoke_visible": "yes"}, {"structure_collapse": "yes"}]),
    "FIRE-04": ("fire", "HIGH", [*singles("flames_visible explosion"), {"gas_or_fuel_leak": "yes", "road_crash": "yes"}, {"gas_or_fuel_leak": "yes", "location_type": "building"}]),
    "FIRE-05": ("fire", "HIGH", [{"smoke_visible": "yes", "location_type": "building"}]),
    "FIRE-06": ("fire", "MEDIUM", singles("gas_or_fuel_leak suspected_carbon_monoxide")),
    "POL-01": ("police", "CRITICAL", singles("weapon_present violence_in_progress threat_to_kill threat_to_harm arson_attempt weapon_assault")),
    "POL-02": ("police", "HIGH", singles("crime_in_progress hit_and_run dangerous_driver missing_person vulnerable_person_at_risk gunshot_or_stab")),
    "POL-03": ("police", "HIGH", [dict(road_crash="yes", **item) for item in [*singles("patient_present breathing_absent lost_consciousness burn_or_scald gunshot_or_stab submersion"), {"responds_to_voice": "no"}]]),
    "POL-04": ("police", "HIGH", [dict(road_blocked_or_hazard="yes", **item) for item in singles("high_speed_or_highway in_tunnel")]),
    "POL-05": ("police", "MEDIUM", [dict(flames_visible="yes", **item) for item in [{"location_type": "building"}, *singles("road_crash road_blocked_or_hazard high_speed_or_highway in_tunnel")]]),
    "POL-06": ("police", "MEDIUM", [{"road_crash": "yes", "road_blocked_or_hazard": "yes", "patient_present": "no"}]),
}


class RuleTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.config, cls.recommendations = load_config(CONFIG_DIR)

    def score(self, values, config=None):
        report, flags = flags_for(**values)
        return score_flags(report, flags, config or self.config, self.recommendations)

    def test_every_rule_and_alternative_has_a_business_example(self):
        self.assertEqual(set(CASES), {r.id for r in self.config.rules})
        for rule in self.config.rules:
            service, level, examples = CASES[rule.id]
            isolated = self.config.model_copy(update={"rules": [rule]})
            covered = set()
            for example in examples:
                with self.subTest(rule=rule.id, example=example):
                    result = self.score(example, isolated)
                    self.assertEqual(result.services[service].level, level)
                    self.assertEqual(result.services[service].rules_fired, [rule.id])
                    self.assertEqual(result.overall_level, level)
                    _, flags = flags_for(**example)
                    covered.update(i for i, clause in enumerate(rule.when) if clause.matches(flags))
            self.assertEqual(covered, set(range(len(rule.when))), rule.id)

    def test_each_clause_requires_all_known_facts_unknown_never_means_no(self):
        for rule in self.config.rules:
            for clause in rule.when:
                for missing in clause.all:
                    values = {k: v for k, v in clause.all.items() if k != missing}
                    _, flags = flags_for(**values)
                    with self.subTest(rule=rule.id, missing=missing):
                        self.assertFalse(clause.matches(flags))
                for unknown in clause.unknown:
                    _, flags = flags_for(**clause.all, **{unknown: "no"})
                    self.assertFalse(clause.matches(flags))

    def test_empty_flags_do_not_fire_rules(self):
        result = self.score({})
        self.assertEqual(result.overall_level, "NONE")
        self.assertTrue(result.needs_human_review)
        self.assertFalse(result.ambulance_send_recommended)

    def test_highest_level_and_all_fired_reasons_are_retained(self):
        result = self.score({"minor_bleeding": "yes", "chest_pain": "yes", "breathing_absent": "yes"})
        self.assertEqual(result.services["ambulance"].level, "CRITICAL")
        self.assertEqual(result.services["ambulance"].rules_fired, ["AMB-01", "AMB-08", "AMB-11"])

    def test_ambulance_threshold_changes_recommendation_not_level(self):
        result = self.score({"chest_pain": "yes"})
        self.assertTrue(result.ambulance_send_recommended)
        critical_only = self.config.model_copy(update={"ambulance_send_threshold": "CRITICAL"})
        result = self.score({"chest_pain": "yes"}, critical_only)
        self.assertEqual(result.services["ambulance"].level, "HIGH")
        self.assertFalse(result.ambulance_send_recommended)
        self.assertEqual(result.services["ambulance"].recommendation, self.recommendations.ambulance_below_threshold)
        self.assertTrue(self.score({"breathing_absent": "yes"}, critical_only).ambulance_send_recommended)

    def test_quality_flags_do_not_lower_levels_and_questions_come_first(self):
        result = self.score({"breathing_absent": "yes", "location_given": "no", "has_usable_detail": "no"})
        self.assertEqual(result.overall_level, "CRITICAL")
        self.assertTrue(result.needs_human_review)
        self.assertEqual(result.questions_to_ask, ["Where exactly is the incident?", "What happened?"])

    def test_non_emergency_override_is_explicit_and_conflicts_are_reviewed(self):
        for values in ({"not_an_emergency": "yes"}, {"not_an_emergency": "yes", "breathing_absent": "yes"}):
            result = self.score(values)
            self.assertEqual(result.overall_level, "NONE")
            self.assertFalse(result.ambulance_send_recommended)
            self.assertTrue(all(s.rules_fired == ["OVR-NON-EMERGENCY"] for s in result.services.values()))
        self.assertTrue(any("conflicts" in text for text in result.review_reasons))

    def test_non_emergency_no_or_unknown_does_not_override(self):
        for values in ({}, {"not_an_emergency": "no"}):
            result = self.score(dict(breathing_absent="yes", **values))
            self.assertEqual(result.overall_level, "CRITICAL")

    def test_scene_safety_note_without_inventing_an_ambulance_patient(self):
        for flag in ("weapon_present", "violence_in_progress", "threat_to_kill", "threat_to_harm", "arson_attempt", "weapon_assault"):
            result = self.score({flag: "yes"})
            self.assertEqual(result.services["police"].level, "CRITICAL")
            self.assertEqual(result.services["ambulance"].level, "NONE")
            self.assertIn("Ambulance to wait nearby until the scene is safe.", result.notes)

    def test_intentional_harm_is_not_cancelled_by_a_non_emergency_claim(self):
        for flag in ("violence_in_progress", "threat_to_kill", "threat_to_harm", "arson_attempt", "weapon_assault"):
            result = self.score({flag: "yes", "not_an_emergency": "yes"})
            self.assertEqual(result.services["police"].level, "CRITICAL")
            self.assertIn("POL-01", result.services["police"].rules_fired)
            self.assertTrue(any("intentional harm" in reason for reason in result.review_reasons))

    def test_accidental_injury_and_denied_intent_do_not_add_police(self):
        for value in ("no", "unknown"):
            values = {"burn_or_scald": "yes"}
            if value == "no":
                values.update({k: value for k in ("threat_to_harm", "arson_attempt", "weapon_assault", "violence_in_progress")})
            self.assertEqual(self.score(values).services["police"].level, "NONE")

    def test_screenshot_arson_quote_routes_to_police_without_inventing_flames(self):
        report = "فيه واحد ماسك انبوبه وعاوز يولع في الشارع مفيش حد عارف يخرج من الشارع"
        flags = Flags.model_validate({"arson_attempt": {"value": "yes", "evidence": "عاوز يولع في الشارع", "said_by_caller": True}})
        result = score_flags(report, flags, self.config, self.recommendations, language="ar-EG")
        self.assertEqual(result.services["police"].level, "CRITICAL")
        self.assertEqual(result.services["police"].evidence["arson_attempt"], "عاوز يولع في الشارع")
        self.assertEqual(result.services["fire"].level, "MEDIUM")
        self.assertNotIn("FIRE-04", result.services["fire"].rules_fired)

    def test_egypt_rules_respect_denied_injury_and_indoor_scenes(self):
        for rule, values in (("AMB-19", {"road_crash": "yes", "victim_count": "several"}), ("AMB-18", {"explosion": "yes"}), ("AMB-18", {"structure_collapse": "yes"})):
            with self.subTest(values=values):
                self.assertEqual(self.score({**values, "patient_present": "no"}).services["ambulance"].level, "NONE")
                self.assertTrue(any(r.startswith(rule + ":") for r in self.score(values).review_reasons))
        for flag in ("submersion", "electric_shock"):
            result = self.score({flag: "yes", "location_type": "building"})
            self.assertNotIn("FIRE-08", result.services["fire"].rules_fired)
            self.assertNotIn("POL-08", result.services["police"].rules_fired)

    def test_reported_symptom_counts_as_a_patient_without_overriding_a_denial(self):
        result = self.score({"explosion": "yes", "breathing_difficulty": "yes"})
        self.assertEqual(result.services["ambulance"].level, "HIGH")
        self.assertFalse(any(r.startswith("AMB-18:") for r in result.review_reasons))
        self.assertNotIn("Is anyone hurt or unwell?", result.questions_to_ask)
        self.assertEqual(result.flags["patient_present"]["value"], "yes")
        result = self.score({"road_crash": "yes", "victim_count": "many", "breathing_difficulty": "yes"})
        self.assertEqual(result.services["ambulance"].level, "CRITICAL")
        self.assertFalse(any(r.startswith("AMB-19:") for r in result.review_reasons))
        for sign in ({"responds_to_voice": "no"}, {"burn_or_scald": "yes"}):
            self.assertFalse(any(r.startswith("AMB-18:") for r in self.score({"explosion": "yes", **sign}).review_reasons))
        self.assertNotIn("patient_present", self.score({"explosion": "yes", "responds_to_voice": "yes"}).flags)
        result = self.score({"explosion": "yes", "minor_bleeding": "yes", "patient_present": "no"})
        self.assertEqual(result.flags["patient_present"]["value"], "no")

    def test_attack_wound_word_marks_a_stab_only_during_an_attack(self):
        report = "واحد ماسك مطوه ومعور واحد في مشو"
        attack = {"weapon_assault": {"value": "yes", "evidence": "ماسك مطوه", "said_by_caller": True}}
        result = score_flags(report, Flags.model_validate(attack), self.config, self.recommendations, language="ar-EG")
        self.assertEqual(result.flags["gunshot_or_stab"]["evidence"], "ومعور")
        self.assertEqual(result.services["ambulance"].level, "CRITICAL")
        accident = "اتعورت من الإزاز"
        result = score_flags(accident, Flags.model_validate({"patient_present": {"value": "yes", "evidence": accident, "said_by_caller": True}}),
                             self.config, self.recommendations, language="ar-EG")
        self.assertNotIn("gunshot_or_stab", result.flags)
        denied = {**attack, "gunshot_or_stab": {"value": "no", "evidence": "ومعور", "said_by_caller": True}}
        result = score_flags(report, Flags.model_validate(denied), self.config, self.recommendations, language="ar-EG")
        self.assertEqual(result.flags["gunshot_or_stab"]["value"], "no")

    def test_bleeding_without_amount_asks_how_heavy(self):
        report = "الميكانيكي بينزف بس مش عارف قد إيه. إحنا في ورشة التصليح."
        flags = Flags.model_validate({"location_given": {"value": "yes", "evidence": "إحنا في ورشة التصليح", "said_by_caller": True},
                                      "has_usable_detail": {"value": "yes", "evidence": "الميكانيكي بينزف", "said_by_caller": True}})
        result = score_flags(report, flags, self.config, self.recommendations, language="ar-EG")
        self.assertIn("النزيف جامد أو مش بيقف؟", result.questions_to_ask)
        heavy = Flags.model_validate({"severe_bleeding": {"value": "yes", "evidence": "الميكانيكي بينزف", "said_by_caller": True}})
        self.assertNotIn("النزيف جامد أو مش بيقف؟", score_flags(report, heavy, self.config, self.recommendations, language="ar-EG").questions_to_ask)

    def test_crime_backstop_catches_owner_report_the_model_missed(self):
        report = "فيه واحد ماسك مطوه معور واحد تاني في وشو وهو بينزف جامد اسمو ابراهيم برهومه ومعاه انبوبه بيقول هايولع في الشارع"
        bleeding = {"severe_bleeding": {"value": "yes", "evidence": "بينزف جامد", "said_by_caller": True}}
        result = score_flags(report, Flags.model_validate(bleeding), self.config, self.recommendations, language="ar-EG")
        self.assertEqual({k: v.level for k, v in result.services.items()}, {"ambulance": "CRITICAL", "fire": "MEDIUM", "police": "CRITICAL"})
        self.assertEqual(result.flags["weapon_present"]["evidence"], "مطوه")
        self.assertEqual(result.flags["arson_attempt"]["evidence"], "هايولع في الشارع")
        for safe in ("مش معاه مطوه ولا حاجة", "اتعورت من الإزاز", "هولع البوتاجاز", "محدش بيحاول يحرق حاجة"):
            with self.subTest(report=safe):
                result = score_flags(safe, Flags(), self.config, self.recommendations, language="ar-EG")
                self.assertNotIn("weapon_present", result.flags)
                self.assertNotIn("gunshot_or_stab", result.flags)
                self.assertNotIn("arson_attempt", result.flags)

    def test_caller_who_is_the_patient_is_responsive(self):
        result = self.score({"choking": "yes", "lost_consciousness": "yes", "caller_is_patient": "yes"})
        self.assertEqual(result.services["ambulance"].level, "HIGH")
        self.assertNotIn("AMB-03", result.services["ambulance"].rules_fired)
        report = "الاكل وقف في زوري وقعدت اكح لحد ما اغمي عليا"
        flags = Flags.model_validate({"choking": {"value": "yes", "evidence": "الاكل وقف في زوري", "said_by_caller": True},
                                      "lost_consciousness": {"value": "yes", "evidence": "اغمي عليا", "said_by_caller": True}})
        self.assertEqual(score_flags(report, flags, self.config, self.recommendations, language="ar-EG").services["ambulance"].level, "HIGH")
        result = self.score({"choking": "yes", "lost_consciousness": "yes"})
        self.assertEqual(result.services["ambulance"].level, "CRITICAL")
        self.assertTrue(any(r.startswith("AMB-03:") for r in result.review_reasons))

    def test_body_part_flags_need_the_body_part_in_their_quote(self):
        report = "كنت بعمل شاي ووقع علي رجلي"
        flags = Flags.model_validate({"head_injury": {"value": "yes", "evidence": report, "said_by_caller": True}})
        result = score_flags(report, flags, self.config, self.recommendations, language="ar-EG")
        self.assertIn("head_injury", result.cleared_flags)
        report = "وقع على دماغه"
        flags = Flags.model_validate({"head_injury": {"value": "yes", "evidence": report, "said_by_caller": True}})
        self.assertEqual(score_flags(report, flags, self.config, self.recommendations).flags["head_injury"]["value"], "yes")

    def test_unsupported_evidence_cannot_trigger_a_rule(self):
        _, flags = flags_for(breathing_absent="yes")
        result = score_flags("Please help.", flags, self.config, self.recommendations)
        self.assertEqual(result.overall_level, "NONE")
        self.assertEqual(result.cleared_flags, ["breathing_absent"])

    def test_uncertainty_is_explicit_and_denial_is_not_unknown(self):
        result = self.score({"road_crash": "yes"})
        self.assertEqual(result.services["ambulance"].level, "HIGH")
        self.assertTrue(any("AMB-09" in text for text in result.review_reasons))
        result = self.score({"road_crash": "yes", "patient_present": "no"})
        self.assertEqual(result.services["ambulance"].level, "NONE")
        result = self.score({"flames_visible": "yes", "location_type": "building", "everyone_out": "yes"})
        self.assertEqual(result.services["fire"].level, "HIGH")
        result = self.score({"flames_visible": "yes", "location_type": "building"})
        self.assertEqual(result.services["fire"].level, "CRITICAL")
        self.assertTrue(any("FIRE-02" in text for text in result.review_reasons))

    def test_arabic_questions_and_evidence_are_preserved(self):
        report = "مش بيرد"
        flags = Flags.model_validate({"responds_to_voice": {"value": "no", "evidence": report, "said_by_caller": True}})
        result = score_flags(report, flags, self.config, self.recommendations, language="ar-EG")
        self.assertEqual(result.services["ambulance"].evidence, {"responds_to_voice": report})
        self.assertEqual(result.questions_to_ask, ["الحادثة فين بالظبط؟", "إيه اللي حصل؟"])

    def test_ten_hand_annotated_workbook_rows(self):
        fixtures = json.loads((Path(__file__).parent / "fixtures" / "rules_workbook_cases.json").read_text(encoding="utf-8"))
        self.assertEqual(len(fixtures), 10)
        for row in fixtures:
            with self.subTest(scenario=row["scenario_id"]):
                flags = Flags.model_validate(row["flags"])
                result = score_flags(row["report"], flags, self.config, self.recommendations)
                self.assertEqual(result.cleared_flags, [])
                self.assertEqual({s: v.level.value for s, v in result.services.items()}, row["expected_policy_levels"])

    def test_rejects_invalid_policy_values(self):
        for clause in ({"all": {"typo": "yes"}}, {"all": {"road_crash": "unknown"}},
                       {"all": {"road_crash": True}}, {"all": {}},
                       {"all": {"road_crash": "yes"}, "unknown": ["road_crash"]}):
            with self.subTest(clause=clause), self.assertRaises(ValidationError):
                Clause.model_validate(clause)
        for change in ({"ambulance_send_threshold": "MEDIUM"}, {"rules": [self.config.rules[0].model_dump()] * 2}):
            with self.assertRaises(ValidationError):
                RuleConfig.model_validate({**self.config.model_dump(), **change})

    def test_rejects_duplicate_yaml_keys_and_python_objects(self):
        with TemporaryDirectory() as directory:
            path = Path(directory) / "rules.yaml"
            for contents in ("version: v1\nversion: v2\n", "!!python/object/apply:os.system ['echo unsafe']"):
                path.write_text(contents, encoding="utf-8")
                with self.assertRaises((ValueError, yaml.YAMLError)):
                    load_config(directory)
