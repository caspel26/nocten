# /// script
# dependencies = ["pillow"]
# ///
"""Generates Nocten's GUI sprites: anti-aliased white shapes that the mod tints at draw time.
Run: uv run tools/gen_sprites.py   (writes into fabric/common/resources/assets/nocten/textures/gui/sprites)
Shapes are original; the 4x supersampled textures keep curves smooth at any GUI scale."""
import json, shutil
from pathlib import Path
from PIL import Image, ImageDraw

OUT = Path(__file__).resolve().parent.parent / "fabric/common/resources/assets/nocten/textures/gui/sprites"
ROOT = Path(__file__).resolve().parent.parent
OUT.mkdir(parents=True, exist_ok=True)
K = 8   # texture pixels per logical unit
SS = 4  # supersampling for anti-aliasing

def save(name, img, mcmeta=None):
    img.save(OUT / f"{name}.png")
    if mcmeta: (OUT / f"{name}.png.mcmeta").write_text(json.dumps(mcmeta, indent=2) + "\n")

def rounded(w, h, r, ring=0):
    W, H = w * K * SS, h * K * SS
    big = Image.new("L", (W, H), 0)
    d = ImageDraw.Draw(big)
    d.rounded_rectangle([0, 0, W - 1, H - 1], radius=r * K * SS, fill=255)
    if ring:
        inner = Image.new("L", (W, H), 0)
        ImageDraw.Draw(inner).rounded_rectangle([ring * K * SS, ring * K * SS, W - 1 - ring * K * SS, H - 1 - ring * K * SS],
                                                radius=max(0, (r - ring)) * K * SS, fill=255)
        big = Image.composite(Image.new("L", (W, H), 0), big, inner)
    mask = big.resize((w * K, h * K), Image.LANCZOS)
    img = Image.new("RGBA", mask.size, (255, 255, 255, 0)); img.putalpha(mask)
    return img

def nine(w, h, border):
    return {"gui": {"scaling": {"type": "nine_slice", "width": w, "height": h, "border": border}}}

# Panels: glass card, small card, pill, and their 1-unit outline rings.
save("panel", rounded(32, 32, 7), nine(32, 32, 9))
save("panel_ring", rounded(32, 32, 7, ring=1), nine(32, 32, 9))
PILL = {"gui": {"scaling": {"type": "nine_slice", "width": 24, "height": 14, "border": {"left": 7, "top": 6, "right": 7, "bottom": 6}}}}
save("pill", rounded(24, 14, 7), PILL)
save("pill_ring", rounded(24, 14, 7, ring=1), PILL)

def diamond(n, ring=0):
    W = n * K * SS
    big = Image.new("L", (W, W), 0); d = ImageDraw.Draw(big)
    c = W / 2
    d.polygon([(c, 0), (W, c), (c, W), (0, c)], fill=255)
    if ring:
        r = ring * K * SS * 1.41421356
        inner = Image.new("L", (W, W), 0)
        ImageDraw.Draw(inner).polygon([(c, r), (W - r, c), (c, W - r), (r, c)], fill=255)
        big = Image.composite(Image.new("L", (W, W), 0), big, inner)
    mask = big.resize((n * K, n * K), Image.LANCZOS)
    img = Image.new("RGBA", mask.size, (255, 255, 255, 0)); img.putalpha(mask)
    return img

save("diamond", diamond(16))
save("diamond_ring", diamond(16, ring=1))

# Glass panels with a tighter radius (the screens), and their 1-unit hairline.
save("glass", rounded(32, 32, 5), nine(32, 32, 7))
save("glass_ring", rounded(32, 32, 5, ring=1), nine(32, 32, 7))

def ramp(w, h, horizontal=True):
    """White with alpha falling from 255 to 0 (left to right, or top to bottom). Stretched, not sliced."""
    img = Image.new("RGBA", (w, h), (255, 255, 255, 0))
    for x in range(w):
        for y in range(h):
            t = (x if horizontal else y) / ((w if horizontal else h) - 1)
            img.putpixel((x, y), (255, 255, 255, round(255 * (1 - t) ** 1.6)))
    return img

save("fade_h", ramp(128, 4))

def tri(n, ring=0):
    """Downward triangle (compass marker, dropdown caret)."""
    W = n * K * SS
    big = Image.new("L", (W, W), 0)
    ImageDraw.Draw(big).polygon([(0, W * 0.2), (W, W * 0.2), (W / 2, W * 0.85)], fill=255)
    if ring:
        r = ring * K * SS
        inner = Image.new("L", (W, W), 0)
        ImageDraw.Draw(inner).polygon([(r * 1.9, W * 0.2 + r), (W - r * 1.9, W * 0.2 + r), (W / 2, W * 0.85 - r * 2.1)], fill=255)
        big = Image.composite(Image.new("L", (W, W), 0), big, inner)
    mask = big.resize((n * K, n * K), Image.LANCZOS)
    img = Image.new("RGBA", mask.size, (255, 255, 255, 0)); img.putalpha(mask)
    return img

