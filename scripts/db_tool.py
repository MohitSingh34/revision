#!/usr/bin/env python3
"""CLI and library utilities for the portable Revision Cards JSON database (v1.2.0)."""

from __future__ import annotations

import argparse
import copy
import hashlib
import json
import os
import re
import sys
import tempfile
import zipfile
from datetime import datetime, timedelta, timezone
from pathlib import Path
from typing import Any

SCHEMA_VERSION = "1.2.0"
ALLOWED_INTERVALS = [1, 2, 3, 4, 5, 7, 15, 30, 90, 180, 360]
ALLOWED_INTERVALS_SET = set(ALLOWED_INTERVALS)
COMPLETION_LADDER = [1, 3, 7, 15, 30, 90]
CULTIVATION_REALMS = {
    0: "Mortal",
    1: "Spark",
    3: "Spirit",
    7: "Huang",
    15: "Ancestor",
    30: "Venerate",
    90: "Saint",
}
CARD_TYPES = {
    "conceptual",
    "code_analysis",
    "coding",
    "mcq",
    "msq",
    "nat",
    "cloze",
    "study_note",
}
REVIEW_STATUSES = {"draft", "verified", "flagged"}
STATUS_VALUES = {"new", "learning", "familiar", "mastered"}
ALLOWED_RATINGS = {1, 2, 3, 4}
AUDIO_MIME_TYPES = {"audio/wav", "audio/wave", "audio/x-wav"}
AUDIO_SAMPLE_RATES = {16000, 24000, 44100}
DIAGRAM_KINDS = {"mermaid", "excalidraw", "cnvs", "svg", "image"}
ID_PATTERN = re.compile(r"^[a-z0-9][a-z0-9-_]*$")
TAG_PATTERN = re.compile(r"^#[a-z0-9][a-z0-9-_]*$")
HASH_PATTERN = re.compile(r"^[a-z0-9]+:[a-f0-9]+$")
AUDIO_FILE_PATTERN = re.compile(r"^assets/audio/[a-z0-9][a-z0-9-_]*\.wav$")
DIAGRAM_FILE_PATTERN = re.compile(r"^assets/diagrams/[a-zA-Z0-9][a-zA-Z0-9._-]*$")
CLOZE_PATTERN = re.compile(r"\{\{c\d+::.+?\}\}", re.DOTALL)
SEMVER_PATTERN = re.compile(r"^[0-9]+\.[0-9]+\.[0-9]+$")


def utc_now_iso() -> str:
    """Return the current UTC timestamp formatted as ISO-8601 with Z suffix."""
    return datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")


def parse_iso(ts: str) -> datetime:
    """Parse an ISO-8601 timestamp into a timezone-aware UTC datetime."""
    if not isinstance(ts, str) or not ts:
        raise ValueError("Timestamp must be a non-empty string")
    normalized = ts[:-1] + "+00:00" if ts.endswith("Z") else ts
    dt = datetime.fromisoformat(normalized)
    if dt.tzinfo is None:
        raise ValueError(f"Timestamp must include timezone info: {ts!r}")
    return dt.astimezone(timezone.utc)


