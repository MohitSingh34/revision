#!/usr/bin/env python3
"""Tests for voice recording metadata, audio lifecycle, selective export, and serve_ui endpoints."""

from __future__ import annotations

import json
import struct
import sys
import tempfile
import threading
import unittest
import urllib.error
import urllib.request
import zipfile
from http.server import ThreadingHTTPServer
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "scripts"))

import db_tool  # noqa: E402
import serve_ui  # noqa: E402


def make_test_wav(sample_rate: int = 24000, num_samples: int = 240) -> bytes:
    """Generate a minimal valid mono 16-bit PCM WAV byte payload."""
    data_size = num_samples * 2
    header = struct.pack(
        "<4sI4s4sIHHIIHH4sI",
        b"RIFF",
        36 + data_size,
        b"WAVE",
        b"fmt ",
        16,
        1,
        1,
        sample_rate,
        sample_rate * 2,
        2,
        16,
        b"data",
        data_size,
    )
    return header + (b"\x00\x00" * num_samples)


def make_sample_db(now: str = "2026-11-27T10:00:00Z") -> dict:
    base = db_tool.create_empty_db(now=now)
    incoming = {
        "profiles": [{"id": "mohit", "name": "Mohit"}],
        "decks": [
            {
                "id": "cn-deck",
                "title": "Computer Networks",
                "profile_id": "mohit",
                "subject": "Computer Networks",
            }
        ],
        "cards": [
            {
                "id": "cn-001",
                "deck_id": "cn-deck",
                "profile_id": "mohit",
                "subject": "Computer Networks",
                "category": "ARP",
                "type": "conceptual",
                "title": "ARP Purpose",
                "prompt": "What does ARP resolve?",
                "answer": "IPv4 address to MAC address.",
                "tags": ["#cn"],
                "audio_notes": [
                    {
                        "id": "cn-001-rec-1",
                        "label": "Quick Summary",
                        "file": "assets/audio/cn-001-rec-1.wav",
                        "mime_type": "audio/wav",
                        "duration_ms": 1000,
                        "sample_rate": 24000,
                        "created_at": now,
                        "updated_at": now,
                    }
                ],
            },
            {
                "id": "cn-002",
                "deck_id": "cn-deck",
                "profile_id": "mohit",
                "subject": "Computer Networks",
                "category": "Routing",
                "type": "conceptual",
                "title": "OSPF Metric",
                "prompt": "What metric does OSPF use?",
                "answer": "Cost based on link bandwidth.",
                "tags": ["#cn"],
            },
        ],
    }
    return db_tool.merge_db(base, incoming, now=now)


