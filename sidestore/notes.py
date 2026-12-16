#!/usr/bin/env python3
"""Änderungen für die iPhone-Version VERSION: alle CHANGELOG-Abschnitte von VERSION bis
ausschließlich der letzten iPhone-Version (aus source.json). So sieht man auf dem iPhone
alles, was seit dem letzten iPhone-Update dazugekommen ist.

Aufruf: notes.py VERSION
"""
import json
import re
import sys
from pathlib import Path

version = sys.argv[1]
root = Path(__file__).resolve().parent.parent
source = json.loads((root / "sidestore" / "source.json").read_text(encoding="utf-8"))
last = source["apps"][0].get("version", "")
text = (root / "CHANGELOG.md").read_text(encoding="utf-8")

out, taking = [], False
for block in re.split(r"(?m)^(?=## )", text):
    m = re.match(r"## (\S+)", block)
    if not m:
        continue
    v = m.group(1)
    if v == version:
        taking = True
    elif taking and v == last:
        break
    if taking:
        # Nur die Kurzfassung jeder Version, sonst wird es zu lang
        short = block.split("Einzelheiten:")[0].strip()
        out.append(short)
print("\n\n".join(out) if out else "Siehe CHANGELOG.md")
