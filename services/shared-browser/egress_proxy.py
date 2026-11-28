"""Allowlisted, DNS-pinned browser egress. TLS passes through CONNECT unchanged.
The cell MUST have no network path except this proxy; firewall is part of deployment.
"""
import ipaddress
import os
import select
import socket
import socketserver
import time
from urllib.parse import urlsplit


def hostname(value):
    if not value or any(c in value for c in "\r\n\t /\\@%#"):
        raise ValueError("Invalid host")
    return value.rstrip(".").encode("idna").decode("ascii").lower()


def allowed(host, domains):
    return any(host == d or host.endswith("." + d) for d in domains)


def resolve(host, port, domains, lookup=socket.getaddrinfo):
    host = hostname(host)
    if port not in (80, 443) or not allowed(host, domains):
        raise PermissionError("Destination is not approved")
    addresses = lookup(host, port, type=socket.SOCK_STREAM)
    if not addresses:
        raise PermissionError("No destination")
    for entry in addresses:
        ip = ipaddress.ip_address(entry[4][0])
        if not ip.is_global or ip.is_multicast or ip.is_reserved or ip.is_unspecified or getattr(ip, "ipv4_mapped", None):
            raise PermissionError("Non-public destination")
    return addresses


def connect(host, port, domains):
    addresses = resolve(host, port, domains)
    for family, kind, proto, _, address in addresses:
        sock = socket.socket(family, kind, proto)
        sock.settimeout(5)
        try:
            sock.connect(address)  # Pinned numerical address, no second DNS lookup.
            return sock
        except OSError:
            sock.close()
    raise OSError("Connect failed")


class Proxy(socketserver.StreamRequestHandler):
    def handle(self):
        self.connection.settimeout(5)
        remote = None
        try:
            request = self.rfile.readline(8193)
            if len(request) > 8192:
                raise ValueError("Request line limit")
            method, target, version = request.decode("ascii").strip().split(" ")
            if version not in ("HTTP/1.0", "HTTP/1.1"):
                raise ValueError("HTTP version")
            headers = []
            size = 0
            while True:
                line = self.rfile.readline(8193)
                size += len(line)
                if size > 32768 or not line or len(line) > 8192:
                    raise ValueError("Header limit")
                if line == b"\r\n":
                    break
                if b":" not in line or line[:1] in (b" ", b"\t"):
                    raise ValueError("Invalid header")
                name, value = line.decode("latin1").rstrip("\r\n").split(":", 1)
                if any(ord(c) < 32 for c in name+value):
                    raise ValueError("Invalid header")
                headers.append((name.lower(), value.strip()))
            if method == "CONNECT":
                u = urlsplit("https://" + target)
                if u.path or u.query or u.fragment or u.username or u.password or u.port != 443:
                    raise ValueError("CONNECT destination")
                remote = connect(u.hostname, 443, self.server.domains)
                self.wfile.write(b"HTTP/1.1 200 Connection Established\r\n\r\n")
                self.wfile.flush()
            else:
                u = urlsplit(target)
                if u.scheme != "http" or u.username or u.password or u.fragment or method not in ("GET", "HEAD") or u.port not in (None, 80):
                    raise ValueError("Use HTTPS for this request")
                if any(k in ("transfer-encoding", "content-length") for k, _ in headers):
                    raise ValueError("Body not allowed")
                remote = connect(u.hostname, 80, self.server.domains)
                path = (u.path or "/") + ("?"+u.query if u.query else "")
                outgoing = f"{method} {path} HTTP/1.1\r\nHost: {hostname(u.hostname)}\r\nConnection: close\r\n"
                excluded = {"host", "connection", "proxy-connection", "proxy-authorization", "upgrade", "keep-alive", "trailer", "te", "content-length", "transfer-encoding"}
                for k, v in headers:
                    if k not in excluded:
                        outgoing += k + ": " + v + "\r\n"
                remote.sendall((outgoing+"\r\n").encode("latin1"))
            self.connection.settimeout(None)
            remote.settimeout(None)
            last = time.monotonic()
            while time.monotonic()-last < 30:
                readable, _, _ = select.select([self.connection, remote], [], [], 1)
                for source in readable:
                    data = source.recv(65536)
                    if not data:
                        return
                    target_socket = remote if source is self.connection else self.connection
                    target_socket.settimeout(5)
                    target_socket.sendall(data)
                    target_socket.settimeout(None)
                    last = time.monotonic()
        except (OSError, ValueError, PermissionError, UnicodeError):
            if remote is None:
                try:
                    self.wfile.write(b"HTTP/1.1 403 Destination unavailable\r\nConnection: close\r\nContent-Length: 0\r\n\r\n")
                except OSError:
                    pass
        finally:
            if remote:
                remote.close()


class Server(socketserver.ThreadingTCPServer):
    allow_reuse_address = True
    daemon_threads = True
    def __init__(self, address, domains):
        import threading
        self.domains = tuple(hostname(d) for d in domains)
        self.slots = threading.BoundedSemaphore(32)
        super().__init__(address, Proxy)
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


if __name__ == "__main__":
    domains = [d.strip() for d in os.environ.get("CUSTOMMUSIC_ALLOWED_DOMAINS", "").split(",") if d.strip()]
    Server((os.environ.get("CUSTOMMUSIC_PROXY_BIND", "127.0.0.1"), 8888), domains).serve_forever()
