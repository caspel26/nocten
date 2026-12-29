# /// script
# dependencies = ["pillow"]
# ///
"""Generates the Nocten inventory sprites (docs/design/inventory.md, "Sprite handoff"): white alpha masks that the mod
tints at draw time, plus the portal's fixed sky and ridge.
Run: uv run tools/gen_inventory_sprites.py   (writes into fabric/common/resources/assets/nocten/textures/gui/sprites)
Sizes are the handoff's source pixels; nine-slice borders are given in gu (4 px per gu), like gen_sprites.py."""
import json
import math
from pathlib import Path
from PIL import Image, ImageDraw, ImageFilter

OUT = Path(__file__).resolve().parent.parent / "fabric/common/resources/assets/nocten/textures/gui/sprites"
OUT.mkdir(parents=True, exist_ok=True)
PX = 4   # source pixels per gu
SS = 4   # supersampling


def save(name, img, mcmeta=None):
    img.save(OUT / f"{name}.png")
    meta = OUT / f"{name}.png.mcmeta"
    if mcmeta:
        meta.write_text(json.dumps(mcmeta, indent=2) + "\n")
    elif meta.exists():
        meta.unlink()


def nine(size_px, border_px):
    gu = size_px // PX
    return {"gui": {"scaling": {"type": "nine_slice", "width": gu, "height": gu, "border": border_px // PX}}}


def mask_to_white(mask):
    img = Image.new("RGBA", mask.size, (255, 255, 255, 0))
    img.putalpha(mask)
    return img


def rounded(size, radius, ring=0.0):
    """A size x size px rounded square (radius in px); with ring > 0 only an inner rim ring px wide."""
    W = size * SS
    big = Image.new("L", (W, W), 0)
    ImageDraw.Draw(big).rounded_rectangle([0, 0, W - 1, W - 1], radius=radius * SS, fill=255)
    if ring:
        r = ring * SS
        inner = Image.new("L", (W, W), 0)
        ImageDraw.Draw(inner).rounded_rectangle([r, r, W - 1 - r, W - 1 - r], radius=max(0, radius * SS - r), fill=255)
        big = Image.composite(Image.new("L", (W, W), 0), big, inner)
    return mask_to_white(big.resize((size, size), Image.LANCZOS))


# The card: radius 9 gu with a 0.5-gu inner edge (128 x 128, border 40 = 10 gu).
save("inventory_card", rounded(128, 36), nine(128, 40))
save("inventory_card_ring", rounded(128, 36, ring=0.5 * PX), nine(128, 40))
# Slot well: 48 x 48, border 16, radius 12 px (3 gu); the ring is the 0.35-gu inner rim.
save("inventory_well", rounded(48, 12), nine(48, 16))
save("inventory_well_ring", rounded(48, 12, ring=0.35 * PX), nine(48, 16))
# Portal frame: 64 x 64, border 24, radius 5 gu, a 0.6-gu structure rim.
save("inventory_portal_mask", rounded(64, 20), nine(64, 24))
save("inventory_portal_ring", rounded(64, 20, ring=0.6 * PX), nine(64, 24))
# Stat pill: 64 x 64, border 28 (a capsule at 14 gu tall).
save("inventory_stat", rounded(64, 28), nine(64, 28))
save("inventory_stat_ring", rounded(64, 28, ring=0.5 * PX), nine(64, 28))

def round_corners(img, radius):
    """Bakes the portal's 5-gu rounded corners into a full-size scenery sprite (it is always drawn at 68 x 93 gu)."""
    w, h = img.size
    big = Image.new("L", (w * SS, h * SS), 0)
    ImageDraw.Draw(big).rounded_rectangle([0, 0, w * SS - 1, h * SS - 1], radius=radius * SS, fill=255)
    mask = big.resize((w, h), Image.LANCZOS)
    a = img.getchannel("A")
    img.putalpha(multiply(a, mask))
    return img


def multiply(a, b):
    from PIL import ImageChops
    return ImageChops.multiply(a, b)


# Portal scenery, 272 x 372 (68 x 93 gu): a dusk gradient (white, alpha ramps; tinted at draw time so every theme gets its
# own dusk), and a stepped ridge silhouette with the corners already rounded off.
W, H = 272, 372
sky = Image.new("RGBA", (W, H), (255, 255, 255, 0))
for y in range(H):
    t = y / (H - 1)
    a = round(255 * (0.15 + 0.85 * t ** 1.4))
    for x in range(W):
        sky.putpixel((x, y), (255, 255, 255, a))
save("inventory_sky", round_corners(sky, 20))

ridge = Image.new("L", (W * SS, H * SS), 0)
d = ImageDraw.Draw(ridge)
# Stepped blocks, like terrain seen from far away: (x0, x1, top) in gu inside the 68 x 93 portal.
steps = [(0, 7, 70), (7, 12, 67), (12, 18, 69), (18, 25, 72), (25, 32, 75), (32, 40, 76), (40, 47, 74),
         (47, 53, 71), (53, 59, 68), (59, 64, 65), (64, 68, 62)]
for x0, x1, top in steps:
    d.rectangle([x0 * PX * SS, top * PX * SS, x1 * PX * SS - 1, H * SS], fill=255)
save("inventory_ridge", round_corners(mask_to_white(ridge.resize((W, H), Image.LANCZOS)), 20))

# A static four-point star highlight, 16 x 16.
S = 16 * SS
star = Image.new("L", (S, S), 0)
c = S / 2
pts = []
for i in range(8):
    ang = math.pi / 4 * i - math.pi / 2
    r = c * (0.98 if i % 2 == 0 else 0.22)
    pts.append((c + r * math.cos(ang), c + r * math.sin(ang)))
ImageDraw.Draw(star).polygon(pts, fill=255)
glow = star.filter(ImageFilter.GaussianBlur(S / 14))
star = Image.composite(star, glow, star)
save("inventory_star", mask_to_white(star.resize((16, 16), Image.LANCZOS)))

# Invalid drop target: a short diagonal slash (8 gu across a 32 x 32 sprite), round caps.
S = 32 * SS
slash = Image.new("L", (S, S), 0)
w = round(1.3 * PX * SS)
a, b = S * 0.2, S * 0.8
ImageDraw.Draw(slash).line([(b, a), (a, b)], fill=255, width=w)
for (px, py) in [(b, a), (a, b)]:
    ImageDraw.Draw(slash).ellipse([px - w / 2, py - w / 2, px + w / 2, py + w / 2], fill=255)
save("inventory_invalid", mask_to_white(slash.resize((32, 32), Image.LANCZOS)))

# The contact shadow under the model: a soft ellipse.
S = 64 * SS
shadow = Image.new("L", (S, S // 4), 0)
ImageDraw.Draw(shadow).ellipse([S * 0.1, S * 0.03, S * 0.9, S * 0.22], fill=255)
shadow = shadow.filter(ImageFilter.GaussianBlur(S / 28))
save("inventory_shadow", mask_to_white(shadow.resize((64, 16), Image.LANCZOS)))

# Thin chevron for crafting (6 gu wide), 24 x 24.
S = 24 * SS
chev = Image.new("L", (S, S), 0)
dd = ImageDraw.Draw(chev)
lw = round(0.9 * PX * SS)
dd.line([(S * 0.08, S * 0.5), (S * 0.86, S * 0.5)], fill=255, width=lw)
dd.line([(S * 0.55, S * 0.2), (S * 0.9, S * 0.5), (S * 0.55, S * 0.8)], fill=255, width=lw, joint="curve")
save("inventory_chevron", mask_to_white(chev.resize((24, 24), Image.LANCZOS)))

# Page arrows for the creative tab pages (‹ ›), 16 x 16.
S = 16 * SS
arr = Image.new("L", (S, S), 0)
ImageDraw.Draw(arr).line([(S * 0.62, S * 0.22), (S * 0.36, S * 0.5), (S * 0.62, S * 0.78)], fill=255, width=round(1.4 * SS * 1.6), joint="curve")
save("inventory_page_prev", mask_to_white(arr.resize((16, 16), Image.LANCZOS)))
save("inventory_page_next", mask_to_white(arr.transpose(Image.FLIP_LEFT_RIGHT).resize((16, 16), Image.LANCZOS)))
print("inventory sprites written to", OUT)
