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

## Project Layout

- `data/revision-db.json` — Your portable flashcard & notes database
- `app/` — Jetpack Compose Android companion app
- `ui/index.html` & `scripts/serve_ui.py` — Local browser viewer & editor
- `assets/diagrams/` & `assets/audio/` — Saved diagrams and `.wav` voice notes
- `scripts/db_tool.py` — CLI for querying, merging, validating, and exporting

---

## For AI Agents & Developers

All schema contracts, JSON examples, CLI commands, and note-generation rules live in **[AGENTS.md](AGENTS.md)** (or run `python3 scripts/db_tool.py describe`).
