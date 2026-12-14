#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright (C) 2026 Dr.Red
"""Checks that every link template in catalog/roms.json answers with 2xx/3xx for a real sample codename.

Needs network access. Run it before opening a PR that touches roms.json (it is not part of the offline CI).
usage: python3 tools/check_links.py [codename ...]
"""
import json
import sys
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
catalog = json.loads((ROOT / "catalog/roms.json").read_text(encoding="utf-8"))
samples = sys.argv[1:] or ["shiba", "FP4"]
bad = 0


def probe(url: str) -> str:
    req = urllib.request.Request(url, method="HEAD", headers={"User-Agent": "DroidTravel-linkcheck/0.1"})
    try:
        with urllib.request.urlopen(req, timeout=15) as r:
            return str(r.status)
    except urllib.error.HTTPError as e:
        if e.code in (403, 405, 501):  # some servers reject HEAD: retry with GET
            try:
                with urllib.request.urlopen(urllib.request.Request(url, headers={"User-Agent": "DroidTravel-linkcheck/0.1"}), timeout=15) as r:
                    return str(r.status)
            except urllib.error.HTTPError as e2:
                return str(e2.code)
        return str(e.code)
    except Exception as e:  # noqa: BLE001
        return f"ERR {e}"


for rom in catalog["roms"]:
    urls = {"homepage": rom["homepage"]}
    for key, tpl in (rom.get("links") or {}).items():
        urls[f"links.{key}"] = tpl
    src = rom["source"]
    if src["type"] == "http_probe":
        urls["source.url"] = src["url"]
    if src["type"] == "lineage_api":
        urls["source.apiBase"] = src["apiBase"] + "/devices/{codename}/builds"
    if src["type"] == "static_list":
        urls["source.verifiedFrom"] = src["verifiedFrom"]
    for name, tpl in urls.items():
        for code in (samples if "{codename}" in tpl else samples[:1]):
            url = tpl.replace("{codename}", urllib.parse.quote(code))
            status = probe(url)
            ok = status.isdigit() and 200 <= int(status) < 400
            bad += 0 if ok else 1
            print(f"{'ok ' if ok else 'BAD'} {status:>8}  {rom['id']}.{name}  {url}")

sys.exit(1 if bad else 0)
