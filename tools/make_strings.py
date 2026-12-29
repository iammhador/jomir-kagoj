"""Writes both strings.xml files from strings.txt (name|Bangla|English), so no text can be missing in one language."""
import re, sys
from pathlib import Path
from xml.sax.saxutils import escape
here = Path(__file__).parent; app = here.parent / "app/src/main"
rows = [l.split("|") for l in (here / "strings.txt").read_text(encoding="utf-8").splitlines() if l.strip()]
assert all(len(r) == 3 for r in rows), [r for r in rows if len(r) != 3]
names = [r[0] for r in rows]; assert len(names) == len(set(names)), [n for n in names if names.count(n) > 1]
for n, bn, en in rows: assert sorted(re.findall(r"%\d\$s", bn)) == sorted(re.findall(r"%\d\$s", en)), n
for n, bn, en in rows:
    for t in (bn, en):
        rest = re.sub(r"%\d\$s", "", t)
        assert "%" not in rest or "%1$s" not in t, f"{n}: a lone % beside %1$s crashes the app"
        assert '"' not in t and not re.search(r"(?<!\\)'", t), f"{n}: write \\' for an apostrophe and “ ” for quotes"
used = set()
for f in list(app.rglob("*.kt")) + list(app.rglob("*.xml")):
    if f.name != "strings.xml": used |= set(re.findall(r"(?:R\.string\.|@string/)(\w+)", f.read_text(encoding="utf-8")))
print("missing:", sorted(used - set(names)), "unused:", sorted(set(names) - used))
for col, d in ((1, "values"), (2, "values-en")):
    p = app / "res" / d; p.mkdir(exist_ok=True)
    (p / "strings.xml").write_text('<?xml version="1.0" encoding="utf-8"?>\n<!-- Made by tools/make_strings.py from tools/strings.txt. Change that file, not this one. -->\n<resources>\n' + "".join(f'    <string name="{r[0]}">{escape(r[col])}</string>\n' for r in rows) + "</resources>\n", encoding="utf-8")
sys.exit(bool(used - set(names)))
