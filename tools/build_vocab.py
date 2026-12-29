#!/usr/bin/env python3
"""Build the bundled vocabulary (app/src/main/assets/vocab.json) from Anki card TSVs.

Each source TSV uses the columns of the original "Vocabulary with Memory Tip" note type:
    Front  Back  MemoryTip  Example
where Front is "<word> /<IPA>/ [<CEFR>]", and Example is "<b>-marked English<br>Chinese".

Usage:
    python3 tools/build_vocab.py [--source-dir DIR] [--out FILE] [--art-dir DIR] [--strict]
"""
import argparse
import csv
import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]

# deck key -> (display name, source TSV)
DECKS = [
    ("podcast_p01", "英语播客 p01 · B2+词汇", "BV11PWt62ETn_p01_anki_cards.txt"),
    ("ft_cognition", "金融时报·高认知家庭 C1+词汇", "BV1AnypzPET3_anki_cards_C1plus.txt"),
]

FRONT_RE = re.compile(r"^(?P<word>.+?)\s+(?P<phonetic>/[^/]+/)\s+\[(?P<level>[^\]]+)\]$")
POS_RE = re.compile(r"^(?P<pos>idiom|phr\.|[a-z]+\.)(?P<rest>.*)$")


def slugify(word: str) -> str:
    return re.sub(r"[^a-z0-9]+", "_", word.lower()).strip("_")


def parse_front(front: str):
    m = FRONT_RE.match(front.strip())
    if not m:
        raise ValueError(f"cannot parse Front field: {front!r}")
    return m["word"].strip(), m["phonetic"].strip(), m["level"].strip().upper()


def split_meaning(back: str):
    """'adj. 蓬勃发展的' -> ('adj.', '蓬勃发展的'); 'idiom 冰山一角' -> ('idiom', '冰山一角')."""
    back = back.strip()
    m = POS_RE.match(back)
    if m:
        return m["pos"].rstrip("."), m["rest"].strip()
    return "", back


def split_example(example: str):
    en, _, zh = example.strip().partition("<br>")
    en = re.sub(r"\s+", " ", en.strip())
    return en, zh.strip()


def load_deck(path: Path):
    words = []
    with path.open(encoding="utf-8") as fh:
        rows = [r for r in csv.reader(fh, delimiter="\t") if r and r[0].strip()]
    header, data = rows[0], rows[1:]
    if header[:4] != ["Front", "Back", "MemoryTip", "Example"]:
        raise ValueError(f"{path.name}: unexpected header {header}")
    for idx, row in enumerate(data):
        front, back, tip, example = (row + [""] * 4)[:4]
        word, phonetic, level = parse_front(front)
        pos, meaning = split_meaning(back)
        example_en, example_zh = split_example(example)
        words.append({
            "word": word,
            "phonetic": phonetic,
            "level": level,
            "pos": pos,
            "meaning": meaning,
            "meaningFull": back.strip(),
            "tip": tip.strip(),
            "example": example_en,
            "exampleZh": example_zh,
            "illustration": slugify(word),
            "order": idx,
        })
    return words


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--source-dir", default=str(ROOT.parent / "audio_transcripts"))
    ap.add_argument("--out", default=str(ROOT / "app/src/main/assets/vocab.json"))
    ap.add_argument("--art-dir", default=str(ROOT / "app/src/main/assets/illustrations"))
    ap.add_argument("--strict", action="store_true", help="fail if an illustration is missing")
    args = ap.parse_args()

    source_dir = Path(args.source_dir)
    decks, missing, seen = [], [], set()
    for key, name, filename in DECKS:
        words = load_deck(source_dir / filename)
        for w in words:
            if w["word"].lower() in seen:
                raise ValueError(f"duplicate word across decks: {w['word']!r}")
            seen.add(w["word"].lower())
            if not (Path(args.art_dir) / f"{w['illustration']}.svg").exists():
                missing.append(w["illustration"])
        decks.append({"key": key, "name": name, "words": words})

    out = Path(args.out)
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text(json.dumps({"decks": decks}, ensure_ascii=False, indent=1), encoding="utf-8")

    total = sum(len(d["words"]) for d in decks)
    print(f"wrote {out.relative_to(ROOT)}: {len(decks)} decks, {total} words")
    for d in decks:
        print(f"  {d['name']}: {len(d['words'])}")
    if missing:
        print(f"missing illustrations ({len(missing)}): {' '.join(missing)}")
    return 1 if (missing and args.strict) else 0


if __name__ == "__main__":
    sys.exit(main())
