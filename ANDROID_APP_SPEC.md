# Revision Cards — Android App Specification & AI Build Guide

This document is the complete specification for building a native **Android (Kotlin + Jetpack Compose, Material 3)** app for the **Revision Cards** portable flashcard and voice-recording database located in `/home/no/Projects/revision`.

An AI assistant building this app in Android Studio should read this file alongside the reference files below before writing code.

---

## 1. Reference Files in This Repository

- **[schema/cards-db.schema.json](schema/cards-db.schema.json)** — Authoritative JSON Schema (Draft 2020-12, `schema_version: "1.2.0"`).
- **[scripts/db_tool.py](scripts/db_tool.py)** — Authoritative Python CLI & library implementation for validation, merging, retention status, topic hierarchy, query filtering, `list_recordings`, `cleanup_orphan_audio`, and `export_bundle`. Run `python3 scripts/db_tool.py describe` for the machine-readable contract.
- **[ui/index.html](ui/index.html)** — Reference browser implementation of all UI views, filters, topic tree, card rendering, selective export, and the non-modal Seekbar Audio Editor.
- **[scripts/serve_ui.py](scripts/serve_ui.py)** — Reference HTTP endpoints (`/api/db`, `/api/recordings`, `/api/audio/<id>`, `/api/export`).
- **[data/revision-db.json](data/revision-db.json)** — Sample/live database file (`profiles`, `decks`, `cards`).
- **[AGENTS.md](AGENTS.md)** & **[README.md](README.md)** — Workflow rules and feature overview.

---

## 2. Database Contract (`schema_version: "1.2.0"`)

The Android app must read, edit, and export databases **100% compatible** with `schema/cards-db.schema.json` and `scripts/db_tool.py`:

### Root Object
- `schema_version`: `"1.2.0"`
- `exported_at`: UTC ISO-8601 string (`YYYY-MM-DDTHH:MM:SSZ`)
- `allowed_intervals_days`: `[1, 2, 3, 4, 5, 7, 15, 30, 90, 180, 360]`
- `profiles`: array of `{ id, name, created_at }` (`id` matches `^[a-z0-9][a-z0-9-_]*$`)
- `decks`: array of `{ id, title, profile_id, subject, description?, tags?, topics?, created_at }`
- `cards`: array of card objects

### Card Object
- **Required:** `id`, `deck_id`, `profile_id`, `subject`, `category`, `type`, `review_status`, `title`, `prompt`, `answer`, `tags`, `created_at`, `updated_at`, `retention`
- **Optional:** `types` (1..7 unique card types, e.g. `["conceptual", "mcq", "nat", "cloze"]`, allowing any combination of the 7 types on one card; `type` is the primary type), `topic_path` (non-empty `List<String>`, e.g. `["Chapter 1: Introduction", "Applications"]`), `generated_by`, `language`, `options` (min 2), `correct_options` (unique 0-based indices), `numerical_answer` (`{ value?, min?, max?, unit? }`), `notes`, `edited_by_user` (`Boolean`), `assets` (`List<String>`), `exam_refs` (`List<String>`), `source_ref` (`{ file, line_start, line_end, content_hash? }`), `audio_notes` (`List<AudioNote>`).
- **7 Card Types (`type`):**
  1. `conceptual` — Direct Q&A (Markdown + LaTeX `$...$` + fenced code blocks).
  2. `code_analysis` — Code snippet + output/behavior question.
  3. `coding` — Implementation task + `language` + solution.
  4. `mcq` — Single-select multiple choice (`correct_options.size == 1`).
  5. `msq` — Multi-select multiple choice (`correct_options.size >= 1`).
  6. `nat` — Numerical Answer Type (exact `value` or inclusive `[min, max]` tolerance + optional `unit`).
  7. `cloze` — Fill-in-the-blank (`{{c1::answer}}`) in `prompt`, interactive reveal.
- **Tags:** Always normalized to lowercase `#tag` matching `^#[a-z0-9][a-z0-9-_]*$`.
- **Review Status:** `"draft" | "verified" | "flagged"`.

