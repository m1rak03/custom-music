"""Per-cell fail-closed Selkies lease supervisor. Python 3.11+, no third-party modules.
Bind to loopback or a private interface behind authenticated HTTPS; never expose master API.
"""
import hashlib
import hmac
import http.client
import json
import os
import re
import threading
import time
import uuid
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path


class Leases:
    def __init__(self, computer, install, isolated, clock=time.monotonic, ttl=10):
        self.computer = str(uuid.UUID(computer))
        self.install, self.isolated, self.clock, self.ttl = install, isolated, clock, ttl
        self.lock = threading.Lock()
        self.deadline = 0
        self.dirty = True

    def replace(self, document):
        if not self.isolated():
            raise PermissionError("Isolation has not been provisioned")
        if document.get("computer") != self.computer:
            raise PermissionError("Wrong computer identity")
        tokens = document.get("tokens")
        if not isinstance(tokens, dict) or len(tokens) > 32:
            raise ValueError("Token limit")
        clean = {}
        for token, policy in tokens.items():
            if not re.fullmatch(r"[a-f0-9]{64}", token) or not isinstance(policy, dict):
                raise ValueError("Invalid token")
            if policy.get("role") not in ("viewer", "controller") or policy.get("slot") is not None or policy.get("mk_control") is not False:
                raise ValueError("Invalid role")
            clean[token] = {"role": policy["role"], "slot": None, "mk_control": False}
        with self.lock:
            self.install(clean)  # ACK only after Selkies installed the exact policy.
            self.deadline = self.clock() + self.ttl
            self.dirty = bool(clean)
            activity=os.environ.get("CUSTOMMUSIC_ACTIVITY_FILE")
            if activity and clean:Path(activity).touch()
        return {"computer": self.computer, "isolationReady": True}

    def expire(self):
        with self.lock:
            if self.dirty and (self.clock() >= self.deadline or not self.isolated()):
                self.install({})
                self.dirty = False


def installer(port, master):
    def install(tokens):
        body = json.dumps(tokens).encode()
        connection = http.client.HTTPConnection("127.0.0.1", port, timeout=2)
        try:
            connection.request("POST", "/api/tokens", body, {"Authorization": "Bearer " + master, "Content-Type": "application/json"})
            response = connection.getresponse()
            response.read(4096)
            if response.status != 200:
                raise OSError("Selkies refused token table")
        finally:
            connection.close()
    return install


def handler(leases, secret):
    class Handler(BaseHTTPRequestHandler):
        def log_message(self, *args):
            pass  # Never log credentials, query strings or request bodies.

        def do_POST(self):
            self.connection.settimeout(3)
            try:
                if self.path != "/tokens" or not hmac.compare_digest(self.headers.get("Authorization", ""), "Bearer " + secret):
                    self.send_error(403)
                    return
                if self.headers.get("Transfer-Encoding") or self.headers.get("Content-Type") != "application/json":
                    self.send_error(400)
                    return
                count = int(self.headers.get("Content-Length", "0"))
                if not 1 <= count <= 16384:
                    self.send_error(413)
                    return
                raw = self.rfile.read(count)
                if len(raw) != count:
                    raise ValueError("Truncated input")
                data = json.dumps(leases.replace(json.loads(raw))).encode()
                self.send_response(200)
                self.send_header("Content-Type", "application/json")
                self.send_header("Cache-Control", "no-store")
                self.send_header("Content-Length", str(len(data)))
                self.end_headers()
                self.wfile.write(data)
            except PermissionError:
                self.send_error(403)
            except (ValueError, TypeError, KeyError):
                self.send_error(400)
            except OSError:
                self.send_error(503)
    return Handler


class BoundedServer(ThreadingHTTPServer):
    daemon_threads = True
    def __init__(self, *args):
        self.slots = threading.BoundedSemaphore(8)
        super().__init__(*args)
    def process_request(self, request, address):
        if not self.slots.acquire(False):
            request.close()
            return
        try:
            super().process_request(request, address)
        except BaseException:
            self.slots.release()
            raise
    def process_request_thread(self, request, address):
        try:
            super().process_request_thread(request, address)
        finally:
            self.slots.release()


def main():
    secret = os.environ["CUSTOMMUSIC_BROWSER_API_SECRET"]
    if not re.fullmatch(r"[a-zA-Z0-9_-]{32,256}", secret):
        raise ValueError("Invalid API secret")
    marker = Path(os.environ.get("CUSTOMMUSIC_ISOLATION_MARKER", "/run/custommusic-isolated"))
    # A root-owned marker is a deployment attestation, not a replacement for firewall rules.
    def isolated():
        try:
            return marker.is_file() and not marker.is_symlink() and marker.stat().st_uid == 0 and marker.stat().st_mode & 0o022 == 0
        except OSError:
            return False
    leases = Leases(os.environ["CUSTOMMUSIC_COMPUTER_UUID"], installer(int(os.environ.get("SELKIES_INTERNAL_PORT", "8080")), os.environ["SELKIES_MASTER_TOKEN"]), isolated)
    leases.expire()  # Clear a previous process' credentials before accepting requests.
    def expire():
        while True:
            time.sleep(.5)
            try:
                leases.expire()
            except OSError:
                os._exit(70)  # A failed revoke must terminate the whole cell, not leave stale viewers connected.
    threading.Thread(target=expire, daemon=True).start()
    BoundedServer((os.environ.get("CUSTOMMUSIC_API_BIND", "127.0.0.1"), int(os.environ.get("CUSTOMMUSIC_API_PORT", "8090"))), handler(leases, secret)).serve_forever()


if __name__ == "__main__":
    main()
