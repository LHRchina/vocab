import json
import os
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch
from xml.etree import ElementTree as ET
import podcast as p

LINK = "https://podcasts.apple.com/cn/podcast/ted%E6%BC%94/id1852255002?l=en-GB&i=1000807332970"
ROW = dict(trackId=1000807332970, collectionId=1852255002, episodeGuid="abc",
           trackName="One", collectionName="Show", episodeUrl="https://media.example/one.mp3")
FEED = "https://feeds.example/show.xml"
RSS = b"""<rss xmlns:podcast="https://podcastindex.org/namespace/1.0"><channel>
<item><guid>other</guid><enclosure url="https://media.example/other.mp3" /></item>
<item><guid>abc</guid><enclosure url="https://media.example/one.mp3" />
<podcast:transcript language="zh" type="text/vtt" url="skip.vtt"/>
<podcast:transcript language="en-US" type="text/vtt" url="one.vtt"/></item></channel></rss>"""


class TestPodcast(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.addCleanup(os.chdir, os.getcwd())
        os.chdir(tmp.name)

    def test_links(self):
        self.assertEqual(p.apple_ids(LINK), ("1852255002", "1000807332970", "cn"))
        self.assertEqual(p.apple_ids("https://podcasts.apple.com/podcast/id1?i=2"), ("1", "2", "us"))
        for link in ("file:///tmp/abc", LINK.split("&i=")[0], LINK.replace(".com/", ".com.example/")):
            with self.assertRaises(p.Problem):
                p.apple_ids(link)

    @patch("podcast.fetch", return_value=RSS)
    @patch("podcast.lookup", side_effect=[[], [{"feedUrl": FEED}, {"trackId": 123}, ROW]])
    def test_catalog_fallback(self, lookup, fetch):
        self.assertEqual(p.resolve(LINK), (ROW["episodeUrl"], "https://feeds.example/one.vtt", "One", "Show"))
        self.assertEqual(lookup.call_count, 2)

    @patch("podcast.fetch", return_value=RSS)
    def test_no_guess(self, fetch):
        self.assertEqual(p.rss({"episodeGuid": "missing"}, FEED), (None, None))

    @patch("podcast.fetch", return_value=b"not XML")
    @patch("podcast.lookup", return_value=[dict(ROW, feedUrl=FEED)])
    def test_no_rss(self, lookup, fetch):
        self.assertEqual(p.resolve(LINK)[:2], (ROW["episodeUrl"], None))

    @patch("podcast.lookup", return_value=[dict(ROW, feedUrl=FEED)])
    def test_rss_refuses_entities_in_any_encoding(self, lookup):
        expected = (ROW["episodeUrl"], "https://feeds.example/one.vtt")
        evil = RSS.replace(b"<rss ", b'<!DOCTYPE a [<!ENTITY x "expansion">]><rss ', 1)
        plain = RSS.replace(b"<rss ", b"<!DOCTYPE rss><rss ", 1)
        for raw in (evil, evil.decode("utf8").encode("utf-16")):
            with patch("podcast.fetch", return_value=raw), self.assertRaises(ET.ParseError):
                p.rss(ROW, FEED)
            with patch("podcast.fetch", return_value=raw):
                self.assertEqual(p.resolve(LINK)[1], None)
        for raw in (plain, plain.decode("utf8").encode("utf-16")):
            with patch("podcast.fetch", return_value=raw):
                self.assertEqual(p.rss(ROW, FEED), expected)
        for raw in (b"", b"   ", b"<!-- comment -->"):
            with patch("podcast.fetch", return_value=raw), self.assertRaises(ET.ParseError):
                p.rss(ROW, FEED)

    @patch("podcast.lookup")
    def test_duplicate_offline(self, lookup):
        key = "apple-1000807332970"
        self.assertTrue(p.import_audio(dict(source=LINK, existing=[key]))["duplicate"])
        lookup.assert_not_called()

    @patch("podcast.lookup", return_value=[dict(ROW, feedUrl=FEED)])
    def test_rss_audio(self, lookup):
        def fetch(url, limit, dest=None):
            if url == FEED:
                return RSS
            if url == ROW["episodeUrl"]:
                dest.write_bytes((Path(__file__).resolve().parents[2] / "app/src/main/assets/episodes/podcast_p01.mp3").read_bytes())
                return
            self.assertEqual(url, "https://feeds.example/one.vtt")
            return b"WEBVTT\n\n00:00:01.000 --> 00:00:02.000\nHello"
        with patch("podcast.fetch", side_effect=fetch):
            result = p.import_audio(dict(source=LINK, existing=[]))
        self.assertEqual(result["origin"], "RSS")
        self.assertTrue(Path("audio.mp3").stat().st_size > 1000)
        self.assertTrue(Path("captions.txt").read_text().startswith("WEBVTT"))

    def test_endpoint_for_extraction_and_translation(self):
        for endpoint, path in [("coding", "coding/paas"), ("standard", "paas")]:
            job = dict(task="analyze", lines=["Hello"], level="C1", token="dummy",
                       glm="glm-5.4", endpoint=endpoint, translate=True)
            results = [{"words": []}, {"translations": {"0": "你好"}}]
            replies = [json.dumps({"choices": [{"message": {"content": json.dumps(r)}}]}).encode()
                       for r in results]
            with patch("podcast.fetch", side_effect=replies) as send:
                self.assertEqual(p.run(job)["translations"], ["你好"])
                self.assertEqual(send.call_count, 2)
                for call in send.call_args_list:
                    self.assertEqual(call.args[0], "https://open.bigmodel.cn/api/" + path + "/v4/chat/completions")
                    self.assertEqual(call.kwargs["token"], "dummy")
                    self.assertEqual(json.loads(call.kwargs["payload"])["model"], "glm-5.4")

    def test_coding_no_fallback(self):
        from io import BytesIO
        job = dict(task="analyze", lines=["Hello"], level="C1", token="dummy",
                   glm="glm-5.4", endpoint="coding", translate=True)
        for status,code in [(401,1001),(403,1220),(429,1113),(429,1302)]:
            body = json.dumps({"error":{"code":code,"message":"dummy"}}).encode()
            with patch("podcast.fetch",side_effect=p.HTTPError("https://example.org",status,"",{},BytesIO(body))) as send:
                message = p.run(job)["error"]
                self.assertIn("Coding Plan",message)
                self.assertNotIn("标准 API 余额不足",message)
                self.assertNotIn("dummy",message)
                self.assertEqual(send.call_count,1)
                self.assertIn("/api/coding/paas/v4/", send.call_args.args[0])
        with patch("podcast.fetch") as send:
            for endpoint in ["unknown","https://example.org", "", None]:
                self.assertIn("接口", p.run(dict(job,endpoint=endpoint))["error"])
            send.assert_not_called()

    def test_scenes(self):
        job = dict(task="scenes", glm="glm-5.4", token="dummy", endpoint="coding",
                   words=[dict(word="speculation", meaning="投机", pos="n", example="Pure speculation!", deck="private deck"),
                          dict(word="hustle", meaning="副业", pos="n", example="a side hustle"), 5])
        answer = {"scenes": [dict(word="Speculation", scene="a person\ngazing into a crystal ball", background="Lavender"),
                             dict(word="hustle", scene="", background="purple"),
                             dict(word="invented", scene="x", background="red"), "junk"]}
        reply = json.dumps({"choices": [{"message": {"content": json.dumps(answer)}}]}).encode()
        with patch("podcast.fetch", return_value=reply) as send:
            scenes = p.run(job)["scenes"]
        self.assertEqual([s["word"] for s in scenes], ["speculation", "hustle"])
        self.assertEqual(scenes[0], dict(word="speculation", scene="a person gazing into a crystal ball", background="lavender"))
        self.assertEqual((scenes[1]["scene"], scenes[1]["background"]), ("", p.BACKGROUNDS[1]))
        self.assertEqual(send.call_args.args[0], "https://open.bigmodel.cn/api/coding/paas/v4/chat/completions")
        sent = json.loads(send.call_args.kwargs["payload"])["messages"][1]["content"]
        self.assertIn("speculation", sent)
        self.assertNotIn("private deck", sent)
        for words in ([], "x", [{}] * 201):
            with patch("podcast.fetch") as send:
                self.assertIn("配图", p.run(dict(job, words=words))["error"])
                send.assert_not_called()
        empty = json.dumps({"choices": [{"message": {"content": '{"scenes":[]}'}}]}).encode()
        with patch("podcast.fetch", return_value=empty):
            self.assertIn("画面描述", p.run(job)["error"])
        with patch("podcast.fetch", return_value=empty):
            self.assertIn("API Key", p.run(dict(job, token=""))["error"])

    def test_illustrate(self):
        picture = b"\xff\xd8\xff\xe0" + b"x" * 4096
        job = dict(task="illustrate", word="speculation", scene="a person gazing into a foggy crystal ball",
                   background="lavender", model="cogview-3-flash", token="dummy", endpoint="coding")
        hosted = "https://maas-watermark-prod-new.cn-wlcb.ufileos.com/a.jpg?sign=x"
        def api(url, limit, dest=None, payload=None, token=None):
            if url.endswith("/images/generations"):
                body = json.loads(payload)
                self.assertEqual((body["model"], body["size"]), ("cogview-3-flash", "1024x1024"))
                self.assertTrue(body["prompt"].startswith("Flat vector illustration of a person gazing into a foggy crystal ball. "))
                self.assertIn("solid lavender background", body["prompt"])
                self.assertIn("no text", body["prompt"])
                self.assertEqual(token, "dummy")
                return json.dumps({"data": [{"url": hosted}]}).encode()
            # The key is for the API only and never follows the picture to its storage.
            self.assertIsNone(token)
            return picture
        for endpoint, base in [("coding", "coding/paas"), ("standard", "paas")]:
            with patch("podcast.fetch", side_effect=api) as send:
                self.assertEqual(p.run(dict(job, endpoint=endpoint)), {"image": "illustration.jpg"})
            self.assertEqual([c.args[0] for c in send.call_args_list],
                             ["https://open.bigmodel.cn/api/" + base + "/v4/images/generations", hosted])
            self.assertEqual(Path("illustration.jpg").read_bytes(), picture)
        self.assertTrue(p.illustration_prompt("", "mint green").startswith("Flat vector illustration of a simple symbolic picture."))

    def test_illustrate_refuses_untrusted_pictures(self):
        job = dict(task="illustrate", scene="x", background="lavender", model="cogview-3-flash", token="dummy", endpoint="coding")
        for url in ("http://a.cn-wlcb.ufileos.com/x.jpg", "https://127.0.0.1/x.jpg", "https://ufileos.com.evil.example/x.jpg",
                    "https://user:pw@a.ufileos.com/x.jpg", "https://a.ufileos.com:8443/x.jpg", "file:///etc/passwd", None, ["x"],
                    "https://a.ufileos.com:not-a-port/x.jpg"):
            with patch("podcast.fetch", return_value=json.dumps({"data": [{"url": url}]}).encode()) as send:
                self.assertIn("插图地址", p.run(job)["error"])
                self.assertEqual(send.call_count, 1)
        for model in ("glm-5.4", "", None, "cogview-9"):
            with patch("podcast.fetch") as send:
                self.assertIn("插图模型", p.run(dict(job, model=model))["error"])
                send.assert_not_called()
        with patch("podcast.fetch") as send:
            self.assertIn("API Key", p.run(dict(job, token=""))["error"])
            send.assert_not_called()
        for endpoint in ("unknown", None, "https://example.org"):
            with patch("podcast.fetch") as send:
                self.assertIn("接口", p.run(dict(job, endpoint=endpoint))["error"])
                send.assert_not_called()

    def test_illustrate_reports_api_and_download_failures(self):
        from io import BytesIO
        job = dict(task="illustrate", scene="x", background="lavender", model="cogview-4", token="secret", endpoint="coding")
        body = json.dumps({"error": {"code": "1113", "message": "secret"}}).encode()
        with patch("podcast.fetch", side_effect=p.HTTPError("https://example.org", 429, "", {}, BytesIO(body))) as send:
            error = p.run(job)["error"]
            self.assertIn("Coding Plan", error)
            self.assertNotIn("secret", error)
            self.assertEqual(send.call_count, 1)
        reply = json.dumps({"data": [{"url": "https://a.ufileos.com/x.jpg"}]}).encode()
        denied = p.HTTPError("https://a.ufileos.com/x.jpg", 403, "", {}, BytesIO(b""))
        with patch("podcast.fetch", side_effect=[reply, denied]):
            self.assertIn("HTTP 403", p.run(job)["error"])
        for short in (b"", b"x" * 10):
            with patch("podcast.fetch", side_effect=[reply, short]):
                self.assertIn("不完整", p.run(job)["error"])

    def test_glm_requires_thinking(self):
        reply = json.dumps({"choices":[{"message":{"content":'{"words":[]}'}}]}).encode()
        for model in ("glm-5.4", "glm-5.3", "GLM-5.3-Flash", "glm-4.7"):
            with patch("podcast.fetch", return_value=reply) as send:
                self.assertEqual(p.chat(dict(glm=model, token="secret"), "test", {}), {"words":[]})
                payload = json.loads(send.call_args.kwargs["payload"])
                if model.lower().startswith("glm-5."):
                    self.assertEqual(payload["thinking"]["type"], "enabled")
                    self.assertEqual(payload["reasoning_effort"], "low")
                else:
                    self.assertNotIn("thinking", payload)
                self.assertNotIn("secret", str(payload))

    def test_glm_failures_are_actionable_and_private(self):
        from io import BytesIO
        job = dict(task="analyze", lines=["private text"],level="C1",token="secret",glm="glm-5.4")
        for status, code, message, hint in [(400,"1210","thinking disabled secret","思考"),
                (400,"1211","model not found secret","模型"),(401,"1001","secret","密钥"),
                (429,"1113","secret","余额"),(429,"1302","secret","频率"),(400,None,"secret","HTTP 400")]:
            body = json.dumps({"error":{"code":code,"message":message}}).encode()
            with patch("podcast.fetch",side_effect=p.HTTPError("https://example.org",status,"",{},BytesIO(body))) as send:
                error = p.run(job)["error"]
                self.assertIn(hint,error)
                self.assertNotIn("secret",error)
                self.assertNotIn("private text",error)
                self.assertEqual(send.call_count,1)
        with patch("podcast.fetch",return_value=b'{"choices":[{"finish_reason":"length","message":{"content":""}}]}'):
            self.assertIn("长度", p.run(job)["error"])

    def test_glm(self):
        item = dict(word="side hustle", index=0, meaning="副业", level="C1")
        rows = [item, item, dict(item, index=3), dict(item, word="hustle", level="B2"),
                dict(item, word="hust"), dict(item, word="invented"), {}, 5]
        job = dict(lines=["A side hustle!"], level="C1", token="test", glm="test", translate=True)
        with patch("podcast.chat", side_effect=[{"words": rows}, {"translations": {"0": "副业！"}}]):
            result = p.analyze(job)
            self.assertEqual([v["word"] for v in result["words"]], ["side hustle"])
            self.assertEqual(result["translations"], ["副业！"])
        with patch("podcast.chat", side_effect=[{"words": []}, {"translations": {}}]):
            with self.assertRaises(p.Problem):
                p.analyze(job)

    @patch("podcast.lookup", return_value=[{"kind": "podcast", "trackId": 1852255002}, ROW, ROW,
                                            dict(ROW, trackId=45, releaseDate="2026-12-12T00:00:00Z")])
    def test_channel(self, lookup):
        rows = p.run(dict(task="channel", source=LINK.split("&i=")[0]))["episodes"]
        self.assertEqual([r["id"] for r in rows], ["45", "1000807332970"])
        self.assertEqual(p.apple_ids(rows[1]["url"]), p.apple_ids(LINK))
        self.assertEqual(p.apple_ids("https://podcasts.apple.com/podcast/id1245002988", True),
                         ("1245002988", "", "us"))

    def test_long(self):
        groups = list(p.batches(["text"] * 900, 500, 60))
        self.assertEqual(len(groups), 15)
        self.assertEqual([int(i) for group in groups for i in group], list(range(900)))

    def test_redirect(self):
        req = p.Request("https://example.org", headers={"Authorization": "Bearer test"})
        with self.assertRaises(p.Problem):
            p.Redirect().redirect_request(req, None, 302, "", {}, "https://other.example.org")


class ProgressTests(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.addCleanup(os.chdir, os.getcwd())
        os.chdir(tmp.name)
        p._job_title = None

    def step(self):
        self.assertFalse(Path("step.tmp").exists())
        return json.loads(Path("step").read_text())

    def test_frames_and_title(self):
        p.status("download", "test", title="我的播客")
        meter = p.WhisperMeter(100, "base")
        meter.write("\r 33%|###       | 3000/9000 [00:02<00:04, 1234.56frames/s]")
        meter.write("Warning: ignored")
        meter.write("12/90 [")
        step = self.step()
        self.assertEqual((step["stage"], step["done"], step["total"], step["unit"]),
                         ("captions", 30, 90, "seconds"))
        self.assertEqual(step["title"], "我的播客")
        meter.write("\r100%|##########| 9000/9000 [00:05<00:00, 1800.00frames/s]")
        self.assertEqual(self.step()["done"], 90)

    def test_download_unknown_known_and_truncated(self):
        from io import BytesIO
        from unittest.mock import Mock
        for length in (None, 256, 512):
            data = BytesIO(b"x" * 256)
            data.headers = {"Content-Length": str(length)} if length else {}
            with patch("podcast.build_opener", return_value=Mock(open=Mock(return_value=data))):
                if length == 512:
                    with self.assertRaises(p.Problem):
                        p.fetch("https://example.org/audio", 1000, Path("file"))
                else:
                    p.fetch("https://example.org/audio", 1000, Path("file"))
            snap = self.step()
            self.assertEqual((snap["done"], snap["total"], snap["unit"]), (256, length, "bytes"))

    def test_glm_counts_completed_batches(self):
        steps = []
        def mock_chat(job, prompt, group):
            step = self.step()
            steps.append((step["stage"], step["done"], step["total"]))
            if step["stage"] == "words":
                return {"words": []}
            return {"translations": {key: "译文" for key in group}}
        with patch("podcast.chat", side_effect=mock_chat):
            p.analyze(dict(level="C1", lines=["text"]*61, token="secret", glm="test", translate=True))
        self.assertEqual(steps, [("words", 0, 1), ("translate", 0, 2), ("translate", 1, 2)])
        self.assertEqual(self.step()["done"], 2)
        self.assertNotIn("secret", Path("step").read_text())


class BiliTests(unittest.TestCase):
    link = "https://www.bilibili.com/video/BV1LcU7zjE8L/?trackid=example&spm_id_from=home&vd_source=example"

    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.addCleanup(os.chdir, os.getcwd())
        os.chdir(tmp.name)
        p._job_title = None

    def test_links(self):
        for url in (self.link, "BV1LcU7zjE8L", self.link.replace("www.", "m.")):
            self.assertEqual(p.bili_video(url), ("BV1LcU7zjE8L", 1))
        self.assertEqual(p.bili_video(self.link + "&p=2"), ("BV1LcU7zjE8L", 2))
        self.assertIsNone(p.bili_video(LINK))
        for bad in ("&p=-1", "&p=0", "&p=1&p=2", "&p=", "&p=test"):
            with self.assertRaises(p.Problem):
                p.bili_video(self.link + bad)
        for bad in (self.link.replace(".com/", ".com.evil/"), self.link.replace("www.", "abc@www."),
                    "BV1LcU7zjE8", "https://b23.tv/test", "https://www.bilibili.com/bangumi/play/ep123",
                    "file:///tmp/test", "https://other.example/?i=3"):
            with self.assertRaises(p.Problem) as caught:
                p.bili_video(bad)
            self.assertNotIn("分享单集", str(caught.exception))

    @patch("podcast.download_bili")
    @patch("podcast.catalog")
    def test_duplicate(self, apple, download):
        key = "bili-BV1LcU7zjE8L-p1"
        self.assertTrue(p.import_audio(dict(source=self.link, existing=[key]))["duplicate"])
        apple.assert_not_called()
        download.assert_not_called()

    @patch("podcast.shutil.which", return_value=None)
    def test_missing_tool(self, which):
        result = p.run(dict(task="import", source=self.link, existing=[]))
        self.assertIn("brew install yt-dlp", result["error"])
        self.assertNotIn("Apple", result["error"])

    def test_worker(self):
        from unittest.mock import MagicMock
        process = MagicMock()
        process.__enter__.return_value = process
        process.stdout = ['META BV1LcU7zjE8L_p2 "An English episode"\n', "BYTES 200 400\n"]
        process.wait.return_value = 0
        Path("download").write_bytes(b"audio")
        with patch("podcast.shutil.which", return_value="/bin/yt-dlp"), \
             patch("podcast.subprocess.Popen", return_value=process) as launch, \
             patch("podcast.convert_audio") as convert, patch("podcast.transcribe") as whisper:
            result = p.import_audio(dict(source=self.link + "&p=2", existing=["bili-BV1LcU7zjE8L-p1"], model="base"))
            cmd = launch.call_args[0][0]
            self.assertEqual(cmd[-1], "https://www.bilibili.com/video/BV1LcU7zjE8L/?p=2")
            self.assertIn("--ignore-config", cmd)
            self.assertIn("--check-formats", cmd)
            self.assertEqual(cmd[cmd.index("--http-chunk-size") + 1], "2M")
            self.assertNotIn("vd_source", str(cmd))
            self.assertEqual(result["key"], "bili-BV1LcU7zjE8L-p2")
            self.assertEqual(result["title"], "An English episode")
            self.assertEqual(json.loads(Path("step").read_text())["done"], 200)
            convert.assert_called_once_with(Path("download"))
            whisper.assert_called_once_with("base")
            self.assertFalse(Path("download").exists())

    def test_blocked(self):
        self.assertIn("HTTP 412", p.bili_failure("ERROR: HTTP 412"))
        self.assertIn("检查网络", p.bili_failure("ERROR: failed to resolve"))
        self.assertIn("512 MB", p.bili_failure("max-filesize"))
