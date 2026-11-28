"""Automated unit tests for the portable revision cards database tool (v1.2.0)."""

from __future__ import annotations

import json
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "scripts"))

import db_tool  # noqa: E402


def make_sample_incoming() -> dict:
    return {
        "profiles": [
            {"id": "mohit", "name": "Mohit"},
            {"id": "vikas", "name": "Vikas"},
        ],
        "decks": [
            {
                "id": "mohit-gate-os",
                "title": "Mohit's GATE OS Notes",
                "profile_id": "mohit",
                "subject": "Operating Systems",
                "tags": ["#gate", "#os"],
                "topics": [{"name": "Deadlocks", "hue": 200}],
            },
            {
                "id": "vikas-ssc-polity",
                "title": "Vikas's SSC Polity Notes",
                "profile_id": "vikas",
                "subject": "Polity",
                "tags": ["#ssc", "#gk"],
                "topics": [{"name": "Amendments", "hue": 45}],
            },
        ],
        "cards": [
            {
                "id": "mohit-gate-os-0001",
                "deck_id": "mohit-gate-os",
                "category": "Deadlocks",
                "type": "mcq",
                "review_status": "verified",
                "generated_by": "antigravity-v1",
                "exam_refs": ["GATE-CS-2022"],
                "title": "Necessary Conditions for Deadlock",
                "prompt": "Which of the following is NOT a necessary condition for deadlock?",
                "options": ["Mutual Exclusion", "Hold and Wait", "Preemption", "Circular Wait"],
                "correct_options": [2],
                "answer": "Deadlock requires **No Preemption**, not Preemption.",
                "assets": ["assets/deadlock-rag.png"],
                "tags": ["#deadlock", "#pyq"],
                "source_ref": {
                    "file": "notes/os_deadlocks.md",
                    "line_start": 40,
                    "line_end": 58,
                },
            },
            {
                "id": "mohit-gate-os-0002",
                "deck_id": "mohit-gate-os",
                "category": "Deadlocks",
                "type": "nat",
                "exam_refs": ["GATE-CS-2021"],
                "title": "Minimum Resources for Deadlock-Free Execution",
                "prompt": "If 3 processes each need 4 units of resource $R$, what is the minimum units of $R$ to guarantee no deadlock?",
                "numerical_answer": {"value": 10, "min": 10, "max": 10, "unit": "units"},
                "answer": "Worst case each holds 3 units ($3 \\times 3 = 9$), so $9 + 1 = 10$ units guarantees progress.",
                "tags": ["#deadlock", "#nat"],
            },
            {
                "id": "vikas-ssc-polity-0001",
                "deck_id": "vikas-ssc-polity",
                "category": "Amendments",
                "type": "cloze",
                "exam_refs": ["SSC-CGL-2024"],
                "title": "Mini-Constitution Amendment",
                "prompt": "The {{c1::42nd}} Constitutional Amendment Act of 1976 added Socialist, Secular, and Integrity to the Preamble.",
                "answer": "42nd Amendment (1976), often called the Mini-Constitution.",
                "tags": ["#polity", "#preamble"],
            },
        ],
    }