def format_iso(dt: datetime) -> str:
    """Format a timezone-aware datetime as UTC ISO-8601 with Z suffix."""
    return dt.astimezone(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")


def is_strict_int(value: Any) -> bool:
    """Return True if value is an int and not a bool."""
    return isinstance(value, int) and not isinstance(value, bool)


def is_strict_number(value: Any) -> bool:
    """Return True if value is an int or float and not a bool."""
    return isinstance(value, (int, float)) and not isinstance(value, bool)


def compute_content_hash(
    card_type: str, prompt: str, options: list[str] | None = None
) -> str:
    """Compute a deterministic SHA-256 fingerprint from card type, prompt, and options."""
    normalized_options = [opt.strip() for opt in (options or [])]
    payload = json.dumps(
        {
            "type": card_type.strip().lower(),
            "prompt": prompt.strip(),
            "options": normalized_options,
        },
        sort_keys=True,
        ensure_ascii=False,
    )
    return "sha256:" + hashlib.sha256(payload.encode("utf-8")).hexdigest()


def card_fingerprint(card: dict[str, Any]) -> str:
    """Return a card's content fingerprint regardless of whether source_ref is present."""
    return compute_content_hash(
        card.get("type", ""),
        card.get("prompt", ""),
        card.get("options"),
    )


def normalize_tag(raw: str) -> str:
    """Normalize a tag string to lowercase '#tag' format and validate it."""
    if not isinstance(raw, str):
        raise ValueError(f"Tag must be a string, got {type(raw).__name__}")
    cleaned = raw.strip().lower()
    if not cleaned.startswith("#"):
        cleaned = f"#{cleaned}"
    if not TAG_PATTERN.match(cleaned):
        raise ValueError(
            f"Invalid tag {raw!r}: normalized form {cleaned!r} must match ^#[a-z0-9][a-z0-9-_]*$"
        )
    return cleaned


def normalize_tags(raw_tags: list[str] | None) -> list[str]:
    """Normalize and deduplicate a list of tags while preserving order."""
    if not raw_tags:
        return []
    seen: set[str] = set()
    result: list[str] = []
    for tag in raw_tags:
        norm = normalize_tag(tag)
        if norm not in seen:
            seen.add(norm)
            result.append(norm)
    return result


def normalize_string_list(values: list[str] | None) -> list[str]:
    """Strip and deduplicate non-empty string lists while preserving order."""
    if not values:
        return []
    seen: set[str] = set()
    result: list[str] = []
    for item in values:
        cleaned = item.strip()
        if cleaned and cleaned not in seen:
            seen.add(cleaned)
            result.append(cleaned)
    return result


def normalize_topic_path(
    raw_path: list[str] | str | None, fallback_category: str | None = None
) -> list[str]:
    """Normalize a topic path (list or 'A / B > C' string) into clean hierarchy segments."""
    segments: list[str] = []
    if isinstance(raw_path, str):
        segments = [part.strip() for part in re.split(r"[/>]", raw_path) if part.strip()]
    elif isinstance(raw_path, list):
        for item in raw_path:
            if not isinstance(item, str) or not item.strip():
                raise ValueError("topic_path segments must be non-empty strings")
            segments.append(item.strip())
    elif raw_path is not None:
        raise ValueError("topic_path must be a list of strings or '/' separated string")

    if not segments and fallback_category and fallback_category.strip():
        segments = [fallback_category.strip()]
    return segments


def card_topic_path(card: dict[str, Any]) -> list[str]:
    """Return a card's normalized topic hierarchy path (falling back to [category])."""
    tpath = card.get("topic_path")
    if isinstance(tpath, list) and tpath:
        return [str(seg).strip() for seg in tpath if str(seg).strip()]
    cat = card.get("category")
    if isinstance(cat, str) and cat.strip():
        return [cat.strip()]
    return []


def status_for_interval(interval_days: int, review_count: int) -> str:
    """Derive card mastery status from selected interval and review count."""
    if review_count <= 0:
        return "new"
    if interval_days <= 5:
        return "learning"
    if interval_days <= 30:
        return "familiar"
    return "mastered"


def default_retention(
    created_at: str, initial_due_immediately: bool = True
) -> dict[str, Any]:
    """Create default retention state for a newly generated card (interval_days=1)."""
    base_dt = parse_iso(created_at)
    due_dt = base_dt if initial_due_immediately else base_dt + timedelta(days=1)
    return {
        "interval_days": 1,
        "status": "new",
        "last_reviewed_at": None,
        "next_review_at": format_iso(due_dt),
        "review_count": 0,
        "history": [],
    }


def create_empty_db(now: str | None = None) -> dict[str, Any]:
    """Create an empty, schema-valid database payload."""
    timestamp = now or utc_now_iso()
    parse_iso(timestamp)
    return {
        "schema_version": SCHEMA_VERSION,
        "exported_at": timestamp,
        "allowed_intervals_days": list(ALLOWED_INTERVALS),
        "profiles": [],
        "decks": [],
        "cards": [],
    }


def _validate_iso_field(value: Any, path: str, errors: list[str]) -> None:
    if not isinstance(value, str):
        errors.append(f"{path}: expected ISO-8601 string, got {type(value).__name__}")
        return
    try:
        parse_iso(value)
    except ValueError as exc:
        errors.append(f"{path}: {exc}")


def _validate_tags_list(tags: Any, path: str, errors: list[str]) -> None:
    if not isinstance(tags, list):
        errors.append(f"{path}: expected list")
        return
    seen: set[str] = set()
    for t_idx, tag in enumerate(tags):
        if not isinstance(tag, str) or not TAG_PATTERN.match(tag):
            errors.append(f"{path}[{t_idx}]: must match ^#[a-z0-9][a-z0-9-_]*$, got {tag!r}")
        elif tag in seen:
            errors.append(f"{path}[{t_idx}]: duplicate tag '{tag}'")
        else:
            seen.add(tag)


def _validate_unique_string_list(values: Any, path: str, errors: list[str]) -> None:
    if not isinstance(values, list):
        errors.append(f"{path}: expected list")
        return
    seen: set[str] = set()
    for idx, val in enumerate(values):
        if not isinstance(val, str) or not val.strip():
            errors.append(f"{path}[{idx}]: must be a non-empty string")
        elif val in seen:
            errors.append(f"{path}[{idx}]: duplicate value '{val}'")
        else:
            seen.add(val)


def _validate_profile(profile: Any, index: int, seen_ids: set[str], errors: list[str]) -> None:
    prefix = f"profiles[{index}]"
    if not isinstance(profile, dict):
        errors.append(f"{prefix}: expected object")
        return

    allowed_keys = {"id", "name", "created_at"}
    extra = set(profile.keys()) - allowed_keys
    if extra:
        errors.append(f"{prefix}: unexpected keys {sorted(extra)}")
    for req in ("id", "name", "created_at"):
        if req not in profile:
            errors.append(f"{prefix}: missing required key '{req}'")

    pid = profile.get("id")
    if isinstance(pid, str) and ID_PATTERN.match(pid):
        if pid in seen_ids:
            errors.append(f"{prefix}.id: duplicate profile id '{pid}'")
        seen_ids.add(pid)
    elif "id" in profile:
        errors.append(f"{prefix}.id: must match ^[a-z0-9][a-z0-9-_]*$")

    if "name" in profile and (not isinstance(profile["name"], str) or not profile["name"].strip()):
        errors.append(f"{prefix}.name: must be a non-empty string")

    if "created_at" in profile:
        _validate_iso_field(profile["created_at"], f"{prefix}.created_at", errors)


def _validate_deck(
    deck: Any,
    index: int,
    profile_ids: set[str],
    seen_ids: set[str],
    errors: list[str],
) -> None:
    prefix = f"decks[{index}]"
    if not isinstance(deck, dict):
        errors.append(f"{prefix}: expected object")
        return

    allowed_keys = {
        "id",
        "title",
        "profile_id",
        "subject",
        "description",
        "tags",
        "created_at",
        "topics",
    }
    extra = set(deck.keys()) - allowed_keys
    if extra:
        errors.append(f"{prefix}: unexpected keys {sorted(extra)}")

    for req in ("id", "title", "profile_id", "subject", "created_at"):
        if req not in deck:
            errors.append(f"{prefix}: missing required key '{req}'")

    deck_id = deck.get("id")
    if isinstance(deck_id, str) and ID_PATTERN.match(deck_id):
        if deck_id in seen_ids:
            errors.append(f"{prefix}.id: duplicate deck id '{deck_id}'")
        seen_ids.add(deck_id)
    elif "id" in deck:
        errors.append(f"{prefix}.id: must match ^[a-z0-9][a-z0-9-_]*$")

    pid = deck.get("profile_id")
    if not isinstance(pid, str) or not ID_PATTERN.match(pid):
        errors.append(f"{prefix}.profile_id: must match ^[a-z0-9][a-z0-9-_]*$")
    elif pid not in profile_ids:
        errors.append(f"{prefix}.profile_id: references unknown profile '{pid}'")

    for text_field in ("title", "subject"):
        if text_field in deck and (
            not isinstance(deck[text_field], str) or not deck[text_field].strip()
        ):
            errors.append(f"{prefix}.{text_field}: must be a non-empty string")

    if "description" in deck and not isinstance(deck["description"], str):
        errors.append(f"{prefix}.description: must be a string")

    if "tags" in deck:
        _validate_tags_list(deck["tags"], f"{prefix}.tags", errors)

    if "created_at" in deck:
        _validate_iso_field(deck["created_at"], f"{prefix}.created_at", errors)

    if "topics" in deck:
        topics = deck["topics"]
        if not isinstance(topics, list):
            errors.append(f"{prefix}.topics: expected list")
        else:
            for t_idx, topic in enumerate(topics):
                t_prefix = f"{prefix}.topics[{t_idx}]"
                if not isinstance(topic, dict):
                    errors.append(f"{t_prefix}: expected object")
                    continue
                t_extra = set(topic.keys()) - {"name", "hue"}
                if t_extra:
                    errors.append(f"{t_prefix}: unexpected keys {sorted(t_extra)}")
                if not isinstance(topic.get("name"), str) or not topic["name"].strip():
                    errors.append(f"{t_prefix}.name: must be a non-empty string")
                if "hue" in topic:
                    hue = topic["hue"]
                    if not is_strict_int(hue) or not (0 <= hue <= 360):
                        errors.append(f"{t_prefix}.hue: must be integer in 0..360")


def _validate_retention(ret: Any, prefix: str, errors: list[str]) -> None:
    if not isinstance(ret, dict):
        errors.append(f"{prefix}: expected object")
        return

    req_keys = {
        "interval_days",
        "status",
        "last_reviewed_at",
        "next_review_at",
        "review_count",
        "history",
    }
    extra = set(ret.keys()) - req_keys
    if extra:
        errors.append(f"{prefix}: unexpected keys {sorted(extra)}")
    for req in sorted(req_keys):
        if req not in ret:
            errors.append(f"{prefix}: missing required key '{req}'")

    interval = ret.get("interval_days")
    if not is_strict_int(interval) or interval not in ALLOWED_INTERVALS_SET:
        errors.append(
            f"{prefix}.interval_days: must be one of {ALLOWED_INTERVALS}, got {interval!r}"
        )

    status = ret.get("status")
    if status not in STATUS_VALUES:
        errors.append(f"{prefix}.status: must be one of {sorted(STATUS_VALUES)}")

    if "last_reviewed_at" in ret and ret["last_reviewed_at"] is not None:
        _validate_iso_field(ret["last_reviewed_at"], f"{prefix}.last_reviewed_at", errors)

    if "next_review_at" in ret:
        _validate_iso_field(ret["next_review_at"], f"{prefix}.next_review_at", errors)

    review_count = ret.get("review_count")
    if not is_strict_int(review_count) or review_count < 0:
        errors.append(f"{prefix}.review_count: must be non-negative integer")

    history = ret.get("history")
    if not isinstance(history, list):
        errors.append(f"{prefix}.history: expected list")
    else:
        for h_idx, event in enumerate(history):
            h_prefix = f"{prefix}.history[{h_idx}]"
            if not isinstance(event, dict):
                errors.append(f"{h_prefix}: expected object")
                continue
            h_req = {"reviewed_at", "selected_interval_days", "previous_interval_days"}
            h_opt = {"rating", "response_time_ms"}
            h_extra = set(event.keys()) - (h_req | h_opt)
            if h_extra:
                errors.append(f"{h_prefix}: unexpected keys {sorted(h_extra)}")
            for req in sorted(h_req):
                if req not in event:
                    errors.append(f"{h_prefix}: missing required key '{req}'")
            if "reviewed_at" in event:
                _validate_iso_field(event["reviewed_at"], f"{h_prefix}.reviewed_at", errors)
            for field in ("selected_interval_days", "previous_interval_days"):
                val = event.get(field)
                if not is_strict_int(val) or val not in ALLOWED_INTERVALS_SET:
                    errors.append(
                        f"{h_prefix}.{field}: must be one of {ALLOWED_INTERVALS}, got {val!r}"
                    )
            if "rating" in event and event["rating"] is not None:
                if not is_strict_int(event["rating"]) or event["rating"] not in ALLOWED_RATINGS:
                    errors.append(f"{h_prefix}.rating: must be 1, 2, 3, 4, or null")
            if "response_time_ms" in event and event["response_time_ms"] is not None:
                rt = event["response_time_ms"]
                if not is_strict_int(rt) or rt < 0:
                    errors.append(f"{h_prefix}.response_time_ms: must be integer >= 0 or null")


def card_types_list(card: dict[str, Any]) -> list[str]:
    """Return a card's active types list (supporting both single 'type' and combined 'types')."""
    raw_types = card.get("types")
    if isinstance(raw_types, list) and raw_types:
        seen: set[str] = set()
        result: list[str] = []
        for t in raw_types:
            if isinstance(t, str) and t not in seen:
                seen.add(t)
                result.append(t)
        if result:
            return result
    ctype = card.get("type")
    return [ctype] if isinstance(ctype, str) and ctype else []


def _validate_card_type_specifics(card: dict[str, Any], prefix: str, errors: list[str]) -> None:
    active_types = set(card_types_list(card))

    if "mcq" in active_types or "msq" in active_types:
        ctype_label = "msq" if "msq" in active_types else "mcq"
        options = card.get("options")
        correct = card.get("correct_options")
        if not isinstance(options, list) or len(options) < 2 or any(
            not isinstance(opt, str) or not opt.strip() for opt in options
        ):
            errors.append(f"{prefix}.options: {ctype_label} requires a list of at least 2 non-empty strings")
            options = None
        if not isinstance(correct, list) or len(correct) < 1:
            errors.append(f"{prefix}.correct_options: {ctype_label} requires at least 1 option index")
        else:
            if "mcq" in active_types and "msq" not in active_types and len(correct) != 1:
                errors.append(f"{prefix}.correct_options: mcq must have exactly 1 correct option")
            if any(not is_strict_int(idx) for idx in correct):
                errors.append(f"{prefix}.correct_options: indices must be integers")
            else:
                if len(set(correct)) != len(correct):
                    errors.append(f"{prefix}.correct_options: indices must be unique")
                if options is not None:
                    for idx in correct:
                        if idx < 0 or idx >= len(options):
                            errors.append(
                                f"{prefix}.correct_options: index {idx} out of range 0..{len(options) - 1}"
                            )

    if "nat" in active_types:
        nat = card.get("numerical_answer")
        if not isinstance(nat, dict):
            errors.append(f"{prefix}.numerical_answer: nat card requires numerical_answer object")
        else:
            nat_extra = set(nat.keys()) - {"value", "min", "max", "unit"}
            if nat_extra:
                errors.append(f"{prefix}.numerical_answer: unexpected keys {sorted(nat_extra)}")
            has_val = "value" in nat and nat["value"] is not None
            has_min = "min" in nat and nat["min"] is not None
            has_max = "max" in nat and nat["max"] is not None
            if not has_val and not (has_min and has_max):
                errors.append(
                    f"{prefix}.numerical_answer: must provide 'value' or both 'min' and 'max'"
                )
            for num_field in ("value", "min", "max"):
                if num_field in nat and nat[num_field] is not None and not is_strict_number(
                    nat[num_field]
                ):
                    errors.append(f"{prefix}.numerical_answer.{num_field}: must be a number")
            if has_min and has_max and is_strict_number(nat["min"]) and is_strict_number(nat["max"]):
                if nat["min"] > nat["max"]:
                    errors.append(f"{prefix}.numerical_answer: min ({nat['min']}) > max ({nat['max']})")
                if has_val and is_strict_number(nat["value"]):
                    if not (nat["min"] <= nat["value"] <= nat["max"]):
                        errors.append(
                            f"{prefix}.numerical_answer: value ({nat['value']}) outside [min, max]"
                        )
            if "unit" in nat and nat["unit"] is not None and not isinstance(nat["unit"], str):
                errors.append(f"{prefix}.numerical_answer.unit: must be string or null")

    if "cloze" in active_types:
        prompt = card.get("prompt", "")
        if isinstance(prompt, str) and not CLOZE_PATTERN.search(prompt):
            errors.append(
                f"{prefix}.prompt: cloze card must include at least one '{{{{c1::...}}}}' deletion"
            )


def _validate_audio_notes(
    audio_notes: Any,
    prefix: str,
    seen_audio_ids: set[str],
    errors: list[str],
) -> None:
    if not isinstance(audio_notes, list):
        errors.append(f"{prefix}.audio_notes: expected list")
        return
    allowed_keys = {
        "id",
        "label",
        "file",
        "mime_type",
        "duration_ms",
        "sample_rate",
        "created_at",
        "updated_at",
    }
    required_keys = (
        "id",
        "label",
        "file",
        "mime_type",
        "duration_ms",
        "created_at",
        "updated_at",
    )
    for idx, note in enumerate(audio_notes):
        n_prefix = f"{prefix}.audio_notes[{idx}]"
        if not isinstance(note, dict):
            errors.append(f"{n_prefix}: expected object")
            continue
        extra = set(note.keys()) - allowed_keys
        if extra:
            errors.append(f"{n_prefix}: unexpected keys {sorted(extra)}")
        for req in required_keys:
            if req not in note:
                errors.append(f"{n_prefix}: missing required key '{req}'")
        nid = note.get("id")
        if isinstance(nid, str) and ID_PATTERN.match(nid):
            if nid in seen_audio_ids:
                errors.append(f"{n_prefix}.id: duplicate audio id '{nid}'")
            seen_audio_ids.add(nid)
        elif "id" in note:
            errors.append(f"{n_prefix}.id: must match ^[a-z0-9][a-z0-9-_]*$")
        if "label" in note and (not isinstance(note["label"], str) or not note["label"].strip()):
            errors.append(f"{n_prefix}.label: must be a non-empty string")
        f_path = note.get("file")
        if "file" in note and (not isinstance(f_path, str) or not AUDIO_FILE_PATTERN.match(f_path)):
            errors.append(f"{n_prefix}.file: must match ^assets/audio/[a-z0-9][a-z0-9-_]*\\.wav$")
        if "mime_type" in note and note["mime_type"] not in AUDIO_MIME_TYPES:
            errors.append(f"{n_prefix}.mime_type: must be one of {sorted(AUDIO_MIME_TYPES)}")
        if "duration_ms" in note and (not is_strict_int(note["duration_ms"]) or note["duration_ms"] < 0):
            errors.append(f"{n_prefix}.duration_ms: must be integer >= 0")
        if "sample_rate" in note and (
            not is_strict_int(note["sample_rate"]) or note["sample_rate"] not in AUDIO_SAMPLE_RATES
        ):
            errors.append(f"{n_prefix}.sample_rate: must be one of {sorted(AUDIO_SAMPLE_RATES)}")
        if "created_at" in note:
            _validate_iso_field(note["created_at"], f"{n_prefix}.created_at", errors)
        if "updated_at" in note:
            _validate_iso_field(note["updated_at"], f"{n_prefix}.updated_at", errors)


def _validate_diagrams(diagrams: Any, prefix: str, errors: list[str]) -> None:
    if not isinstance(diagrams, list):
        errors.append(f"{prefix}.diagrams: expected list")
        return
    allowed_keys = {"id", "kind", "title", "source", "file", "caption"}
    required_keys = ("id", "kind", "title")
    seen_ids: set[str] = set()
    for idx, diag in enumerate(diagrams):
        d_prefix = f"{prefix}.diagrams[{idx}]"
        if not isinstance(diag, dict):
            errors.append(f"{d_prefix}: expected object")
            continue
        extra = set(diag.keys()) - allowed_keys
        if extra:
            errors.append(f"{d_prefix}: unexpected keys {sorted(extra)}")
        for req in required_keys:
            if req not in diag:
                errors.append(f"{d_prefix}: missing required key '{req}'")
        did = diag.get("id")
        if isinstance(did, str) and ID_PATTERN.match(did):
            if did in seen_ids:
                errors.append(f"{d_prefix}.id: duplicate diagram id '{did}' on card")
            seen_ids.add(did)
        elif "id" in diag:
            errors.append(f"{d_prefix}.id: must match ^[a-z0-9][a-z0-9-_]*$")
        if "kind" in diag and diag["kind"] not in DIAGRAM_KINDS:
            errors.append(f"{d_prefix}.kind: must be one of {sorted(DIAGRAM_KINDS)}")
        if "title" in diag and (not isinstance(diag["title"], str) or not diag["title"].strip()):
            errors.append(f"{d_prefix}.title: must be a non-empty string")
        if "source" in diag and not isinstance(diag["source"], str):
            errors.append(f"{d_prefix}.source: must be a string")
        if "file" in diag and (
            not isinstance(diag["file"], str) or not DIAGRAM_FILE_PATTERN.match(diag["file"])
        ):
            errors.append(f"{d_prefix}.file: must match ^assets/diagrams/[a-zA-Z0-9][a-zA-Z0-9._-]*$")
        if "caption" in diag and not isinstance(diag["caption"], str):
            errors.append(f"{d_prefix}.caption: must be a string")
        if not diag.get("source") and not diag.get("file"):
            errors.append(f"{d_prefix}: must provide at least 'source' or 'file'")


def _validate_card(
    card: Any,
    index: int,
    profile_ids: set[str],
    decks_by_id: dict[str, dict[str, Any]],
    seen_card_ids: set[str],
    errors: list[str],
    seen_audio_ids: set[str] | None = None,
) -> None:
    prefix = f"cards[{index}]"
    if not isinstance(card, dict):
        errors.append(f"{prefix}: expected object")
        return

    allowed_keys = {
        "id",
        "deck_id",
        "profile_id",
        "subject",
        "category",
        "topic_path",
        "type",
        "types",
        "review_status",
        "generated_by",
        "language",
        "title",
        "prompt",
        "options",
        "correct_options",
        "numerical_answer",
        "answer",
        "notes",
        "study_notes",
        "obsidian_ref",
        "diagrams",
        "edited_by_user",
        "assets",
        "exam_refs",
        "tags",
        "source_ref",
        "audio_notes",
        "created_at",
        "updated_at",
        "retention",
    }
    extra = set(card.keys()) - allowed_keys
    if extra:
        errors.append(f"{prefix}: unexpected keys {sorted(extra)}")

    required_keys = (
        "id",
        "deck_id",
        "profile_id",
        "subject",
        "category",
        "type",
        "review_status",
        "title",
        "prompt",
        "answer",
        "tags",
        "created_at",
        "updated_at",
        "retention",
    )
    for req in required_keys:
        if req not in card:
            errors.append(f"{prefix}: missing required key '{req}'")

    card_id = card.get("id")
    if isinstance(card_id, str) and ID_PATTERN.match(card_id):
        if card_id in seen_card_ids:
            errors.append(f"{prefix}.id: duplicate card id '{card_id}'")
        seen_card_ids.add(card_id)
    elif "id" in card:
        errors.append(f"{prefix}.id: must match ^[a-z0-9][a-z0-9-_]*$")

    deck_id = card.get("deck_id")
    parent_deck = decks_by_id.get(deck_id) if isinstance(deck_id, str) else None
    if not isinstance(deck_id, str) or not ID_PATTERN.match(deck_id):
        errors.append(f"{prefix}.deck_id: must match ^[a-z0-9][a-z0-9-_]*$")
    elif parent_deck is None:
        errors.append(f"{prefix}.deck_id: references unknown deck '{deck_id}'")

    pid = card.get("profile_id")
    if not isinstance(pid, str) or not ID_PATTERN.match(pid):
        errors.append(f"{prefix}.profile_id: must match ^[a-z0-9][a-z0-9-_]*$")
    elif pid not in profile_ids:
        errors.append(f"{prefix}.profile_id: references unknown profile '{pid}'")
    elif parent_deck is not None and pid != parent_deck.get("profile_id"):
        errors.append(
            f"{prefix}.profile_id: '{pid}' must match deck '{deck_id}' "
            f"profile_id '{parent_deck.get('profile_id')}'"
        )

    for text_field in ("subject", "category", "title", "prompt", "answer"):
        if text_field in card and (
            not isinstance(card[text_field], str) or not card[text_field].strip()
        ):
            errors.append(f"{prefix}.{text_field}: must be a non-empty string")

    if "topic_path" in card:
        tpath = card["topic_path"]
        if (
            not isinstance(tpath, list)
            or not tpath
            or any(not isinstance(seg, str) or not seg.strip() for seg in tpath)
        ):
            errors.append(f"{prefix}.topic_path: must be a non-empty list of non-empty strings")

    if (
        parent_deck is not None
        and isinstance(card.get("subject"), str)
        and isinstance(parent_deck.get("subject"), str)
        and card["subject"].strip() != parent_deck["subject"].strip()
    ):
        errors.append(
            f"{prefix}.subject: '{card['subject']}' must match deck '{deck_id}' "
            f"subject '{parent_deck['subject']}'"
        )

    if card.get("type") not in CARD_TYPES:
        errors.append(f"{prefix}.type: must be one of {sorted(CARD_TYPES)}")

    if "types" in card:
        ctypes = card["types"]
        if (
            not isinstance(ctypes, list)
            or not ctypes
            or any(not isinstance(t, str) or t not in CARD_TYPES for t in ctypes)
        ):
            errors.append(f"{prefix}.types: must be a non-empty list of valid card types")
        elif len(set(ctypes)) != len(ctypes):
            errors.append(f"{prefix}.types: duplicate card types are not allowed")
        elif card.get("type") in CARD_TYPES and card["type"] not in ctypes:
            errors.append(f"{prefix}.types: must include primary type '{card['type']}'")

    if card.get("review_status") not in REVIEW_STATUSES:
        errors.append(f"{prefix}.review_status: must be one of {sorted(REVIEW_STATUSES)}")

    for opt_str in ("language", "generated_by", "notes", "study_notes", "obsidian_ref"):
        if opt_str in card and card[opt_str] is not None and not isinstance(card[opt_str], str):
            errors.append(f"{prefix}.{opt_str}: must be string or null")

    if "edited_by_user" in card and not isinstance(card["edited_by_user"], bool):
        errors.append(f"{prefix}.edited_by_user: must be boolean")

    if "tags" in card:
        _validate_tags_list(card["tags"], f"{prefix}.tags", errors)
    if "assets" in card:
        _validate_unique_string_list(card["assets"], f"{prefix}.assets", errors)
    if "exam_refs" in card:
        _validate_unique_string_list(card["exam_refs"], f"{prefix}.exam_refs", errors)

    if "source_ref" in card:
        ref = card["source_ref"]
        if not isinstance(ref, dict):
            errors.append(f"{prefix}.source_ref: expected object")
        else:
            ref_extra = set(ref.keys()) - {"file", "line_start", "line_end", "content_hash"}
            if ref_extra:
                errors.append(f"{prefix}.source_ref: unexpected keys {sorted(ref_extra)}")
            if not isinstance(ref.get("file"), str) or not ref["file"].strip():
                errors.append(f"{prefix}.source_ref.file: must be a non-empty string")
            ls = ref.get("line_start")
            le = ref.get("line_end")
            if not is_strict_int(ls) or ls < 1:
                errors.append(f"{prefix}.source_ref.line_start: must be integer >= 1")
            if not is_strict_int(le) or le < 1:
                errors.append(f"{prefix}.source_ref.line_end: must be integer >= 1")
            if is_strict_int(ls) and is_strict_int(le) and le < ls:
                errors.append(f"{prefix}.source_ref: line_end ({le}) < line_start ({ls})")
            if "content_hash" in ref:
                ch = ref["content_hash"]
                if not isinstance(ch, str) or not HASH_PATTERN.match(ch):
                    errors.append(f"{prefix}.source_ref.content_hash: must match ^[a-z0-9]+:[a-f0-9]+$")

    if "audio_notes" in card:
        _validate_audio_notes(
            card["audio_notes"],
            prefix,
            seen_audio_ids if seen_audio_ids is not None else set(),
            errors,
        )
    if "diagrams" in card:
        _validate_diagrams(card["diagrams"], prefix, errors)

    _validate_card_type_specifics(card, prefix, errors)

    if "created_at" in card:
        _validate_iso_field(card["created_at"], f"{prefix}.created_at", errors)
    if "updated_at" in card:
        _validate_iso_field(card["updated_at"], f"{prefix}.updated_at", errors)

    if "retention" in card:
        _validate_retention(card["retention"], f"{prefix}.retention", errors)


def validate_db(db: Any) -> list[str]:
    """Validate database structure and domain invariants, returning error messages."""
    errors: list[str] = []
    if not isinstance(db, dict):
        return ["Root payload must be a JSON object"]

    expected_top = {
        "schema_version",
        "exported_at",
        "allowed_intervals_days",
        "profiles",
        "decks",
        "cards",
    }
    extra = set(db.keys()) - expected_top
    if extra:
        errors.append(f"Root: unexpected keys {sorted(extra)}")
    for req in sorted(expected_top):
        if req not in db:
            errors.append(f"Root: missing required key '{req}'")

    sv = db.get("schema_version")
    if not isinstance(sv, str) or not SEMVER_PATTERN.match(sv):
        errors.append("Root.schema_version: expected semver string like '1.2.0'")

    if "exported_at" in db:
        _validate_iso_field(db["exported_at"], "Root.exported_at", errors)

    intervals = db.get("allowed_intervals_days")
    if intervals != ALLOWED_INTERVALS or any(not is_strict_int(x) for x in (intervals or [])):
        errors.append(f"Root.allowed_intervals_days: must equal {ALLOWED_INTERVALS}")

    profile_ids: set[str] = set()
    profiles = db.get("profiles")
    if not isinstance(profiles, list):
        errors.append("Root.profiles: expected list")
    else:
        for idx, profile in enumerate(profiles):
            _validate_profile(profile, idx, profile_ids, errors)

    deck_ids: set[str] = set()
    decks_by_id: dict[str, dict[str, Any]] = {}
    decks = db.get("decks")
    if not isinstance(decks, list):
        errors.append("Root.decks: expected list")
    else:
        for idx, deck in enumerate(decks):
            _validate_deck(deck, idx, profile_ids, deck_ids, errors)
            if isinstance(deck, dict) and isinstance(deck.get("id"), str):
                decks_by_id[deck["id"]] = deck

    seen_card_ids: set[str] = set()
    seen_audio_ids: set[str] = set()
    cards = db.get("cards")
    if not isinstance(cards, list):
        errors.append("Root.cards: expected list")
    else:
        for idx, card in enumerate(cards):
            _validate_card(
                card,
                idx,
                profile_ids,
                decks_by_id,
                seen_card_ids,
                errors,
                seen_audio_ids=seen_audio_ids,
            )

    return errors


def merge_db(
    base_db: dict[str, Any],
    incoming: dict[str, Any],
    initial_due_immediately: bool = True,
    overwrite_edited: bool = False,
    now: str | None = None,
) -> dict[str, Any]:
    """Merge profiles, decks, and cards while preserving retention, user edits, and hashes."""
    timestamp = now or utc_now_iso()
    result = copy.deepcopy(base_db)
    result["schema_version"] = SCHEMA_VERSION
    result["exported_at"] = timestamp

    profile_index = {p["id"]: i for i, p in enumerate(result["profiles"])}
    for inc_prof in incoming.get("profiles", []):
        prof_copy = copy.deepcopy(inc_prof)
        prof_copy.setdefault("created_at", timestamp)
        if prof_copy["id"] in profile_index:
            idx = profile_index[prof_copy["id"]]
            created_at = result["profiles"][idx]["created_at"]
            result["profiles"][idx].update(prof_copy)
            result["profiles"][idx]["created_at"] = created_at
        else:
            profile_index[prof_copy["id"]] = len(result["profiles"])
            result["profiles"].append(prof_copy)

    deck_index = {d["id"]: i for i, d in enumerate(result["decks"])}
    for inc_deck in incoming.get("decks", []):
        inc_copy = copy.deepcopy(inc_deck)
        inc_copy.setdefault("created_at", timestamp)
        if "tags" in inc_copy:
            inc_copy["tags"] = normalize_tags(inc_copy["tags"])
        if inc_copy["id"] in deck_index:
            idx = deck_index[inc_copy["id"]]
            existing = result["decks"][idx]
            created_at = existing["created_at"]
            existing.update(inc_copy)
            existing["created_at"] = created_at
        else:
            deck_index[inc_copy["id"]] = len(result["decks"])
            result["decks"].append(inc_copy)

    decks_by_id = {d["id"]: d for d in result["decks"]}
    card_index = {c["id"]: i for i, c in enumerate(result["cards"])}
    seen_fingerprints: dict[tuple[str, str], str] = {
        (c.get("deck_id", ""), card_fingerprint(c)): c["id"]
        for c in result["cards"]
    }

    for inc_card in incoming.get("cards", []):
        card_copy = copy.deepcopy(inc_card)
        parent_deck = decks_by_id.get(card_copy.get("deck_id", ""))
        if parent_deck is not None:
            card_copy.setdefault("profile_id", parent_deck.get("profile_id"))
            card_copy.setdefault("subject", parent_deck.get("subject"))
        if "topic_path" in card_copy and card_copy["topic_path"] is not None:
            tpath = normalize_topic_path(card_copy["topic_path"], card_copy.get("category"))
            if tpath:
                card_copy["topic_path"] = tpath
                card_copy.setdefault("category", tpath[-1])
        card_copy["tags"] = normalize_tags(card_copy.get("tags"))
        if isinstance(card_copy.get("types"), list) and card_copy["types"]:
            deduped_types = list(dict.fromkeys(t for t in card_copy["types"] if isinstance(t, str) and t))
            if card_copy.get("type") and card_copy["type"] not in deduped_types:
                deduped_types.insert(0, card_copy["type"])
            card_copy["types"] = deduped_types
            card_copy.setdefault("type", deduped_types[0])
        card_copy.setdefault("review_status", "draft")
        if "exam_refs" in card_copy:
            card_copy["exam_refs"] = normalize_string_list(card_copy["exam_refs"])
        if "assets" in card_copy:
            card_copy["assets"] = normalize_string_list(card_copy["assets"])

        fp = card_fingerprint(card_copy)
        if isinstance(card_copy.get("source_ref"), dict) and not card_copy["source_ref"].get(
            "content_hash"
        ):
            card_copy["source_ref"]["content_hash"] = fp

        cid = card_copy["id"]
        fp_key = (card_copy.get("deck_id", ""), fp)

        # Skip adding a brand-new duplicate card if same type+prompt+options already exists in deck
        if cid not in card_index and fp_key in seen_fingerprints:
            continue

        if cid in card_index:
            idx = card_index[cid]
            existing = result["cards"][idx]
            if existing.get("edited_by_user") and not overwrite_edited:
                continue
            card_copy["created_at"] = existing["created_at"]
            card_copy["updated_at"] = card_copy.get("updated_at") or timestamp
            card_copy["retention"] = copy.deepcopy(existing["retention"])
            if "notes" not in card_copy and "notes" in existing:
                card_copy["notes"] = existing["notes"]
            if "study_notes" not in card_copy and "study_notes" in existing:
                card_copy["study_notes"] = existing["study_notes"]
            if "obsidian_ref" not in card_copy and "obsidian_ref" in existing:
                card_copy["obsidian_ref"] = existing["obsidian_ref"]
            if "diagrams" not in card_copy and "diagrams" in existing:
                card_copy["diagrams"] = copy.deepcopy(existing["diagrams"])
            if "audio_notes" not in card_copy and "audio_notes" in existing:
                card_copy["audio_notes"] = copy.deepcopy(existing["audio_notes"])
            result["cards"][idx] = card_copy
        else:
            created = card_copy.get("created_at") or timestamp
            card_copy["created_at"] = created
            card_copy["updated_at"] = card_copy.get("updated_at") or created
            if "retention" not in card_copy or card_copy["retention"] is None:
                card_copy["retention"] = default_retention(
                    created, initial_due_immediately=initial_due_immediately
                )
            card_index[cid] = len(result["cards"])
            result["cards"].append(card_copy)

        seen_fingerprints[fp_key] = cid

    errors = validate_db(result)
    if errors:
        raise ValueError("Merged database failed validation:\n- " + "\n- ".join(errors))
    return result


def update_card_tags(
    db: dict[str, Any],
    card_id: str,
    add_tags: list[str] | None = None,
    remove_tags: list[str] | None = None,
    now: str | None = None,
) -> dict[str, Any]:
    """Add or remove normalized #tags on a card."""
    updated = copy.deepcopy(db)
    target = next((c for c in updated["cards"] if c["id"] == card_id), None)
    if target is None:
        raise KeyError(f"Card '{card_id}' not found")

    to_add = normalize_tags(add_tags)
    to_remove = set(normalize_tags(remove_tags))
    current = [t for t in target.get("tags", []) if t not in to_remove]
    target["tags"] = normalize_tags(current + to_add)
    ts = now or utc_now_iso()
    target["updated_at"] = ts
    updated["exported_at"] = ts
    return updated


_UNSET: Any = object()


def edit_card(
    db: dict[str, Any],
    card_id: str,
    *,
    title: str | None = None,
    prompt: str | None = None,
    answer: str | None = None,
    notes: Any = _UNSET,
    category: str | None = None,
    topic_path: list[str] | str | None = None,
    language: Any = _UNSET,
    options: list[str] | None = None,
    correct_options: list[int] | None = None,
    numerical_answer: dict[str, Any] | None = None,
    assets: list[str] | None = None,
    exam_refs: list[str] | None = None,
    tags: list[str] | None = None,
    review_status: str | None = None,
    now: str | None = None,
) -> dict[str, Any]:
    """Edit a card's content or personal notes while preserving retention and marking edited_by_user."""
    updated = copy.deepcopy(db)
    target = next((c for c in updated["cards"] if c["id"] == card_id), None)
    if target is None:
        raise KeyError(f"Card '{card_id}' not found")

    if title is not None:
        target["title"] = title
    if prompt is not None:
        target["prompt"] = prompt
    if answer is not None:
        target["answer"] = answer
    if notes is not _UNSET:
        target["notes"] = notes
    if topic_path is not None:
        tpath = normalize_topic_path(topic_path)
        if not tpath:
            raise ValueError("topic_path cannot be empty")
        target["topic_path"] = tpath
        target["category"] = category if category is not None else tpath[-1]
    elif category is not None:
        target["category"] = category
        if isinstance(target.get("topic_path"), list) and target["topic_path"]:
            target["topic_path"][-1] = category
    if language is not _UNSET:
        target["language"] = language
    if options is not None:
        target["options"] = options
    if correct_options is not None:
        target["correct_options"] = correct_options
    if numerical_answer is not None:
        target["numerical_answer"] = numerical_answer
    if assets is not None:
        target["assets"] = normalize_string_list(assets)
    if exam_refs is not None:
        target["exam_refs"] = normalize_string_list(exam_refs)
    if tags is not None:
        target["tags"] = normalize_tags(tags)
    if review_status is not None:
        target["review_status"] = review_status

    if isinstance(target.get("source_ref"), dict):
        target["source_ref"]["content_hash"] = card_fingerprint(target)

    ts = now or utc_now_iso()
    target["edited_by_user"] = True
    target["updated_at"] = ts
    updated["exported_at"] = ts
    return updated


def delete_card(
    db: dict[str, Any],
    card_id: str,
    now: str | None = None,
) -> dict[str, Any]:
    """Remove a card by id from the database."""
    updated = copy.deepcopy(db)
    before = len(updated["cards"])
    updated["cards"] = [c for c in updated["cards"] if c["id"] != card_id]
    if len(updated["cards"]) == before:
        raise KeyError(f"Card '{card_id}' not found")
    updated["exported_at"] = now or utc_now_iso()
    return updated


def delete_deck(
    db: dict[str, Any],
    deck_id: str,
    now: str | None = None,
) -> tuple[dict[str, Any], int]:
    """Delete a deck and all cards belonging to it."""
    updated = copy.deepcopy(db)
    before_decks = len(updated["decks"])
    updated["decks"] = [d for d in updated["decks"] if d["id"] != deck_id]
    if len(updated["decks"]) == before_decks:
        raise KeyError(f"Deck '{deck_id}' not found")

    before_cards = len(updated["cards"])
    updated["cards"] = [c for c in updated["cards"] if c["deck_id"] != deck_id]
    deleted_cards = before_cards - len(updated["cards"])
    updated["exported_at"] = now or utc_now_iso()
    return updated, deleted_cards


def delete_subject(
    db: dict[str, Any],
    subject: str,
    now: str | None = None,
) -> tuple[dict[str, Any], int, int]:
    """Delete a subject, all matching decks, and all cards under that subject."""
    target_clean = subject.strip().lower()
    if not target_clean:
        raise ValueError("subject must be non-empty")

    updated = copy.deepcopy(db)
    deleted_deck_ids = {
        d["id"]
        for d in updated.get("decks", [])
        if d.get("subject", "").strip().lower() == target_clean
    }
    before_decks = len(updated["decks"])
    updated["decks"] = [d for d in updated["decks"] if d["id"] not in deleted_deck_ids]
    deleted_decks = before_decks - len(updated["decks"])

    before_cards = len(updated["cards"])
    updated["cards"] = [
        c
        for c in updated["cards"]
        if c.get("subject", "").strip().lower() != target_clean
        and c.get("deck_id") not in deleted_deck_ids
    ]
    deleted_cards = before_cards - len(updated["cards"])

    if deleted_decks == 0 and deleted_cards == 0:
        raise KeyError(f"Subject {subject!r} not found in any deck or card")

    updated["exported_at"] = now or utc_now_iso()
    return updated, deleted_decks, deleted_cards


def _matches_topic_prefix(card_path: list[str], prefix: list[str]) -> bool:
    if len(card_path) < len(prefix):
        return False
    return [s.lower() for s in card_path[: len(prefix)]] == [s.lower() for s in prefix]


def delete_topic(
    db: dict[str, Any],
    subject: str,
    topic_path: list[str] | str,
    now: str | None = None,
) -> tuple[dict[str, Any], int]:
    """Delete all cards under a subject matching the given topic_path prefix."""
    subj_clean = subject.strip().lower()
    prefix = normalize_topic_path(topic_path)
    if not subj_clean or not prefix:
        raise ValueError("Both subject and topic_path must be non-empty")

    updated = copy.deepcopy(db)
    before = len(updated["cards"])
    updated["cards"] = [
        c
        for c in updated["cards"]
        if not (
            c.get("subject", "").strip().lower() == subj_clean
            and _matches_topic_prefix(card_topic_path(c), prefix)
        )
    ]
    deleted_count = before - len(updated["cards"])
    if deleted_count == 0:
        raise KeyError(f"No cards found under subject {subject!r} and topic {prefix!r}")
    updated["exported_at"] = now or utc_now_iso()
    return updated, deleted_count


def infer_root_dir(db_path: Path) -> Path:
    """Infer project root directory from a database file path (handles data/revision-db.json)."""
    resolved = db_path.resolve()
    return resolved.parent.parent if resolved.parent.name == "data" else resolved.parent


def collect_referenced_audio_files(db: dict[str, Any]) -> set[str]:
    """Return the set of relative audio file paths referenced by all cards."""
    referenced: set[str] = set()
    for card in db.get("cards", []):
        for note in card.get("audio_notes", []) or []:
            rel_file = note.get("file")
            if isinstance(rel_file, str) and rel_file:
                referenced.add(rel_file)
    return referenced


def cleanup_orphan_audio(db: dict[str, Any], root_dir: Path) -> list[str]:
    """Delete audio files under assets/audio/ that are no longer referenced by any card."""
    audio_dir = (root_dir / "assets" / "audio").resolve()
    if not audio_dir.is_dir():
        return []
    referenced = collect_referenced_audio_files(db)
    removed: list[str] = []
    for path in sorted(audio_dir.iterdir()):
        if not path.is_file():
            continue
        rel = f"assets/audio/{path.name}"
        if rel not in referenced:
            path.unlink()
            removed.append(rel)
    return removed


def list_recordings(
    db: dict[str, Any],
    card_id: str | None = None,
    root_dir: Path | None = None,
) -> list[dict[str, Any]]:
    """Derive a flat list of voice recordings (per-card or global) from card.audio_notes."""
    results: list[dict[str, Any]] = []
    for card in db.get("cards", []):
        if card_id is not None and card.get("id") != card_id:
            continue
        for note in card.get("audio_notes", []) or []:
            entry = {
                **note,
                "card_id": card.get("id"),
                "card_title": card.get("title"),
                "subject": card.get("subject"),
                "deck_id": card.get("deck_id"),
            }
            if root_dir is not None and isinstance(note.get("file"), str):
                candidate = (root_dir / note["file"]).resolve()
                audio_root = (root_dir / "assets" / "audio").resolve()
                entry["exists_on_disk"] = (
                    candidate.is_file() and candidate.parent == audio_root
                )
            results.append(entry)
    return results


def export_bundle(
    db: dict[str, Any],
    out_path: Path,
    mode: str = "json",
    root_dir: Path | None = None,
) -> dict[str, Any]:
    """Export database as JSON only, audio-only .zip, or combined JSON + audio .zip."""
    if mode not in {"json", "audio", "zip"}:
        raise ValueError(f"Unsupported export mode: {mode!r} (expected json, audio, or zip)")

    out_db = copy.deepcopy(db)
    out_db["exported_at"] = utc_now_iso()

    if mode == "json":
        atomic_write_json(out_path, out_db)
        return {"mode": mode, "out": str(out_path), "audio_count": 0}

    if root_dir is None:
        raise ValueError("root_dir is required for audio/zip export")

    out_path.parent.mkdir(parents=True, exist_ok=True)
    audio_root = (root_dir / "assets" / "audio").resolve()
    referenced = sorted(collect_referenced_audio_files(out_db))

    fd, tmp_name = tempfile.mkstemp(prefix=".tmp-", dir=str(out_path.parent))
    os.close(fd)
    audio_count = 0
    try:
        with zipfile.ZipFile(tmp_name, "w", compression=zipfile.ZIP_DEFLATED) as zf:
            if mode == "zip":
                zf.writestr(
                    "revision-db.json",
                    json.dumps(out_db, indent=2, ensure_ascii=False) + "\n",
                )
            for rel_file in referenced:
                src = (root_dir / rel_file).resolve()
                if src.is_file() and src.parent == audio_root:
                    zf.write(src, arcname=rel_file)
                    audio_count += 1
            if mode == "zip":
                assets_root = (root_dir / "assets").resolve()
                extra_assets: set[str] = set()
                for card in out_db.get("cards", []):
                    for a in card.get("assets", []) or []:
                        if isinstance(a, str) and a:
                            extra_assets.add(a)
                    for diag in card.get("diagrams", []) or []:
                        df = diag.get("file") if isinstance(diag, dict) else None
                        if isinstance(df, str) and df:
                            extra_assets.add(df)
                for rel_asset in sorted(extra_assets):
                    src = (root_dir / rel_asset).resolve()
                    try:
                        src.relative_to(assets_root)
                    except ValueError:
                        continue
                    if src.is_file():
                        zf.write(src, arcname=rel_asset)
        os.replace(tmp_name, out_path)
    except Exception:
        if os.path.exists(tmp_name):
            os.unlink(tmp_name)
        raise
    return {"mode": mode, "out": str(out_path), "audio_count": audio_count}


def rename_topic(
    db: dict[str, Any],
    subject: str,
    old_topic_path: list[str] | str,
    new_topic_path: list[str] | str,
    now: str | None = None,
) -> tuple[dict[str, Any], int]:
    """Rename a topic_path prefix under a subject while preserving retention."""
    subj_clean = subject.strip().lower()
    old_prefix = normalize_topic_path(old_topic_path)
    new_prefix = normalize_topic_path(new_topic_path)
    if not subj_clean or not old_prefix or not new_prefix:
        raise ValueError("subject, old_topic_path, and new_topic_path must be non-empty")

    updated = copy.deepcopy(db)
    ts = now or utc_now_iso()
    changed = 0
    for card in updated["cards"]:
        if card.get("subject", "").strip().lower() != subj_clean:
            continue
        cpath = card_topic_path(card)
        if _matches_topic_prefix(cpath, old_prefix):
            new_full = new_prefix + cpath[len(old_prefix) :]
            card["topic_path"] = new_full
            card["category"] = new_full[-1]
            card["updated_at"] = ts
            changed += 1

    if changed == 0:
        raise KeyError(f"No cards found under subject {subject!r} and topic {old_prefix!r}")
    updated["exported_at"] = ts
    return updated, changed


def set_review_status(
    db: dict[str, Any],
    review_status: str,
    *,
    card_id: str | None = None,
    all_drafts: bool = False,
    now: str | None = None,
) -> dict[str, Any]:
    """Update review_status ('draft' | 'verified' | 'flagged') on a card or all drafts."""
    if review_status not in REVIEW_STATUSES:
        raise ValueError(f"review_status must be one of {sorted(REVIEW_STATUSES)}")
    if not all_drafts and not card_id:
        raise ValueError("Provide either card_id or all_drafts=True")

    updated = copy.deepcopy(db)
    ts = now or utc_now_iso()
    changed = 0
    for card in updated["cards"]:
        if all_drafts:
            if card.get("review_status") == "draft":
                card["review_status"] = review_status
                card["updated_at"] = ts
                changed += 1
        elif card["id"] == card_id:
            card["review_status"] = review_status
            card["updated_at"] = ts
            changed += 1
            break

    if not all_drafts and changed == 0:
        raise KeyError(f"Card '{card_id}' not found")
    updated["exported_at"] = ts
    return updated


def rename_subject(
    db: dict[str, Any],
    old_subject: str,
    new_subject: str,
    now: str | None = None,
) -> tuple[dict[str, Any], int]:
    """Rename a subject across all matching decks and cards while preserving retention."""
    old_clean = old_subject.strip().lower()
    new_clean = new_subject.strip()
    if not old_clean or not new_clean:
        raise ValueError("Both old_subject and new_subject must be non-empty")

    updated = copy.deepcopy(db)
    ts = now or utc_now_iso()
    matched_deck_ids: set[str] = set()
    deck_hits = 0

    for deck in updated.get("decks", []):
        if deck.get("subject", "").strip().lower() == old_clean:
            deck["subject"] = new_clean
            matched_deck_ids.add(deck["id"])
            deck_hits += 1

    card_hits = 0
    for card in updated.get("cards", []):
        if (
            card.get("subject", "").strip().lower() == old_clean
            or card.get("deck_id") in matched_deck_ids
        ):
            card["subject"] = new_clean
            card["updated_at"] = ts
            card_hits += 1

    if deck_hits == 0 and card_hits == 0:
        raise KeyError(f"Subject {old_subject!r} not found in any deck or card")

    updated["exported_at"] = ts
    return updated, card_hits


def rename_exam(
    db: dict[str, Any],
    old_exam: str,
    new_exam: str,
    now: str | None = None,
) -> tuple[dict[str, Any], int]:
    """Rename an exam reference across all cards while preserving retention."""
    old_clean = old_exam.strip().lower()
    new_clean = new_exam.strip()
    if not old_clean or not new_clean:
        raise ValueError("Both old_exam and new_exam must be non-empty")

    updated = copy.deepcopy(db)
    ts = now or utc_now_iso()
    card_hits = 0

    for card in updated.get("cards", []):
        refs = card.get("exam_refs")
        if not refs:
            continue
        replaced = [new_clean if r.strip().lower() == old_clean else r for r in refs]
        if any(r.strip().lower() == old_clean for r in refs):
            card["exam_refs"] = normalize_string_list(replaced)
            card["updated_at"] = ts
            card_hits += 1

    if card_hits == 0:
        raise KeyError(f"Exam reference {old_exam!r} not found in any card")

    updated["exported_at"] = ts
    return updated, card_hits


def rename_tag(
    db: dict[str, Any],
    old_tag: str,
    new_tag: str,
    now: str | None = None,
) -> tuple[dict[str, Any], int]:
    """Rename a normalized #tag across all decks and cards while preserving retention."""
    old_norm = normalize_tag(old_tag)
    new_norm = normalize_tag(new_tag)

    updated = copy.deepcopy(db)
    ts = now or utc_now_iso()
    hits = 0

    for deck in updated.get("decks", []):
        tags = deck.get("tags")
        if tags and old_norm in tags:
            deck["tags"] = normalize_tags([new_norm if t == old_norm else t for t in tags])
            hits += 1

    card_hits = 0
    for card in updated.get("cards", []):
        tags = card.get("tags", [])
        if old_norm in tags:
            card["tags"] = normalize_tags([new_norm if t == old_norm else t for t in tags])
            card["updated_at"] = ts
            card_hits += 1

    if hits == 0 and card_hits == 0:
        raise KeyError(f"Tag {old_norm!r} not found in any deck or card")

    updated["exported_at"] = ts
    return updated, card_hits


def filter_cards(
    db: dict[str, Any],
    *,
    profile_id: str | None = None,
    subject: str | None = None,
    topic_prefix: list[str] | str | None = None,
    deck_id: str | None = None,
    tags: list[str] | None = None,
    any_tag: bool = False,
    exam_ref: str | None = None,
    review_status: str | None = None,
    status: str | None = None,
    card_type: str | None = None,
    due_only: bool = False,
    as_of: str | None = None,
) -> list[dict[str, Any]]:
    """Filter cards by profile, subject, topic_path prefix, deck, #tags, exam_ref, status, type, and due state."""
    norm_tags = normalize_tags(tags)
    norm_topic = normalize_topic_path(topic_prefix) if topic_prefix else []
    as_of_dt = parse_iso(as_of) if as_of else datetime.now(timezone.utc)
    subject_lower = subject.strip().lower() if subject else None
    exam_lower = exam_ref.strip().lower() if exam_ref else None

    matches: list[dict[str, Any]] = []
    for card in db.get("cards", []):
        if profile_id and card.get("profile_id") != profile_id:
            continue
        if subject_lower and card.get("subject", "").strip().lower() != subject_lower:
            continue
        if norm_topic and not _matches_topic_prefix(card_topic_path(card), norm_topic):
            continue
        if deck_id and card.get("deck_id") != deck_id:
            continue
        if review_status and card.get("review_status") != review_status:
            continue
        if status and card["retention"].get("status") != status:
            continue
        if card_type and card_type not in card_types_list(card):
            continue
        if exam_lower:
            card_exams = {e.strip().lower() for e in card.get("exam_refs", [])}
            if exam_lower not in card_exams:
                continue
        if due_only and parse_iso(card["retention"]["next_review_at"]) > as_of_dt:
            continue
        if norm_tags:
            card_tags = set(card.get("tags", []))
            if any_tag:
                if not any(t in card_tags for t in norm_tags):
                    continue
            else:
                if not all(t in card_tags for t in norm_tags):
                    continue
        matches.append(card)
    return matches


def record_review(
    db: dict[str, Any],
    card_id: str,
    interval_days: int,
    reviewed_at: str | None = None,
    rating: int | None = None,
    response_time_ms: int | None = None,
) -> dict[str, Any]:
    """Apply a spaced-repetition review decision (1..360 days) to a card."""
    if not is_strict_int(interval_days) or interval_days not in ALLOWED_INTERVALS_SET:
        raise ValueError(
            f"interval_days must be one of {ALLOWED_INTERVALS}, got {interval_days!r}"
        )
    if rating is not None and (not is_strict_int(rating) or rating not in ALLOWED_RATINGS):
        raise ValueError("rating must be 1, 2, 3, or 4")
    if response_time_ms is not None and (
        not is_strict_int(response_time_ms) or response_time_ms < 0
    ):
        raise ValueError("response_time_ms must be integer >= 0")

    review_ts = reviewed_at or utc_now_iso()
    review_dt = parse_iso(review_ts)
    review_iso = format_iso(review_dt)
    next_iso = format_iso(review_dt + timedelta(days=interval_days))

    updated = copy.deepcopy(db)
    target_card = next((c for c in updated["cards"] if c["id"] == card_id), None)
    if target_card is None:
        raise KeyError(f"Card '{card_id}' not found")

    ret = target_card["retention"]
    prev_interval = ret["interval_days"]
    ret["interval_days"] = interval_days
    ret["last_reviewed_at"] = review_iso
    ret["next_review_at"] = next_iso
    ret["review_count"] += 1
    ret["status"] = status_for_interval(interval_days, ret["review_count"])

    event: dict[str, Any] = {
        "reviewed_at": review_iso,
        "selected_interval_days": interval_days,
        "previous_interval_days": prev_interval,
    }
    if rating is not None:
        event["rating"] = rating
    if response_time_ms is not None:
        event["response_time_ms"] = response_time_ms
    ret["history"].append(event)

    updated["exported_at"] = review_iso
    return updated


def compute_stats(db: dict[str, Any], as_of: str | None = None) -> dict[str, Any]:
    """Compute profile, subject, tag, exam, review_status, due-card, status, and type stats."""
    now_dt = parse_iso(as_of) if as_of else datetime.now(timezone.utc)
    status_counts = {s: 0 for s in ("new", "learning", "familiar", "mastered")}
    review_status_counts = {s: 0 for s in ("draft", "verified", "flagged")}
    type_counts = {t: 0 for t in sorted(CARD_TYPES)}
    by_profile: dict[str, int] = {}
    by_subject: dict[str, int] = {}
    by_exam: dict[str, int] = {}
    by_tag: dict[str, int] = {}
    due_count = 0

    for card in db.get("cards", []):
        ret = card["retention"]
        status_counts[ret["status"]] = status_counts.get(ret["status"], 0) + 1
        rstatus = card.get("review_status", "draft")
        review_status_counts[rstatus] = review_status_counts.get(rstatus, 0) + 1
        type_counts[card["type"]] = type_counts.get(card["type"], 0) + 1

        pid = card["profile_id"]
        subj = card["subject"]
        by_profile[pid] = by_profile.get(pid, 0) + 1
        by_subject[subj] = by_subject.get(subj, 0) + 1
        for exam in card.get("exam_refs", []):
            by_exam[exam] = by_exam.get(exam, 0) + 1
        for tag in card.get("tags", []):
            by_tag[tag] = by_tag.get(tag, 0) + 1
        if parse_iso(ret["next_review_at"]) <= now_dt:
            due_count += 1

    # BTTH 90%-subject-coverage cultivation model (ladder: 1, 3, 7, 15, 30, 90)
    subj_cards_map: dict[str, list[dict[str, Any]]] = {}
    for card in db.get("cards", []):
        subj_cards_map.setdefault(card["subject"], []).append(card)

    by_subject_cultivation: dict[str, Any] = {}
    for subj, scards in sorted(subj_cards_map.items()):
        total = len(scards)
        active = []
        backlog = 0
        for c in scards:
            r = c["retention"]
            until = r.get("completed_until")
            had_comp = r.get("completed_at") is not None or r.get("completion_step_days") is not None
            if until:
                if parse_iso(until) > now_dt:
                    active.append(r.get("completion_step_days") or r["interval_days"])
                elif had_comp:
                    backlog += 1
            elif had_comp:
                backlog += 1
        held_tier = 0
        held_count = 0
        peak_tier = 0
        peak_count = 0
        for tier in reversed(COMPLETION_LADDER):
            cnt = sum(1 for d in active if d >= tier)
            if peak_tier == 0 and cnt > 0:
                peak_tier = tier
                peak_count = cnt
            if held_tier == 0 and total > 0 and (cnt / total) >= 0.90:
                held_tier = tier
                held_count = cnt
        by_subject_cultivation[subj] = {
            "held_rank": CULTIVATION_REALMS[held_tier],
            "held_days": held_tier,
            "held_count": held_count,
            "peak_rank": CULTIVATION_REALMS[peak_tier],
            "peak_count": peak_count,
            "total_cards": total,
            "backlog": backlog,
        }

    total_subjects = len(by_subject_cultivation)
    overall_tier = 0
    held_subjects = 0
    if total_subjects > 0:
        for tier in reversed(COMPLETION_LADDER):
            scnt = sum(1 for info in by_subject_cultivation.values() if info["held_days"] >= tier)
            if (scnt / total_subjects) >= 0.90:
                overall_tier = tier
                held_subjects = scnt
                break

    return {
        "schema_version": db.get("schema_version"),
        "profiles": len(db.get("profiles", [])),
        "decks": len(db.get("decks", [])),
        "cards": len(db.get("cards", [])),
        "due_cards": due_count,
        "by_status": status_counts,
        "by_review_status": review_status_counts,
        "by_type": type_counts,
        "by_profile": by_profile,
        "by_subject": by_subject,
        "by_exam": dict(sorted(by_exam.items())),
        "by_tag": dict(sorted(by_tag.items())),
        "cultivation": {
            "ladder_days": list(COMPLETION_LADDER),
            "overall_rank": CULTIVATION_REALMS[overall_tier],
            "held_subjects": held_subjects,
            "total_subjects": total_subjects,
            "total_backlog": sum(i["backlog"] for i in by_subject_cultivation.values()),
            "by_subject": by_subject_cultivation,
        },
    }


def load_json(path: Path) -> Any:
    """Load JSON file from disk."""
    with path.open("r", encoding="utf-8") as fh:
        return json.load(fh)


def atomic_write_json(path: Path, data: Any) -> None:
    """Atomically write pretty-formatted JSON to disk."""
    path.parent.mkdir(parents=True, exist_ok=True)
    fd, tmp_name = tempfile.mkstemp(dir=str(path.parent), prefix=f".{path.name}.", suffix=".tmp")
    try:
        with os.fdopen(fd, "w", encoding="utf-8") as fh:
            json.dump(data, fh, indent=2, ensure_ascii=False)
            fh.write("\n")
        os.replace(tmp_name, path)
    except Exception:
        if os.path.exists(tmp_name):
            os.unlink(tmp_name)
        raise


def describe_contract() -> dict[str, Any]:
    """Return a machine-readable summary of the database schema, query flags, and CLI commands."""
    return {
        "schema_version": SCHEMA_VERSION,
        "default_db_path": "data/revision-db.json",
        "schema_path": "schema/cards-db.schema.json",
        "allowed_intervals_days": list(ALLOWED_INTERVALS),
        "default_interval_days": 1,
        "cultivation_ladder": {
            "ladder_days": list(COMPLETION_LADDER),
            "realms": {str(k): v for k, v in CULTIVATION_REALMS.items() if k > 0},
            "subject_coverage_threshold": 0.90,
            "overall_multiplier": "subjects_held_at_rank",
            "backlog_freeze": True,
        },
        "card_types": sorted(CARD_TYPES),
        "multi_type_cards": "Cards may combine any 1..7 types via card.types (array) with card.type as the primary type.",
        "review_statuses": sorted(REVIEW_STATUSES),
        "retention_statuses": sorted(STATUS_VALUES),
        "tag_format": "^#[a-z0-9][a-z0-9-_]*$ (auto-normalized to lowercase '#tag')",
        "query_flags": [
            "--profile <id>",
            "--subject <name>",
            "--topic <A/B/C>",
            "--deck <id>",
            "--tag <#tag> (repeatable)",
            "--any-tag",
            "--exam <exam_ref>",
            "--review-status <draft|verified|flagged>",
            "--status <new|learning|familiar|mastered>",
            "--type <conceptual|code_analysis|coding|mcq|msq|nat|cloze|study_note>",
            "--due",
            "--as-of <ISO-8601>",
        ],
        "commands": [
            "describe",
            "init",
            "validate",
            "merge",
            "record-review",
            "review-status",
            "tag",
            "edit-card",
            "delete-card",
            "delete-deck",
            "delete-subject",
            "delete-topic",
            "rename-subject",
            "rename-topic",
            "rename-exam",
            "rename-tag",
            "query",
            "stats",
            "list-recordings",
            "gc-audio",
            "export",
            "import",
        ],
        "export_modes": ["json", "audio", "zip"],
        "audio_notes": {
            "directory": "assets/audio",
            "mime_types": sorted(AUDIO_MIME_TYPES),
            "sample_rates_hz": sorted(AUDIO_SAMPLE_RATES),
            "required_fields": [
                "id",
                "label",
                "file",
                "mime_type",
                "duration_ms",
                "created_at",
                "updated_at",
            ],
            "optional_fields": ["sample_rate"],
        },
        "diagrams": {
            "directory": "assets/diagrams",
            "kinds": sorted(DIAGRAM_KINDS),
            "required_fields": ["id", "kind", "title"],
            "optional_fields": ["source", "file", "caption"],
            "inline_fences": ["```mermaid", "```excalidraw"],
            "obsidian_callouts": ["> [!NOTE]", "> [!TIP]", "> [!IMPORTANT]", "> [!WARNING]", "> [!CAUTION]"],
        },
        "study_notes_fields": ["study_notes", "obsidian_ref"],
        "ai_workflow_rules": [
            "Read notes line-by-line and populate source_ref {file, line_start, line_end}.",
            "Use topic_path (array of nested levels, e.g. ['Network Layer', 'ARP', 'Packet Format']) under subject.",
            "For rich long-form theory notes, populate card.study_notes (Markdown + LaTeX + Obsidian callouts), card.obsidian_ref (relative path in /home/no/Notes), and card.diagrams (mermaid, excalidraw, cnvs, svg, image).",
            "Use merge to add/update cards; retention, notes, study_notes, obsidian_ref, diagrams, audio_notes, and edited_by_user cards are preserved.",
            "Use list-recordings to inspect voice notes and gc-audio (or delete-*) to clean up unreferenced files in assets/audio/.",
            "Always run validate after modifying the database.",
        ],
    }


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Manage portable revision cards JSON database.")
    sub = parser.add_subparsers(dest="command", required=True)

    sub.add_parser("describe", help="Print machine-readable schema and CLI contract for AI/tools")

    p_init = sub.add_parser("init", help="Initialize a new empty database file")
    p_init.add_argument("target", type=Path)
    p_init.add_argument("--force", action="store_true")

    p_val = sub.add_parser("validate", help="Validate a database JSON file")
    p_val.add_argument("target", type=Path)

    p_merge = sub.add_parser("merge", help="Merge profiles/decks/cards preserving retention")
    p_merge.add_argument("base", type=Path)
    p_merge.add_argument("incoming", type=Path)
    p_merge.add_argument("--out", type=Path, required=True)
    p_merge.add_argument(
        "--due-after-one-day",
        action="store_true",
        help="Set new card next_review_at to created_at + 1 day instead of immediate",
    )
    p_merge.add_argument(
        "--overwrite-edited",
        action="store_true",
        help="Overwrite cards marked edited_by_user=true during merge",
    )

    p_rev = sub.add_parser("record-review", help="Record a spaced-repetition interval click")
    p_rev.add_argument("db", type=Path)
    p_rev.add_argument("card_id", type=str)
    p_rev.add_argument("interval_days", type=int)
    p_rev.add_argument("--reviewed-at", type=str, default=None)
    p_rev.add_argument("--rating", type=int, choices=[1, 2, 3, 4], default=None)
    p_rev.add_argument("--response-time-ms", type=int, default=None)

    p_rstat = sub.add_parser("review-status", help="Set AI verification status on card(s)")
    p_rstat.add_argument("db", type=Path)
    p_rstat.add_argument("status", choices=sorted(REVIEW_STATUSES))
    p_rstat.add_argument("--card-id", type=str, default=None)
    p_rstat.add_argument("--all-drafts", action="store_true")

    p_tag = sub.add_parser("tag", help="Add or remove #tags on a card")
    p_tag.add_argument("db", type=Path)
    p_tag.add_argument("card_id", type=str)
    p_tag.add_argument("--add", action="append", default=[])
    p_tag.add_argument("--remove", action="append", default=[])

    p_edit = sub.add_parser("edit-card", help="Edit a card's notes or content")
    p_edit.add_argument("db", type=Path)
    p_edit.add_argument("card_id", type=str)
    p_edit.add_argument("--title", type=str, default=None)
    p_edit.add_argument("--prompt", type=str, default=None)
    p_edit.add_argument("--answer", type=str, default=None)
    p_edit.add_argument("--notes", type=str, default=None)
    p_edit.add_argument("--clear-notes", action="store_true")
    p_edit.add_argument("--category", type=str, default=None)
    p_edit.add_argument("--topic", type=str, default=None, help="Slash-separated topic_path e.g. 'A/B/C'")
    p_edit.add_argument("--review-status", choices=sorted(REVIEW_STATUSES), default=None)

    p_del = sub.add_parser("delete-card", help="Delete a card by id")
    p_del.add_argument("db", type=Path)
    p_del.add_argument("card_id", type=str)

    p_ddeck = sub.add_parser("delete-deck", help="Delete a deck and all its cards")
    p_ddeck.add_argument("db", type=Path)
    p_ddeck.add_argument("deck_id", type=str)

    p_dsub = sub.add_parser("delete-subject", help="Delete a subject, its decks, and all its cards")
    p_dsub.add_argument("db", type=Path)
    p_dsub.add_argument("subject", type=str)

    p_dtop = sub.add_parser("delete-topic", help="Delete all cards under a subject matching a topic_path prefix")
    p_dtop.add_argument("db", type=Path)
    p_dtop.add_argument("subject", type=str)
    p_dtop.add_argument("topic_path", type=str)

    p_rsub = sub.add_parser("rename-subject", help="Rename a subject across decks and cards")
    p_rsub.add_argument("db", type=Path)
    p_rsub.add_argument("old_subject", type=str)
    p_rsub.add_argument("new_subject", type=str)

    p_rtop = sub.add_parser("rename-topic", help="Rename a topic_path prefix under a subject")
    p_rtop.add_argument("db", type=Path)
    p_rtop.add_argument("subject", type=str)
    p_rtop.add_argument("old_topic_path", type=str)
    p_rtop.add_argument("new_topic_path", type=str)

    p_rex = sub.add_parser("rename-exam", help="Rename an exam reference across cards")
    p_rex.add_argument("db", type=Path)
    p_rex.add_argument("old_exam", type=str)
    p_rex.add_argument("new_exam", type=str)

    p_rtag = sub.add_parser("rename-tag", help="Rename a #tag across decks and cards")
    p_rtag.add_argument("db", type=Path)
    p_rtag.add_argument("old_tag", type=str)
    p_rtag.add_argument("new_tag", type=str)

    p_query = sub.add_parser("query", help="Filter cards by profile, subject, topic, #tag, exam, status, or due")
    p_query.add_argument("db", type=Path)
    p_query.add_argument("--profile", type=str, default=None)
    p_query.add_argument("--subject", type=str, default=None)
    p_query.add_argument("--topic", type=str, default=None, help="Topic path prefix e.g. 'Network Layer/ARP'")
    p_query.add_argument("--deck", type=str, default=None)
    p_query.add_argument("--tag", action="append", default=[])
    p_query.add_argument("--any-tag", action="store_true")
    p_query.add_argument("--exam", type=str, default=None)
    p_query.add_argument("--review-status", choices=sorted(REVIEW_STATUSES), default=None)
    p_query.add_argument("--status", choices=sorted(STATUS_VALUES), default=None)
    p_query.add_argument("--type", choices=sorted(CARD_TYPES), default=None)
    p_query.add_argument("--due", action="store_true")
    p_query.add_argument("--as-of", type=str, default=None)

    p_exp = sub.add_parser("export", help="Validate and export database JSON, audio, or zip bundle")
    p_exp.add_argument("db", type=Path)
    p_exp.add_argument("--out", type=Path, required=True)
    p_exp.add_argument("--mode", choices=("json", "audio", "zip"), default="json")
    p_exp.add_argument("--root", type=Path, default=None)

    p_rec = sub.add_parser("list-recordings", help="List voice recordings (per-card or global)")
    p_rec.add_argument("db", type=Path)
    p_rec.add_argument("--card-id", type=str, default=None)
    p_rec.add_argument("--root", type=Path, default=None)

    p_gc = sub.add_parser("gc-audio", help="Remove unreferenced audio files from assets/audio")
    p_gc.add_argument("db", type=Path)
    p_gc.add_argument("--root", type=Path, default=None)

    p_imp = sub.add_parser("import", help="Import a portable database file into target db")
    p_imp.add_argument("bundle", type=Path)
    p_imp.add_argument("--into", type=Path, required=True)
    p_imp.add_argument(
        "--mode",
        choices=("preserve-base", "replace"),
        default="preserve-base",
    )

    p_stats = sub.add_parser("stats", help="Show database summary statistics")
    p_stats.add_argument("db", type=Path)
    p_stats.add_argument("--as-of", type=str, default=None)

    args = parser.parse_args(argv)

    if args.command == "describe":
        print(json.dumps(describe_contract(), indent=2, ensure_ascii=False))
        return 0

    if args.command == "init":
        if args.target.exists() and not args.force:
            print(f"Error: {args.target} already exists (use --force to overwrite)", file=sys.stderr)
            return 1
        db = create_empty_db()
        atomic_write_json(args.target, db)
        print(f"Initialized {args.target}")
        return 0

    if args.command == "validate":
        data = load_json(args.target)
        errors = validate_db(data)
        if errors:
            for err in errors:
                print(f"INVALID: {err}", file=sys.stderr)
            return 1
        print(
            f"VALID: {args.target} ({len(data['profiles'])} profiles, "
            f"{len(data['decks'])} decks, {len(data['cards'])} cards)"
        )
        return 0

    if args.command == "merge":
        base = load_json(args.base)
        inc = load_json(args.incoming)
        merged = merge_db(
            base,
            inc,
            initial_due_immediately=not args.due_after_one_day,
            overwrite_edited=args.overwrite_edited,
        )
        atomic_write_json(args.out, merged)
        print(f"Merged into {args.out} ({len(merged['cards'])} cards)")
        return 0

    if args.command == "record-review":
        db = load_json(args.db)
        updated = record_review(
            db,
            args.card_id,
            args.interval_days,
            args.reviewed_at,
            rating=args.rating,
            response_time_ms=args.response_time_ms,
        )
        errors = validate_db(updated)
        if errors:
            for err in errors:
                print(f"INVALID: {err}", file=sys.stderr)
            return 1
        atomic_write_json(args.db, updated)
        print(f"Updated '{args.card_id}' -> next review in {args.interval_days} day(s)")
        return 0

    if args.command == "review-status":
        db = load_json(args.db)
        updated = set_review_status(
            db,
            args.status,
            card_id=args.card_id,
            all_drafts=args.all_drafts,
        )
        errors = validate_db(updated)
        if errors:
            for err in errors:
                print(f"INVALID: {err}", file=sys.stderr)
            return 1
        atomic_write_json(args.db, updated)
        print(f"Updated review_status -> {args.status}")
        return 0

    if args.command == "tag":
        db = load_json(args.db)
        updated = update_card_tags(db, args.card_id, add_tags=args.add, remove_tags=args.remove)
        errors = validate_db(updated)
        if errors:
            for err in errors:
                print(f"INVALID: {err}", file=sys.stderr)
            return 1
        atomic_write_json(args.db, updated)
        card = next(c for c in updated["cards"] if c["id"] == args.card_id)
        print(f"Updated tags for '{args.card_id}': {card['tags']}")
        return 0

    if args.command == "edit-card":
        db = load_json(args.db)
        notes_val: Any = None if args.clear_notes else (args.notes if args.notes is not None else _UNSET)
        updated = edit_card(
            db,
            args.card_id,
            title=args.title,
            prompt=args.prompt,
            answer=args.answer,
            notes=notes_val,
            category=args.category,
            topic_path=args.topic,
            review_status=args.review_status,
        )
        errors = validate_db(updated)
        if errors:
            for err in errors:
                print(f"INVALID: {err}", file=sys.stderr)
            return 1
        atomic_write_json(args.db, updated)
        print(f"Edited card '{args.card_id}'")
        return 0

    if args.command == "delete-card":
        db = load_json(args.db)
        updated = delete_card(db, args.card_id)
        errors = validate_db(updated)
        if errors:
            for err in errors:
                print(f"INVALID: {err}", file=sys.stderr)
            return 1
        atomic_write_json(args.db, updated)
        cleanup_orphan_audio(updated, infer_root_dir(args.db))
        print(f"Deleted card '{args.card_id}'")
        return 0

    if args.command == "delete-deck":
        db = load_json(args.db)
        updated, card_count = delete_deck(db, args.deck_id)
        errors = validate_db(updated)
        if errors:
            for err in errors:
                print(f"INVALID: {err}", file=sys.stderr)
            return 1
        atomic_write_json(args.db, updated)
        cleanup_orphan_audio(updated, infer_root_dir(args.db))
        print(f"Deleted deck '{args.deck_id}' and {card_count} card(s)")
        return 0

    if args.command == "delete-subject":
        db = load_json(args.db)
        updated, deck_count, card_count = delete_subject(db, args.subject)
        errors = validate_db(updated)
        if errors:
            for err in errors:
                print(f"INVALID: {err}", file=sys.stderr)
            return 1
        atomic_write_json(args.db, updated)
        cleanup_orphan_audio(updated, infer_root_dir(args.db))
        print(
            f"Deleted subject {args.subject!r} ({deck_count} deck(s), {card_count} card(s))"
        )
        return 0

    if args.command == "delete-topic":
        db = load_json(args.db)
        updated, card_count = delete_topic(db, args.subject, args.topic_path)
        errors = validate_db(updated)
        if errors:
            for err in errors:
                print(f"INVALID: {err}", file=sys.stderr)
            return 1
        atomic_write_json(args.db, updated)
        cleanup_orphan_audio(updated, infer_root_dir(args.db))
        print(
            f"Deleted topic {args.topic_path!r} under {args.subject!r} ({card_count} card(s))"
        )
        return 0

    if args.command in ("rename-subject", "rename-topic", "rename-exam", "rename-tag"):
        db = load_json(args.db)
        if args.command == "rename-subject":
            updated, count = rename_subject(db, args.old_subject, args.new_subject)
            msg = f"Renamed subject {args.old_subject!r} -> {args.new_subject!r} ({count} card(s) updated)"
        elif args.command == "rename-topic":
            updated, count = rename_topic(
                db, args.subject, args.old_topic_path, args.new_topic_path
            )
            msg = f"Renamed topic {args.old_topic_path!r} -> {args.new_topic_path!r} ({count} card(s) updated)"
        elif args.command == "rename-exam":
            updated, count = rename_exam(db, args.old_exam, args.new_exam)
            msg = f"Renamed exam {args.old_exam!r} -> {args.new_exam!r} ({count} card(s) updated)"
        else:
            updated, count = rename_tag(db, args.old_tag, args.new_tag)
            msg = f"Renamed tag {args.old_tag!r} -> {args.new_tag!r} ({count} card(s) updated)"
        errors = validate_db(updated)
        if errors:
            for err in errors:
                print(f"INVALID: {err}", file=sys.stderr)
            return 1
        atomic_write_json(args.db, updated)
        print(msg)
        return 0

    if args.command == "query":
        db = load_json(args.db)
        errors = validate_db(db)
        if errors:
            for err in errors:
                print(f"INVALID: {err}", file=sys.stderr)
            return 1
        results = filter_cards(
            db,
            profile_id=args.profile,
            subject=args.subject,
            topic_prefix=args.topic,
            deck_id=args.deck,
            tags=args.tag,
            any_tag=args.any_tag,
            exam_ref=args.exam,
            review_status=args.review_status,
            status=args.status,
            card_type=args.type,
            due_only=args.due,
            as_of=args.as_of,
        )
        print(json.dumps(results, indent=2, ensure_ascii=False))
        return 0

    if args.command == "export":
        db = load_json(args.db)
        errors = validate_db(db)
        if errors:
            for err in errors:
                print(f"INVALID: {err}", file=sys.stderr)
            return 1
        root_dir = args.root or infer_root_dir(args.db)
        summary = export_bundle(db, args.out, mode=args.mode, root_dir=root_dir)
        print(f"Exported {summary['out']} (mode={summary['mode']}, audio={summary['audio_count']})")
        return 0

    if args.command == "list-recordings":
        db = load_json(args.db)
        errors = validate_db(db)
        if errors:
            for err in errors:
                print(f"INVALID: {err}", file=sys.stderr)
            return 1
        root_dir = args.root or infer_root_dir(args.db)
        recs = list_recordings(db, card_id=args.card_id, root_dir=root_dir)
        print(json.dumps(recs, indent=2, ensure_ascii=False))
        return 0

    if args.command == "gc-audio":
        db = load_json(args.db)
        errors = validate_db(db)
        if errors:
            for err in errors:
                print(f"INVALID: {err}", file=sys.stderr)
            return 1
        root_dir = args.root or infer_root_dir(args.db)
        removed = cleanup_orphan_audio(db, root_dir)
        print(json.dumps({"removed": removed, "count": len(removed)}, indent=2))
        return 0

    if args.command == "import":
        bundle = load_json(args.bundle)
        errors = validate_db(bundle)
        if errors:
            for err in errors:
                print(f"INVALID BUNDLE: {err}", file=sys.stderr)
            return 1
        if args.mode == "replace" or not args.into.exists():
            atomic_write_json(args.into, bundle)
            print(f"Imported bundle into {args.into} ({len(bundle['cards'])} cards)")
            return 0
        base = load_json(args.into)
        merged = merge_db(base, bundle)
        atomic_write_json(args.into, merged)
        print(f"Merged bundle into {args.into} ({len(merged['cards'])} cards)")
        return 0

    if args.command == "stats":
        db = load_json(args.db)
        errors = validate_db(db)
        if errors:
            for err in errors:
                print(f"INVALID: {err}", file=sys.stderr)
            return 1
        print(json.dumps(compute_stats(db, args.as_of), indent=2))
        return 0

    return 1


if __name__ == "__main__":
    raise SystemExit(main())
