# Revision Cards Database — Agent Guide

This workspace contains a portable single-file flashcard and spaced-repetition database (`data/revision-db.json`, schema `1.2.0`).

## Quick Discovery

Run this command first to get the complete machine-readable schema contract, card types, allowed intervals, and CLI commands:

```bash
python3 scripts/db_tool.py describe
```

## Key Files

- `data/revision-db.json` — Single portable database file (profiles, decks, cards, `#tags`, `exam_refs`, `audio_notes`, `retention`).
- `assets/audio/` — Mono 16-bit WAV voice recordings referenced by `card.audio_notes`.
- `schema/cards-db.schema.json` — Formal JSON Schema (Draft 2020-12).
- `scripts/db_tool.py` — Zero-dependency CLI & Python library for querying, merging, editing, validating, listing/cleaning audio, and exporting.
- `scripts/serve_ui.py` & `ui/index.html` — Local browser viewer/editor (`http://127.0.0.1:8765`) with voice recording & seekbar editor.
- `tests/` — Test suite (`test_db_tool.py`, `test_audio_and_server.py`; run with `python3 -m unittest discover -s tests -v`).

## Rules for Future AI Agents

1. **Always use `scripts/db_tool.py` instead of hand-editing JSON** so validation, `source_ref.content_hash`, `#tag` normalization, `audio_notes` uniqueness, and atomic writes are preserved.
2. **Querying cards & recordings:** Use `python3 scripts/db_tool.py query data/revision-db.json` with `--profile`, `--subject`, `--topic`, `--deck`, `--tag`, `--any-tag`, `--exam`, `--review-status`, `--status`, `--type`, `--due`, `--as-of`, and `list-recordings` (`--card-id`) for voice notes.
3. **Generating cards from user notes:**
   - Read notes line-by-line and record exact `source_ref` (`file`, `line_start`, `line_end`).
   - Organize nested hierarchies using `topic_path` (e.g. `["Network Layer", "Address Resolution", "ARP"]`) and set `category` to the leaf segment.
   - Use MasteringSWE-style concise Markdown (`prompt`, `answer`, fenced code blocks, ASCII diagrams, LaTeX `$...$`).
   - Pick the right `type`: `conceptual`, `code_analysis`, `coding`, `mcq`, `msq`, `nat`, or `cloze`.
   - New cards default to `retention.interval_days = 1` and `review_status = "draft"` (unless explicitly verified).
   - Merge via `python3 scripts/db_tool.py merge data/revision-db.json <incoming.json> --out data/revision-db.json` so existing `retention`, `notes`, `audio_notes`, and `edited_by_user` cards are never overwritten.
4. **Audio cleanup:** `delete-card`, `delete-deck`, `delete-subject`, and `delete-topic` automatically clean up unreferenced `.wav` files in `assets/audio/` (or run `python3 scripts/db_tool.py gc-audio data/revision-db.json`).
5. **Always validate after changes:**
   ```bash
   python3 scripts/db_tool.py validate data/revision-db.json
   ```
