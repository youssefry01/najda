import unittest
from pathlib import Path

from app.emergency.extract import verify_evidence
from app.emergency.rules import load_config, score_flags
from app.emergency.schema import Flags


INDUSTRIAL_FLAGS = ("machinery_entrapment", "chemical_exposure", "confined_space_incident", "electrical_hazard")


class IndustrialTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.config, cls.recommendations = load_config(Path(__file__).resolve().parents[1] / "config")

    def score(self, value, language="en"):
        report = "Factory report."
        data = {name: {"value": value, "evidence": report, "said_by_caller": True} for name in INDUSTRIAL_FLAGS} if value != "unknown" else {}
        return score_flags(report, Flags.model_validate(data), self.config, self.recommendations, language=language)

    def test_denied_and_unknown_hazards_do_not_trigger_industrial_rules(self):
        for value in ("no", "unknown"):
            result = self.score(value)
            self.assertEqual(result.overall_level, "NONE")
            self.assertFalse(any(any(name + ":" in reason for name in INDUSTRIAL_FLAGS) for reason in result.review_reasons))

    def test_missing_quotes_clear_industrial_assertions(self):
        flags = Flags.model_validate({name: {"value": "yes", "evidence": "invented quote", "said_by_caller": True} for name in INDUSTRIAL_FLAGS})
        checked, cleared = verify_evidence("Factory report.", flags)
        self.assertEqual(set(cleared), set(INDUSTRIAL_FLAGS))
        self.assertTrue(all(getattr(checked, name).value == "unknown" for name in INDUSTRIAL_FLAGS))

    def test_chemical_exposure_requires_reported_patient(self):
        report = "Factory report."
        for value in ("yes", "no", "unknown"):
            data = {"chemical_exposure": {"value": "yes", "evidence": report, "said_by_caller": True}}
            if value != "unknown":
                data["patient_present"] = {"value": value, "evidence": report, "said_by_caller": True}
            result = score_flags(report, Flags.model_validate(data), self.config, self.recommendations)
            self.assertEqual(result.services["ambulance"].level, "HIGH" if value == "yes" else "NONE")
            self.assertEqual(result.ambulance_send_recommended, value == "yes")

    def test_critical_injury_and_police_rules_still_win(self):
        report = "Factory report."
        flags = Flags.model_validate({name: {"value": "yes", "evidence": report, "said_by_caller": True} for name in ("machinery_entrapment", "severe_bleeding", "weapon_assault")})
        result = score_flags(report, flags, self.config, self.recommendations)
        self.assertEqual(result.services["ambulance"].level, "CRITICAL")
        self.assertEqual(result.services["fire"].level, "HIGH")
        self.assertEqual(result.services["police"].level, "CRITICAL")
        self.assertIn("AMB-14", result.services["ambulance"].rules_fired)
        self.assertTrue(result.ambulance_send_recommended)

    def test_industrial_alert_questions_available_in_both_languages(self):
        for language in ("en", "ar-EG"):
            for name in INDUSTRIAL_FLAGS:
                report = "Factory report."
                flags = Flags.model_validate({key: {"value": "yes", "evidence": report, "said_by_caller": True} for key in (name, "location_given", "has_usable_detail")})
                result = score_flags(report, flags, self.config, self.recommendations, language=language)
                alert = next(alert for alert in self.config.review_alerts if alert.flag == name)
                self.assertIn(alert.question[language], result.questions_to_ask)
                self.assertEqual(result.services["police"].level, "NONE")


if __name__ == "__main__":
    unittest.main()
