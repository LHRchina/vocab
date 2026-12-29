#!/usr/bin/env python3
"""A local stand-in for open.bigmodel.cn, for trying the app's AI card flow without spending tokens.

It answers the chat-completion and image-generation endpoints with canned responses in the real API's
format, and accepts any API key that starts with "test". The answers are obviously placeholders: this
checks the wiring, not the quality of the cards.

Build the app against it with (10.0.2.2 is the host machine as seen from an emulator):
    ./gradlew :app:assembleDebug -PaiBaseUrl=http://10.0.2.2:8787/api/paas/v4

Usage:
    python3 tools/mock_bigmodel.py [port]
"""
import json
import struct
import sys
import time
import zlib
from http.server import BaseHTTPRequestHandler, HTTPServer

PORT = int(sys.argv[1]) if len(sys.argv) > 1 else 8787
IMAGE_URL = f"http://10.0.2.2:{PORT}/img.png"


def demo_png(size=1024):
    """A flat "sunrise" test picture, written by hand so no imaging library is needed."""
    rows = bytearray()
    for y in range(size):
        rows.append(0)
        for x in range(size):
            dx, dy = x - size / 2, y - size / 2
            if dx * dx + dy * dy < (size * 0.27) ** 2:
                rgb = (255, 152, 0)
            elif dy > size * 0.2:
                rgb = (44, 177, 166)
            else:
                t = y / size
                rgb = (int(214 - 60 * t), int(233 + 10 * t), 251)
            rows += bytes(rgb)

    def chunk(kind, data):
        return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data) & 0xFFFFFFFF)

    header = struct.pack(">IIBBBBB", size, size, 8, 2, 0, 0, 0)
    return b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", header) + chunk(b"IDAT", zlib.compress(bytes(rows), 9)) + chunk(b"IEND", b"")


IMAGE = demo_png()


class Handler(BaseHTTPRequestHandler):
    def reply(self, status, payload):
        body = json.dumps(payload, ensure_ascii=False).encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def error(self, status, code, message):
        self.reply(status, {"error": {"code": code, "message": message}})

    def do_POST(self):
        request = json.loads(self.rfile.read(int(self.headers.get("Content-Length", 0))) or b"{}")
        key = self.headers.get("Authorization", "")
        self.log_message("%s %s key=%s", self.command, self.path, key)
        if not key.startswith("Bearer test"):
            self.error(401, "1000", "Authorization Token 非法")
        elif self.path.endswith("/chat/completions"):
            self.chat(request)
        elif self.path.endswith("/images/generations"):
            self.reply(200, {"created": int(time.time()), "data": [{"url": IMAGE_URL}]})
        else:
            self.error(404, "1211", "接口不存在")

    def do_GET(self):
        if self.path != "/img.png":
            self.send_error(404)
            return
        self.send_response(200)
        self.send_header("Content-Type", "image/png")
        self.send_header("Content-Length", str(len(IMAGE)))
        self.end_headers()
        self.wfile.write(IMAGE)

    def chat(self, request):
        user = next(m["content"] for m in request["messages"] if m["role"] == "user")
        if "Reply with the single word OK" in user:
            content = "OK"
        else:
            word = user.split("：", 1)[-1].strip()
            content = json.dumps({
                "word": word,
                "phonetic": "/dɪˈmoʊ/",
                "pos": "n.",
                "level": "B2",
                "meaning": "演示释义；来自本地替身服务器",
                "tip": "这是 mock 返回的记忆技巧",
                "example": f"This demo sentence is about {word}.",
                "exampleZh": "这是替身服务器给出的例句。",
                "scene": "a small paper card with a star on it",
                "background": "mint green",
            }, ensure_ascii=False)
        self.reply(200, {
            "id": "mock-1",
            "created": int(time.time()),
            "model": request.get("model", ""),
            "choices": [{"index": 0, "finish_reason": "stop",
                         "message": {"role": "assistant", "reasoning_content": "(mock) thinking…", "content": content}}],
            "usage": {"prompt_tokens": 10, "completion_tokens": 20, "total_tokens": 30},
        })


if __name__ == "__main__":
    print(f"mock open.bigmodel.cn on http://127.0.0.1:{PORT}/api/paas/v4 (images at {IMAGE_URL})")
    HTTPServer(("", PORT), Handler).serve_forever()
