#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright (C) 2026 Dr.Red
"""Static checks for Android resources (runs in CI without the Android SDK).

* every R.string.X used in Kotlin exists in values/strings.xml
* every locale defines exactly the same keys with the same format placeholders
* all XML resources are well-formed
Exit code 1 when something is wrong.
"""
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "app/src/main/res"
SRC = ROOT / "app/src/main/java"
PLACEHOLDER = re.compile(r"%(\d+\$)?[sdf]")


def strings(path: Path) -> dict:
    out = {}
    for el in ET.parse(path).getroot().findall("string"):
        out[el.get("name")] = "".join(el.itertext())
    return out


def placeholders(text: str) -> list:
    # Normalise "%s" and "%1$s" so both spellings compare equal when order is the same.
    return sorted(m.group(0).replace("1$", "").replace("2$", "") for m in PLACEHOLDER.finditer(text))


errors = []

for xml in sorted(RES.rglob("*.xml")) + [ROOT / "app/src/main/AndroidManifest.xml"]:
    try:
        ET.parse(xml)
    except ET.ParseError as e:
        errors.append(f"{xml.relative_to(ROOT)}: not well-formed: {e}")

base = strings(RES / "values/strings.xml")
used = set()
for kt in SRC.rglob("*.kt"):
    used |= set(re.findall(r"R\.string\.([a-z0-9_]+)", kt.read_text(encoding="utf-8")))

for key in sorted(used - base.keys()):
    errors.append(f"R.string.{key} is used in code but missing in values/strings.xml")
for key in sorted(base.keys() - used):
    print(f"note: string '{key}' is not referenced from Kotlin (fine if used from XML)")

for loc in sorted(RES.glob("values-*/strings.xml")):
    other = strings(loc)
    name = loc.parent.name
    for key in sorted(base.keys() - other.keys()):
        errors.append(f"{name}: missing '{key}'")
    for key in sorted(other.keys() - base.keys()):
        errors.append(f"{name}: extra '{key}' not in default locale")
    for key in base.keys() & other.keys():
        if placeholders(base[key]) != placeholders(other[key]):
            errors.append(f"{name}: placeholders differ for '{key}'")

for key, text in base.items():
    if "'" in text and "\\'" not in text:
        errors.append(f"values/strings.xml: unescaped apostrophe in '{key}' (use ’ or \\')")

print(f"{len(base)} strings, {len(used)} used in code, {len(list(RES.glob('values-*/strings.xml')))} extra locale(s)")
if errors:
    print("\n".join("ERROR: " + e for e in errors))
    sys.exit(1)
print("resources OK")
