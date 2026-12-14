#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright (C) 2026 Dr.Red
"""Builds catalog/lineage_devices.json from a checkout of github.com/LineageOS/lineage_wiki.

usage: gen_lineage_index.py <path-to-lineage_wiki-checkout> <output.json> <YYYY-MM-DD>

Devices with several variant files (e.g. A6020_variant1.yml) are merged by codename.
`lastBranch` is the last OFFICIAL LineageOS branch for the device: old values (14.1, 17.1) mean "abandoned".
Requires: pip install pyyaml
"""
import sys, json, glob, os, yaml
src = sys.argv[1]; out = sys.argv[2]; stamp = sys.argv[3]
devs = {}
for f in sorted(glob.glob(os.path.join(src, '_data/devices/*.yml'))):
    d = yaml.safe_load(open(f, encoding='utf-8'))
    if not d or 'codename' not in d: continue
    code = str(d['codename'])
    e = devs.setdefault(code, {'codename': code, 'vendor': d.get('vendor',''), 'name': str(d.get('name','')), 'models': [], 'lastBranch': None, 'installMethod': None, 'isAB': None})
    for m in (d.get('models') or []):
        m = str(m)
        if m not in e['models']: e['models'].append(m)
    if d.get('current_branch') is not None:
        e['lastBranch'] = str(d['current_branch'])
    if d.get('install_method'): e['installMethod'] = str(d['install_method'])
    if d.get('is_ab_device') is not None: e['isAB'] = bool(d['is_ab_device'])
    if e['name'] == '' : e['name'] = str(d.get('name',''))
arr = sorted(devs.values(), key=lambda x: x['codename'].lower())
for e in arr:
    e['models'].sort()
    if e['lastBranch'] is None: del e['lastBranch']
    if e['installMethod'] is None: del e['installMethod']
    if e['isAB'] is None: del e['isAB']
    if not e['models']: del e['models']
json.dump({'schemaVersion': 1, 'source': 'LineageOS Wiki (github.com/LineageOS/lineage_wiki)', 'generated': stamp, 'devices': arr}, open(out, 'w', encoding='utf-8'), ensure_ascii=False, separators=(',', ':'))
print(len(arr), 'devices;', sum(1 for e in arr if 'lastBranch' in e), 'with current branch;', sum(1 for e in arr if 'models' in e), 'with models')
