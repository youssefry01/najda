import json
from pathlib import Path
import unittest
from unittest.mock import patch

from app.emergency.extract import ExtractionError, extract_flags, verify_evidence
from app.emergency.rules import load_config, score_flags
from app.emergency.schema import Flags


def observation(value, evidence):
    return {"value": value, "evidence": evidence, "said_by_caller": True}


class EvidenceTests(unittest.TestCase):
    def test_invented_quote_is_cleared_without_mutating_input(self):
        original = Flags.model_validate({
            "breathing_absent": observation("yes", "not breathing"),
            "smoke_visible": observation("yes", "Smoke"),
        })
        flags, cleared = verify_evidence("Smoke is visible.", original)
        self.assertEqual(cleared, ("breathing_absent",))
        self.assertEqual(flags.breathing_absent.value, "unknown")
        self.assertEqual(flags.breathing_absent.evidence, "")
        self.assertFalse(flags.breathing_absent.said_by_caller)
        self.assertNotIn("breathing_absent", flags.model_dump(exclude_unset=True))
        self.assertEqual(original.breathing_absent.value, "yes")
        self.assertEqual(flags.smoke_visible.value, "yes")

    def test_exact_denials_and_arabic_categories_survive(self):
        for name, value, report, quote in [
            ("lost_consciousness", "no", "He didn't pass out.", "didn't pass out"),
            ("responds_to_voice", "no", "كل ما بنادي عليه مبيردش.", "مبيردش"),
            ("age_group", "infant", "الطفل عنده تلات شهور.", "عنده تلات شهور"),
        ]:
            with self.subTest(name=name):
                flags = Flags.model_validate({name: observation(value, quote)})
                checked, cleared = verify_evidence(report, flags)
                self.assertEqual(cleared, ())
                self.assertEqual(getattr(checked, name).value, value)

    def test_armed_person_alone_is_not_violence_in_progress(self):
        for report, quote, kept in [
            ("فيه واحد مسلح قدام باب شقتي ومعاه مطوه", "واحد مسلح قدام باب شقتي", False),
            ("There is an armed man outside my door.", "There is an armed man outside my door", False),
            ("واحد مسلح بيضرب جاري دلوقتي", "واحد مسلح بيضرب جاري", True),
            ("He is stabbing my brother right now!", "He is stabbing my brother", True),
        ]:
            with self.subTest(quote=quote):
                _, cleared = verify_evidence(report, Flags.model_validate({"violence_in_progress": observation("yes", quote)}))
                self.assertEqual(cleared, () if kept else ("violence_in_progress",))

    def test_no_case_whitespace_translation_or_unicode_normalisation(self):
        for report, quote in [
            ("Smoke", "smoke"), ("في  دخان", "في دخان"),
            ("في دخان", "There is smoke"), ("ألم", "الم"),
            ("Smoke and then flames", "Smoke flames"),
        ]:
            with self.subTest(quote=quote):
                _, cleared = verify_evidence(report, Flags.model_validate({
                    "smoke_visible": observation("yes", quote),
                }))
                self.assertEqual(cleared, ("smoke_visible",))

    def test_all_quotes_rejected_after_retry_is_an_extraction_failure(self):
        content = {"smoke_visible": observation("yes", "invented smoke")}
        cleaned = []
        with patch("app.emergency.extract.request", return_value={
            "done": True, "message": {"content": json.dumps(content)},
        }) as call:
            with self.assertRaisesRegex(ExtractionError, "No supported facts"):
                extract_flags("Please help.", on_cleanup=cleaned.extend)
        self.assertEqual(cleaned, ["smoke_visible"])
        self.assertEqual(call.call_count, 2)

    def test_corrected_quotes_keep_typos_and_allow_facts_in_report_order(self):
        report = "their is and accident on the ring road  that alot of peopel hurt bleeding and not responding and their is a man with a knive running towward me "
        wrong = {"road_crash": observation("yes", "there is an accident")}
        corrected = {
            "road_crash": observation("yes", "accident on the ring road"),
            "responds_to_voice": observation("no", "not responding"),
            "weapon_present": observation("yes", "man with a knive"),
        }
        cleaned = []
        with patch("app.emergency.extract.request", side_effect=[
            {"done": True, "message": {"content": json.dumps(wrong)}},
            {"done": True, "message": {"content": json.dumps([
                {"flag": name, **value} for name, value in corrected.items()
            ])}},
        ]) as call:
            flags = extract_flags(report, on_cleanup=cleaned.extend)
        self.assertEqual(call.call_count, 2)
        self.assertIn("not verbatim", call.call_args.args[2]["messages"][0]["content"])
        self.assertEqual(flags.weapon_present.evidence, "man with a knive")
        self.assertEqual(cleaned, [])
        config, recommendations = load_config(Path(__file__).resolve().parents[1] / "config")
        result = score_flags(report, flags, config, recommendations)
        self.assertEqual(result.services["ambulance"].level, "CRITICAL")
        self.assertEqual(result.services["police"].level, "CRITICAL")
        self.assertEqual(result.services["fire"].level, "NONE")

    def test_partial_quote_failure_keeps_supported_facts_after_two_attempts(self):
        content = {"smoke_visible": observation("yes", "invented"),
                   "responds_to_voice": observation("no", "not responding")}
        cleaned = []
        with patch("app.emergency.extract.request", return_value={
            "done": True, "message": {"content": json.dumps(content)},
        }) as call:
            flags = extract_flags("He is not responding.", on_cleanup=cleaned.extend)
        self.assertEqual(call.call_count, 2)
        self.assertEqual(flags.responds_to_voice.value, "no")
        self.assertEqual(flags.smoke_visible.value, "unknown")
        self.assertEqual(cleaned, ["smoke_visible"])

    def test_retry_combines_schema_cleanup_and_missing_quotes(self):
        content = {
            "smoke_visible": observation("yes", ""),
            "flames_visible": observation("yes", "invented flames"),
            "minor_bleeding": observation("yes", "small cut"),
        }
        cleaned = []
        with patch("app.emergency.extract.request", return_value={
            "done": True, "message": {"content": json.dumps(content)},
        }) as call:
            flags = extract_flags("A small cut.", on_cleanup=cleaned.extend)
        self.assertEqual(call.call_count, 2)
        self.assertEqual(cleaned, ["smoke_visible", "flames_visible"])
        self.assertEqual(flags.minor_bleeding.value, "yes")
