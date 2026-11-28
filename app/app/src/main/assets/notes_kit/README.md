# Revision Cards

A portable, single-file study & spaced-repetition system for **GATE**, **SSC**, **Engineering Interviews**, and **Personal Study Notes** — with a local **Web UI** and an **Android Companion App** (`app/`).

<p align="center">
  <img src="appScreen.jpg" alt="Revision Cards Android App" width="300" />
</p>

## What Makes It Special

- **One Portable File (`data/revision-db.json`):** Your profiles, subjects, nested topics, cards, diagrams, voice notes, and review history all live in one JSON file you control.
- **Rich Visual Study Notes:** Supports Markdown, LaTeX math (`$...$`), Obsidian callouts (`[!ABSTRACT]`, `[!TIP]`, `[!WARNING]`), Mermaid & Excalidraw diagrams, and pinch-to-zoom on mobile.
- **6-Tier Cultivation Ladder:** Mark cards completed and level up each subject across **Spark (`1d`) → Spirit (`3d`) → Huang (`7d`) → Ancestor (`15d`) → Venerate (`30d`) → Saint (`90d`)**. A subject holds a rank when `≥ 90%` of its cards are active and free of backlog.
- **Smart Time-to-Finish Estimate:** Tracks your real reading pace (`lines/min`, ignoring quick `< 3m` skims) and estimates how much time is left to finish your cards.
- **Voice Notes & Built-in Editor:** Record audio notes per card, edit markdown with a live preview toggle, and swipe smoothly between cards.

---

## Quick Start

### 1. Local Web UI
```bash
python3 scripts/serve_ui.py
```
Then open `http://127.0.0.1:8765` in your browser.

### 2. Android Companion App (`app/`)
Open `app/` in **Android Studio**, or build & install from the terminal:
```bash
cd app
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

---

## How to Use (Generate, Write, Import & Export)

### 1. Generate Notes with Any AI
- **In the Android App:** Open **Settings → AI Notes Prompt Generator** (or **Menu → AI Notes Generation**) to download the **Notes Kit (`.zip`)** and copy the ready-made prompt.
- **With Your AI Assistant:** Give the AI your PDFs, lecture notes, or YouTube links along with `AGENTS.md` and `schema/cards-db.schema.json` (or tell it to run `python3 scripts/db_tool.py describe` and `merge`).
- **Result:** The AI creates a visual `study_note` card (diagrams, callouts, tables) plus a `conceptual` Q&A bank card for each topic.

### 2. Write or Edit Notes Yourself
- **Android App:** Go to the **Cards** tab → tap **`+`** in the top bar to create a new card, or tap the pencil icon on any card to edit it. Use the **Preview / Raw Markdown** toggle at the top of the editor to see how your card looks while writing.
- **Web UI (`http://127.0.0.1:8765`):** Click **`+ New Card`** or **`Edit`** on any card. You can write Markdown, LaTeX math (`$...$`), Obsidian callouts (`> [!TIP]`), Mermaid diagrams, and record **Voice Notes**.

### 3. Import & Export (Sync Between PC & Phone)
- **Export from PC / Web UI:** Click **Export** (`JSON only`, `Audio only`, or `Full Backup .zip`) — or use `python3 scripts/db_tool.py export data/revision-db.json --mode zip --out backup.zip`.
- **Import into Android App:** Go to **Settings** (or **Menu**) → **Import (.json / .zip) — Merge** to add new notes without losing your existing progress, or **Replace** to load a fresh backup.
- **Export from Android App:** Go to **Settings → Export Full Backup (.zip)** to back up all your cards, study progress, and voice recordings in one file.

---

## Project Layout

- `data/revision-db.json` — Your portable flashcard & notes database
- `app/` — Jetpack Compose Android companion app
- `ui/index.html` & `scripts/serve_ui.py` — Local browser viewer & editor
- `assets/diagrams/` & `assets/audio/` — Saved diagrams and `.wav` voice notes
- `scripts/db_tool.py` — CLI for querying, merging, validating, and exporting

---

## For AI Agents & Developers

All schema contracts, JSON examples, CLI commands, and note-generation rules live in **[AGENTS.md](AGENTS.md)** (or run `python3 scripts/db_tool.py describe`).
