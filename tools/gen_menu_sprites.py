# /// script
# dependencies = ["pillow"]
# ///
"""Generates the menu sprites of the selector pass: the line icons that help the menus scan (pause rail entries,
Settings pages, Theme tabs, server cards) and the soft backlight that marks the focused entry.
Icons follow brand/modules: white, rounded line strokes on a 24-unit grid, diamonds as the only ornament; the mod
tints them at draw time (about 60% ink, brighter with focus).
Run: uv run tools/gen_menu_sprites.py   (writes into fabric/common/resources/assets/nocten/textures/gui/sprites)"""
import math
from pathlib import Path
from PIL import Image, ImageDraw

OUT = Path(__file__).resolve().parent.parent / "fabric/common/resources/assets/nocten/textures/gui/sprites"
N = 96          # output size, as the brand module icons
SS = 4          # supersampling
U = N * SS / 24  # pixels per grid unit while drawing
STROKE = 1.75    # line weight in grid units (the module icons are about 1.6 to 1.9)


def white(alpha):
    img = Image.new("RGBA", alpha.size, (255, 255, 255, 0)); img.putalpha(alpha); return img


class Pen:
    def __init__(self):
        self.img = Image.new("L", (N * SS, N * SS), 0)
        self.d = ImageDraw.Draw(self.img)

    def p(self, x, y): return (x * U, y * U)

    def dot(self, x, y, r):
        cx, cy = self.p(x, y); rr = r * U
        self.d.ellipse([cx - rr, cy - rr, cx + rr, cy + rr], fill=255)

    def line(self, *pts, w=STROKE, closed=False):
        pts = list(pts) + ([pts[0]] if closed else [])
        self.d.line([self.p(*q) for q in pts], fill=255, width=round(w * U), joint="curve")
        for q in pts: self.dot(*q, w / 2)  # round caps and joints

    def circle(self, x, y, r, w=STROKE):
        cx, cy = self.p(x, y); rr = r * U
        self.d.ellipse([cx - rr, cy - rr, cx + rr, cy + rr], outline=255, width=round(w * U))

    def ellipse(self, x0, y0, x1, y1, w=STROKE):
        self.d.ellipse([*self.p(x0, y0), *self.p(x1, y1)], outline=255, width=round(w * U))

    def rrect(self, x0, y0, x1, y1, r, w=STROKE, fill=False):
        self.d.rounded_rectangle([*self.p(x0, y0), *self.p(x1, y1)], radius=r * U, outline=255,
                                 width=round(w * U), fill=255 if fill else None)

    def diamond(self, x, y, h, w=STROKE, fill=False):
        pts = [(x, y - h), (x + h, y), (x, y + h), (x - h, y)]
        if fill: self.d.polygon([self.p(*q) for q in pts], fill=255)
        else: self.line(*pts, w=w, closed=True)

    def arc(self, x, y, r, a0, a1, w=STROKE, steps=24):
        pts = [(x + r * math.cos(math.radians(a0 + (a1 - a0) * i / steps)),
                y + r * math.sin(math.radians(a0 + (a1 - a0) * i / steps))) for i in range(steps + 1)]
        self.line(*pts, w=w)

    def save(self, name):
        white(self.img.resize((N, N), Image.LANCZOS)).save(OUT / f"icon_{name}.png")


def icon(name):
    def wrap(fn):
        pen = Pen(); fn(pen); pen.save(name); return fn
    return wrap


@icon("back")
def _(p):
    p.line((19.5, 12), (5, 12)); p.line((10.5, 6.5), (5, 12), (10.5, 17.5))

@icon("settings")
def _(p):
    p.circle(12, 12, 6.4, w=2.0)
    for k in range(8):
        a = math.radians(k * 45)
        p.line((12 + 6.4 * math.cos(a), 12 + 6.4 * math.sin(a)), (12 + 8.6 * math.cos(a), 12 + 8.6 * math.sin(a)), w=3.0)
    p.diamond(12, 12, 2.3, fill=True)

@icon("waypoints")
def _(p):
    p.diamond(12, 9, 6.2); p.line((12, 15.6), (12, 20.5)); p.line((8.5, 20.5), (15.5, 20.5))
    p.diamond(12, 9, 1.9, fill=True)

@icon("social")
def _(p):
    p.circle(9, 7.4, 3.1); p.arc(9, 20, 6, 180, 360)
    p.circle(17, 8.6, 2.4); p.arc(17, 19.6, 4.8, 250, 360)

@icon("mods")
def _(p):
    for (x, y) in [(6.4, 12), (12, 6.4), (17.6, 12), (12, 17.6)]: p.diamond(x, y, 3.3, w=1.5)
    p.diamond(12, 6.4, 1.3, fill=True)

@icon("options")
def _(p):
    p.rrect(2.8, 6.8, 21.2, 17.2, 5.2); p.dot(15.9, 12, 2.9)

@icon("advancements")
def _(p):
    pts = []
    for k in range(10):
        a = math.radians(-90 + k * 36); r = 9.3 if k % 2 == 0 else 4.1
        pts.append((12 + r * math.cos(a), 12.8 + r * math.sin(a)))
    p.line(*pts, closed=True, w=1.6)

