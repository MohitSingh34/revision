#!/usr/bin/env python3
"""Tiny zero-dependency local web server for viewing and editing revision-db.json in Chrome."""

from __future__ import annotations

import argparse
import json
import os
import sys
import tempfile
from http import HTTPStatus
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import parse_qs, urlparse

ROOT_DIR = Path(__file__).resolve().parents[1]
UI_FILE = ROOT_DIR / "ui" / "index.html"
DEFAULT_DB = ROOT_DIR / "data" / "revision-db.json"
MAX_AUDIO_UPLOAD_BYTES = 100 * 1024 * 1024  # 100 MB safety cap

sys.path.insert(0, str(ROOT_DIR / "scripts"))
import db_tool  # noqa: E402


def _parse_byte_range(range_header: str, file_size: int) -> tuple[int, int] | None:
    """Parse an HTTP Range header like 'bytes=0-1023' or 'bytes=512-'."""
    if not range_header.startswith("bytes="):
        return None
    spec = range_header[len("bytes=") :].split(",", 1)[0].strip()
    if "-" not in spec:
        return None
    start_s, end_s = spec.split("-", 1)
    try:
        if start_s == "":
            suffix = int(end_s)
            if suffix <= 0:
                return None
            start = max(0, file_size - suffix)
            end = file_size - 1
        else:
            start = int(start_s)
            end = int(end_s) if end_s else file_size - 1
    except ValueError:
        return None
    if start < 0 or end < start or start >= file_size:
        return None
    return start, min(end, file_size - 1)