### Spaced Repetition (`retention`)
- Allowed intervals: `[1, 2, 3, 4, 5, 7, 15, 30, 90, 180, 360]` days.
- New card default: `interval_days = 1`, `status = "new"`, `review_count = 0`, `last_reviewed_at = null`, `next_review_at = created_at`.
- Status mapping after review:
  - `review_count <= 0` -> `"new"`
  - `interval_days <= 5` -> `"learning"`
  - `interval_days <= 30` -> `"familiar"`
  - `interval_days >= 90` -> `"mastered"`
- Each interval tap appends to `retention.history`:
  `{ reviewed_at, selected_interval_days, previous_interval_days, rating?, response_time_ms? }`.

### Audio Note Object (`card.audio_notes[*]`)
- `id`: globally unique slug (`^[a-z0-9][a-z0-9-_]*$`) across all cards in the DB
- `label`: non-empty display name (e.g. `"Voice Note 1"`)
- `file`: relative path `"assets/audio/<id>.wav"`
- `mime_type`: `"audio/wav"`
- `duration_ms`: integer `>= 0`
- `sample_rate`: optional integer in `{16000, 24000, 44100}`
- `created_at`, `updated_at`: UTC ISO-8601 timestamps

---

## 3. Required App Features

### A. Dashboard, Filtering & Topic Tree
- **Stats Bar:** Total Cards, Due Now (`next_review_at <= now`), Draft, Verified, Mastered (`90d+`).
- **Multi-Facet Filters:**
  - Profile, Subject, `#tag`, Exam ref, Review Status / Retention Status, Due-only toggle, and live text search across title/prompt/answer/notes/tags.
  - **Hierarchical Nested Topic Tree:** Collapsible tree built from `card.topic_path` (fallback `[card.category]`) with card counts per node, active breadcrumb trail, and `Delete Topic Branch` / `Delete Subject` actions.
- **Card List & Study Viewer:**
  - Master-detail or smooth navigation between card list and card study view.
  - Previous / Next card navigation + keyboard/swipe support.
  - Rich rendering of Markdown, syntax-highlighted code, LaTeX math, interactive MCQ/MSQ checking, NAT numeric checking, Cloze blank reveal, Personal Notes callout, and one-tap Retention Interval buttons (`1d..360d`).

### B. Card Management & Merge Protection
- **Create / Edit Card:** Edit title, subject, `topic_path` (e.g. `A / B / C`), category, type, prompt, options/correct_options, numerical_answer, answer, notes, `#tags`, `exam_refs`, `review_status`. Editing sets `edited_by_user = true` and updates `updated_at`.
- **Bulk Actions:** Verify All Drafts, Delete Card, Delete Deck, Delete Topic Branch, Delete Subject.
- **Orphan Audio Cleanup:** Deleting a card, deck, topic, subject, or single audio note must delete unreferenced `.wav` files from local `assets/audio/` storage.

### C. Voice Recordings & Seekbar Audio Editor (Native Android)
- **Per-Card Voice Notes Panel:**
  - List all `card.audio_notes` with label, duration (`mm:ss.d`), sample rate (`16/24/44.1 kHz`), **Play/Pause**, **Edit**, **Delete**, and **+ Record Voice Note**.
- **Audio Format & Quality/Size Preset:**
  - Store as **mono 16-bit PCM WAV** (`assets/audio/<id>.wav`).
  - For **new recordings**, let the user choose:
    - `16 kHz` (~1.9 MB/min / ~0.032 MB/s)
    - `24 kHz` (~2.9 MB/min / ~0.048 MB/s) — default
    - `44.1 kHz` (~5.3 MB/min / ~0.088 MB/s)
  - When **editing or appending** an existing recording, automatically select and lock the sample rate to match that recording's existing sample rate.
- **Non-Blocking / Readable Card While Recording:**
  - The audio recorder/editor must **not** block the card behind a dim modal. Use an expandable/draggable bottom sheet or floating overlay so the user can scroll and read the card's prompt, answer, and notes while recording.