@icon("stats")
def _(p):
    p.line((6, 19.5), (6, 13)); p.line((12, 19.5), (12, 5.5)); p.line((18, 19.5), (18, 10))
    p.line((3, 21.6), (21, 21.6), w=1.2)

@icon("quit")
def _(p):
    p.line((11, 4), (5, 4), (5, 20), (11, 20)); p.line((10, 12), (20, 12)); p.line((16, 8), (20, 12), (16, 16))

@icon("world")
def _(p):
    p.circle(12, 12, 9); p.ellipse(8, 3, 16, 21); p.line((3.4, 12), (20.6, 12), w=1.4)

@icon("map")
def _(p):
    p.line((3, 6.5), (9, 4), (15, 6.5), (21, 4), (21, 17.5), (15, 20), (9, 17.5), (3, 20), closed=True, w=1.6)
    p.line((9, 4), (9, 17.5), w=1.3); p.line((15, 6.5), (15, 20), w=1.3)

@icon("keys")
def _(p):
    p.rrect(2.6, 5, 21.4, 19, 3.2)
    for x in (7.6, 12, 16.4): p.dot(x, 10, 1.25)
    p.line((7.5, 14.6), (16.5, 14.6), w=1.6)

@icon("access")
def _(p):
    p.dot(12, 4.6, 2.3); p.line((4.5, 9), (19.5, 9)); p.line((12, 9), (12, 14.2))
    p.line((12, 14.2), (8, 20.6)); p.line((12, 14.2), (16, 20.6))

@icon("server")
def _(p):
    p.rrect(3.5, 3.8, 20.5, 11, 2.2); p.rrect(3.5, 13, 20.5, 20.2, 2.2)
    p.diamond(7.6, 7.4, 1.6, fill=True); p.diamond(7.6, 16.6, 1.6, fill=True)

@icon("material")
def _(p):
    p.rrect(3.5, 3.5, 20.5, 20.5, 3.4); p.line((8, 14.5), (14.5, 8), w=1.5); p.line((11, 17), (17, 11), w=1.5)

@icon("shape")
def _(p):
    p.rrect(3, 9, 15, 21, 3.6); p.diamond(15.6, 8.4, 5.6)

@icon("type")
def _(p):
    p.line((5, 7), (5, 4.5), (19, 4.5), (19, 7)); p.line((12, 4.5), (12, 19.5)); p.line((8.6, 19.5), (15.4, 19.5))

@icon("menu")
def _(p):
    # the Nocten menu: its rail with the selector diamond on it, and three entries
    p.line((5, 3.5), (5, 20.5)); p.diamond(5, 7.5, 2.4, fill=True)
    p.line((10, 7.5), (19.5, 7.5)); p.line((10, 12), (17, 12)); p.line((10, 16.5), (18.5, 16.5))

@icon("motion")
def _(p):
    pts = [(3 + 18 * i / 40, 12 - 4.6 * math.sin(i / 40 * 2 * math.pi)) for i in range(41)]
    p.line(*pts); p.diamond(21, 12, 1.6, fill=True)

@icon("clock")
def _(p):
    p.circle(12, 12, 8.8); p.line((12, 12), (12, 6.8)); p.line((12, 12), (15.6, 14.2))

@icon("dot")
def _(p):
    p.diamond(12, 12, 4.8)

@icon("feedback")
def _(p):
    p.line((5.5, 4), (18.5, 4), (21, 6.5), (21, 13.5), (18.5, 16), (11.5, 16), (7, 20.5), (7, 16), (5.5, 16), (3, 13.5), (3, 6.5), closed=True)

@icon("report")
def _(p):
    p.line((6, 21), (6, 3.6)); p.line((6, 4), (18.5, 4), (15.5, 8), (18.5, 12), (6, 12), w=1.6)

@icon("lan")
def _(p):
    p.rrect(8.5, 2.8, 15.5, 8.8, 1.6); p.line((12, 8.8), (12, 13)); p.line((5, 16), (5, 13), (19, 13), (19, 16))
    p.rrect(2, 16, 8, 21.2, 1.4); p.rrect(16, 16, 22, 21.2, 1.4)


def backlight(w=128, h=32):
    """The selector's light: brightest a little in from the left, falling off softly to the right and at the top and
    bottom, so it reads as light leaking from behind the text, never as a bar. Stretched, not sliced."""
    a = Image.new("L", (w, h), 0); px = a.load()
    for x in range(w):
        u = (x + 0.5) / w
        rise = min(1.0, u / 0.16); rise = rise * rise * (3 - 2 * rise)
        fall = (1 - u) ** 1.5
        hx = rise * fall
        for y in range(h):
            r = abs((y + 0.5) / h - 0.5) * 2
            v = math.exp(-(r * r) / (2 * 0.34 * 0.34)) * max(0.0, 1 - r) ** 0.6
            px[x, y] = round(255 * hx * v)
    return white(a)


backlight().save(OUT / "backlight.png")
print("menu sprites written to", OUT)
