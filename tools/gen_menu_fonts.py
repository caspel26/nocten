#!/usr/bin/env python3
"""Writes fabric/common/resources/assets/nocten/font/<face>_m<code>.json: each face rasterised so that one glyph texel
is one screen pixel for body text in the menus. Minecraft samples TrueType glyph sheets with NEAREST filtering, so a
sheet finer or coarser than the screen drops or doubles texels (uneven stems). The menu's physical pixels per unit is
clamp(guiScale * 0.75, 4/3, 3) * Menu size, and body text is 8/9.5 of the face's size, so the sheet needs an
oversample of ppu * 8/9.5. `code` is that value in sixteenths. The same table is built in Ui.menuCodes()."""
import json, pathlib

FONT = pathlib.Path(__file__).resolve().parent.parent / "fabric/common/resources/assets/nocten/font"
BASES = [4 / 3, 1.5, 2.25, 3.0]
SIZES = [0.85, 1.0, 1.25, 1.5]
BODY = 8 / 9.5
FACES = ["ui", "strong", "title", "names"]

codes = sorted({round(b * s * BODY * 16) for b in BASES for s in SIZES})
for old in FONT.glob("*_m[0-9]*.json"):
    old.unlink()
for face in FACES:
    tpl = json.loads((FONT / f"{face}_o3.json").read_text())
    for c in codes:
        d = json.loads(json.dumps(tpl))
        for p in d["providers"]:
            if p["type"] == "ttf":
                p["oversample"] = c / 16
        (FONT / f"{face}_m{c}.json").write_text(json.dumps(d, indent="\t") + "\n")
print(codes)
