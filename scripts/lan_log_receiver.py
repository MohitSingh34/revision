#!/usr/bin/env python3
"""Zero-dependency LAN/hotspot log & crash receiver for Android debug builds."""

from __future__ import annotations

import argparse
import json
import socket
import threading
from datetime import datetime
from http import HTTPStatus
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

ROOT_DIR = Path(__file__).resolve().parents[1]
DEFAULT_LOG_FILE = ROOT_DIR / "logs" / "android-app.log"
DISCOVER_MAGIC = b"REVISION_LOG_DISCOVER"


def _local_ipv4s() -> list[str]:
    ips: set[str] = set()
    try:
        hostname = socket.gethostname()
        for info in socket.getaddrinfo(hostname, None, socket.AF_INET):
            ips.add(info[4][0])
    except OSError:
        pass
    try:
        with socket.socket(socket.AF_INET, socket.SOCK_DGRAM) as s:
            s.connect(("8.8.8.8", 80))
            ips.add(s.getsockname()[0])
    except OSError:
        pass
    return sorted(ip for ip in ips if not ip.startswith("127."))


def _udp_discovery_loop(udp_port: int, http_port: int, stop_event: threading.Event) -> None:
    sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    sock.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    sock.setsockopt(socket.SOL_SOCKET, socket.SO_BROADCAST, 1)
    sock.settimeout(1.0)
    sock.bind(("0.0.0.0", udp_port))
    reply = f"REVISION_LOG_HERE:{http_port}".encode("utf-8")
    try:
        while not stop_event.is_set():
            try:
                data, addr = sock.recvfrom(1024)
            except socket.timeout:
                continue
            except OSError:
                break
            if DISCOVER_MAGIC in data:
                sock.sendto(reply, addr)
    finally:
        sock.close()


def make_handler(log_file: Path, lock: threading.Lock) -> type[BaseHTTPRequestHandler]:
    class LogHandler(BaseHTTPRequestHandler):
        def do_GET(self) -> None:  # noqa: N802
            if self.path == "/health":
                body = b'{"ok":true}\n'
                self.send_response(HTTPStatus.OK)
                self.send_header("Content-Type", "application/json")
                self.send_header("Content-Length", str(len(body)))
                self.end_headers()
                self.wfile.write(body)
                return
            self.send_error(HTTPStatus.NOT_FOUND)

        def do_POST(self) -> None:  # noqa: N802
            if self.path != "/logs":
                self.send_error(HTTPStatus.NOT_FOUND)
                return
            length = int(self.headers.get("Content-Length", "0") or 0)
            raw = self.rfile.read(length).decode("utf-8", errors="replace")
            client_ip = self.client_address[0]
            ts = datetime.now().strftime("%H:%M:%S")
            lines: list[str] = []
            device = client_ip
            kind = "log"

            try:
                payload = json.loads(raw)
                device = str(payload.get("device") or client_ip)
                kind = str(payload.get("kind") or "log")
                raw_lines = payload.get("lines")
                if isinstance(raw_lines, list):
                    lines = [str(x) for x in raw_lines if str(x).strip()]
                elif "message" in payload:
                    lines = [str(payload["message"])]
            except json.JSONDecodeError:
                lines = [ln for ln in raw.splitlines() if ln.strip()]

            if lines:
                log_file.parent.mkdir(parents=True, exist_ok=True)
                with lock:
                    with log_file.open("a", encoding="utf-8") as fh:
                        for ln in lines:
                            prefix = f"[{ts}][{device}][{kind.upper()}]"
                            formatted = f"{prefix} {ln}"
                            print(formatted, flush=True)
                            fh.write(formatted + "\n")

            resp = b'{"ok":true}'
            self.send_response(HTTPStatus.OK)
            self.send_header("Content-Type", "application/json")
            self.send_header("Content-Length", str(len(resp)))
            self.end_headers()
            self.wfile.write(resp)

        def log_message(self, format: str, *args: object) -> None:
            return

    return LogHandler


def main() -> int:
    parser = argparse.ArgumentParser(description="Receive Android app logs over LAN/hotspot.")
    parser.add_argument("--http-port", type=int, default=9876)
    parser.add_argument("--udp-port", type=int, default=9877)
    parser.add_argument("--out", type=Path, default=DEFAULT_LOG_FILE)
    args = parser.parse_args()

    stop_event = threading.Event()
    udp_thread = threading.Thread(
        target=_udp_discovery_loop,
        args=(args.udp_port, args.http_port, stop_event),
        daemon=True,
    )
    udp_thread.start()

    lock = threading.Lock()
    server = ThreadingHTTPServer(("0.0.0.0", args.http_port), make_handler(args.out, lock))
    ips = _local_ipv4s()
    print(f"LAN Log Receiver listening on HTTP :{args.http_port} and UDP discovery :{args.udp_port}")
    if ips:
        print(f"Detected LAN/hotspot IP(s): {', '.join(ips)}")
    print(f"Writing logs to: {args.out}")
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        print("\nStopped.")
    finally:
        stop_event.set()
        server.server_close()
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
