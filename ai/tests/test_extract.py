import json
from pathlib import Path
import re
import unittest
from unittest.mock import patch

from pydantic import ValidationError

from app.emergency.extract import ExtractionError, OUTPUT_SCHEMA, PROMPT_VERSION, extract_flags, parse_flags, understand, verify_evidence, with_notes
from app.emergency.schema import Flags


class ExtractionTests(unittest.TestCase):
    def test_current_prompt_examples_have_valid_schema_and_exact_quotes(self):
        prompt = (Path(__file__).resolve().parents[1] / "app" / "emergency" / f"prompt_{PROMPT_VERSION}.md").read_text(encoding="utf-8")
        self.assertNotIn("???", prompt, "Prompt text was corrupted by an ASCII shell pipe")
        examples = re.findall(r"Report: (.+)\n\s+JSON: (.+)", prompt)
        self.assertGreaterEqual(len(examples), 8)
        self.assertLessEqual(len(examples), 12)
        for report, content in examples:
            with self.subTest(report=report):
                flags, cleared = parse_flags(content, allow_unsupported=False)
                self.assertFalse(cleared)
                self.assertFalse(verify_evidence(report, flags)[1])

    def test_defaults_to_unknown_and_keeps_categorical_evidence(self):
        flags = Flags.model_validate({
            "age_group": {"value": "infant", "evidence": "عنده تلات شهور", "said_by_caller": True},
        })
        self.assertEqual(flags.breathing_absent.value, "unknown")
        self.assertEqual(flags.age_group.value, "infant")
        self.assertEqual(flags.age_group.evidence, "عنده تلات شهور")

    def test_known_flag_requires_caller_evidence(self):
        with self.assertRaises(ValidationError):
            Flags.model_validate({
                "smoke_visible": {"value": "yes", "evidence": "", "said_by_caller": True},
            })

    def test_rejects_unsolicited_triage_score(self):
        with self.assertRaises(ValidationError):
            Flags.model_validate({"urgency": "HIGH"})

    def test_retries_invalid_json_then_accepts_explicit_denial(self):
        report = "He didn't pass out."
        result = {"lost_consciousness": {"value": "no", "evidence": report, "said_by_caller": True}}
        with patch("app.emergency.extract.request", side_effect=[
            {"done": True, "message": {"content": "not JSON"}},
            {"done": True, "message": {"content": json.dumps(result)}},
        ]) as call:
            flags = extract_flags(report)

        self.assertEqual(flags.model_dump(exclude_unset=True), result)
        self.assertEqual(call.call_count, 2)
        method, path, payload = call.call_args.args
        self.assertEqual((method, path), ("POST", "/api/chat"))
        self.assertEqual(payload["format"], OUTPUT_SCHEMA)
        self.assertEqual(payload["format"]["type"], "array")
        self.assertEqual(payload["options"]["temperature"], 0)
        self.assertFalse(payload["think"])
        self.assertEqual(payload["messages"][-1]["content"], report)

    def test_understanding_keeps_only_exact_quotes_and_feeds_flag_step(self):
        report = "The dog did not bite me."
        notes = [{"quote": "did not bite me", "meaning": "No bite happened.", "about": "caller", "status": "denied"},
                 {"quote": "الكلب معضنيش", "meaning": "Translated, so not a quote.", "about": "caller", "status": "denied"}]
        with patch("app.emergency.extract.request", return_value={"done": True, "message": {"content": json.dumps(notes)}}):
            kept = understand(report)
        self.assertEqual(kept, notes[:1])
        self.assertIn("(denied; about caller)", with_notes(report, kept))
        self.assertEqual(with_notes(report, []), report)
        with patch("app.emergency.extract.request", return_value={"done": False}):
            self.assertEqual(understand(report), [])

    def test_fails_after_two_invalid_replies(self):
        with patch("app.emergency.extract.request", return_value={"done": False}) as call:
            with self.assertRaisesRegex(ExtractionError, "two"):
                extract_flags("في دخان.")
        self.assertEqual(call.call_count, 2)

    def test_token_limited_reply_is_an_error_even_if_its_prefix_is_valid_json(self):
        with patch("app.emergency.extract.request", return_value={"done": True, "done_reason": "length", "message": {"content": "[]"}}) as call:
            with self.assertRaises(ExtractionError):
                extract_flags("Please check the incident.")
        self.assertEqual(call.call_count, 2)
        self.assertEqual(call.call_args.args[2]["options"]["num_predict"], 1024)

    def test_wire_schema_does_not_weaken_flag_name_or_value_validation(self):
        for result in (
            {"invented_flag": {"value": "yes", "evidence": "smoke", "said_by_caller": True}},
            {"smoke_visible": {"value": "infant", "evidence": "smoke", "said_by_caller": True}},
        ):
            with self.subTest(result=result), patch("app.emergency.extract.request", return_value={
                "done": True, "message": {"content": json.dumps(result)},
            }), self.assertRaises(ExtractionError):
                extract_flags("smoke")

    def test_observation_list_rejects_conflicting_values_and_unknown_names(self):
        item = {"flag": "weapon_present", "value": "yes", "evidence": "knife", "said_by_caller": True}
        for items in ([item, {**item, "value": "no"}], [{**item, "flag": "invented_flag"}]):
            with self.subTest(items=items), self.assertRaises(ValueError):
                parse_flags(json.dumps(items), allow_unsupported=True)

    def test_valid_empty_observation_list_is_not_an_extraction_error(self):
        with patch("app.emergency.extract.request", return_value={"done": True, "message": {"content": "[]"}}):
            self.assertEqual(extract_flags("Please help.").model_dump(exclude_unset=True), {})

    def test_local_evaluation_observer_receives_invalid_and_retried_raw_replies(self):
        replies = [{"done": True, "message": {"content": "invalid"}},
                   {"done": True, "message": {"content": "[]"}, "prompt_eval_count": 123}]
        captured = []
        with patch("app.emergency.extract.request", side_effect=replies):
            extract_flags("No further information.", on_reply=captured.append)
        self.assertEqual(captured, replies)

    def test_explicit_unknowns_are_not_asserted_facts_or_cleanup_failures(self):
        item = {"flag": "weapon_present", "value": "unknown", "evidence": "I cannot tell", "said_by_caller": False}
        for content in ([item], {"weapon_present": {k: v for k, v in item.items() if k != "flag"}}):
            with self.subTest(content=content), patch("app.emergency.extract.request", return_value={
                "done": True, "message": {"content": json.dumps(content)}
            }) as call:
                cleaned = []
                flags = extract_flags("I cannot tell.", on_cleanup=cleaned.extend)
                self.assertEqual(flags.weapon_present.value, "unknown")
                self.assertEqual(flags.weapon_present.evidence, "")
                self.assertFalse(flags.weapon_present.said_by_caller)
                self.assertEqual(cleaned, [])
                self.assertEqual(call.call_count, 1)

    def test_duplicate_feedback_names_the_problem_instead_of_generic_json_failure(self):
        item = {"flag": "animal_bite", "value": "yes", "evidence": "bit me", "said_by_caller": True}
        with patch("app.emergency.extract.request", side_effect=[
            {"done": True, "message": {"content": json.dumps([item, {**item, "value": "no"}])}},
            {"done": True, "message": {"content": json.dumps([item])}},
        ]) as call:
            self.assertEqual(extract_flags("A dog bit me.").animal_bite.value, "yes")
        self.assertIn("Conflicting observations for: animal_bite", call.call_args.args[2]["messages"][0]["content"])

    def test_unknown_duplicate_does_not_conflict_with_a_known_value(self):
        known = {"flag": "suspect_name_given", "value": "yes", "evidence": "اسمه إبراهيم", "said_by_caller": True}
        unknown = {"flag": "suspect_name_given", "value": "unknown", "evidence": "", "said_by_caller": False}
        for order in ([unknown, known], [known, unknown]):
            flags, _ = parse_flags(json.dumps(order), allow_unsupported=False)
            self.assertEqual(flags.suspect_name_given.evidence, "اسمه إبراهيم")

    def test_repeated_agreement_keeps_one_observation_and_still_checks_its_quote(self):
        item = {"flag": "smoke_visible", "value": "yes", "evidence": "smoke", "said_by_caller": True}
        flags, cleared = parse_flags(json.dumps([item, item]), allow_unsupported=False)
        self.assertEqual(list(flags.model_dump(exclude_unset=True)), ["smoke_visible"])
        self.assertEqual(cleared, ())
        with patch("app.emergency.extract.request", return_value={"done": True, "message": {"content": json.dumps([item, item])}}):
            with self.assertRaisesRegex(ExtractionError, "No supported facts"):
                extract_flags("Nothing has been reported.")
