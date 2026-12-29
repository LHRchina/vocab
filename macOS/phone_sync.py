"""Serve exactly one prepared archive over a short-lived, pinned TLS connection."""
import hashlib
import hmac
import ipaddress
import json
import os
from pathlib import Path
import secrets
import ssl
import subprocess
import time
from http.server import BaseHTTPRequestHandler, HTTPServer


def notify(**payload):
    Path("state.tmp").write_text(json.dumps(payload), encoding="utf-8")
    os.replace("state.tmp", "state.json")


def lan_address():
    # Only bind to a LAN interface, never a wildcard or public address.
    for name in ("en0", "en1", "en2", "en3", "en4", "en5", "en6", "en7", "en8", "en9"):
        proc = subprocess.run(["/usr/sbin/ipconfig", "getifaddr", name],
                              stdout=subprocess.PIPE, stderr=subprocess.DEVNULL)
        if proc.returncode:
            continue
        ip = ipaddress.IPv4Address(proc.stdout.decode().strip())
        if any(ip in ipaddress.ip_network(net) for net in ("10.0.0.0/8", "172.16.0.0/12", "192.168.0.0/16")):
            return str(ip)
    raise RuntimeError("no LAN")


def serve(address):
    os.umask(0o077)
    archive = Path("Vocabulary.zip")
    token = secrets.token_hex(24)
    subprocess.run(["/usr/bin/openssl", "req", "-x509", "-newkey", "rsa:2048", "-nodes",
                    "-keyout", "key.pem", "-out", "cert.pem", "-days", "1", "-sha256",
                    "-subj", "/CN=Vocabulary"], check=True, timeout=20, stderr=subprocess.DEVNULL)
    context = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
    context.minimum_version = ssl.TLSVersion.TLSv1_2
    context.load_cert_chain("cert.pem", "key.pem")
    pin = hashlib.sha256(ssl.PEM_cert_to_DER_cert(Path("cert.pem").read_text())).hexdigest()
    Path("key.pem").unlink()
    Path("cert.pem").unlink()

    class Server(HTTPServer):
        sent = False

        def get_request(self):
            sock, addr = self.socket.accept()
            sock.settimeout(12)
            try:
                return context.wrap_socket(sock, server_side=True), addr
            except OSError:
                sock.close()
                raise

        def handle_error(self, *args):
            notify(link=link)

    class Handler(BaseHTTPRequestHandler):
        def log_message(self, *args):
            pass

        def do_GET(self):
            if time.monotonic() >= deadline or self.path != "/sync" or not hmac.compare_digest(
                    self.headers.get("Authorization", "").encode(), ("Bearer " + token).encode()):
                self.send_error(403)
                return
            with archive.open("rb") as source:
                self.send_response(200)
                self.send_header("Content-Type", "application/zip")
                self.send_header("Content-Length", str(archive.stat().st_size))
                self.send_header("Cache-Control", "no-store")
                self.end_headers()
                total = archive.stat().st_size
                last = 0
                while True:
                    block = source.read(128 * 1024)
                    if not block:
                        break
                    self.wfile.write(block)
                    if time.monotonic() - last >= 0.3:
                        notify(link=link, percent=min(99, source.tell() * 100 // total))
                        last = time.monotonic()
                self.wfile.flush()
                self.server.sent = True

    with Server((address, 0), Handler) as server:
        server.timeout = 0.75
        link = f"picwords://sync/{address}/{server.server_port}/{pin}/{token}"
        notify(link=link)
        deadline = time.monotonic() + 300
        parent = os.getppid()
        while not server.sent and time.monotonic() < deadline and os.getppid() == parent:
            server.handle_request()
        notify(sent=server.sent)


if __name__ == "__main__":
    try:
        serve(lan_address())
    except Exception:
        notify(error=True)
