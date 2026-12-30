# /// script
# dependencies = ["pillow"]
# ///
"""Generates the pixel art of the world entry title card (Settings > HUD > World entry title: Full).

One sheet, textures/gui/world_entry/sheet.png, drawn pixel by pixel with small palettes. WorldEntryTitle uploads it
once into its own texture and draws it with nearest sampling at a whole number of screen pixels per art pixel, so the
pixels stay crisp at every window size (the GUI sprite atlas would smooth them).

The art has no backdrop: every pixel outside a silhouette is fully transparent, and the card draws it straight over
the world. Each scene is a canvas of W x H that surrounds the title: low ground and small things in the middle, under
the words (the CENTRE columns stay below row CLEAR), and tall things (trees, spires, peaks, cacti, pillars) rising on
both sides, so the art frames the name instead of sitting under it. The canvas ends are not faded here: the card
fades them at run time, wherever the screen's width cuts the canvas.

Layout (the Java side, WorldEntryTitle.Art, uses the same numbers):
  scenes   SCENES below, in order; each is three layers of W x H stacked from y = 0: far, near, ground. The card
           builds them in that order: the ground grows out from the middle column by column, then the far and the
           near layers rise row by row (the cave's ceiling grows down instead).
  sprites  in the row at y = SPRITE_Y, at the rectangles of SPRITES below (sun, moon, ghasts, dragon, islands, cloud).

Everything is generic and drawn here: no trademarked shapes, no copied art. Run: uv run tools/gen_world_entry_sprites.py
"""
import math, random
from pathlib import Path
from PIL import Image

OUT = Path(__file__).resolve().parent.parent / "fabric/common/resources/assets/nocten/textures/gui/world_entry"
W, H = 384, 72
MID = W // 2
GROUND = 63      # the ground layer's top row (rows GROUND .. H)
CLEAR = 57       # in the middle columns nothing but the ground rises above this row: the name stands there
CENTRE = 104     # half the width of the middle (the longest name is about 200 art pixels wide)
SCENES = ["forest_day", "forest_night", "plains", "desert", "snow", "ocean", "nether", "end", "cave", "mushroom"]
SPRITE_Y = len(SCENES) * 3 * H
SPRITES = {"sun": (0, 24, 24), "moon": (24, 20, 20), "ghast": (48, 20, 22), "ghast_small": (72, 12, 14),
           "dragon": (88, 56, 22), "island": (148, 48, 24), "island_small": (200, 28, 14), "cloud": (232, 40, 10)}
SHEET_H = SPRITE_Y + 24


def hexc(h, a=255):
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), a)


CLEAR_PX = (0, 0, 0, 0)


class Canvas:
    def __init__(self, w, h):
        self.w, self.h = w, h
        self.px = [[CLEAR_PX] * w for _ in range(h)]

    def put(self, x, y, c):
        x, y = int(x), int(y)
        if 0 <= x < self.w and 0 <= y < self.h: self.px[y][x] = c

    def rect(self, x0, y0, x1, y1, c):
        for y in range(int(y0), int(y1)):
            for x in range(int(x0), int(x1)): self.put(x, y, c)

    def column(self, x, top, bottom, c):
        for y in range(int(top), int(bottom)): self.put(x, y, c)

    def disc(self, cx, cy, r, c):
        for y in range(int(cy - r - 1), int(cy + r + 2)):
            for x in range(int(cx - r - 1), int(cx + r + 2)):
                if (x + 0.5 - cx) ** 2 + (y + 0.5 - cy) ** 2 <= r * r: self.put(x, y, c)

    def soften_bottom(self, rows=5):
        """The last rows fade out with real alpha, so the land never ends on a hard bottom edge."""
        for k in range(rows):
            y = self.h - 1 - k
            keep = smooth((k + 0.5) / rows)
            for x in range(self.w):
                r, g, b, a = self.px[y][x]
                if a: self.px[y][x] = (r, g, b, int(round(a * keep)))

    def image(self):
        img = Image.new("RGBA", (self.w, self.h))
        img.putdata([c for row in self.px for c in row])
        return img


# ---- the frame: how high things may rise at column x ----

def smooth(t):
    t = max(0.0, min(1.0, t))
    return t * t * (3 - 2 * t)


def side(x):
    """0 in the middle (under the name), 1 out at the sides."""
    return smooth((abs(x + 0.5 - MID) - CENTRE) / 56)


def room(x, base=GROUND + 1):
    """The most rows a thing standing on {@code base} may rise at column x."""
    return int((base - CLEAR) + side(x) * (CLEAR - 6))


def wave(x, parts, phase=0.0):
    return sum(a * math.sin(x / p + ph + phase) for a, p, ph in parts)


