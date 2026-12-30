from io import BytesIO
import json
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch
from urllib.error import HTTPError, URLError

import podcast as p


class ExplanationTests(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        home = patch.object(Path, "home", return_value=Path(folder.name))
        home.start()
        self.addCleanup(home.stop)
        self.path = Path.home() / ".workbuddy/models.json"
        self.path.parent.mkdir()
        self.model = dict(id="deepseek-flash", apiKey="test-key",
                          url="https://api.deepseek.com/chat/completions")
        self.job = dict(task="explain", before=["The negotiations had stalled."],
                        line="They finally broke the ice.", after=["Everyone relaxed."],
                        selection="broke the ice")
        self.save()

    def save(self):
        self.path.write_text(json.dumps([{"id": "deepseek-v4-pro", "apiKey": "other"}, self.model]))

    @patch("podcast.fetch")
    def test_phrase_and_sentence(self, send):
        send.return_value = json.dumps({"choices": [{"message": {"content": "  打破僵局。 "}}]}).encode()
        for phrase in ["broke the ice", ""]:
            job = dict(self.job, selection=phrase, extra="private")
            self.assertEqual(p.run(job), {"explanation": "打破僵局。"})
            self.assertEqual(send.call_args.args[0], self.model["url"])
            self.assertEqual(send.call_args.kwargs["token"], "test-key")
            body = json.loads(send.call_args.kwargs["payload"])
            self.assertEqual(body["model"], "deepseek-flash")
            self.assertNotIn("private", str(body))
            self.assertNotIn("test-key", str(body))
            self.assertEqual(json.loads(body["messages"][1]["content"]),
                             {k: job[k] for k in ("before", "after", "line", "selection")})

    @patch("podcast.fetch")
    def test_bad_config_and_bad_input_do_not_send(self, send):
        for changes in [dict(selection="missing"), dict(line=""), dict(before=["x"] * 3)]:
            self.assertIn("error", p.run(dict(self.job, **changes)))
        for changes in [dict(url="https://api.deepseek.com.example.org/chat/completions"),
                        dict(apiKey=""), dict(id="other")]:
            original = self.model
            self.model = dict(original, **changes)
            self.save()
            self.assertIn("error", p.run(self.job))
            self.model = original
        self.path.write_text("[")
        self.assertIn("error", p.run(self.job))
        self.path.unlink()
        self.assertIn("error", p.run(self.job))
        send.assert_not_called()

    @patch("podcast.fetch")
    def test_failure_sanitized_no_fallback(self, send):
        for error in [HTTPError("https://api.deepseek.com", code, "test-key", {}, BytesIO(b"error"))
                      for code in (401, 402, 429, 503)] + [URLError("test-key")]:
            send.side_effect = error
            message = p.run(self.job)["error"]
            self.assertIn("DeepSeek", message)
            self.assertNotIn("test-key", message)
        self.assertEqual(send.call_count, 5)
        send.side_effect = None
        for response in [b"bad", b"{}", b'{"choices":[{"message":{"content":""}}]}',
                         b'{"choices":[{"finish_reason":"length","message":{"content":"half"}}]}']:
            send.return_value = response
            self.assertIn("error", p.run(self.job))
