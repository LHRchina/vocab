"""Assemble shared learning resources without modifying the Android project."""
from pathlib import Path
import json
import shutil
import sys
import xml.etree.ElementTree as ET

root = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(root / "tools"))
from build_vocab import load_deck

main = root / "app/src/main"
assets = main / "assets"
out = Path(sys.argv[1])
out.mkdir(exist_ok=True, parents=True)
data = json.loads((assets / "vocab.json").read_text(encoding="utf-8"))
for deck in data["decks"]:
    for word in deck["words"]:
        assert (assets / "illustrations" / (word["illustration"] + ".svg")).is_file()
extra = root / "podcast_notes/Hard-Fork-C1.tsv"
if extra.exists():
    words = load_deck(extra)
    for word in words:
        word["illustration"] = ""
    data["decks"].append(dict(name="Hard Fork · C1+", key="hard_fork", words=words))
(out / "vocab.json").write_text(json.dumps(data, ensure_ascii=False), encoding="utf-8")
for group in ("episodes", "illustrations"):
    for f in (assets / group).iterdir():
        if f.suffix in (".json", ".mp3", ".svg"):
            (out / group).mkdir(exist_ok=True)
            shutil.copyfile(f, out / group / f.name)

# Use the app's existing launcher artwork on a macOS icon background.
android = "{http://schemas.android.com/apk/res/android}"
paths = ET.parse(main / "res/drawable/ic_launcher_foreground.xml").getroot()
svg = ['<svg xmlns="http://www.w3.org/2000/svg" width="1024" height="1024" viewBox="0 0 108 108">',
       '<defs><linearGradient id="bg" x2="0" y2="1"><stop stop-color="#8382ff"/><stop offset="1" stop-color="#4640bf"/></linearGradient></defs>',
       '<rect x="8" y="8" width="92" height="92" rx="21" fill="url(#bg)"/>']
for item in paths:
    svg.append('<path fill="{}" d="{}"/>'.format(item.attrib[android+"fillColor"], item.attrib[android+"pathData"]))
svg.append("</svg>")
Path("build/icon.svg").write_text("".join(svg))
print("Bundled", len(data["decks"]), "decks,", sum(len(d["words"]) for d in data["decks"]), "cards")
