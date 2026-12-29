#!/usr/bin/env python3
"""Refresh docs/assets/ingame from a client game test run.

usage: tools/sync_screens.py fabric/v26_4/build/run/clientGameTest/screenshots [--dry]
Every image already under docs/assets/ingame is replaced by the newest capture with the matching name
(inventory/x <- inventory-x, minimap/x <- map-x, resolutions/x <- res-x, signals/x <- signal-x). Captures with no matching asset are listed, not added.
"""
import re, subprocess, sys
from pathlib import Path

src = Path(sys.argv[1]); dry = "--dry" in sys.argv
dst = Path("docs/assets/ingame")
shots = {}
for f in sorted(src.glob("*.png")):
    shots[re.sub(r"^\d+_", "", f.stem)] = f  # later captures win
used, missing = set(), []
for a in sorted(dst.rglob("*")):
    if a.suffix not in (".jpg", ".png") or a.stem.startswith(("font-", "hero-")) or a.parent.name == "motion":
        continue
    rel = a.relative_to(dst).with_suffix("")
    cands = [str(rel).replace("/", "-")]
    if rel.parts[0] == "minimap": cands.insert(0, "map-" + "-".join(rel.parts[1:]))
    if rel.parts[0] == "inventory": cands.insert(0, "inventory-" + "-".join(rel.parts[1:]))
    if rel.parts[0] == "resolutions": cands.insert(0, "res-" + rel.name)
    if rel.parts[0] == "signals": cands.insert(0, "signal-" + rel.name)
    if rel.parts[0] == "spacing": cands.insert(0, "spacing-" + rel.name)
    cands.append(rel.name)
    s = next((shots[c] for c in cands if c in shots), None)
    if s is None: missing.append(str(a)); continue
    used.add(s.stem)
    if dry: continue
    if a.suffix == ".jpg": subprocess.run(["magick", str(s), "-quality", "88", str(a)], check=True)
    else: subprocess.run(["magick", str(s), str(a)], check=True)
print("no capture for:", *missing, sep="\n  ")