- **Live Recording Feedback:**
  - Pulsing red `● REC` indicator, live elapsed duration (`mm:ss.d`), live estimated MB size, and live scrolling red waveform bars driven by `AudioRecord` PCM peaks (with no speaker echo).
- **Zoomable Seekbar & Non-Destructive Piece-Table Editor:**
  - Zoomable waveform canvas (`1x`–`16x`) with tap-to-seek, drag-to-select `[start, end]`, plus **Set Start**, **Set End**, **Clear Selection**, and **Jump to End** buttons.
  - Piece-table PCM engine (`chunks` + ordered `pieces` slices) with multi-step **Undo / Redo** before saving.
  - **Delete Range:** Removes `[start, end]` and shifts tail audio left.
  - **Re-record Range:** Replaces `[start, end]` with newly recorded audio and shifts tail audio right/left without overwriting.
  - **Append:** Recording when at the end of the timeline (or empty) appends to the end.
  - **Mid-timeline Guard:** Disallow recording in the middle of the timeline when no `[start, end]` range is selected (prompt user to select `[start, end]` or tap Jump to End).
  - **Splice Smoothing:** Apply 5–10 ms (e.g. 8 ms) linear fade-in/fade-out at piece boundaries to prevent clicks.
  - **Unsaved Changes Prompt:** Confirm before discarding unsaved Undo/Redo edits.

### D. Portable Import & Selective Export (Storage Access Framework)
- **Import:**
  - Import `.json` (`revision-db.json`) or `.zip` (`revision-db.json` + `assets/audio/*.wav`) in **Merge** (preserve existing `retention`, `notes`, `audio_notes`, `edited_by_user` cards) or **Replace** mode.
- **Selective Export:**
  1. **JSON only** (`revision-db.json`)
  2. **Audio only (`.zip`)** (`assets/audio/*.wav`)
  3. **Both (`.zip`)** (`revision-db.json` + `assets/audio/*.wav`)

---

## 4. UI, Visual Polish & Animations (Jetpack Compose)

- **Theme:** Polished Material 3 dark-first theme (inspired by GitHub Dark: `#0d1117` background, `#161b22` surfaces, `#58a6ff` primary accent, `#d29922` / `#3fb950` / `#f85149` semantic accents) plus an optional Light theme toggle.
- **Animations:**
  - `AnimatedContent` with directional slide + fade when navigating between cards.
  - `AnimatedVisibility` (`expandVertically` + `fadeIn` with spring physics) when revealing answers, personal notes, and MCQ/MSQ/NAT feedback.
  - Smooth spring animations on retention interval chips, due-count badges, and topic tree expand/collapse.
  - 60fps Canvas waveform rendering, animated playhead, and pulsing `● REC` badge during recording.
- **Responsive Layout:** Adaptive layout for phones (compact bottom/modal sheets + draggable mini-recorder) and tablets/foldables (split topic tree + card list + viewer).

---

## 5. Recommended Android Architecture & Testing

- **Language & Stack:** Kotlin, Jetpack Compose, Material 3, Coroutines + `StateFlow`, `AudioRecord` + `AudioTrack` (PCM 16-bit mono WAV), `java.util.zip.ZipOutputStream` / `ZipInputStream`.
- **Storage:** App-private directory storing `revision-db.json` (atomic temp-file + rename writes) and `assets/audio/<id>.wav`, with SAF (`ActivityResultContracts.CreateDocument` / `OpenDocument`) for portable import/export.
- **Unit Tests to Include:**
  - Schema validation & JSON round-trip compatibility with `schema_version: "1.2.0"`.
  - Retention interval calculation & status transitions.
  - Merge preservation of `retention`, `notes`, `audio_notes`, and `edited_by_user`.
  - Piece-table PCM splicing (`Delete`, `Re-record` tail-shift, `Append`, `Undo/Redo`) and mono 16-bit WAV header encoding.
  - Orphan `.wav` cleanup on card/deck/topic/subject delete.