class TestRevisionDatabase(unittest.TestCase):
    def test_empty_db_is_valid_v1_2(self) -> None:
        db = db_tool.create_empty_db("2026-11-27T10:00:00Z")
        self.assertEqual(db["schema_version"], "1.2.0")
        self.assertEqual(db_tool.validate_db(db), [])

    def test_merge_populates_defaults_content_hash_and_exam_types(self) -> None:
        base = db_tool.create_empty_db("2026-11-27T10:00:00Z")
        merged = db_tool.merge_db(base, make_sample_incoming(), now="2026-11-27T10:05:00Z")
        self.assertEqual(db_tool.validate_db(merged), [])

        mcq, nat, cloze = merged["cards"]
        self.assertEqual(mcq["review_status"], "verified")
        self.assertTrue(mcq["source_ref"]["content_hash"].startswith("sha256:"))
        self.assertEqual(mcq["retention"]["interval_days"], 1)
        self.assertEqual(nat["review_status"], "draft")
        self.assertEqual(nat["numerical_answer"]["value"], 10)
        self.assertEqual(cloze["type"], "cloze")

    def test_content_hash_deduplication_skips_duplicate_new_card(self) -> None:
        base = db_tool.create_empty_db("2026-11-27T10:00:00Z")
        db = db_tool.merge_db(base, make_sample_incoming(), now="2026-11-27T10:00:00Z")

        duplicate = {
            "cards": [
                {
                    "id": "mohit-gate-os-9999",
                    "deck_id": "mohit-gate-os",
                    "category": "Deadlocks",
                    "type": "mcq",
                    "title": "Duplicate Card",
                    "prompt": "Which of the following is NOT a necessary condition for deadlock?",
                    "options": ["Mutual Exclusion", "Hold and Wait", "Preemption", "Circular Wait"],
                    "correct_options": [2],
                    "answer": "Deadlock requires **No Preemption**, not Preemption.",
                    "tags": ["#deadlock"],
                    "source_ref": {"file": "notes/other.md", "line_start": 1, "line_end": 5},
                }
            ]
        }
        merged = db_tool.merge_db(db, duplicate, now="2026-11-27T10:10:00Z")
        self.assertEqual(len(merged["cards"]), 3)

    def test_validation_catches_bad_mcq_msq_nat_and_cloze(self) -> None:
        base = db_tool.create_empty_db("2026-11-27T10:00:00Z")
        db = db_tool.merge_db(base, make_sample_incoming(), now="2026-11-27T10:00:00Z")

        bad_mcq = json.loads(json.dumps(db))
        bad_mcq["cards"][0]["correct_options"] = [0, 2]  # mcq must have exactly 1
        self.assertTrue(any("mcq must have exactly 1" in e for e in db_tool.validate_db(bad_mcq)))

        bad_nat = json.loads(json.dumps(db))
        bad_nat["cards"][1]["numerical_answer"] = {"min": 20, "max": 10}
        self.assertTrue(any("min (20) > max (10)" in e for e in db_tool.validate_db(bad_nat)))

        bad_cloze = json.loads(json.dumps(db))
        bad_cloze["cards"][2]["prompt"] = "Missing cloze marker"
        self.assertTrue(any("cloze card must include" in e for e in db_tool.validate_db(bad_cloze)))

    def test_msq_card_validates_multiple_correct_options(self) -> None:
        base = db_tool.create_empty_db("2026-11-27T10:00:00Z")
        incoming = make_sample_incoming()
        incoming["cards"].append(
            {
                "id": "mohit-gate-os-0003",
                "deck_id": "mohit-gate-os",
                "category": "Deadlocks",
                "type": "msq",
                "title": "Deadlock Prevention Strategies",
                "prompt": "Which strategies prevent circular wait or hold-and-wait?",
                "options": [
                    "Order resources globally",
                    "Allocate all resources upfront",
                    "Allow thrashing",
                    "Disable interrupts forever",
                ],
                "correct_options": [0, 1],
                "answer": "Resource ordering breaks circular wait; upfront allocation breaks hold-and-wait.",
                "tags": ["#deadlock", "#msq"],
            }
        )
        db = db_tool.merge_db(base, incoming, now="2026-11-27T10:00:00Z")
        self.assertEqual(db_tool.validate_db(db), [])

    def test_record_review_with_fsrs_rating_and_response_time(self) -> None:
        base = db_tool.create_empty_db("2026-11-27T10:00:00Z")
        db = db_tool.merge_db(base, make_sample_incoming(), now="2026-11-27T10:00:00Z")

        updated = db_tool.record_review(
            db,
            "mohit-gate-os-0001",
            30,
            reviewed_at="2026-11-27T12:00:00Z",
            rating=4,
            response_time_ms=4200,
        )
        self.assertEqual(db_tool.validate_db(updated), [])
        event = updated["cards"][0]["retention"]["history"][0]
        self.assertEqual(event["selected_interval_days"], 30)
        self.assertEqual(event["rating"], 4)
        self.assertEqual(event["response_time_ms"], 4200)

    def test_query_by_exam_and_review_status_plus_bulk_verify(self) -> None:
        base = db_tool.create_empty_db("2026-11-27T10:00:00Z")
        db = db_tool.merge_db(base, make_sample_incoming(), now="2026-11-27T10:00:00Z")

        pyq = db_tool.filter_cards(db, exam_ref="GATE-CS-2022")
        self.assertEqual([c["id"] for c in pyq], ["mohit-gate-os-0001"])

        drafts = db_tool.filter_cards(db, review_status="draft")
        self.assertEqual(len(drafts), 2)

        verified_db = db_tool.set_review_status(db, "verified", all_drafts=True)
        self.assertEqual(len(db_tool.filter_cards(verified_db, review_status="draft")), 0)
        self.assertEqual(len(db_tool.filter_cards(verified_db, review_status="verified")), 3)

    def test_cli_end_to_end_v1_2(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            tmp_dir = Path(tmp)
            db_path = tmp_dir / "db.json"
            inc_path = tmp_dir / "incoming.json"
            exp_path = tmp_dir / "export.json"

            self.assertEqual(db_tool.main(["init", str(db_path)]), 0)
            inc_path.write_text(json.dumps(make_sample_incoming()), encoding="utf-8")
            self.assertEqual(
                db_tool.main(["merge", str(db_path), str(inc_path), "--out", str(db_path)]), 0
            )
            self.assertEqual(
                db_tool.main(["review-status", str(db_path), "verified", "--all-drafts"]), 0
            )
            self.assertEqual(
                db_tool.main(
                    [
                        "record-review",
                        str(db_path),
                        "vikas-ssc-polity-0001",
                        "90",
                        "--rating",
                        "4",
                        "--response-time-ms",
                        "2500",
                    ]
                ),
                0,
            )
            self.assertEqual(
                db_tool.main(["query", str(db_path), "--exam", "SSC-CGL-2024", "--review-status", "verified"]),
                0,
            )
            self.assertEqual(db_tool.main(["export", str(db_path), "--out", str(exp_path)]), 0)
            self.assertEqual(db_tool.main(["validate", str(exp_path)]), 0)

            stats = db_tool.compute_stats(json.loads(exp_path.read_text(encoding="utf-8")))
            self.assertEqual(stats["by_review_status"]["verified"], 3)
            self.assertEqual(stats["by_exam"]["GATE-CS-2022"], 1)
            self.assertEqual(stats["by_exam"]["SSC-CGL-2024"], 1)

    def test_rename_subject_exam_and_tag_preserve_retention(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            tmp_dir = Path(tmp)
            db_path = tmp_dir / "db.json"
            inc_path = tmp_dir / "incoming.json"

            self.assertEqual(db_tool.main(["init", str(db_path)]), 0)
            inc_path.write_text(json.dumps(make_sample_incoming()), encoding="utf-8")
            self.assertEqual(
                db_tool.main(["merge", str(db_path), str(inc_path), "--out", str(db_path)]), 0
            )
            self.assertEqual(
                db_tool.main(["record-review", str(db_path), "mohit-gate-os-0001", "30"]), 0
            )

            self.assertEqual(
                db_tool.main(["rename-subject", str(db_path), "Operating Systems", "OS Core"]), 0
            )
            self.assertEqual(
                db_tool.main(["rename-exam", str(db_path), "GATE-CS-2022", "GATE-2022-CS"]), 0
            )
            self.assertEqual(
                db_tool.main(["rename-tag", str(db_path), "#deadlock", "#deadlocks"]), 0
            )
            self.assertEqual(db_tool.main(["validate", str(db_path)]), 0)

            db = json.loads(db_path.read_text(encoding="utf-8"))
            self.assertEqual(db["decks"][0]["subject"], "OS Core")
            card = db["cards"][0]
            self.assertEqual(card["subject"], "OS Core")
            self.assertEqual(card["exam_refs"], ["GATE-2022-CS"])
            self.assertIn("#deadlocks", card["tags"])
            self.assertNotIn("#deadlock", card["tags"])
            self.assertEqual(card["retention"]["interval_days"], 30)
            self.assertEqual(card["retention"]["review_count"], 1)

    def test_edit_card_notes_merge_protection_and_delete_card(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            tmp_dir = Path(tmp)
            db_path = tmp_dir / "db.json"
            inc_path = tmp_dir / "incoming.json"

            self.assertEqual(db_tool.main(["init", str(db_path)]), 0)
            inc_path.write_text(json.dumps(make_sample_incoming()), encoding="utf-8")
            self.assertEqual(
                db_tool.main(["merge", str(db_path), str(inc_path), "--out", str(db_path)]), 0
            )
            self.assertEqual(
                db_tool.main(["record-review", str(db_path), "mohit-gate-os-0001", "15"]), 0
            )

            # User adds personal notes and edits the answer in the app/CLI
            self.assertEqual(
                db_tool.main(
                    [
                        "edit-card",
                        str(db_path),
                        "mohit-gate-os-0001",
                        "--notes",
                        "Mnemonic: Hold-Circular-Mutex-NoPreempt",
                        "--answer",
                        "Updated explanation by Mohit.",
                    ]
                ),
                0,
            )

            db = json.loads(db_path.read_text(encoding="utf-8"))
            edited = next(c for c in db["cards"] if c["id"] == "mohit-gate-os-0001")
            self.assertTrue(edited["edited_by_user"])
            self.assertEqual(edited["notes"], "Mnemonic: Hold-Circular-Mutex-NoPreempt")
            self.assertEqual(edited["retention"]["interval_days"], 15)

            # Re-merging original AI notes does NOT overwrite user edits
            self.assertEqual(
                db_tool.main(["merge", str(db_path), str(inc_path), "--out", str(db_path)]), 0
            )
            db_after = json.loads(db_path.read_text(encoding="utf-8"))
            still_edited = next(c for c in db_after["cards"] if c["id"] == "mohit-gate-os-0001")
            self.assertEqual(still_edited["answer"], "Updated explanation by Mohit.")
            self.assertEqual(still_edited["notes"], "Mnemonic: Hold-Circular-Mutex-NoPreempt")

            # Clearing notes and deleting another card works cleanly
            self.assertEqual(
                db_tool.main(["edit-card", str(db_path), "mohit-gate-os-0001", "--clear-notes"]), 0
            )
            self.assertEqual(
                db_tool.main(["delete-card", str(db_path), "vikas-ssc-polity-0001"]), 0
            )
            self.assertEqual(db_tool.main(["validate", str(db_path)]), 0)
            final_db = json.loads(db_path.read_text(encoding="utf-8"))
            self.assertEqual(len(final_db["cards"]), 2)
            cleared = next(c for c in final_db["cards"] if c["id"] == "mohit-gate-os-0001")
            self.assertIsNone(cleared["notes"])

    def test_describe_outputs_machine_readable_contract(self) -> None:
        contract = db_tool.describe_contract()
        self.assertEqual(contract["schema_version"], "1.2.0")
        self.assertEqual(contract["allowed_intervals_days"], [1, 2, 3, 4, 5, 7, 15, 30, 90, 180, 360])
        self.assertIn("mcq", contract["card_types"])
        self.assertIn("query", contract["commands"])
        self.assertEqual(db_tool.main(["describe"]), 0)

    def test_cross_field_consistency_rejects_mismatched_profile_or_subject(self) -> None:
        base = db_tool.create_empty_db("2026-11-27T10:00:00Z")
        db = db_tool.merge_db(base, make_sample_incoming(), now="2026-11-27T10:00:00Z")

        bad_profile = json.loads(json.dumps(db))
        bad_profile["cards"][0]["profile_id"] = "vikas"
        errors = db_tool.validate_db(bad_profile)
        self.assertTrue(any("must match deck 'mohit-gate-os' profile_id" in e for e in errors))

        bad_subject = json.loads(json.dumps(db))
        bad_subject["cards"][0]["subject"] = "Polity"
        errors = db_tool.validate_db(bad_subject)
        self.assertTrue(any("must match deck 'mohit-gate-os' subject" in e for e in errors))

    def test_deduplicates_without_source_ref_and_with_reworded_answer(self) -> None:
        base = db_tool.create_empty_db("2026-11-27T10:00:00Z")
        db = db_tool.merge_db(base, make_sample_incoming(), now="2026-11-27T10:00:00Z")
        self.assertEqual(len(db["cards"]), 3)

        # Duplicate NAT card WITHOUT source_ref and with slightly reworded answer
        reworded_nat = {
            "cards": [
                {
                    "id": "mohit-gate-os-9998",
                    "deck_id": "mohit-gate-os",
                    "category": "Deadlocks",
                    "type": "nat",
                    "title": "Duplicate NAT Question",
                    "prompt": "If 3 processes each need 4 units of resource $R$, what is the minimum units of $R$ to guarantee no deadlock?",
                    "numerical_answer": {"value": 10, "min": 10, "max": 10, "unit": "units"},
                    "answer": "Different phrasing of the same 3*(4-1)+1 = 10 explanation.",
                    "tags": ["#deadlock"],
                }
            ]
        }
        merged = db_tool.merge_db(db, reworded_nat, now="2026-11-27T10:15:00Z")
        self.assertEqual(len(merged["cards"]), 3)

    def test_delete_subject_and_delete_deck_cascade_cards(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            tmp_dir = Path(tmp)
            db_path = tmp_dir / "db.json"
            inc_path = tmp_dir / "incoming.json"

            self.assertEqual(db_tool.main(["init", str(db_path)]), 0)
            inc_path.write_text(json.dumps(make_sample_incoming()), encoding="utf-8")
            self.assertEqual(
                db_tool.main(["merge", str(db_path), str(inc_path), "--out", str(db_path)]), 0
            )

            # Deleting Operating Systems removes its deck and both OS cards, leaving Polity intact
            self.assertEqual(
                db_tool.main(["delete-subject", str(db_path), "operating systems"]), 0
            )
            self.assertEqual(db_tool.main(["validate", str(db_path)]), 0)
            db = json.loads(db_path.read_text(encoding="utf-8"))
            self.assertEqual([d["id"] for d in db["decks"]], ["vikas-ssc-polity"])
            self.assertEqual([c["id"] for c in db["cards"]], ["vikas-ssc-polity-0001"])

            # Deleting remaining deck removes its card too
            self.assertEqual(
                db_tool.main(["delete-deck", str(db_path), "vikas-ssc-polity"]), 0
            )
            self.assertEqual(db_tool.main(["validate", str(db_path)]), 0)
            db_empty = json.loads(db_path.read_text(encoding="utf-8"))
            self.assertEqual(db_empty["decks"], [])
            self.assertEqual(db_empty["cards"], [])

    def test_nested_topic_path_query_rename_and_delete(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            tmp_dir = Path(tmp)
            db_path = tmp_dir / "db.json"
            inc_path = tmp_dir / "incoming.json"

            self.assertEqual(db_tool.main(["init", str(db_path)]), 0)
            incoming = {
                "profiles": [{"id": "mohit", "name": "Mohit"}],
                "decks": [
                    {
                        "id": "mohit-cn",
                        "title": "Mohit CN",
                        "profile_id": "mohit",
                        "subject": "Computer Networks",
                    }
                ],
                "cards": [
                    {
                        "id": "cn-001",
                        "deck_id": "mohit-cn",
                        "topic_path": ["Network Layer", "Address Resolution", "ARP", "Packet Format"],
                        "type": "conceptual",
                        "title": "ARP Packet Size",
                        "prompt": "What is the ARP packet size?",
                        "answer": "28 bytes",
                        "tags": ["#arp"],
                    },
                    {
                        "id": "cn-002",
                        "deck_id": "mohit-cn",
                        "topic_path": ["Network Layer", "Address Resolution", "RARP"],
                        "type": "conceptual",
                        "title": "RARP Role",
                        "prompt": "What does RARP do?",
                        "answer": "MAC to IP mapping",
                        "tags": ["#rarp"],
                    },
                    {
                        "id": "cn-003",
                        "deck_id": "mohit-cn",
                        "topic_path": ["Transport Layer", "TCP"],
                        "type": "conceptual",
                        "title": "TCP Handshake",
                        "prompt": "How many steps in TCP handshake?",
                        "answer": "3-way handshake",
                        "tags": ["#tcp"],
                    },
                ],
            }
            inc_path.write_text(json.dumps(incoming), encoding="utf-8")
            self.assertEqual(
                db_tool.main(["merge", str(db_path), str(inc_path), "--out", str(db_path)]), 0
            )
            self.assertEqual(
                db_tool.main(["record-review", str(db_path), "cn-001", "30"]), 0
            )

            db = json.loads(db_path.read_text(encoding="utf-8"))
            self.assertEqual(db["cards"][0]["category"], "Packet Format")

            # Prefix filter on level 2 matches both ARP/Packet Format and RARP
            addr_cards = db_tool.filter_cards(
                db, subject="Computer Networks", topic_prefix="Network Layer / Address Resolution"
            )
            self.assertEqual([c["id"] for c in addr_cards], ["cn-001", "cn-002"])

            # Rename level-2 subtree preserves deeper levels and retention
            self.assertEqual(
                db_tool.main(
                    [
                        "rename-topic",
                        str(db_path),
                        "Computer Networks",
                        "Network Layer/Address Resolution",
                        "Network Layer/Resolution",
                    ]
                ),
                0,
            )
            db_renamed = json.loads(db_path.read_text(encoding="utf-8"))
            c1 = next(c for c in db_renamed["cards"] if c["id"] == "cn-001")
            self.assertEqual(c1["topic_path"], ["Network Layer", "Resolution", "ARP", "Packet Format"])
            self.assertEqual(c1["retention"]["interval_days"], 30)

            # Edit card topic_path via CLI
            self.assertEqual(
                db_tool.main(["edit-card", str(db_path), "cn-003", "--topic", "Transport Layer/TCP/Handshake"]),
                0,
            )

            # Delete topic subtree removes cn-001 & cn-002, leaves cn-003
            self.assertEqual(
                db_tool.main(["delete-topic", str(db_path), "Computer Networks", "Network Layer/Resolution"]),
                0,
            )
            self.assertEqual(db_tool.main(["validate", str(db_path)]), 0)
            db_final = json.loads(db_path.read_text(encoding="utf-8"))
            self.assertEqual([c["id"] for c in db_final["cards"]], ["cn-003"])
            self.assertEqual(db_final["cards"][0]["topic_path"], ["Transport Layer", "TCP", "Handshake"])

    def test_multi_type_combination_validation_and_query(self) -> None:
        base = db_tool.create_empty_db(now="2026-11-28T10:00:00Z")
        incoming = {
            "profiles": [{"id": "mohit", "name": "Mohit"}],
            "decks": [
                {
                    "id": "mohit-cn",
                    "title": "Mohit CN",
                    "profile_id": "mohit",
                    "subject": "Computer Networks",
                }
            ],
            "cards": [
                {
                    "id": "cn-multi-1",
                    "deck_id": "mohit-cn",
                    "topic_path": ["Transport Layer", "TCP"],
                    "type": "conceptual",
                    "types": ["conceptual", "mcq", "nat", "cloze"],
                    "title": "TCP Header Multi-Type",
                    "prompt": "Minimum TCP header size is {{c1::20}} bytes.",
                    "options": ["10 bytes", "20 bytes", "32 bytes"],
                    "correct_options": [1],
                    "numerical_answer": {"value": 20, "unit": "bytes"},
                    "answer": "Minimum TCP header is 20 bytes without options.",
                    "tags": ["#tcp"],
                }
            ],
        }
        merged = db_tool.merge_db(base, incoming, now="2026-11-28T10:00:00Z")
        self.assertEqual(db_tool.validate_db(merged), [])

        # Filtering by any combined type finds the card
        for qtype in ("conceptual", "mcq", "nat", "cloze"):
            res = db_tool.filter_cards(merged, card_type=qtype)
            self.assertEqual([c["id"] for c in res], ["cn-multi-1"])

        # Missing numerical_answer for combined nat type is caught
        broken = json.loads(json.dumps(merged))
        del broken["cards"][0]["numerical_answer"]
        errs = db_tool.validate_db(broken)
        self.assertTrue(any("numerical_answer" in e for e in errs))

        # Primary type missing from types array is caught
        broken_primary = json.loads(json.dumps(merged))
        broken_primary["cards"][0]["types"] = ["mcq", "nat"]
        errs2 = db_tool.validate_db(broken_primary)
        self.assertTrue(any("must include primary type" in e for e in errs2))

    def test_study_note_diagrams_and_obsidian_ref_validation_and_merge(self) -> None:
        base = db_tool.create_empty_db(now="2026-11-28T10:00:00Z")
        incoming = {
            "profiles": [{"id": "mohit", "name": "Mohit"}],
            "decks": [
                {
                    "id": "mohit-cn",
                    "title": "Mohit CN",
                    "profile_id": "mohit",
                    "subject": "Computer Networks",
                }
            ],
            "cards": [
                {
                    "id": "cn-long-1",
                    "deck_id": "mohit-cn",
                    "topic_path": ["Network Layer", "ARP"],
                    "type": "study_note",
                    "types": ["study_note", "conceptual", "mcq"],
                    "title": "ARP Deep Dive",
                    "prompt": "Explain ARP packet flow and select the broadcast address.",
                    "options": ["0.0.0.0", "FF:FF:FF:FF:FF:FF"],
                    "correct_options": [1],
                    "answer": "ARP Request uses MAC broadcast FF:FF:FF:FF:FF:FF.",
                    "study_notes": "## Theory\n> [!NOTE] ARP resolves IPv4 to MAC.\n```mermaid\nflowchart LR\n  A[Host] --> B[Switch]\n```",
                    "obsidian_ref": "Computer Networks/ARP.md",
                    "diagrams": [
                        {
                            "id": "arp-flow",
                            "kind": "mermaid",
                            "title": "ARP Flow",
                            "source": "flowchart TD\n  Host --> Broadcast --> Reply",
                            "caption": "ARP request/reply",
                        },
                        {
                            "id": "arp-sketch",
                            "kind": "excalidraw",
                            "title": "Packet Sketch",
                            "file": "assets/diagrams/arp-packet.excalidraw",
                        },
                    ],
                    "tags": ["#arp"],
                }
            ],
        }
        merged = db_tool.merge_db(base, incoming, now="2026-11-28T10:00:00Z")
        self.assertEqual(db_tool.validate_db(merged), [])

        # Re-merging without study_notes/diagrams preserves them
        update_only = {
            "profiles": incoming["profiles"],
            "decks": incoming["decks"],
            "cards": [
                {
                    "id": "cn-long-1",
                    "deck_id": "mohit-cn",
                    "topic_path": ["Network Layer", "ARP"],
                    "type": "study_note",
                    "title": "ARP Deep Dive Updated",
                    "prompt": "Explain ARP packet flow.",
                    "answer": "ARP Request uses MAC broadcast FF:FF:FF:FF:FF:FF.",
                    "tags": ["#arp"],
                }
            ],
        }
        merged2 = db_tool.merge_db(merged, update_only, now="2026-11-28T10:05:00Z")
        c = merged2["cards"][0]
        self.assertEqual(c["obsidian_ref"], "Computer Networks/ARP.md")
        self.assertEqual(len(c["diagrams"]), 2)


if __name__ == "__main__":
    unittest.main()
