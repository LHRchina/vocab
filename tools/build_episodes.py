#!/usr/bin/env python3
"""Build the bundled listening episodes (app/src/main/assets/episodes/*.json) from transcripts or SRT files.

A transcript is the markdown written after speech recognition. Its timed section has one line per
utterance, with a start and end time, the speaker and what was said:
    **[0:02.750 – 0:07.975] A:** Hello English learners and welcome to English podcast.

The title comes from the first heading and the series from the "系列" line of the same file. An SRT file
carries neither, so its title and series are written in EPISODES; either way the cues are [start, end,
speaker, text] in milliseconds.

The audio is not copied here: encode it next to the JSON as <key>.mp3, e.g.
    ffmpeg -i in.mp3 -ac 1 -b:a 64k app/src/main/assets/episodes/<key>.mp3

Usage:
    python3 tools/build_episodes.py [--source-dir DIR] [--out-dir DIR]
"""

import argparse
import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]

# episode key -> (source file, builtin key of the deck whose words come from the episode or None,
#                 title and series when the source file has none, as an SRT file does not)
EPISODES = [
    ("podcast_p01", "BV11PWt62ETn_p01_transcript.md", "podcast_p01", None),
    ("ft_cognition", "BV1AnypzPET3_transcript.md", "ft_cognition", None),
    ("bbc_news_20261203", "BV1uJkqzVEDG/subtitles.srt", None, ("BBC News 2026-12-03", "英语半小时磨耳朵")),
]

TIMED_LINE = re.compile(r"^\s*(?:\*\*)?\[([^\]]+?)\s*[–—]\s*([^\]]+?)\]\s*\**\s*(.*)$")
TITLE = re.compile(r"^#\s+(.+?)\s*(?:—\s*文字稿)?\s*$")
SERIES = re.compile(r"^-\s*\*\*系列\*\*[：:]\s*(.+?)\s*$")
SPEAKER = re.compile(r"^([A-Za-z][A-Za-z0-9 ._&+_-]{0,23})[:：]\s*(.+)$")
SRT_STAMP = re.compile(r"(\d+):(\d+):(\d+)[,.](\d+)")


def milliseconds(stamp: str) -> int:
    """'0:02.750' or '00:00.00' -> 2750 or 0; the fraction may have one to three digits."""
    parts = stamp.strip().split(":")
    seconds = float(parts[-1])
    minutes = int(parts[-2]) if len(parts) > 1 else 0
    hours = int(parts[-3]) if len(parts) > 2 else 0
    return round(((hours * 60 + minutes) * 60 + seconds) * 1000)


def srt_milliseconds(stamp):
    """The four groups of an SRT_STAMP match (hours, minutes, seconds, fraction) -> milliseconds."""
    return (int(stamp[0]) * 3600 + int(stamp[1]) * 60 + int(stamp[2])) * 1000 + int(stamp[3].ljust(3, "0"))


def load_srt(path: Path):
    """The cues of an SRT file; a cue's lines are joined, as there is no speaker to tell apart."""
    cues = []
    for block in re.split(r"\n\s*\n", path.read_text(encoding="utf-8-sig").strip()):
        lines = block.splitlines()
        timing = next((i for i, line in enumerate(lines) if "-->" in line), None)
        if timing is None:
            continue
        stamps = [SRT_STAMP.search(part) for part in lines[timing].split("-->")]
        text = " ".join(line.strip() for line in lines[timing + 1:] if line.strip())
        if None in stamps or not text:
            continue
        cues.append([srt_milliseconds(stamps[0].groups()), srt_milliseconds(stamps[1].groups()), "", text])
    return cues


def load_episode(path: Path, title: str = "", series: str = ""):
    if path.suffix.lower() == ".srt":
        cues = load_srt(path)
    else:
        cues = []
        for raw in path.read_text(encoding="utf-8").splitlines():
            heading = TITLE.match(raw)
            if heading and not title:
                title = heading.group(1)
            meta = SERIES.match(raw)
            if meta:
                series = meta.group(1)
            line = TIMED_LINE.match(raw)
            if not line:
                continue
            start, end, rest = line.groups()
            rest = rest.replace("**", " ").strip()
            speaker, text = "", rest
            named = SPEAKER.match(rest)
            if named:
                speaker, text = named.group(1).strip(), named.group(2)
            text = re.sub(r"\s+", " ", text).strip()
            if text:
                cues.append([milliseconds(start), milliseconds(end), speaker, text])
    if not title or not cues:
        raise ValueError(f"{path.name}: no title or no timed lines found")
    cues.sort(key=lambda c: c[0])
    for cue, following in zip(cues, cues[1:]):
        if cue[1] < cue[0] or cue[1] > following[0]:
            # An end before the next start keeps every moment in at most one line.
            cue[1] = max(cue[0], min(cue[1], following[0]))
    return title, series, cues


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--source-dir", default=str(ROOT.parent / "audio_transcripts"))
    ap.add_argument("--out-dir", default=str(ROOT / "app/src/main/assets/episodes"))
    args = ap.parse_args()

    out_dir = Path(args.out_dir)
    out_dir.mkdir(parents=True, exist_ok=True)
    for key, filename, deck_key, names in EPISODES:
        title, series, cues = load_episode(Path(args.source_dir) / filename, *(names or ("", "")))
        episode = {
            "key": key,
            "title": title,
            "series": series,
            "audio": f"asset://episodes/{key}.mp3",
            "deckKey": deck_key,
            "cues": cues,
        }
        out = out_dir / f"{key}.json"
        out.write_text(json.dumps(episode, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")
        print(f"wrote {out.relative_to(ROOT)}: {len(cues)} lines, {cues[-1][1] / 1000:.0f} s")
        print(f"  {title} — {series}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
