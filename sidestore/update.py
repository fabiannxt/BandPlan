#!/usr/bin/env python3
"""Trägt eine neue iPhone-Version in die SideStore-Quelle ein (wird beim Release aufgerufen).

Aufruf: update.py VERSION DATUM GRÖSSE NOTIZEN.md
"""
import json
import sys
from pathlib import Path

version, date, size, notes_file = sys.argv[1], sys.argv[2], int(sys.argv[3]), sys.argv[4]
src = Path(__file__).with_name("source.json")
data = json.loads(src.read_text(encoding="utf-8"))
app = data["apps"][0]
notes = Path(notes_file).read_text(encoding="utf-8").strip()[:3000]
url = f"https://github.com/fabiannxt/BandPlan/releases/download/v{version}/BandPlan-{version}.ipa"
entry = {
    "version": version,
    "buildVersion": version,
    "date": date,
    "localizedDescription": notes,
    "downloadURL": url,
    "size": size,
    "minOSVersion": "15.0",
}
app["versions"] = [entry] + [v for v in app.get("versions", []) if v["version"] != version][:9]
# Ältere SideStore-Versionen lesen diese Felder direkt am App-Eintrag
app.update(version=version, versionDate=date, versionDescription=notes, downloadURL=url, size=size)
src.write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
print(f"SideStore-Quelle: Version {version} eingetragen")
