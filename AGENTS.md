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
   - Pick the right `type`: **`conceptual`**, **`code_analysis`**, **`coding`**, **`nat`**, **`cloze`**, or **`study_note`** (or combine via `types: [...]`). **NEVER generate `mcq` or `msq` cards** — the user strictly prefers deep, open-ended conceptual, theoretical, exam, technical-interview, and system-design Q&A over multiple-choice questions.
   - **Bundled Card Structure (Do NOT split 1 question per card):** Organize each topic into **consolidated, high-density cards** rather than many tiny cards:
     1. **Concepts & Visuals Card (`study_note`):** All core concepts, theories, visual diagrams (Mermaid/Excalidraw), comparison tables, code walkthroughs, and glossary.
     2. **Comprehensive Q&A Bank Card (`conceptual`):** **All** exam, technical-interview, and system-design questions and detailed answers for that topic bundled together in one card (10–15+ deep questions per topic—more questions = deeper expertise).
   - **Depth & Term Explanations:** Every question should target **exam, technical-round, or system-design depth** (why it works, trade-offs, failure modes, scaling). Whenever you introduce a **new technical term** in an explanation (e.g., *backpressure*, *ephemeral*, *fan-out*, *consumer group*), briefly explain what that term means inline so there are zero assumed gaps.
   - For **long, rich study notes**, populate `study_notes` (Markdown, LaTeX, Obsidian callouts `> [!NOTE]`/`[!TIP]`/`[!IMPORTANT]`/`[!WARNING]`, inline ```` ```mermaid ```` / ```` ```excalidraw ```` blocks), `obsidian_ref` (relative path in `/home/no/Notes`), and `diagrams` (`[{ id, kind: "mermaid|excalidraw|cnvs|svg|image", title, source?, file?, caption? }]` with files under `assets/diagrams/`).
   - **MCP Usage Guidelines for Visuals & Notes:**
     - **YouTube Videos (`yt-video`):** When generating notes from a YouTube video, **extract the exact 1080p frame** of any diagram, architecture sketch, or important visual shown in the video using `get_frames_around_timestamp`, save it under `assets/diagrams/<slug>.jpg`, and attach it directly to the card's `diagrams` (`kind: "image"`, `file: "assets/diagrams/<slug>.jpg"`) **instead of regenerating/redrawing the same diagram locally**. Only use local drawing MCPs (`mermaid`, `excalidraw`, `cnvs`) when explaining *new or related* concepts that are not already drawn in the video.
     - **Obsidian MCP (`/home/no/Notes`):** Write the full chapter/topic study guide in Obsidian Markdown using `> [!NOTE]`/`[!TIP]`/`[!IMPORTANT]`/`[!WARNING]` callouts, Markdown tables, LaTeX `$...$`, and ```mermaid``` diagrams. Link it via `card.obsidian_ref`.
     - **Mermaid (`mermaid`):** Use **vertical** orientation (`flowchart TD` / `graph TD`, `stateDiagram-v2`, `sequenceDiagram`) for flowcharts and trees — **never** horizontal (`flowchart LR`) — so diagrams stay readable on mobile screens without tiny text. Both Web UI and Android render Mermaid with a colorful theme automatically.
     - **Excalidraw (`excalidraw`):** When creating shapes (`rectangle`, `ellipse`, `diamond`, `arrow`), include descriptive `text` labels and distinct pastel `backgroundColor` + `strokeColor` values, then save the JSON scene under `assets/diagrams/<slug>.excalidraw` (`kind: "excalidraw"`).
     - **cnvs (`cnvs`):** Export SVG/PNG visuals into `assets/diagrams/<slug>.svg` (or `.png`) and attach via `diagrams` (`kind: "svg"` or `"image"`).
   - New cards default to `retention.interval_days = 1` and `review_status = "draft"` (unless explicitly verified).
   - Merge via `python3 scripts/db_tool.py merge data/revision-db.json <incoming.json> --out data/revision-db.json` so existing `retention`, `notes`, `study_notes`, `obsidian_ref`, `diagrams`, `audio_notes`, and `edited_by_user` cards are never overwritten.
4. **Audio cleanup:** `delete-card`, `delete-deck`, `delete-subject`, and `delete-topic` automatically clean up unreferenced `.wav` files in `assets/audio/` (or run `python3 scripts/db_tool.py gc-audio data/revision-db.json`).
5. **Cultivation & Progress Model (`research.md`):**
   - Completion ladder: **`1, 3, 7, 15, 30, 90` days** → **Spark (`1d`)**, **Spirit (`3d`)**, **Huang (`7d`)**, **Ancestor (`15d`)**, **Venerate (`30d`)**, **Saint (`90d`)** (`180d` is not used in the ladder).
   - **Subject Rank (`≥ 90%` coverage):** A subject holds tier `L` when `≥ 90%` of its cards completed `L` and are not frozen in backlog (`completed_until > now`).
   - **Overall Rank (`×K` subjects):** Highest tier `L` where `≥ 90%` of active subjects hold `L`; `×K` is the **number of subjects** held at that rank (not cards).
   - **Backlog Freeze:** Expired/due completion cards (`completed_until <= now`) do not count toward `C(L)` and must clear their backlog review at their current tier before promoting.
   - **Reading Pace:** Default `2.0 lines/min`, refined from `card.study_sessions` with `duration_ms > 180_000` (`> 3 min`).
6. **Always validate after changes:**
   ```bash
   python3 scripts/db_tool.py validate data/revision-db.json
   ```

