import json
from pathlib import Path
import unittest

from app.emergency.rules import load_config, score_flags
from app.emergency.schema import Flags


ROOT = Path(__file__).resolve().parents[1]


class DigitInjuryTests(unittest.TestCase):
    def test_injury_routes_independently_from_rescue_and_violence(self):
        config, recommendations = load_config(ROOT / "config")
        cases = json.loads((ROOT / "tests/fixtures/digit_injury_cases.json").read_text(encoding="utf-8"))["cases"]
        for case in cases:
            # Isolated policy checks; live extraction uses the same fixture via najda.evaluate.
            report = "; ".join(f"{key}={value}" for key, value in case["expected"].items())
            flags = Flags.model_validate({key: {"value": value, "evidence": f"{key}={value}", "said_by_caller": True}
                                         for key, value in case["expected"].items() if value != "unknown"})
            with self.subTest(case=case["id"]):
                result = score_flags(report, flags, config, recommendations)
                self.assertEqual({key: value.level for key, value in result.services.items()}, case["expected_levels"])
                self.assertEqual(result.ambulance_send_recommended, case["expected_levels"]["ambulance"] in ("HIGH", "CRITICAL"))
                self.assertEqual("Ambulance to wait nearby until the scene is safe." in result.notes,
                                 case["expected_levels"]["police"] == "CRITICAL")
                if case["id"] == "DIGIT-07":
                    self.assertTrue(result.needs_human_review)
                    self.assertTrue(any("No scoring rule matched" in reason for reason in result.review_reasons))

    def test_denied_or_unknown_amputation_does_not_trigger_ambulance(self):
        config, recommendations = load_config(ROOT / "config")
        report = "My finger is not cut off."
        for observations in ({}, {"digit_amputation": {"value": "no", "evidence": report, "said_by_caller": True}}):
            with self.subTest(observations=observations):
                result = score_flags(report, Flags.model_validate(observations), config, recommendations)
                self.assertEqual(result.overall_level, "NONE")
                self.assertNotIn("AMB-16", result.services["ambulance"].rules_fired)
