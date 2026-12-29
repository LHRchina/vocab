#!/usr/bin/env python3
"""Render the PicWords illustrations.

Writes one SVG per word into app/src/main/assets/illustrations/ and, with --sheet, contact
sheets (SVG + PNG via macOS QuickLook) into build/art/ for visual review.

Usage:
    python3 tools/art/build.py                 # write all SVGs
    python3 tools/art/build.py --sheet         # also render contact sheets
    python3 tools/art/build.py --only booming boost --sheet
"""
import argparse
import subprocess
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

from lib import H, W  # noqa: E402
from scenes_podcast import SCENES as PODCAST  # noqa: E402
from scenes_ft import SCENES as FT  # noqa: E402

ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / "app/src/main/assets/illustrations"
SHEETS = ROOT / "build/art"
SCENES = {**PODCAST, **FT}


def wrap(fragment: str) -> str:
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {W} {H}" width="{W}" height="{H}">'
            f"{fragment}</svg>\n")


def contact_sheet(slugs, out: Path, cols=3, tile=500):
    rows = -(-len(slugs) // cols)
    parts = [f'<rect width="{cols * tile}" height="{rows * tile}" fill="#FFFFFF"/>']
    for i, slug in enumerate(slugs):
        x, y = (i % cols) * tile, (i // cols) * tile
        parts.append(f'<g transform="translate({x},{y}) scale({tile / W})">{SCENES[slug]()}</g>')
        parts.append(f'<text x="{x + 12}" y="{y + tile - 14}" font-family="Helvetica" font-size="22" '
                     f'fill="#2B344B" paint-order="stroke" stroke="#FFFFFF" stroke-width="5">{slug}</text>')
    out.write_text(wrap("".join(parts)).replace(f'viewBox="0 0 {W} {H}" width="{W}" height="{H}"',
                                                f'viewBox="0 0 {cols * tile} {rows * tile}" '
                                                f'width="{cols * tile}" height="{rows * tile}"'), encoding="utf-8")


def render_png(svg: Path, size: int):
    subprocess.run(["qlmanage", "-t", "-s", str(size), "-o", str(svg.parent), str(svg)],
                   check=True, capture_output=True)
    produced = svg.with_name(svg.name + ".png")
    target = svg.with_suffix(".png")
    produced.replace(target)
    return target


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--sheet", action="store_true", help="also render contact sheets to build/art")
    ap.add_argument("--only", nargs="*", help="limit to these slugs")
    ap.add_argument("--per-sheet", type=int, default=9)
    args = ap.parse_args()

    slugs = args.only if args.only else list(SCENES)
    unknown = [s for s in slugs if s not in SCENES]
    if unknown:
        print("unknown slugs:", " ".join(unknown))
        return 1

    ASSETS.mkdir(parents=True, exist_ok=True)
    for slug in slugs:
        (ASSETS / f"{slug}.svg").write_text(wrap(SCENES[slug]()), encoding="utf-8")
    print(f"wrote {len(slugs)} illustrations to {ASSETS.relative_to(ROOT)}")

    if args.sheet:
        SHEETS.mkdir(parents=True, exist_ok=True)
        for old in SHEETS.glob("sheet-*"):
            old.unlink()
        chunks = [slugs[i:i + args.per_sheet] for i in range(0, len(slugs), args.per_sheet)]
        for i, chunk in enumerate(chunks, 1):
            svg = SHEETS / f"sheet-{i}.svg"
            contact_sheet(chunk, svg)
            size = 500 * min(3, len(chunk))
            print("rendered", render_png(svg, size).relative_to(ROOT), "-", " ".join(chunk))
    return 0


if __name__ == "__main__":
    sys.exit(main())