def ridge(c, heights, fill, top=None, shade=None):
    for x, h in enumerate(heights):
        h = int(round(h))
        c.column(x, h, H, fill)
        if shade is not None and x + 1 < len(heights) and heights[x + 1] < heights[x] - 0.4:
            c.column(x, h, min(H, h + 3), shade)
        if top is not None: c.put(x, h, top)


def framed_line(low, high, parts, phase=0.0):
    """A skyline at row {@code low} under the name, rising to row {@code high} at the sides."""
    return [low + (high - low) * side(x) + wave(x, parts, phase) * (0.35 + 0.65 * side(x)) for x in range(W)]


def spots(rnd, step_lo, step_hi, start=3):
    x = start
    while x < W - 2:
        yield x
        x += rnd.randint(step_lo, step_hi)


# ---- shared pieces ----

def pine(c, x, base, height, body, rim, snow=None):
    c.column(x, base - 2, base, hexc("#2a2018"))
    for r in range(height):
        y = base - 2 - height + r
        tier = r % 5
        half = int(r * 0.28 + tier * 0.55)
        for dx in range(-half, half + 1):
            col = rim if dx == -half and half > 0 else body
            if snow is not None and tier == 0 and r > 1 and abs(dx) >= half - 1: col = snow
            c.put(x + dx, y, col)
    c.put(x, base - 2 - height - 1, rim)


