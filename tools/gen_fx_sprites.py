# /// script
# dependencies = ["pillow"]
# ///
"""Generates the light sprites of Nocten's impact pass: white, soft shapes that the mod tints and layers at draw time
(glows around the thread and the node, the travelling shimmer, the menu aurora). No new shader pipeline: everything is
a tinted GUI sprite. The mark is not drawn here: tools/gen_brand_marks.py writes it from the vector masters.
Run: uv run tools/gen_fx_sprites.py"""
import math
from pathlib import Path
from PIL import Image, ImageDraw, ImageFilter

OUT = Path(__file__).resolve().parent.parent / "fabric/common/resources/assets/nocten/textures/gui/sprites"

def white(alpha):
    img = Image.new("RGBA", alpha.size, (255, 255, 255, 0)); img.putalpha(alpha); return img

def glow(n=64, sigma=0.36):
    a = Image.new("L", (n, n), 0); px = a.load(); c = (n - 1) / 2
    for y in range(n):
        for x in range(n):
            r = math.hypot(x - c, y - c) / (n / 2)
            v = math.exp(-(r * r) / (2 * sigma * sigma)) * max(0.0, 1 - r) ** 0.5 if r < 1 else 0
            px[x, y] = round(255 * v)
    return white(a)

def glow_line(w=16, h=32, sigma=0.28):
    a = Image.new("L", (w, h), 0); px = a.load(); c = (h - 1) / 2
    for y in range(h):
        r = abs(y - c) / (h / 2)
        v = math.exp(-(r * r) / (2 * sigma * sigma)) * max(0.0, 1 - r) ** 0.5
        for x in range(w): px[x, y] = round(255 * v)
    return white(a)

def glow_diamond(n=128, inner=0.56, blur=8):
    a = Image.new("L", (n, n), 0); d = ImageDraw.Draw(a); c = n / 2; r = n * inner / 2
    d.polygon([(c, c - r), (c + r, c), (c, c + r), (c - r, c)], fill=255)
    return white(a.filter(ImageFilter.GaussianBlur(blur)))

glow().save(OUT / "glow.png")
glow_line().save(OUT / "glow_line.png")
glow_diamond().save(OUT / "glow_diamond.png")
print("written to", OUT)