class TestAudioNotesAndServer(unittest.TestCase):
    def test_audio_notes_validation_and_duplicate_id_rejection(self) -> None:
        db = make_sample_db()
        self.assertEqual(db_tool.validate_db(db), [])

        bad = json.loads(json.dumps(db))
        bad["cards"][1]["audio_notes"] = [
            {
                "id": "cn-001-rec-1",  # duplicate across cards
                "label": "Dup",
                "file": "assets/audio/cn-001-rec-1.wav",
                "mime_type": "audio/wav",
                "duration_ms": 500,
                "sample_rate": 16000,
                "created_at": "2026-11-27T10:00:00Z",
                "updated_at": "2026-11-27T10:00:00Z",
            }
        ]
        errs = db_tool.validate_db(bad)
        self.assertTrue(any("duplicate audio id" in e for e in errs))

        bad_path = json.loads(json.dumps(db))
        bad_path["cards"][0]["audio_notes"][0]["file"] = "../escape.wav"
        errs2 = db_tool.validate_db(bad_path)
        self.assertTrue(any("audio_notes[0].file" in e for e in errs2))

    def test_merge_preserves_audio_notes(self) -> None:
        base = make_sample_db()
        incoming = {
            "profiles": [{"id": "mohit", "name": "Mohit"}],
            "decks": [
                {
                    "id": "cn-deck",
                    "title": "Computer Networks",
                    "profile_id": "mohit",
                    "subject": "Computer Networks",
                }
            ],
            "cards": [
                {
                    "id": "cn-001",
                    "deck_id": "cn-deck",
                    "profile_id": "mohit",
                    "subject": "Computer Networks",
                    "category": "ARP",
                    "type": "conceptual",
                    "title": "ARP Purpose Updated",
                    "prompt": "What does ARP resolve?",
                    "answer": "IPv4 to MAC.",
                    "tags": ["#cn"],
                }
            ],
        }
        merged = db_tool.merge_db(base, incoming)
        c1 = next(c for c in merged["cards"] if c["id"] == "cn-001")
        self.assertEqual(len(c1["audio_notes"]), 1)
        self.assertEqual(c1["audio_notes"][0]["id"], "cn-001-rec-1")

    def test_list_recordings_selective_export_and_orphan_cleanup(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            db_path = root / "data" / "revision-db.json"
            audio_dir = root / "assets" / "audio"
            audio_dir.mkdir(parents=True)
            (audio_dir / "cn-001-rec-1.wav").write_bytes(make_test_wav())
            (audio_dir / "stale-orphan.wav").write_bytes(make_test_wav())

            db = make_sample_db()
            db_tool.atomic_write_json(db_path, db)

            all_recs = db_tool.list_recordings(db, root_dir=root)
            self.assertEqual(len(all_recs), 1)
            self.assertTrue(all_recs[0]["exists_on_disk"])
            self.assertEqual(db_tool.list_recordings(db, card_id="cn-002", root_dir=root), [])

            removed = db_tool.cleanup_orphan_audio(db, root)
            self.assertEqual(removed, ["assets/audio/stale-orphan.wav"])
            self.assertFalse((audio_dir / "stale-orphan.wav").exists())
            self.assertTrue((audio_dir / "cn-001-rec-1.wav").exists())

            # Selective export: audio only
            audio_zip = root / "out" / "audio.zip"
            db_tool.export_bundle(db, audio_zip, mode="audio", root_dir=root)
            with zipfile.ZipFile(audio_zip) as zf:
                self.assertEqual(zf.namelist(), ["assets/audio/cn-001-rec-1.wav"])

            # Selective export: both json + audio
            full_zip = root / "out" / "both.zip"
            db_tool.export_bundle(db, full_zip, mode="zip", root_dir=root)
            with zipfile.ZipFile(full_zip) as zf:
                self.assertEqual(
                    sorted(zf.namelist()),
                    ["assets/audio/cn-001-rec-1.wav", "revision-db.json"],
                )

            # Deleting card via CLI cleans up its audio file
            self.assertEqual(db_tool.main(["delete-card", str(db_path), "cn-001"]), 0)
            self.assertFalse((audio_dir / "cn-001-rec-1.wav").exists())

    def test_serve_ui_audio_endpoints_range_and_export(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            db_path = root / "data" / "revision-db.json"
            db = make_sample_db()
            db_tool.atomic_write_json(db_path, db)

            server = ThreadingHTTPServer(("127.0.0.1", 0), serve_ui.make_handler(db_path))
            port = server.server_address[1]
            thread = threading.Thread(target=server.serve_forever, daemon=True)
            thread.start()
            try:
                base_url = f"http://127.0.0.1:{port}"
                wav_bytes = make_test_wav(sample_rate=16000, num_samples=160)

                # Upload WAV
                req = urllib.request.Request(
                    f"{base_url}/api/audio/cn-001-rec-1",
                    data=wav_bytes,
                    method="POST",
                    headers={"Content-Type": "audio/wav"},
                )
                with urllib.request.urlopen(req) as resp:
                    self.assertEqual(resp.status, 200)
                    body = json.loads(resp.read().decode("utf-8"))
                    self.assertTrue(body["ok"])

                # GET full WAV
                with urllib.request.urlopen(f"{base_url}/api/audio/cn-001-rec-1") as resp:
                    self.assertEqual(resp.status, 200)
                    self.assertEqual(resp.read(), wav_bytes)

                # GET Range (206 Partial Content)
                range_req = urllib.request.Request(
                    f"{base_url}/api/audio/cn-001-rec-1",
                    headers={"Range": "bytes=0-15"},
                )
                with urllib.request.urlopen(range_req) as resp:
                    self.assertEqual(resp.status, 206)
                    self.assertEqual(resp.read(), wav_bytes[:16])

                # GET /api/recordings
                with urllib.request.urlopen(f"{base_url}/api/recordings") as resp:
                    recs = json.loads(resp.read().decode("utf-8"))["recordings"]
                    self.assertEqual(len(recs), 1)
                    self.assertTrue(recs[0]["exists_on_disk"])

                # GET /api/export?mode=zip
                with urllib.request.urlopen(f"{base_url}/api/export?mode=zip") as resp:
                    self.assertEqual(resp.status, 200)
                    zip_path = root / "dl.zip"
                    zip_path.write_bytes(resp.read())
                    with zipfile.ZipFile(zip_path) as zf:
                        self.assertIn("revision-db.json", zf.namelist())
                        self.assertIn("assets/audio/cn-001-rec-1.wav", zf.namelist())

                # DELETE /api/audio/cn-001-rec-1
                del_req = urllib.request.Request(
                    f"{base_url}/api/audio/cn-001-rec-1",
                    method="DELETE",
                )
                with urllib.request.urlopen(del_req) as resp:
                    self.assertEqual(resp.status, 200)
                with self.assertRaises(urllib.error.HTTPError) as ctx:
                    urllib.request.urlopen(f"{base_url}/api/audio/cn-001-rec-1")
                self.assertEqual(ctx.exception.code, 404)
            finally:
                server.shutdown()
                server.server_close()


if __name__ == "__main__":
    unittest.main()