def oak(c, x, base, height, rnd, dark="#3c7444", mid="#4f8f50", lit="#69a85e", shadow="#2f5e38", bark="#4a3424"):
    r = max(2, min(9, height // 2))
    trunk = max(1, height - 2 * r + 1)
    c.rect(x, base - trunk, x + 2, base, hexc(bark))
    cy = base - trunk - r + 1
    c.disc(x + 1, cy, r, hexc(dark))
    c.disc(x + 1 - r * 0.25, cy - r * 0.3, r * 0.65, hexc(mid))
    c.disc(x + 1 - r * 0.4, cy - r * 0.45, r * 0.3, hexc(lit))
    for _ in range(r):
        c.put(x + 1 + rnd.randint(-r + 1, r - 1), cy + rnd.randint(0, r - 1), hexc(shadow))


def bush(c, x, base, rnd, dark, lit):
    r = rnd.choice((1.6, 2.2, 2.6))
    c.disc(x, base - r + 0.5, r, hexc(dark))
    c.put(x - 1, base - int(r * 1.4), hexc(lit))


def grass_ground(c, rnd, top, dirt, blade, tip):
    heights = [GROUND + 2 + wave(x, [(0.8, 23, 0), (0.5, 7, 1)]) for x in range(W)]
    for x, h in enumerate(heights):
        h = int(round(h))
        c.column(x, h, H, hexc(dirt))
        c.column(x, h, h + 2, hexc(top))
        if rnd.random() < 0.5: c.put(x, h - 1, hexc(blade))
        if rnd.random() < 0.12: c.put(x, h - 2, hexc(tip))
        if rnd.random() < 0.08: c.put(x, h + rnd.randint(3, 7), hexc(top))
    return heights


# ---- scenes: each returns (far, near, ground) ----

def hills_far(c, rnd, a="#3f5f52", a_top="#5a7d68", b="#2f4c40", b_top="#46695a"):
    ridge(c, framed_line(CLEAR + 2, 22, [(3, 23, 0), (2, 9, 1.3), (1, 4, 0.2)]), hexc(a), hexc(a_top))
    ridge(c, framed_line(CLEAR + 4, 34, [(3, 31, 2), (1.6, 12, 0.4), (0.8, 5, 1)]), hexc(b), hexc(b_top))


def forest_day(far, near, ground, rnd):
    hills_far(far, rnd)
    for x in spots(rnd, 5, 10):
        top = room(x, GROUND + 2)
        if top <= 9:
            bush(near, x, GROUND + 2, rnd, "#2f5e38", "#4f8f50")
        elif rnd.random() < 0.3:
            pine(near, x, GROUND + 2, max(6, min(top - 3, rnd.randint(top * 2 // 3, top))), hexc("#2c5a3a"), hexc("#41774c"))
        else:
            oak(near, x, GROUND + 2, max(6, rnd.randint(top * 2 // 3, top)), rnd)
    grass_ground(ground, rnd, "#4a7d48", "#3a2c22", "#5f9a54", "#9ad07a")


def forest_night(far, near, ground, rnd):
    hills_far(far, rnd, "#2a3a48", "#3c5064", "#1f2c38", "#30445a")
    for x in spots(rnd, 4, 9):
        top = room(x, GROUND + 2)
        if top <= 9:
            bush(near, x, GROUND + 2, rnd, "#1a2e28", "#2c4a3e")
        else:
            pine(near, x, GROUND + 2, max(6, min(top - 3, rnd.randint(top * 2 // 3, top))), hexc("#1a3328"), hexc("#2e5444"))
    grass_ground(ground, rnd, "#24402e", "#1a1a1e", "#2e5040", "#4e7a5c")


def plains(far, near, ground, rnd):
    hills_far(far, rnd, "#5a7458", "#7a9670", "#46604a", "#62805e")
    for x in range(W):
        if rnd.random() < 0.55:
            h = rnd.randint(2, 5) + int(side(x) * 4)
            base = GROUND + 2
            near.column(x, base - h, base, hexc("#a8903e"))
            near.put(x, base - h, hexc("#e2c260"))
        if rnd.random() < 0.035: near.put(x, GROUND + rnd.randint(-1, 1), hexc("#e05a4a" if rnd.random() < 0.6 else "#f0e8ff"))
    for x in (24, 46, 78, 302, 336, 362):
        top = room(x, GROUND + 2)
        oak(near, x, GROUND + 2, max(8, rnd.randint(top * 3 // 4, top)), rnd, "#4a7a3a", "#5e9446", "#80b25e", "#3c6030")
    grass_ground(ground, rnd, "#5f8a3e", "#4a3424", "#78a24a", "#c8d878")


def dunes(c, base_low, base_high, amp, spacing, lit, dark, crest, rnd):
    heights = [base_low + (base_high - base_low) * side(x) for x in range(W)]
    x = -20
    while x < W + 20:
        a = amp * rnd.uniform(0.6, 1.0) * (0.3 + 0.7 * side(int(max(0, min(W - 1, x)))))
        up, down = spacing * rnd.uniform(0.7, 1.1), spacing * rnd.uniform(0.3, 0.45)
        for px in range(max(0, int(x - up)), min(W, int(x + down) + 1)):
            t = (x - px) / up if px <= x else (px - x) / down
            heights[px] = min(heights[px], heights[px] - a * max(0.0, 1 - t * t) * 0.5)
        x += spacing * rnd.uniform(0.6, 0.95)
    lit, dark, crest = hexc(lit), hexc(dark), hexc(crest)
    ripple = tuple((dark[i] * 3 + lit[i] * 5) // 8 for i in range(3)) + (255,)
    for x, h in enumerate(heights):
        falling = x + 1 < W and heights[x + 1] > h + 0.05
        c.column(x, int(h), H, lit)
        if falling:
            # the shaded face reaches down to the trough it falls into, not to the bottom of the canvas (full-height
            # dark columns read as tiling seams behind the name, where the dunes are low)
            end = x
            while end + 1 < W and heights[end + 1] > heights[end] + 0.05: end += 1
            c.column(x, int(h), min(H, int(heights[end]) + 2), dark)
        else:
            c.put(x, int(h), crest)
            for depth in (4, 9, 15):
                if (x // 3 + depth) % 4: c.put(x, int(h) + depth + (x // 5) % 2, ripple)


def cactus(c, x, base, h, rnd):
    body, stripe, lit = hexc("#4f7a3a"), hexc("#3a5c2c"), hexc("#6a9a4a")
    c.rect(x, base - h, x + 3, base, body)
    c.column(x + 1, base - h + 1, base, stripe)
    c.column(x, base - h + 1, base, lit)
    c.put(x, base - h, CLEAR_PX); c.put(x + 2, base - h, CLEAR_PX)
    if h < 8: return
    for s in (-1, 1):
        if rnd.random() < 0.85:
            ay = base - rnd.randint(h // 3, max(h // 3 + 1, h - 5))
            ax = x - 2 if s < 0 else x + 3
            c.rect(ax, ay, ax + 2, ay + 2, body)
            top = rnd.randint(3, max(3, h // 3))
            ex = ax if s < 0 else ax + 1
            c.rect(ex - (1 if s < 0 else 0), ay - top, ex + (1 if s < 0 else 2), ay + 2, body)


def desert(far, near, ground, rnd):
    dunes(far, CLEAR + 3, 30, 14, 46, "#c9a46a", "#a07c4a", "#e2c48a", rnd)
    # a stepped pyramid on the far left
    for r in range(16):
        y = 40 + r
        for x in range(40 - r * 2, 41 + r * 2): far.put(x, y, hexc("#d8b47a" if x < 40 else "#b08a56"))
    for x in (12, 30, 58, 84, 300, 318, 344, 366):
        top = room(x, GROUND + 2)
        cactus(near, x, GROUND + 2 + rnd.randint(0, 1), max(7, rnd.randint(top // 2, max(top // 2 + 1, top * 4 // 5))), rnd)
    for x in rnd.sample(range(10, W - 10, 5), 14):
        for dx, dy in ((0, 0), (-1, -1), (1, -1), (-2, -2), (2, -2), (0, -2), (1, -3)):
            near.put(x + dx, GROUND + 2 + dy, hexc("#7a5a3a"))
    heights = [GROUND + 2 + wave(x, [(1, 29, 0), (0.6, 9, 1)]) for x in range(W)]
    for x, h in enumerate(heights):
        h = int(round(h))
        ground.column(x, h, H, hexc("#c09658"))
        ground.put(x, h, hexc("#e8c88e"))
        if (x // 4) % 3 == 0: ground.put(x, h + 3 + (x // 7) % 2, hexc("#a88048"))


def snow(far, near, ground, rnd):
    # sharp peaks on both sides, a low snowy saddle under the name
    peaks = [(px, CLEAR - 4 - side(px) * rnd.uniform(34, 50)) for px in (14, 46, 70, 96, 290, 316, 344, 372)]
    heights = []
    for x in range(W):
        h = CLEAR + 2 + wave(x, [(1.2, 17, 0)])
        for px, py in peaks: h = min(h, py + abs(x - px) * (1.05 if x < px else 1.35) + wave(x, [(1.3, 3, px)]))
        heights.append(h)
    slope = [(heights[min(W - 1, x + 4)] - heights[max(0, x - 4)]) / 8 for x in range(W)]
    rock, shade, cap, cap_shade = hexc("#5c667a"), hexc("#454d60"), hexc("#e6edf5"), hexc("#b8c4d4")
    for x, h in enumerate(heights):
        top = int(h)
        falling = slope[x] > 0.15
        far.column(x, top, H, shade if falling else rock)
        far.column(x, top, top + max(1, int((40 - h) * 0.5)) + 1, cap_shade if falling else cap)
    for x in spots(rnd, 6, 13):
        top = room(x, GROUND + 2)
        if top <= 9: continue
        pine(near, x, GROUND + 2, max(6, min(top - 4, rnd.randint(top // 2, top))), hexc("#24453c"), hexc("#3a6656"), snow=hexc("#eef4fa"))
    heights = [GROUND + 2 + wave(x, [(1.2, 23, 0), (0.6, 7, 1.1)]) for x in range(W)]
    for x, h in enumerate(heights):
        h = int(round(h))
        ground.column(x, h, H, hexc("#dfe8f0"))
        ground.column(x, h + 3, H, hexc("#c4d2e0"))
        ground.put(x, h, hexc("#f6fbff"))


def ocean(far, near, ground, rnd):
    # the horizon under the name, a far island and a small sail
    far.rect(0, CLEAR + 1, W, H, hexc("#24506c"))
    for x in range(W): far.put(x, CLEAR + 1, hexc("#6fa8c8"))
    for _ in range(120):
        x, y, l = rnd.randint(0, W - 6), rnd.randint(CLEAR + 3, H - 1), rnd.randint(2, 6)
        for i in range(l): far.put(x + i, y, hexc("#3f7898" if y > CLEAR + 7 else "#5590b2"))
    for x in range(250, 288):
        h = CLEAR + 1 - int(5 * math.sin((x - 250) / 38 * math.pi) ** 0.8)
        far.column(x, h, CLEAR + 1, hexc("#2a4050"))
    far.column(150, CLEAR - 8, CLEAR + 1, hexc("#3a3a44"))
    for r in range(7):
        for x in range(151, 151 + r // 2 + 1): far.put(x, CLEAR - 8 + r, hexc("#e8e4da"))
    far.rect(146, CLEAR - 1, 156, CLEAR + 1, hexc("#5a4434"))
    # cliffs with grass on both sides, a lighthouse on the right one
    for x in range(W):
        s = side(x)
        if s <= 0.02: continue
        top = int(GROUND + 2 - s * 40 + wave(x, [(2, 7, 0), (1, 3, 1)]) * s)
        near.column(x, top, H, hexc("#5a5a66" if (x // 3 + top) % 5 else "#4a4a56"))
        near.column(x, top, top + 2, hexc("#4f8a48"))
        near.put(x, top, hexc("#6aa85e"))
        if rnd.random() < 0.2: near.put(x, top + rnd.randint(4, 30), hexc("#6a6a78"))
    lx = 338
    ltop = int(GROUND + 2 - side(lx) * 40 + wave(lx, [(2, 7, 0), (1, 3, 1)]))
    for r in range(18):
        y = ltop - 18 + r
        for dx in range(-2, 3): near.put(lx + dx, y, hexc("#f0ece4" if (r // 3) % 2 else "#c84a3e"))
    near.rect(lx - 2, ltop - 22, lx + 3, ltop - 18, hexc("#2a2a34"))
    near.rect(lx - 1, ltop - 21, lx + 2, ltop - 19, hexc("#ffe28a"))
    # foam on the shore
    deep, mid, light, foam = hexc("#1f5a7e"), hexc("#2a6f96"), hexc("#68b4d8"), hexc("#dcf2ff")
    ground.rect(0, GROUND + 2, W, H, deep)
    for y, off in ((GROUND + 3, 0), (GROUND + 7, 8)):
        for x in range(W):
            p = (x + off) % 16
            if p < 9:
                lift = [0, 1, 2, 2, 3, 3, 2, 1, 0][p]
                ground.column(x, y - lift, y + 2, mid)
                ground.put(x, y - lift, light)
                if p in (4, 5, 6): ground.put(x, y - lift, foam)


def nether(far, near, ground, rnd):
    basalt, edge = hexc("#3a2c36"), hexc("#56404c")
    for x in spots(rnd, 6, 12, 2):
        h, w = rnd.randint(4, 10) + int(side(x) * rnd.randint(24, 46)), rnd.randint(5, 9)
        base = H - 4
        for r in range(h):
            half = max(0, int(w * min(1, 2.2 * r / h) / 2))
            for dx in range(-half, half + 1): far.put(x + dx, base - h + r, edge if dx == -half else basalt)
        far.rect(x - w // 2, base, x + w // 2 + 1, H, basalt)
    # a dark, blocky fortress on the right skyline: towers, a bridge, a few lit windows
    keep = hexc("#24121a")
    for tx, tw, th in ((300, 10, 46), (322, 8, 36), (344, 12, 52), (368, 7, 32)):
        far.rect(tx, H - th, tx + tw, H, keep)
        for bx in range(tx, tx + tw, 3): far.rect(bx, H - th - 2, bx + 2, H - th, keep)
        for _ in range(2):
            wx, wy = rnd.randint(tx + 2, tx + tw - 3), rnd.randint(H - th + 4, H - 10)
            far.put(wx, wy, hexc("#ff9a40")); far.put(wx, wy + 1, hexc("#c85a2a"))
    far.rect(300, H - 26, W, H - 23, keep)
    # netherrack crags on the sides, with a lava fall on the left
    rack, rack_hi, rack_dark = hexc("#6e2a2a"), hexc("#8e3a34"), hexc("#4e1a1e")
    for x in range(W):
        s = side(x)
        if s <= 0.05: continue
        top = int(GROUND + 2 - s * (16 + 8 * math.sin(x / 9)) + wave(x, [(1.5, 5, 0)]) * s) // 3 * 3
        near.column(x, top, H, rack)
        near.put(x, top, rack_hi)
        if (x * 7 + top) % 11 == 0: near.column(x, top + 3, top + 6, rack_dark)
        if rnd.random() < 0.05: near.put(x, top + rnd.randint(2, 20), hexc("#ff7a2a"))
    for x in range(26, 30):
        top = int(GROUND + 2 - side(x) * (16 + 8 * math.sin(26 / 9)) + wave(26, [(1.5, 5, 0)]) * side(x)) // 3 * 3 + 1
        near.column(x, top, H, hexc("#ffb43a" if x in (27, 28) else "#e8561c"))
    # the lava river under the name
    ground.rect(0, GROUND + 3, W, H, hexc("#e8561c"))
    for x in range(W):
        ground.put(x, GROUND + 4 + int(1.2 * math.sin(x / 7)), hexc("#ffb43a"))
        ground.put(x, GROUND + 7 + int(math.sin(x / 5 + 2)), hexc("#ff8a24"))
        if rnd.random() < 0.08: ground.put(x, rnd.randint(GROUND + 4, H - 1), hexc("#ffe28a"))
        bank = int(GROUND + 2 + wave(x, [(1, 11, 0), (0.6, 4, 1)]))
        ground.column(x, bank, GROUND + 3, hexc("#4e1a1e"))
        ground.put(x, bank, hexc("#6e2a2a"))


def end(far, near, ground, rnd):
    pillar, lit = hexc("#1c1226"), hexc("#3a2a50")
    for px in (10, 34, 62, 88, 292, 318, 346, 370, 140, 236):
        w = rnd.randint(5, 7)
        h = rnd.randint(6, 12) if 110 < px < 270 else int(side(px + w // 2) * rnd.randint(34, 54)) + 6
        base = H - 6
        far.rect(px, base - h, px + w, H, pillar)
        far.column(px, base - h, H, lit)
        cx = px + w // 2
        for dx, dy, col in ((0, -2, "#ffffff"), (-1, -2, "#e07cff"), (1, -2, "#e07cff"), (0, -1, "#b04ad8"), (0, -3, "#e07cff")):
            far.put(cx + dx, base - h + dy, hexc(col))
    stone, dark, hi = hexc("#d6d39e"), hexc("#b0ac78"), hexc("#ecebc0")
    for x in range(W):
        s = side(x)
        if s <= 0.05: continue
        top = int(GROUND + 2 - s * 12 + wave(x, [(1.5, 8, 0), (1, 3, 1)]) * s)
        near.column(x, top, H, stone)
        near.column(x, top + 3, H, dark)
        near.put(x, top, hi)
    heights = [GROUND + 2 + wave(x, [(1.2, 19, 0), (0.6, 6, 2)]) for x in range(W)]
    for x, h in enumerate(heights):
        ground.column(x, int(h), H, stone)
        ground.column(x, int(h) + 3, H, dark)
        ground.put(x, int(h), hi)


def cave(far, near, ground, rnd):
    # the ceiling: an unbroken rock band (never thinner than two rows, so it reads as one roof), thin in the middle and
    # heavy at the sides, with dripstone hanging on a steady rhythm: a long tooth, then a short one, a middling one and
    # a short one again, every 7 columns, longer towards the sides. The teeth over the falling drops (WorldEntryTitle
    # drips: x = 22 + 56 i, from row 14) end just above row 14 with a wet glint, so the drops fall from their tips.
    stone, hi, dark, shade = hexc("#4c4c58"), hexc("#6a6a78"), hexc("#383842"), hexc("#30303a")
    heights = [max(2.0, 3 + side(x) * 8 + wave(x, [(0.8, 9, 0), (0.4, 3, 1)])) for x in range(W)]
    for x, h in enumerate(heights):
        far.column(x, 0, int(h), dark)
        far.put(x, int(h) - 1, stone)

    def tooth(x, length, w, glint=None):
        top = int(heights[max(0, min(W - 1, x))]) - 1
        for r in range(length):
            half = int((w / 2) * (1 - r / length) + 0.5)
            for dx in range(-half, half + 1):
                far.put(x + dx, top + r, hi if dx == -half else shade if dx == half and half > 0 else stone)
        if glint is not None: far.put(x, top + length, glint)

    drips = [22 + 56 * i for i in range(7)]
    rhythm = (1.0, 0.35, 0.7, 0.3)
    for k, x in enumerate(range(3, W - 2, 7)):
        if any(abs(x - d) < 4 for d in drips): continue
        s = side(x)
        length = 2 + int(rhythm[k % 4] * rnd.uniform(0.85, 1.1) * (4 + s * 26))
        tooth(x + rnd.randint(-1, 1), length, 2 + int(rhythm[k % 4] * 2) + int(s * 3))
    for d in drips:
        tooth(d, 13 - int(heights[d]) + 1, 3 + int(side(d) * 2), hexc("#9ad8ff"))
    for x in range(8, W - 8, 37):
        far.put(x, int(heights[x]), hexc("#4fe0c8"))
    # stalagmites, glowing mushrooms, crystals
    nstone, nhi = hexc("#3e3e4a"), hexc("#5a5a68")
    for x in spots(rnd, 7, 16, 4):
        h = max(3, min(room(x, GROUND + 2), rnd.randint(3, 6) + int(side(x) * rnd.randint(14, 34))))
        w = rnd.randint(3, 6) + int(side(x) * 3)
        base = GROUND + 3
        for r in range(h):
            half = int((w / 2) * (r / h) + 0.5)
            for dx in range(-half, half + 1): near.put(x + dx, base - h + r, nhi if dx == -half else nstone)
    for x in rnd.sample(range(8, W - 8, 4), 16):
        base = GROUND + 2
        cap = rnd.choice(("#4fe0c8", "#ffb04a"))
        near.column(x, base - 3, base, hexc("#c8c0b0"))
        for dx in (-1, 0, 1): near.put(x + dx, base - 4, hexc(cap))
        near.put(x, base - 5, hexc(cap))
    for x in (40, 196, 340):
        base = GROUND + 2
        for dx, h in ((-2, 3), (-1, 5), (0, 7), (1, 4), (2, 2)):
            near.column(x + dx, base - h, base, hexc("#9a62d0"))
            near.put(x + dx, base - h, hexc("#e2c6ff"))
    heights = [GROUND + 2 + wave(x, [(1, 11, 0.5), (0.6, 4, 0)]) for x in range(W)]
    for x, h in enumerate(heights):
        ground.column(x, int(h), H, nstone)
        ground.put(x, int(h), nhi)
        if (x * 13) % 17 == 0: ground.put(x, int(h) + 3, hexc("#2e2e38"))


def mushroom(far, near, ground, rnd):
    hills_far(far, rnd, "#6a5a7c", "#8a789c", "#54486a", "#6e5e88")
    x = 10
    while x < W - 6:
        top = room(x, GROUND + 2)
        base = GROUND + 2
        if top <= 9:
            near.column(x, base - 2, base, hexc("#d8cfc0"))
            col = "#b8343a" if rnd.random() < 0.5 else "#8a6a4a"
            for dx in (-1, 0, 1): near.put(x + dx, base - 3, hexc(col))
            x += rnd.randint(9, 18)
            continue
        stem = max(6, rnd.randint(top // 2, max(top // 2 + 1, top - 8)))
        if rnd.random() < 0.55:
            w = rnd.randint(14, 20)
            near.rect(x - 1, base - stem, x + 2, base, hexc("#d8cfc0"))
            near.column(x - 1, base - stem, base, hexc("#b8ae9c"))
            for r in range(6):
                half = int(w / 2 * math.sqrt(1 - ((5 - r) / 6) ** 2)) + 1
                for dx in range(-half, half + 1): near.put(x + dx, base - stem - 6 + r, hexc("#b8343a"))
            for sx, sy in ((-4, 3), (2, 2), (5, 4), (-1, 1), (-6, 5)):
                near.put(x + sx, base - stem - 6 + sy, hexc("#f2e8e0"))
        else:
            w = rnd.randint(18, 24)
            near.rect(x - 1, base - stem, x + 2, base, hexc("#d8cfc0"))
            near.rect(x - w // 2, base - stem - 3, x + w // 2, base - stem, hexc("#8a6a4a"))
            near.rect(x - w // 2 + 1, base - stem - 4, x + w // 2 - 1, base - stem - 3, hexc("#a8865e"))
        x += rnd.randint(16, 26)
    grass_ground(ground, rnd, "#6a566c", "#4a3e50", "#8c7890", "#b49cc0")


# ---- sprites ----

def sun(c, ox, oy):
    cx, cy = ox + 12, oy + 12
    for a in range(8):
        ang = a * math.pi / 4
        for r in range(9, 12 if a % 2 == 0 else 11):
            c.put(cx + round(math.cos(ang) * r) - 0.5, cy + round(math.sin(ang) * r) - 0.5, hexc("#ffd86a"))
    c.disc(cx, cy, 7, hexc("#ffcf5a"))
    c.disc(cx - 0.5, cy - 0.5, 5.5, hexc("#ffe58e"))
    c.disc(cx - 1.5, cy - 1.5, 3, hexc("#fff6cc"))


def moon(c, ox, oy):
    cx, cy = ox + 10, oy + 10
    c.disc(cx, cy, 7.5, hexc("#e9e5d2"))
    c.disc(cx + 1, cy + 1, 7, hexc("#d8d2ba"))
    c.disc(cx - 0.5, cy - 0.5, 6.5, hexc("#efebd9"))
    for dx, dy, r in ((-3, -2, 1.6), (2, 1, 2.2), (-1, 4, 1.2), (3, -4, 1)):
        c.disc(cx + dx, cy + dy, r, hexc("#c9c2a6"))


def ghast(c, ox, oy, size, tentacles):
    body, shade, face = hexc("#ece8e8"), hexc("#c8c0c4"), hexc("#7a6a70")
    c.rect(ox, oy, ox + size, oy + size, body)
    c.rect(ox, oy + size - max(1, size // 5), ox + size, oy + size, shade)
    c.column(ox + size - 1, oy + 1, oy + size, shade)
    e = max(1, size // 7)
    for ex in (ox + size // 4, ox + size - size // 4 - e - 1):
        c.rect(ex, oy + size // 3 + 1, ex + e + 1, oy + size // 3 + 2, face)
    c.rect(ox + size // 3, oy + size * 2 // 3, ox + size - size // 3, oy + size * 2 // 3 + e, face)
    for i, l in enumerate(tentacles):
        tx = ox + 1 + i * (size - 2) // max(1, len(tentacles) - 1)
        c.column(tx, oy + size, oy + size + l, shade)


def inside(poly, x, y):
    hit = False
    for i in range(len(poly)):
        (x0, y0), (x1, y1) = poly[i], poly[i - 1]
        if (y0 > y) != (y1 > y) and x < x0 + (y - y0) * (x1 - x0) / (y1 - y0): hit = not hit
    return hit


def fill(c, ox, oy, poly, col):
    xs, ys = [p[0] for p in poly], [p[1] for p in poly]
    for y in range(int(min(ys)), int(max(ys)) + 1):
        for x in range(int(min(xs)), int(max(xs)) + 1):
            if inside(poly, x + 0.5, y + 0.5): c.put(ox + x, oy + y, col)


def dragon(c, ox, oy):
    """A generic winged dragon in flight, heading right: a dusky silhouette with one lit eye."""
    body, wing, bone = hexc("#3a2a52"), hexc("#2c2040"), hexc("#4a3868")
    fill(c, ox, oy, [(30, 12), (36, 2), (46, 0), (42, 5), (40, 8), (37, 9), (35, 12)], wing)
    fill(c, ox, oy, [(20, 13), (12, 1), (4, 0), (9, 5), (12, 6), (14, 9), (17, 9), (19, 12), (26, 13)], wing)
    for (x0, y0), (x1, y1) in (((20, 13), (6, 0)), ((30, 12), (44, 0))):
        n = max(abs(x1 - x0), abs(y1 - y0))
        for i in range(n + 1): c.put(ox + x0 + (x1 - x0) * i / n, oy + y0 + (y1 - y0) * i / n, bone)
    fill(c, ox, oy, [(14, 14), (22, 12), (34, 12), (40, 13), (34, 16), (22, 16)], body)
    fill(c, ox, oy, [(38, 13), (44, 9), (47, 9), (42, 14)], body)
    fill(c, ox, oy, [(44, 8), (51, 8), (54, 10), (49, 10), (46, 11)], body)
    c.put(ox + 46, oy + 7, body); c.put(ox + 45, oy + 6, body)
    c.put(ox + 49, oy + 9, hexc("#e07cff"))
    for i, x in enumerate(range(0, 15)):
        y = 15 + round(2 * math.sin(i / 14 * math.pi))
        c.put(ox + x, oy + y, body)
        if i > 5: c.put(ox + x, oy + y - 1, body)
    for dx, dy in ((0, 13), (0, 14), (1, 14), (0, 16), (-1, 15)): c.put(ox + dx, oy + dy, body)
    for x in (20, 31): c.column(ox + x, oy + 16, oy + 19, body); c.put(ox + x + 1, oy + 18, body)


def island(c, ox, oy, w, h):
    stone, hi, under, under_dark = hexc("#d6d39e"), hexc("#ecebc0"), hexc("#a8a478"), hexc("#868258")
    top = 3
    for x in range(w):
        lump = int(1.2 * math.sin(x / 3.1) + 0.5)
        c.column(ox + x, oy + 2 - lump, oy + 2 + top, stone)
        c.put(ox + x, oy + 2 - lump, hi)
        depth = int((h - top - 3) * math.sin(math.pi * (x + 0.5) / w) ** 1.6)
        c.column(ox + x, oy + 2 + top, oy + 2 + top + depth, under if x < w * 0.6 else under_dark)


def cloud(c, ox, oy):
    for cx, cy, r in ((10, 6, 4), (18, 4.5, 5), (27, 6, 4), (33, 7, 2.5), (5, 7.5, 2.5)):
        c.disc(ox + cx, oy + cy, r, hexc("#eef3ff"))
    c.rect(ox + 4, oy + 8, ox + 36, oy + 10, hexc("#c9d4ea"))


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    sheet = Image.new("RGBA", (W, SHEET_H), (0, 0, 0, 0))
    for i, name in enumerate(SCENES):
        layers = [Canvas(W, H) for _ in range(3)]
        globals()[name](*layers, random.Random(1000 + i))
        for j, c in enumerate(layers):
            c.soften_bottom()
            sheet.paste(c.image(), (0, (i * 3 + j) * H))
    c = Canvas(W, SHEET_H - SPRITE_Y)
    sun(c, SPRITES["sun"][0], 0)
    moon(c, SPRITES["moon"][0], 0)
    ghast(c, SPRITES["ghast"][0] + 3, 0, 14, [6, 8, 5, 7, 4, 8, 6])
    ghast(c, SPRITES["ghast_small"][0] + 2, 0, 8, [4, 6, 3, 5])
    dragon(c, SPRITES["dragon"][0], 0)
    island(c, SPRITES["island"][0], 0, 48, 24)
    island(c, SPRITES["island_small"][0], 0, 28, 14)
    cloud(c, SPRITES["cloud"][0], 0)
    sheet.paste(c.image(), (0, SPRITE_Y), c.image())
    sheet.save(OUT / "sheet.png")
    print("written", OUT / "sheet.png", sheet.size)


main()
