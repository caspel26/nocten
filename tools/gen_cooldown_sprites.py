# /// script
# dependencies = ["pillow"]
# ///
"""Generates the item-cooldown wipe: white, anti-aliased masks that ItemOverlay tints and layers at draw time.

The cooldown veils what is left of the wait as a clockwise sector that starts at 12 o'clock, clipped to the slot's
own shape: the hotbar node's diamond (|x| + |y| <= 1) or a soft rounded tile (a superellipse, |x|^p + |y|^p <= 1)
for every other slot. The wipe is cut into pieces that meet only on the axes through the centre, which fall exactly
on texel edges (an even size), so they join without a seam:

cooldown/<s>_w00 .. w39   the moving piece: the part of the top-right quadrant from angle 90*k/40 to 90 degrees
                          (clockwise from 12 o'clock); the mod rotates it by quarter turns into the current quadrant
cooldown/<s>_b0 .. b3     the quadrants still to come: b0 the whole shape, b1 from 90 degrees on, b2 from 180, b3 from 270

<s> is d (diamond) or t (tile). The edge is the same curve ItemOverlay strokes for its lit arc (core of the shape:
radius r(theta) = (|sin|^p + |cos|^p)^(-1/p)), so arc and veil agree.

Run: uv run tools/gen_cooldown_sprites.py
"""
import math
from pathlib import Path
from PIL import Image

OUT = Path(__file__).resolve().parent.parent / "fabric/common/resources/assets/nocten/textures/gui/sprites/cooldown"
N, SS, FRAMES = 96, 4, 40
SHAPES = {"d": 1.0, "t": 4.0}  # superellipse exponents: 1 is the diamond; 4 a tile with soft corners


def samples():
    """Every sub-sample of the canvas, in [-1, 1] with y down: (texel index, x, y, angle clockwise from 12 o'clock)."""
    out = []
    for py in range(N):
        for px in range(N):
            for sy in range(SS):
                for sx in range(SS):
                    x = (px + (sx + 0.5) / SS) / N * 2 - 1
                    y = (py + (sy + 0.5) / SS) / N * 2 - 1
                    a = math.degrees(math.atan2(x, -y)) % 360
                    out.append((py * N + px, x, y, a))
    return out


def save(name, counts):
    img = Image.new("RGBA", (N, N), (255, 255, 255, 0))
    img.putdata([(255, 255, 255, round(255 * c / (SS * SS))) for c in counts])
    img.save(OUT / f"{name}.png")


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    pts = samples()
    for key, p in SHAPES.items():
        # 0.985 leaves the outermost texel ring for the anti-aliased edge instead of clipping at the canvas
        inside = [(i, a) for i, x, y, a in pts if abs(x) ** p + abs(y) ** p <= 0.985 ** p]
        for k in range(FRAMES):
            lo = 90.0 * k / FRAMES
            counts = [0] * (N * N)
            for i, a in inside:
                if lo <= a < 90: counts[i] += 1
            save(f"{key}_w{k:02d}", counts)
        for b, lo in enumerate((0, 90, 180, 270)):
            counts = [0] * (N * N)
            for i, a in inside:
                if a >= lo: counts[i] += 1
            save(f"{key}_b{b}", counts)
    print("written to", OUT)


main()