save("caret", tri(8))
save("caret_ring", tri(8, ring=1))

# Brand art: the Axis mark (Lilac-Nights tracing) and the module icons as white masks, tinted by the theme.
shutil.copy(ROOT / "brand/marks/Lilac-Nights/256.png", OUT / "mark.png")
for icon in ["HUD", "Item-Lore", "Studio", "Theme", "Nexus", "Shift", "Pulse", "Prism", "Echo"]:
    src = Image.open(ROOT / f"brand/modules/dark/{icon}-96.png").convert("RGBA")
    white = Image.new("RGBA", src.size, (255, 255, 255, 0)); white.putalpha(src.getchannel("A"))
    white.save(OUT / f"icon_{icon.lower().replace('-', '_')}.png")

# Theme previews: the prototype's original voxel scenes, cropped to the thumbnail shape (99 x 38 gu, 3 px per gu).
for scene in ["day", "snow", "night", "combat"]:
    src = Image.open(ROOT / f"product/prototype/bg/{scene}.jpg").convert("RGB")
    w, h = src.size
    ch = round(w * 38 / 99)
    top = max(0, round(h * 0.62) - ch // 2)
    crop = src.crop((0, min(top, h - ch), w, min(top, h - ch) + ch)).resize((297, 114), Image.LANCZOS)
    crop.save(OUT / f"scene_{scene}.png")
    px = list(crop.resize((1, 1), Image.BOX).getdata())[0]
    print(f"scene {scene} average #{px[0]:02X}{px[1]:02X}{px[2]:02X}")
# Menu kit (design audit wave 1): a vertical fade, a soft shadow, the switch track, search / clear / check icons.
from PIL import ImageFilter
save("fade_v", ramp(4, 128, horizontal=False))

# A stroke cross-section for lines at any angle (Ui.bar): the GUI pipeline has no multisampling, so the edges are
# drawn as a 20 % smoothstep ramp that bilinear sampling keeps soft when the quad is rotated. Half coverage sits at
# 10 % and 90 %, so a quad 1.25x the wanted thickness shows exactly that thickness.
def smoothstep(t): t = max(0.0, min(1.0, t)); return t * t * (3 - 2 * t)
stroke = Image.new("RGBA", (4, 128), (255, 255, 255, 0))
for yy in range(128):
    t = (yy + 0.5) / 128
    a = smoothstep(t / 0.2) * smoothstep((1 - t) / 0.2)
    for xx in range(4): stroke.putpixel((xx, yy), (255, 255, 255, round(255 * a)))
save("stroke", stroke)

def soft(w, h, r, blur):
    """A rounded rectangle blurred outwards: soft shadows and local text backing. Nine-sliced, so it stretches."""
    pad = blur * 2
    W, H = (w + 2 * pad) * K, (h + 2 * pad) * K
    big = Image.new("L", (W, H), 0)
    ImageDraw.Draw(big).rounded_rectangle([pad * K, pad * K, W - 1 - pad * K, H - 1 - pad * K], radius=r * K, fill=255)
    big = big.filter(ImageFilter.GaussianBlur(blur * K / 2))
    img = Image.new("RGBA", big.size, (255, 255, 255, 0)); img.putalpha(big)
    return img

save("soft", soft(16, 16, 6, 5), nine(36, 36, 15))
save("track", rounded(24, 10, 5))  # always drawn at 24 x 10 gu: stretched, not sliced
save("track_ring", rounded(24, 10, 5, ring=1))

def glyph(n, draw):
    W = n * K * SS
    big = Image.new("L", (W, W), 0)
    draw(ImageDraw.Draw(big), W)
    mask = big.resize((n * K, n * K), Image.LANCZOS)
    img = Image.new("RGBA", mask.size, (255, 255, 255, 0)); img.putalpha(mask)
    return img

def search(d, W):
    s = W / 16
    d.ellipse([2 * s, 2 * s, 11 * s, 11 * s], outline=255, width=round(1.6 * s))
    d.line([(9.6 * s, 9.6 * s), (14 * s, 14 * s)], fill=255, width=round(1.9 * s))

def close(d, W):
    s = W / 16
    d.line([(4 * s, 4 * s), (12 * s, 12 * s)], fill=255, width=round(1.6 * s))
    d.line([(12 * s, 4 * s), (4 * s, 12 * s)], fill=255, width=round(1.6 * s))

def check(d, W):
    s = W / 16
    d.line([(3 * s, 8.5 * s), (6.5 * s, 12 * s), (13 * s, 4.5 * s)], fill=255, width=round(1.8 * s), joint="curve")

def folder(d, W):
    s = W / 16
    d.polygon([(2 * s, 4 * s), (6.5 * s, 4 * s), (8 * s, 5.5 * s), (14 * s, 5.5 * s), (14 * s, 13 * s), (2 * s, 13 * s)], outline=255, width=round(1.4 * s))

save("icon_search", glyph(16, search))
save("icon_close", glyph(16, close))
save("icon_check", glyph(16, check))
save("icon_folder", glyph(16, folder))
print("sprites written to", OUT)