## CLI Reference (`scripts/db_tool.py`)

```bash
# Initialize / validate
python3 scripts/db_tool.py init data/revision-db.json
python3 scripts/db_tool.py validate data/revision-db.json

# Non-destructive merge (preserves retention, notes, study_notes, diagrams, audio_notes, edited_by_user)
python3 scripts/db_tool.py merge data/revision-db.json incoming-cards.json --out data/revision-db.json

# Review status & tags
python3 scripts/db_tool.py review-status data/revision-db.json verified --all-drafts
python3 scripts/db_tool.py review-status data/revision-db.json flagged --card-id <card_id>
python3 scripts/db_tool.py tag data/revision-db.json <card_id> --add "#must-know" --remove "#old"

# Record review & query
python3 scripts/db_tool.py record-review data/revision-db.json <card_id> 30 --rating 4 --response-time-ms 4200
python3 scripts/db_tool.py query data/revision-db.json --profile mohit --subject "Operating Systems" --topic "Memory/Paging" --due
python3 scripts/db_tool.py stats data/revision-db.json

# Bulk rename & edit/delete
python3 scripts/db_tool.py rename-subject data/revision-db.json "Old" "New"
python3 scripts/db_tool.py rename-topic data/revision-db.json "Subject" "Old/Path" "New/Path"
python3 scripts/db_tool.py rename-exam data/revision-db.json "OLD-EXAM" "NEW-EXAM"
python3 scripts/db_tool.py rename-tag data/revision-db.json "#old" "#new"
python3 scripts/db_tool.py edit-card data/revision-db.json <card_id> --topic "A/B/C" --notes "Tip" --answer "Updated"
python3 scripts/db_tool.py delete-card data/revision-db.json <card_id>
python3 scripts/db_tool.py delete-deck data/revision-db.json <deck_id>
python3 scripts/db_tool.py delete-topic data/revision-db.json "Subject" "A/B"
python3 scripts/db_tool.py delete-subject data/revision-db.json "Subject"

# Export / import & audio cleanup
python3 scripts/db_tool.py export data/revision-db.json --mode zip --out backup-full.zip
python3 scripts/db_tool.py import backup-cards.json --into data/revision-db.json --mode preserve-base
python3 scripts/db_tool.py list-recordings data/revision-db.json
python3 scripts/db_tool.py gc-audio data/revision-db.json
```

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
      "created_at": "2026-11-27T11:30:00Z"
    }
  ],
  "cards": [
    {
      "id": "mohit-gate-os-0001",
      "deck_id": "mohit-gate-os",
      "profile_id": "mohit",
      "subject": "Operating Systems",
      "category": "Deadlocks",
      "topic_path": ["Processes & Sync", "Deadlocks"],
      "type": "conceptual",
      "review_status": "verified",
      "title": "Necessary Conditions for Deadlock",
      "prompt": "What are the 4 Coffman conditions for deadlock?",
      "answer": "Mutual Exclusion, Hold & Wait, No Preemption, Circular Wait.",
      "tags": ["#deadlock", "#pyq"],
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

## Running Tests

```bash
python3 -m unittest discover -s tests -v
```


User : { ---
name: study-notes
description: Generates visually structured, high-retention study notes with vertical diagrams, comparison tables, callouts, and active recall questions.
---

# Visual Study Notes & Diagram Standards

When generating or formatting study notes, strictly follow these layout and visual rules:

## 1. Document Architecture
1. **TL;DR Core Concept Box:** Start every note with a `> [!ABSTRACT] Core Idea` callout summarizing the topic in 2–3 plain sentences.
2. **Big-Picture Visual Map:** Place a vertical concept map immediately after the TL;DR.
3. **Deep-Dive Sections:** Break concepts into scannable `##` and `###` sections. Keep paragraphs under 3 sentences; use bold lead-ins for bullet points.
4. **Comparison & Formula Tables:** Use Markdown tables whenever contrasting 2+ mechanisms, components, or formulas. Format all math cleanly in LaTeX (`$...$` inline, `$$...$$` block).
5. **Exam Traps & Misconceptions:** Include a `> [!WARNING] Common Mistakes` callout highlighting frequent errors.
6. **Active Recall Check:** End with 3–5 self-test questions with answers hidden inside `<details><summary>Show Answer</summary>...</details>` blocks.

## 2. Diagram Rules (Strict Visual Constraints)
- **NEVER use Mermaid `mindmap` syntax** (it renders cramped horizontal blobs).
- **Use `flowchart TD` (Top-Down) for Concept Maps & Hierarchies:** Always orient hierarchies vertically (`TD`) so they fit cleanly on a page without horizontal scrolling.
- **Group with Subgraphs:** Use `subgraph` blocks to separate phases, layers, or categories visually.
- **Apply Clean Color Styling:** Style root/key nodes with high-contrast pastel fills and dark borders using `style` or `classDef` (e.g., `fill:#e0f2fe,stroke:#0284c7,stroke-width:2px,color:#0f172a`).
- **Diagram Selection by Type:**
  - *Process / Mechanism / Signal Flow* → `flowchart TD`
  - *Step-by-step Interaction / Protocols* → `sequenceDiagram`
  - *State Transitions / Lifecycles* → `stateDiagram-v2`
  - *Custom Spatial / Circuit / Architecture Sketches* → Use the Excalidraw MCP tool with aligned vertical columns, generous spacing (60px+ gaps), and a limited 3-color palette.
}

i dont know how u r gonna make, but just do something so i could grasp things visually better