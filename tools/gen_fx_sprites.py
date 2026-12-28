# /// script
# dependencies = ["pillow"]
# ///
"""Generates the light sprites of Nocten's impact pass: white, soft shapes that the mod tints and layers at draw time
(glows around the thread and the node, the travelling shimmer, the menu aurora) and the three parts of the Axis mark
that the introduction draws one after the other. No new shader pipeline: everything is a tinted GUI sprite.
Run: uv run tools/gen_fx_sprites.py   (needs rsvg-convert for the mark parts)"""
import math, subprocess, tempfile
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

def mark_parts():
    # The Axis mark (brand/marks), split into its arcs, its diamond and its base so the introduction can draw them in turn.
    arcs = '<path d="M12.283 56.631A38 38 0 0 1 47.614 14.075L43.184 28.988A24 24 0 0 0 26.058 50.326Z"/>' \
           '<path transform="translate(100 0) scale(-1 1)" d="M12.283 56.631A38 38 0 0 1 47.614 14.075L43.184 28.988A24 24 0 0 0 26.058 50.326Z"/>'
    parts = {"mark_arcs": arcs, "mark_core": '<path d="M50 32.5l12.5 12.5L50 57.5 37.5 45Z"/>',
             "mark_base": '<path d="M13 66Q50 71.6 87 66L85 70.5Q50 76.1 15 70.5Z"/>'}
    with tempfile.TemporaryDirectory() as tmp:
        for name, body in parts.items():
            svg = Path(tmp) / f"{name}.svg"
            svg.write_text(f'<svg xmlns="http://www.w3.org/2000/svg" width="256" height="256" viewBox="0 0 100 100" fill="#FFFFFF">{body}</svg>')
            subprocess.run(["rsvg-convert", "-w", "256", "-h", "256", "-o", str(OUT / f"{name}.png"), str(svg)], check=True)

glow().save(OUT / "glow.png")
glow_line().save(OUT / "glow_line.png")
glow_diamond().save(OUT / "glow_diamond.png")
mark_parts()
print("written to", OUT)
