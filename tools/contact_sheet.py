# /// script
# dependencies = ["pillow"]
# ///
"""Tiles the client game test's motion frames into one contact sheet per sequence.

The game test (NoctenClientGameTest.motion) freezes Nocten's animation clock, steps it by exact milliseconds and saves
one real framebuffer capture per step: <index>_motion-<sequence>-<ms>.png. This script crops each frame to the part
that moves, labels it with its time and lays the frames out left to right, top to bottom.

Run: uv run tools/contact_sheet.py fabric/v26_4/build/run/clientGameTest/screenshots docs/assets/ingame/motion
"""
import re, sys
from collections import defaultdict
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

# crop boxes as fractions of the frame (left, top, right, bottom), and the width of one tile in the sheet
HUD = ((0.27, 0.70, 0.73, 1.0), 560)
LEFT = ((0.0, 0.0, 0.5, 1.0), 400)
FULL = ((0.0, 0.0, 1.0, 1.0), 520)
CROPS = {
    "slot": HUD, "lines": HUD, "retract": HUD, "levelup": HUD, "pickup": HUD, "heartbeat": HUD, "heal": HUD, "settle": HUD,
    "rail-in": LEFT, "rail-move": ((0.0, 0.0, 0.32, 0.6), 360), "rail-out": LEFT, "theme": LEFT, "theme-base": LEFT,
    "theme-back": LEFT, "settings-in": FULL, "toggle": ((0.15, 0.06, 0.68, 0.36), 520), "toggle-back": ((0.15, 0.06, 0.68, 0.36), 520),
    "intro": FULL, "intro-out": FULL,
    # quality-of-life signals (NoctenClientGameTest.signals)
    "durability-low": ((0.38, 0.80, 0.52, 0.97), 300), "durability-critical": ((0.38, 0.80, 0.52, 0.97), 300),
    "rare": ((0.25, 0.76, 0.75, 0.99), 560), "hit": HUD, "vignette": FULL, "vignette-reduced": FULL, "vignette-contrast": FULL,
    "direction-left": FULL, "direction-right": FULL, "direction-behind": FULL, "direction-ahead": FULL, "direction-reduced": FULL,
    "pills": ((0.30, 0.0, 1.0, 1.0), 560), "record-out": FULL, "record-in": FULL,
    # minimap (NoctenClientGameTest.minimap): the map in the top right while turning, and its three zooms
    "map-turn": ((0.855, 0.0, 1.0, 0.235), 300), "map-zoom": ((0.855, 0.0, 1.0, 0.235), 300),
}
# what the number in a frame's name means: milliseconds, unless the sequence steps something else
LABELS = {"map-turn": "yaw {}°", "map-zoom": "zoom {}×"}
NAME = re.compile(r"^\d+_motion-(?P<seq>.+)-(?P<ms>\d{4})\.png$")


def font(size):
    for p in ("/usr/share/fonts/TTF/DejaVuSans.ttf", "/usr/share/fonts/dejavu/DejaVuSans.ttf", "/usr/share/fonts/noto/NotoSans-Regular.ttf"):
        if Path(p).exists():
            return ImageFont.truetype(p, size)
    return ImageFont.load_default()


def crop_for(seq):
    if seq in CROPS:
        return CROPS[seq]
    base = re.sub(r"-\d+x\d+$", "", seq)  # e.g. slot-1280x720 uses the slot crop
    return CROPS.get(base, FULL)


def sheet(seq, frames, out_dir, cols=5):
    (box, tile_w), = [crop_for(seq)]
    label_font, title_font = font(15), font(19)
    tiles = []
    for ms, path in frames:
        im = Image.open(path).convert("RGB")
        w, h = im.size
        c = im.crop((round(box[0] * w), round(box[1] * h), round(box[2] * w), round(box[3] * h)))
        c = c.resize((tile_w, round(c.height * tile_w / c.width)), Image.LANCZOS)
        tiles.append((ms, c))
    th = tiles[0][1].height
    cols = min(cols, len(tiles))
    rows = (len(tiles) + cols - 1) // cols
    pad, head, cap = 10, 34, 22
    W = cols * tile_w + (cols + 1) * pad
    H = head + rows * (th + cap) + (rows + 1) * pad
    img = Image.new("RGB", (W, H), (18, 16, 26))
    d = ImageDraw.Draw(img)
    what = "real captures, player turned between frames" if seq == "map-turn" else "real captures, zoom changed between frames" if seq == "map-zoom" \
        else "real captures, animation clock stepped"
    d.text((pad, 8), f"{seq}  ({len(tiles)} frames, {what})", fill=(241, 233, 255), font=title_font)
    for i, (ms, t) in enumerate(tiles):
        x = pad + (i % cols) * (tile_w + pad)
        y = head + pad + (i // cols) * (th + cap + pad)
        img.paste(t, (x, y + cap))
        d.text((x, y + 2), LABELS[seq].format(ms) if seq in LABELS else f"+{ms} ms", fill=(185, 160, 231), font=label_font)
    out = out_dir / f"{seq}.jpg"
    img.save(out, quality=88)
    return out


def main():
    src, out_dir = Path(sys.argv[1]), Path(sys.argv[2])
    out_dir.mkdir(parents=True, exist_ok=True)
    seqs = defaultdict(list)
    for p in sorted(src.iterdir()):
        m = NAME.match(p.name)
        if m:
            seqs[m["seq"]].append((int(m["ms"]), p))
    for seq, frames in sorted(seqs.items()):
        frames.sort()
        print(sheet(seq, frames, out_dir))


if __name__ == "__main__":
    main()
