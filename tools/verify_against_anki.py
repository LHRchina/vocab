#!/usr/bin/env python3
"""Cross-check app/src/main/assets/vocab.json against the notes of an Anki collection copy.

Usage: python3 tools/verify_against_anki.py /path/to/collection.anki2
Read-only. Only used while developing; needs the sqlite3 module and Anki's schema (notes/cards).
"""
import json
import sqlite3
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]


def main() -> int:
    db_path = sys.argv[1]
    con = sqlite3.connect(f"file:{db_path}?mode=ro", uri=True)
    rows = con.execute(
        "select n.flds, c.did from notes n join cards c on c.nid = n.id"
    ).fetchall()
    phone = {}
    for flds, _did in rows:
        front, back, tip, ex = flds.split("\x1f")[:4]
        phone[front.split(" /")[0].strip().lower()] = (front, back, tip, ex)

    data = json.loads((ROOT / "app/src/main/assets/vocab.json").read_text(encoding="utf-8"))
    local = {w["word"].lower(): w for d in data["decks"] for w in d["words"]}

    mismatches = 0
    for key, w in local.items():
        p = phone.get(key)
        if not p:
            print("MISSING on phone:", key)
            mismatches += 1
            continue
        en, _, zh = p[3].partition("<br>")
        checks = {
            "meaning": p[1].strip() == w["meaningFull"],
            "tip": " ".join(p[2].split()) == " ".join(w["tip"].split()),
            "example": " ".join(en.split()) == w["example"],
            "exampleZh": zh.strip() == w["exampleZh"],
        }
        if not all(checks.values()):
            mismatches += 1
            print("DIFF", key, checks)
    for key in phone:
        if key not in local:
            print("phone-only:", key)
            mismatches += 1
    print(f"phone notes: {len(phone)}  local words: {len(local)}  mismatches: {mismatches}")
    return 0 if mismatches == 0 else 1


if __name__ == "__main__":
    sys.exit(main())
