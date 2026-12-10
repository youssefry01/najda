"""The adapter between extract.py (Ollama dialect) and Ollama / OpenAI-compatible APIs.

Uses a throw-away local HTTP server, so it needs no model, no network and no third-party packages.
"""
import json
import os
import threading
import time
import unittest
from http.server import BaseHTTPRequestHandler, HTTPServer
from unittest.mock import patch

from app.emergency import llm

SCHEMA = {"type": "array", "items": {"$ref": "#/$defs/Item"}, "$defs": {"Item": {"type": "object"}}}
PAYLOAD = {
    "model": "m1", "stream": False, "think": False, "format": SCHEMA,
    "messages": [{"role": "system", "content": "SYS"}, {"role": "user", "content": "REPORT"}],
    "options": {"num_ctx": 8192, "num_predict": 777, "temperature": 0, "seed": 42},
}


class Fake(BaseHTTPRequestHandler):
    seen: list = []
    reply = {"status": 200, "body": {}, "delay": 0}

    def log_message(self, *_):
        pass

    def _answer(self):
        time.sleep(self.reply["delay"])
        raw = json.dumps(self.reply["body"]).encode()
        self.send_response(self.reply["status"])
        self.send_header("Content-Length", str(len(raw)))
        self.end_headers()
        try:
            self.wfile.write(raw)
        except BrokenPipeError:      # the client gave up (timeout test)
            pass

    def do_GET(self):
        Fake.seen.append({"path": self.path, "auth": self.headers.get("Authorization")})
        self._answer()

    def do_POST(self):
        body = json.loads(self.rfile.read(int(self.headers["Content-Length"])))
        Fake.seen.append({"path": self.path, "auth": self.headers.get("Authorization"), "body": body})
        self._answer()


class AdapterTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.server = HTTPServer(("127.0.0.1", 0), Fake)
        cls.url = f"http://127.0.0.1:{cls.server.server_port}"
        threading.Thread(target=cls.server.serve_forever, daemon=True).start()

    @classmethod
    def tearDownClass(cls):
        cls.server.shutdown()

    def setUp(self):
        Fake.seen = []
        Fake.reply = {"status": 200, "body": {}, "delay": 0}

    def env(self, **extra):
        base = {"LLM_PROVIDER": "openai", "LLM_BASE_URL": self.url + "/v1", "LLM_API_KEY": "sk-test",
                "LLM_TIMEOUT_SECONDS": "5"}
        return patch.dict(os.environ, {**base, **extra})

    def chat(self, content, finish="stop"):
        Fake.reply["body"] = {"choices": [{"message": {"content": content}, "finish_reason": finish}]}

    # ---- openai-compatible
    def test_openai_request_translation_and_unwrap(self):
        self.chat(json.dumps({"items": [{"flag": "fall"}]}, ensure_ascii=False))
        with self.env():
            reply = llm.request("POST", "/api/chat", PAYLOAD)
        sent = Fake.seen[0]
        self.assertEqual(sent["path"], "/v1/chat/completions")
        self.assertEqual(sent["auth"], "Bearer sk-test")
        body = sent["body"]
        self.assertEqual((body["model"], body["max_tokens"], body["temperature"], body["seed"]), ("m1", 777, 0, 42))
        self.assertNotIn("think", body)
        self.assertNotIn("options", body)
        schema = body["response_format"]["json_schema"]["schema"]
        self.assertEqual(schema["type"], "object")                       # arrays are nested under "items"
        self.assertEqual(schema["properties"]["items"]["type"], "array")
        self.assertIn("$defs", schema)                                   # $ref targets stay resolvable
        self.assertNotIn("$defs", schema["properties"]["items"])
        self.assertFalse(body["response_format"]["json_schema"]["strict"])
        self.assertEqual(reply, {"done": True, "done_reason": "stop", "message": {"content": '[{"flag": "fall"}]'}})
        self.assertEqual(PAYLOAD["messages"][0]["content"], "SYS")       # caller's payload is not mutated

    def test_length_finish_reason_and_code_fences(self):
        self.chat("```json\n{\"items\": []}\n```", finish="length")
        with self.env():
            reply = llm.request("POST", "/api/chat", PAYLOAD)
        self.assertEqual(reply["done_reason"], "length")                 # extract.py treats this as incomplete
        self.assertEqual(reply["message"]["content"], "[]")

    def test_json_object_mode_puts_schema_in_the_prompt(self):
        self.chat('{"items": []}')
        with self.env(LLM_JSON_MODE="json_object"):
            llm.request("POST", "/api/chat", PAYLOAD)
        body = Fake.seen[0]["body"]
        self.assertEqual(body["response_format"], {"type": "json_object"})
        self.assertIn("JSON Schema", body["messages"][0]["content"])
        self.assertTrue(body["messages"][0]["content"].startswith("SYS"))

    def test_extra_body_is_merged(self):
        self.chat('{"items": []}')
        with self.env(LLM_EXTRA_BODY='{"reasoning": {"enabled": false}}'):
            llm.request("POST", "/api/chat", PAYLOAD)
        self.assertEqual(Fake.seen[0]["body"]["reasoning"], {"enabled": False})

    def test_http_error_becomes_runtime_error_without_the_report(self):
        Fake.reply.update(status=500, body={"error": "boom"})
        with self.env(), self.assertRaises(RuntimeError) as caught:
            llm.request("POST", "/api/chat", PAYLOAD)
        self.assertIn("500", str(caught.exception))
        self.assertNotIn("REPORT", str(caught.exception))

    def test_timeout(self):
        self.chat("{}")
        Fake.reply["delay"] = 1.0
        with self.env(LLM_TIMEOUT_SECONDS="0.2"), self.assertRaises(TimeoutError):
            llm.request("POST", "/api/chat", PAYLOAD)

    def test_unexpected_shape(self):
        Fake.reply["body"] = {"nope": 1}
        with self.env(), self.assertRaises(RuntimeError):
            llm.request("POST", "/api/chat", PAYLOAD)

    # ---- ollama passthrough
    def test_ollama_payload_is_forwarded_unchanged(self):
        Fake.reply["body"] = {"done": True, "message": {"content": "[]"}}
        with patch.dict(os.environ, {"LLM_PROVIDER": "ollama", "OLLAMA_URL": self.url}):
            reply = llm.request("POST", "/api/chat", PAYLOAD)
        self.assertEqual(Fake.seen[0]["path"], "/api/chat")
        self.assertEqual(Fake.seen[0]["body"], PAYLOAD)
        self.assertEqual(reply, {"done": True, "message": {"content": "[]"}})

    # ---- config + status
    def test_config_problems(self):
        with patch.dict(os.environ, {"LLM_PROVIDER": "nope"}):
            self.assertTrue(llm.config_problems())
        with patch.dict(os.environ, {"LLM_PROVIDER": "openai", "LLM_BASE_URL": "", "LLM_API_KEY": ""}):
            self.assertEqual(len(llm.config_problems()), 2)
        with patch.dict(os.environ, {"LLM_PROVIDER": "ollama", "LLM_EXTRA_BODY": "[1]"}):
            self.assertTrue(llm.config_problems())
        with self.env():
            self.assertEqual(llm.config_problems(), [])

    def test_status_never_raises(self):
        with patch.dict(os.environ, {"LLM_PROVIDER": "ollama", "OLLAMA_URL": "http://127.0.0.1:1"}):
            self.assertFalse(llm.status()["ready"])
        Fake.reply["body"] = {"data": []}
        with self.env():
            self.assertTrue(llm.status()["ready"])
        self.assertEqual(Fake.seen[-1]["path"], "/v1/models")


if __name__ == "__main__":
    unittest.main()
