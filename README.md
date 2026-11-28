# Revision Cards Database

A portable, single-file flashcard and spaced-repetition retention database modeled on [MasteringSWE](https://masteringswe.com/decks/java-deck)'s concise Markdown card structure and extended for **GATE**, **SSC**, and **AI-generated notes** and **ANY TYPE OF EXAM**

![alt text](appScreen.jpg)

# DONT FEAR FROM BELOW COMPLEXITY, Complexity is for ai to handle


## Features

- **Single-File Import/Export:** Everything—user profiles, subjects, decks, cards, `#tags`, exam references, and retention history—lives in `data/revision-db.json` (each user has their own separate database file).
- **User Profiles (`profiles`):** Track note ownership (`mohit`, `vikas`, etc.).
- **Multiple Subjects & Unlimited Nested Topics:** Organize decks by `subject` (`Java`, `Computer Networks`, `Operating Systems`, `Polity`, `DBMS`) and cards by `topic_path` (e.g., `["Network Layer", "Address Resolution", "ARP", "Packet Format"]`) plus leaf `category`.
- **`#tag` Normalization & Filtering:** Tags are automatically normalized to lowercase `#tag` format (e.g., `#java`, `#pyq`, `#deadlock`) and validated against `^#[a-z0-9][a-z0-9-_]*$`.
- **8 Card Types (SWE + GATE + SSC + Study Notes):**
  - `conceptual` — Direct Q&A prose, diagrams, and examples (Markdown + LaTeX `$...$`).
  - `code_analysis` — Code snippet + compilation/output question in `prompt`.
  - `coding` — Implementation task + `language` + reference code solution.
  - `mcq` — Single-select multiple choice (`options` + 1-element `correct_options`).
  - `msq` — Multi-select multiple choice (`options` + 1+ `correct_options`).
  - `nat` — Numerical Answer Type (`numerical_answer` with `value` or `min`/`max` tolerance + optional `unit`).
  - `cloze` — Fill-in-the-blank deletions (`{{c1::...}}`) in `prompt`.
  - `study_note` — Comprehensive visual study guide with `study_notes`, `obsidian_ref`, and embedded `diagrams`.
  - **Multi-Type Combination (`types`):** Any card can combine multiple types together (e.g., `["conceptual", "mcq", "nat", "cloze"]` with `type` as the primary type) and edit/add types anytime in the UI (`+ Add Type`).
- **Media, Diagrams & Obsidian Callouts:** Cards support `assets` (relative image paths), `diagrams` (`mermaid`, `excalidraw`, `cnvs`, `svg`, `image`), LaTeX math, and all standard Obsidian callouts (`[!NOTE]`, `[!ABSTRACT]`, `[!TIP]`, `[!IMPORTANT]`, `[!WARNING]`, `[!CAUTION]`, `[!INFO]`, `[!EXAMPLE]`, etc.).
- **Android Companion App (`/home/no/AndroidStudioProjects/revision`):**
  - Native Jetpack Compose app with subject-scoped Topic Tree, preserved Back-stack navigation, horizontal swipe (`HorizontalPager`) between cards in Study mode, pinch-to-zoom diagram modal, and Live Preview / Raw Markdown toggle in the editor.
  - **Adaptive Reading-Time Estimator:** Estimates remaining study time on the Home Progress Card starting at `2.0 lines/min`, automatically refined from foreground study sessions `> 3 min` (shorter visits are logged at the bottom of the card without skewing reading speed).
  - **Cultivation & Completion Ladder (90% Subject Coverage):** Separate **Mark Completed** action using the 6-tier ladder `1 → 3 → 7 → 15 → 30 → 90d` (**Spark → Spirit → Huang → Ancestor → Venerate → Saint**). A subject holds a rank when `≥ 90%` of its cards have completed that tier without unfinished backlog (`B end = 0`); overall rank uses `×K` = number of subjects held at that rank (see [research.md](research.md)).
- **AI Quality Guardrails & Edit Protection:**
  - `review_status`: `"draft" | "verified" | "flagged"` (defaults to `"draft"` on merge unless specified).
  - `generated_by`: Optional model/prompt identifier.
  - **Strict deduplication:** `merge` hashes `type + prompt + options` across every card in a deck (with or without `source_ref`) and auto-populates `source_ref.content_hash`.
  - **Personal notes & edit protection:** Cards support `notes` and `edited_by_user: true` so user edits inside the browser/CLI are never overwritten by future AI merges.
- **Exam Metadata (`exam_refs`):** Tag PYQs cleanly (e.g., `["GATE-CS-2022", "SSC-CGL-2024"]`).
- **Custom Fixed-Interval Spaced Repetition (with FSRS-ready logs):**
  - Allowed `interval_days`: `1, 2, 3, 4, 5, 7, 15, 30, 90, 180, 360`
  - Default on card creation: `interval_days: 1`, `status: "new"`, `review_count: 0`, `last_reviewed_at: null`, `next_review_at: created_at` (or `created_at + 1 day` with `--due-after-one-day` during `merge`).
  - Status mapping after review: `1–5` days → `"learning"`, `7–30` days → `"familiar"`, `90–360` days → `"mastered"`.
  - Optional `rating` (`1..4`) and `response_time_ms` logged on each `retention.history` entry.
- **Voice Recordings & Seekbar Audio Editor:**
  - Attach one or more voice recordings (`card.audio_notes`) to any card, stored as mono 16-bit WAV files in `assets/audio/` (`16 kHz`, `24 kHz`, or `44.1 kHz` presets; editing/appending automatically matches the existing recording's sample rate).
  - Non-modal, draggable, 8-way resizable floating editor in the browser with uniform proportional scaling, live recording timer/waveform, zoomable seekbar, `[start, end]` range selection, **Delete Range**, **Re-record Range** (tail-shifting without overwriting), **Append** at the end, 8 ms splice fades, and multi-step **Undo/Redo**.
  - Selective export (`JSON only`, `Audio only (.zip)`, or `Both (.zip)`) via UI and CLI.

## Project Structure

- `data/revision-db.json` — Single portable database file (schema `1.2.0`).
- `assets/audio/` — Mono 16-bit WAV voice recordings referenced by `card.audio_notes`.
- `schema/cards-db.schema.json` — JSON Schema (Draft 2020-12) defining the database contract.
- `scripts/db_tool.py` — Zero-dependency Python CLI and library for managing the database.
- `scripts/serve_ui.py` — Local HTTP server for live browser viewing/saving (`http://127.0.0.1:8765`), audio streaming (`Range` 206), and ZIP export.
- `ui/index.html` — Self-contained browser viewer & editor (works with `serve_ui.py` or standalone via file import/export).
- `tests/` — Automated unit and server integration test suite (`test_db_tool.py`, `test_audio_and_server.py`).

## JSON Schema Example (v1.2.0)

```json
{
  "schema_version": "1.2.0",
  "exported_at": "2026-11-27T11:30:00Z",
  "allowed_intervals_days": [1, 2, 3, 4, 5, 7, 15, 30, 90, 180, 360],
  "profiles": [
    { "id": "mohit", "name": "Mohit", "created_at": "2026-11-27T11:30:00Z" }
  ],
  "decks": [
    {
      "id": "mohit-gate-os",
      "title": "Mohit's GATE OS Notes",
      "profile_id": "mohit",
      "subject": "Operating Systems",
      "tags": ["#gate", "#os"],
      "topics": [{ "name": "Deadlocks", "hue": 200 }],
      "created_at": "2026-11-27T11:30:00Z"
    }
  ],
  "cards": [
    {
      "id": "mohit-gate-os-0001",
      "deck_id": "mohit-gate-os",
      "profile_id": "mohit",
      "subject": "Operating Systems",
      "category": "Resource Allocation",
      "topic_path": ["Processes & Sync", "Deadlocks", "Resource Allocation"],
      "type": "mcq",
      "review_status": "verified",
      "generated_by": "antigravity-v1",
      "exam_refs": ["GATE-CS-2022"],
      "title": "Necessary Conditions for Deadlock",
      "prompt": "Which of the following is NOT a necessary condition for deadlock?",
      "options": ["Mutual Exclusion", "Hold and Wait", "Preemption", "Circular Wait"],
      "correct_options": [2],
      "answer": "Deadlock requires **No Preemption**, not Preemption.",
      "notes": "Mnemonic: Hold-Circular-Mutex-NoPreempt",
      "edited_by_user": false,
      "assets": ["assets/deadlock-rag.png"],
      "tags": ["#deadlock", "#pyq"],
      "source_ref": {
        "file": "notes/os_deadlocks.md",
        "line_start": 40,
        "line_end": 58,
        "content_hash": "sha256:..."
      },
      "created_at": "2026-11-27T11:30:00Z",
      "updated_at": "2026-11-27T11:30:00Z",
      "retention": {
        "interval_days": 1,
        "status": "new",
        "last_reviewed_at": null,
        "next_review_at": "2026-11-27T11:30:00Z",
        "review_count": 0,
        "history": []
      }
    }
  ]
}
```

## CLI Commands (`scripts/db_tool.py`)

```bash
# 1. Initialize a new empty database file (use --force to overwrite)
python3 scripts/db_tool.py init data/revision-db.json

# 2. Validate any database file against all schema and card-type rules
python3 scripts/db_tool.py validate data/revision-db.json

# 3. Non-destructively merge new/updated cards (preserves retention, notes, and edited_by_user; deduplicates by type+prompt+options)
python3 scripts/db_tool.py merge data/revision-db.json incoming-cards.json --out data/revision-db.json

# 4. Approve/flag AI-generated cards
python3 scripts/db_tool.py review-status data/revision-db.json verified --all-drafts
python3 scripts/db_tool.py review-status data/revision-db.json flagged --card-id mohit-gate-os-0001

# 5. Add or remove #tags on a card
python3 scripts/db_tool.py tag data/revision-db.json mohit-gate-os-0001 --add "#must-know" --remove "#old"

# 6. Record a spaced-repetition review click (1..360) with optional rating (1..4) and response time
python3 scripts/db_tool.py record-review data/revision-db.json mohit-gate-os-0001 30 --rating 4 --response-time-ms 4200

# 7. Query/filter cards (including nested --topic prefix)
python3 scripts/db_tool.py query data/revision-db.json --profile mohit --subject "Operating Systems" --topic "Memory/Paging" --exam GATE-CS-2022 --tag "#deadlock" --review-status verified --due

# 8. View summary stats
python3 scripts/db_tool.py stats data/revision-db.json

# 9. Bulk-rename a subject, topic prefix, exam, or #tag (preserves all retention history)
python3 scripts/db_tool.py rename-subject data/revision-db.json "Operating Systems" "OS Core"
python3 scripts/db_tool.py rename-topic data/revision-db.json "OS Core" "Memory/Paging" "Memory Management/Paging"
python3 scripts/db_tool.py rename-exam data/revision-db.json "GATE-CS-2022" "GATE-2022-CS"
python3 scripts/db_tool.py rename-tag data/revision-db.json "#deadlock" "#deadlocks"

# 10. Edit a card's notes, topic_path, or content (sets edited_by_user=true) or delete cards/decks/topics/subjects
python3 scripts/db_tool.py edit-card data/revision-db.json mohit-gate-os-0001 --topic "OS/Memory/Paging" --notes "My revision tip" --answer "Updated answer"
python3 scripts/db_tool.py edit-card data/revision-db.json mohit-gate-os-0001 --clear-notes
python3 scripts/db_tool.py delete-card data/revision-db.json mohit-gate-os-0002
python3 scripts/db_tool.py delete-deck data/revision-db.json mohit-gate-os
python3 scripts/db_tool.py delete-topic data/revision-db.json "Operating Systems" "Memory/Paging"
python3 scripts/db_tool.py delete-subject data/revision-db.json "Operating Systems"

# 11. Export (JSON only, audio only, or both in .zip) / import database
python3 scripts/db_tool.py export data/revision-db.json --mode json --out backup-cards.json
python3 scripts/db_tool.py export data/revision-db.json --mode audio --out backup-audio.zip
python3 scripts/db_tool.py export data/revision-db.json --mode zip --out backup-full.zip
python3 scripts/db_tool.py import backup-cards.json --into data/revision-db.json --mode preserve-base

# 12. List voice recordings (global or per-card) and clean up orphan audio files
python3 scripts/db_tool.py list-recordings data/revision-db.json
python3 scripts/db_tool.py gc-audio data/revision-db.json

# 13. Print machine-readable schema, query flags, and workflow guide for any AI agent
python3 scripts/db_tool.py describe
```

## Running Tests

```bash
python3 -m unittest discover -s tests -v
```

## Building the Android APK

```bash
# Optional: sync updated database & diagrams into Android assets
cp /home/no/Projects/revision/data/revision-db.json /home/no/AndroidStudioProjects/revision/app/src/main/assets/revision-db.json
cp -r /home/no/Projects/revision/assets/diagrams/* /home/no/AndroidStudioProjects/revision/app/src/main/assets/diagrams/

# Build debug APK
cd /home/no/AndroidStudioProjects/revision
./gradlew assembleDebug

# Install via ADB
adb install -r /home/no/AndroidStudioProjects/revision/app/build/outputs/apk/debug/app-debug.apk
```