def make_handler(db_path: Path) -> type[BaseHTTPRequestHandler]:
    root_dir = db_tool.infer_root_dir(db_path)
    audio_dir = (root_dir / "assets" / "audio").resolve()

    def _load_or_init_db() -> dict:
        if not db_path.exists():
            db = db_tool.create_empty_db()
            db_tool.atomic_write_json(db_path, db)
            return db
        return db_tool.load_json(db_path)

    def _resolve_audio_path(audio_id: str) -> Path | None:
        if not db_tool.ID_PATTERN.match(audio_id):
            return None
        candidate = (audio_dir / f"{audio_id}.wav").resolve()
        if candidate.parent != audio_dir:
            return None
        return candidate

    class RevisionHandler(BaseHTTPRequestHandler):
        def _send_json(self, code: int, payload: object) -> None:
            body = json.dumps(payload, indent=2, ensure_ascii=False).encode("utf-8")
            self.send_response(code)
            self.send_header("Content-Type", "application/json; charset=utf-8")
            self.send_header("Content-Length", str(len(body)))
            self.send_header("Cache-Control", "no-store")
            self.end_headers()
            self.wfile.write(body)

        def do_GET(self) -> None:  # noqa: N802
            parsed = urlparse(self.path)
            path = parsed.path
            qs = parse_qs(parsed.query)

            if path in ("/", "/index.html"):
                if not UI_FILE.exists():
                    self.send_error(HTTPStatus.NOT_FOUND, "ui/index.html not found")
                    return
                body = UI_FILE.read_bytes()
                self.send_response(HTTPStatus.OK)
                self.send_header("Content-Type", "text/html; charset=utf-8")
                self.send_header("Content-Length", str(len(body)))
                self.end_headers()
                self.wfile.write(body)
                return

            if path == "/api/db":
                db = _load_or_init_db()
                self._send_json(HTTPStatus.OK, db)
                return

            if path == "/api/recordings":
                db = _load_or_init_db()
                card_id = qs.get("card_id", [None])[0]
                recs = db_tool.list_recordings(db, card_id=card_id, root_dir=root_dir)
                self._send_json(HTTPStatus.OK, {"recordings": recs})
                return

            if path.startswith("/assets/"):
                assets_root = (root_dir / "assets").resolve()
                rel = path[len("/assets/"):]
                target = (assets_root / rel).resolve()
                try:
                    target.relative_to(assets_root)
                except ValueError:
                    self.send_error(HTTPStatus.FORBIDDEN, "Invalid asset path")
                    return
                if not target.is_file():
                    self.send_error(HTTPStatus.NOT_FOUND, "Asset not found")
                    return
                ext = target.suffix.lower()
                mime_map = {
                    ".svg": "image/svg+xml; charset=utf-8",
                    ".png": "image/png",
                    ".jpg": "image/jpeg",
                    ".jpeg": "image/jpeg",
                    ".webp": "image/webp",
                    ".gif": "image/gif",
                    ".json": "application/json; charset=utf-8",
                    ".excalidraw": "application/json; charset=utf-8",
                    ".html": "text/html; charset=utf-8",
                    ".wav": "audio/wav",
                }
                body = target.read_bytes()
                self.send_response(HTTPStatus.OK)
                self.send_header("Content-Type", mime_map.get(ext, "application/octet-stream"))
                self.send_header("Content-Length", str(len(body)))
                self.send_header("Cache-Control", "no-store")
                self.end_headers()
                self.wfile.write(body)
                return

            if path.startswith("/api/audio/"):
                audio_id = path[len("/api/audio/") :]
                target = _resolve_audio_path(audio_id)
                if target is None:
                    self._send_json(HTTPStatus.BAD_REQUEST, {"error": "Invalid audio id"})
                    return
                if not target.is_file():
                    self._send_json(HTTPStatus.NOT_FOUND, {"error": "Audio not found"})
                    return
                data = target.read_bytes()
                total = len(data)
                range_hdr = self.headers.get("Range")
                if range_hdr:
                    parsed_range = _parse_byte_range(range_hdr, total)
                    if parsed_range is None:
                        self.send_response(HTTPStatus.REQUESTED_RANGE_NOT_SATISFIABLE)
                        self.send_header("Content-Range", f"bytes */{total}")
                        self.end_headers()
                        return
                    start, end = parsed_range
                    chunk = data[start : end + 1]
                    self.send_response(HTTPStatus.PARTIAL_CONTENT)
                    self.send_header("Content-Type", "audio/wav")
                    self.send_header("Accept-Ranges", "bytes")
                    self.send_header("Content-Range", f"bytes {start}-{end}/{total}")
                    self.send_header("Content-Length", str(len(chunk)))
                    self.send_header("Cache-Control", "no-store")
                    self.end_headers()
                    self.wfile.write(chunk)
                    return

                self.send_response(HTTPStatus.OK)
                self.send_header("Content-Type", "audio/wav")
                self.send_header("Accept-Ranges", "bytes")
                self.send_header("Content-Length", str(total))
                self.send_header("Cache-Control", "no-store")
                self.end_headers()
                self.wfile.write(data)
                return

            if path == "/api/export":
                mode = qs.get("mode", ["json"])[0]
                if mode not in ("json", "audio", "zip"):
                    self._send_json(HTTPStatus.BAD_REQUEST, {"error": f"Invalid export mode: {mode}"})
                    return
                db = _load_or_init_db()
                errors = db_tool.validate_db(db)
                if errors:
                    self._send_json(HTTPStatus.BAD_REQUEST, {"error": "Validation failed", "details": errors})
                    return
                ext = "json" if mode == "json" else "zip"
                filename = f"revision-db.{ext}" if mode == "json" else f"revision-{mode}.zip"
                mime = "application/json; charset=utf-8" if mode == "json" else "application/zip"
                fd, tmp_name = tempfile.mkstemp(prefix=".export-", suffix=f".{ext}")
                os.close(fd)
                tmp_path = Path(tmp_name)
                try:
                    db_tool.export_bundle(db, tmp_path, mode=mode, root_dir=root_dir)
                    payload = tmp_path.read_bytes()
                finally:
                    if tmp_path.exists():
                        tmp_path.unlink()
                self.send_response(HTTPStatus.OK)
                self.send_header("Content-Type", mime)
                self.send_header("Content-Disposition", f'attachment; filename="{filename}"')
                self.send_header("Content-Length", str(len(payload)))
                self.send_header("Cache-Control", "no-store")
                self.end_headers()
                self.wfile.write(payload)
                return

            self.send_error(HTTPStatus.NOT_FOUND, "Not found")

        def do_POST(self) -> None:  # noqa: N802
            parsed = urlparse(self.path)
            path = parsed.path

            if path == "/api/db":
                try:
                    length = int(self.headers.get("Content-Length", "0"))
                    raw = self.rfile.read(length)
                    payload = json.loads(raw.decode("utf-8"))
                except (ValueError, UnicodeDecodeError) as exc:
                    self._send_json(HTTPStatus.BAD_REQUEST, {"error": f"Invalid JSON: {exc}"})
                    return

                errors = db_tool.validate_db(payload)
                if errors:
                    self._send_json(
                        HTTPStatus.BAD_REQUEST,
                        {"error": "Validation failed", "details": errors},
                    )
                    return

                payload["exported_at"] = db_tool.utc_now_iso()
                db_tool.atomic_write_json(db_path, payload)
                removed = db_tool.cleanup_orphan_audio(payload, root_dir)
                self._send_json(
                    HTTPStatus.OK,
                    {
                        "ok": True,
                        "exported_at": payload["exported_at"],
                        "cleaned_audio": removed,
                    },
                )
                return

            if path.startswith("/api/audio/"):
                audio_id = path[len("/api/audio/") :]
                target = _resolve_audio_path(audio_id)
                if target is None:
                    self._send_json(HTTPStatus.BAD_REQUEST, {"error": "Invalid audio id"})
                    return
                try:
                    length = int(self.headers.get("Content-Length", "0"))
                except ValueError:
                    self._send_json(HTTPStatus.BAD_REQUEST, {"error": "Invalid Content-Length"})
                    return
                if length <= 12 or length > MAX_AUDIO_UPLOAD_BYTES:
                    self._send_json(
                        HTTPStatus.BAD_REQUEST,
                        {"error": "Audio payload size out of bounds"},
                    )
                    return
                raw = self.rfile.read(length)
                if raw[:4] != b"RIFF" or raw[8:12] != b"WAVE":
                    self._send_json(
                        HTTPStatus.BAD_REQUEST,
                        {"error": "Payload must be a valid RIFF/WAVE (.wav) file"},
                    )
                    return

                audio_dir.mkdir(parents=True, exist_ok=True)
                fd, tmp_name = tempfile.mkstemp(prefix=".tmp-", suffix=".wav", dir=str(audio_dir))
                try:
                    with os.fdopen(fd, "wb") as fh:
                        fh.write(raw)
                    os.replace(tmp_name, target)
                except Exception:
                    if os.path.exists(tmp_name):
                        os.unlink(tmp_name)
                    raise
                self._send_json(
                    HTTPStatus.OK,
                    {
                        "ok": True,
                        "id": audio_id,
                        "file": f"assets/audio/{audio_id}.wav",
                        "size": len(raw),
                    },
                )
                return

            self.send_error(HTTPStatus.NOT_FOUND, "Not found")

        def do_DELETE(self) -> None:  # noqa: N802
            parsed = urlparse(self.path)
            path = parsed.path
            if path.startswith("/api/audio/"):
                audio_id = path[len("/api/audio/") :]
                target = _resolve_audio_path(audio_id)
                if target is None:
                    self._send_json(HTTPStatus.BAD_REQUEST, {"error": "Invalid audio id"})
                    return
                existed = target.is_file()
                if existed:
                    target.unlink()
                self._send_json(HTTPStatus.OK, {"ok": True, "deleted": existed, "id": audio_id})
                return
            self.send_error(HTTPStatus.NOT_FOUND, "Not found")

        def log_message(self, format: str, *args: object) -> None:
            return

    return RevisionHandler


def main() -> int:
    parser = argparse.ArgumentParser(description="Serve local Revision Cards UI.")
    parser.add_argument("--db", type=Path, default=DEFAULT_DB)
    parser.add_argument("--host", type=str, default="127.0.0.1")
    parser.add_argument("--port", type=int, default=8765)
    args = parser.parse_args()

    server = ThreadingHTTPServer((args.host, args.port), make_handler(args.db))
    print(f"Revision Cards UI running at http://{args.host}:{args.port} (DB: {args.db})")
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        print("\nStopped.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
