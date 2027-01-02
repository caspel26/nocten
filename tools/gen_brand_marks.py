# /// script
# dependencies = ["pillow", "fonttools"]
# ///
"""Writes every export of the Nocten mark from one set of vector masters.

Run: uv run tools/gen_brand_marks.py      (needs rsvg-convert on PATH)

The mark ("Axis" in the guidelines) is three shapes on a 100-unit grid:
  - the frame: two open brackets, drawn in the structure colour (the only part that is redrawn here);
  - the diamond and the Subtle Arc base, drawn in the selection colour. Their geometry is FROZEN: base depth 2.8,
    weight 4.5, diamond centre (50, 45), radius 12.5. The paths below are the exact strings the repository has always
    shipped; the script refuses to run if they are edited.
16, 24 and 32 px have their own pixel-grid drawings (flat base at 16 and 24, same diamond and base as before); every
other size uses the primary master. The optical frame on the 100 grid is used in game for draws of 32 px or less.

Outputs
  brand/marks/<colourway>/{16,24,32,64,256,1024,horizontal,signed}.{svg,png}
  brand/Identity.{svg,png}, brand/applications/*.{svg,png}  (mark geometry rewritten in place, PNGs re-rendered)
  brand/proofs/Axis-Arc.png, brand/proofs/Axis-World.png
  brand/tokens.json (Paper as the light theme, symbol frame), brand/brand-guidelines.html (table, text, images)
  docs/assets/readme/lockup-{dark,light}.svg
  fabric/common/resources/assets/nocten/textures/gui/brand/*.png   (in-game masks, white with alpha, linear + mipmaps)
  fabric/common/resources/assets/nocten/textures/gui/sprites/mark_{frame,axis}.png   (atlas fallback, 256)
Fonts: Space Grotesk 600 (name) and IBM Plex Sans Condensed 600 (signature, labels), both SIL OFL, bundled in the mod.
"""
import base64, json, re, subprocess, tempfile
from pathlib import Path
from fontTools.ttLib import TTFont
from fontTools.pens.svgPathPen import SVGPathPen
from fontTools.pens.transformPen import TransformPen
from PIL import Image, ImageDraw, ImageFilter

ROOT = Path(__file__).resolve().parent.parent
BRAND = ROOT / "brand"
RES = ROOT / "fabric/common/resources/assets/nocten"
FONTS = RES / "font"
LEGAL = "NOT AN OFFICIAL MINECRAFT PRODUCT. NOT APPROVED BY OR ASSOCIATED WITH MOJANG OR MICROSOFT."

# ---- geometry (100-unit grid) ----
# Frozen Axis: never edit (checked below).
CORE = "M50 32.5l12.5 12.5L50 57.5 37.5 45Z"
BASE = "M13 66Q50 71.6 87 66L85 70.5Q50 76.1 15 70.5Z"
assert (CORE, BASE) == ("M50 32.5l12.5 12.5L50 57.5 37.5 45Z", "M13 66Q50 71.6 87 66L85 70.5Q50 76.1 15 70.5Z"), "the Axis is frozen"
# The frame: the left bracket; the right one is its mirror about x = 50. Outer radius 38 and inner 27 around (50, 52),
# 14 units of opening at the crown, horizontal feet at y = 52, vertical upper terminals.
FRAME = "M12 52A38 38 0 0 1 43 14.65L43 25.925A27 27 0 0 0 23 52Z"
# Optical frame for draws of 32 px or less: the same bracket with quadratic curves and 2-pixel terminals at 16 px.
FRAME_OPTICAL = "M12.5 50Q12.5 20 43.75 12.5V25Q25 31.25 25 50Z"
# Pixel-grid sizes: (frame, diamond and base exactly as shipped before).
PIXEL = {
    16: ("M2 9Q2 3 7 2V4Q4 5 4 9Z", "M8 6L10 8 8 10 6 8Z M2 12H14V13H2Z"),
    24: ("M3 13Q3 5 10 3V6Q6 7 6 13Z", "M12 9L15 12 12 15 9 12Z M3 17H21V18.5H3Z"),
    32: ("M4 16Q4 6 14 4V8Q8 10 8 16Z", "M16 11L20 15 16 19 12 15Z M4 22Q16 24 28 22L27.5 24Q16 26 4.5 24Z"),
}
# The frames this script replaces in composite artwork (the retired "helmet" arcs), new frame per old one.
RETIRED = {
    "M12.283 56.631A38 38 0 0 1 47.614 14.075L43.184 28.988A24 24 0 0 0 26.058 50.326Z": FRAME,
    "M1 10Q1 3 7 3L6.5 5.5Q4 6 3.5 9Z": PIXEL[16][0],
    "M2 15Q2 5 11 5L10 8Q6 9 5.5 14Z": PIXEL[24][0],
    "M3 20Q3 7 15 6L14 11Q8 12 8 18Z": PIXEL[32][0],
}

# ---- colourways: structure (frame, signature), selection (diamond, base), text (name) ----
COLOURWAYS = {
    "Lilac-Nights": ("#B9A0E7", "#F1E9FF", "#F1E9FF"),
    "Ember": ("#F0B27A", "#FFF0DF", "#FFF0DF"),
    "Tide": ("#8FD6CF", "#E6FFFB", "#E6FFFB"),
    "Orchard": ("#B7D488", "#F7FFE4", "#F7FFE4"),
    # Paper is the light theme: warm ink on paper (core InventoryPalette's light mapping: secondary #6B5E46, ink #25211B).
    "Paper": ("#6B5E46", "#25211B", "#25211B"),
    "Day": ("#5F3DA5", "#0D0D10", "#0D0D10"),
    "Ink": ("#0D0D10", "#0D0D10", "#0D0D10"),
    "White": ("#FFFFFF", "#FFFFFF", "#FFFFFF"),
}
# Surfaces used for previews (marks themselves are exported on transparency).
SURFACE = {"Lilac-Nights": "#0D0D10", "Ember": "#100C0A", "Tide": "#0A0F11", "Orchard": "#0C100A", "Paper": "#F8F7F5",
           "Day": "#F8F6FB", "Ink": "#FFFFFF", "White": "#000000"}


def num(v):
    s = f"{v:.3f}".rstrip("0").rstrip(".")
    return "0" if s == "-0" else s


# ---- type: glyph outlines from the bundled fonts ----
class Face:
    def __init__(self, file):
        self.font = TTFont(FONTS / file)
        self.glyphs = self.font.getGlyphSet()
        self.cmap = self.font.getBestCmap()
        self.upm = self.font["head"].unitsPerEm
        self.cap = self.font["OS/2"].sCapHeight

    def width(self, text, size, track=0.0):
        """Advance width of text whose cap height is size (track in em)."""
        s = size / self.cap
        return sum(self.font["hmtx"][self.cmap[ord(c)]][0] + track * self.upm for c in text) * s - track * self.upm * s

    def lsb(self, ch, size):
        g = self.cmap[ord(ch)]
        return self.font["hmtx"][g][1] * size / self.cap

    def paths(self, text, x, baseline, size, fill, track=0.0):
        """One <path> per glyph, outlines in user units; cap height = size."""
        s = size / self.cap
        out = []
        for c in text:
            g = self.cmap[ord(c)]
            pen = SVGPathPen(self.glyphs, ntos=num)
            self.glyphs[g].draw(TransformPen(pen, (s, 0, 0, -s, x, baseline)))
            d = pen.getCommands()
            if d: out.append(f'<path fill="{fill}" d="{d}"/>')
            x += (self.font["hmtx"][g][0] + track * self.upm) * s
        return "".join(out)


GROTESK = Face("space-grotesk-semibold.ttf")
PLEX = Face("plex-condensed-semibold.ttf")
NAME_TRACK = -0.015


# ---- mark SVGs ----
def mark_group(cw, size=100, x=0.0, y=0.0, scale=1.0, optical=False):
    s, sel, _ = COLOURWAYS[cw] if isinstance(cw, str) else cw
    if size in PIXEL:
        frame, axis, w = PIXEL[size][0], PIXEL[size][1], size
    else:
        frame, axis, w = (FRAME_OPTICAL if optical else FRAME), f"{CORE} {BASE}", 100
    return (f'<g transform="translate({num(x)} {num(y)}) scale({num(scale)})">'
            f'<path fill="{s}" d="{frame}"/><path transform="translate({w} 0) scale(-1 1)" fill="{s}" d="{frame}"/>'
            f'<path fill="{sel}" d="{axis}"/></g>')


def mark_svg(cw, size):
    scale = 1 if size in PIXEL else size / 100
    return (f'<svg xmlns="http://www.w3.org/2000/svg" width="{size}" height="{size}" viewBox="0 0 {size} {size}" role="img">'
            f'<title>Nocten</title>{mark_group(cw, size, scale=scale)}</svg>\n')


def lockup_svg(cw, signed):
    """Horizontal lockup (cap 48, baseline 68) or signed (cap 42, baseline 55; signature cap 12, baseline 74), with 16
    units between the visible symbol (x 12..88) and the lettering."""
    s, _, text = COLOURWAYS[cw]
    cap, base = (42, 55) if signed else (48, 68)
    x = 88 + 16 - GROTESK.lsb("N", cap)
    name_w = GROTESK.width("Nocten", cap, NAME_TRACK)
    width = round(x + name_w + 12)
    body = mark_group(cw) + GROTESK.paths("Nocten", x, base, cap, text, NAME_TRACK)
    title = "Nocten by Caspel" if signed else "Nocten"
    if signed:
        stem = x + GROTESK.lsb("N", cap)
        body += PLEX.paths("by Caspel", stem - PLEX.lsb("b", 12), 74, 12, s)
    return (f'<svg xmlns="http://www.w3.org/2000/svg" width="{width}" height="100" viewBox="0 0 {width} 100" role="img">'
            f'<title>{title}</title>{body}</svg>\n')


def render(svg_path, png_path, width=None, height=None):
    cmd = ["rsvg-convert", "-o", str(png_path)]
    if width: cmd += ["-w", str(width)]
    if height: cmd += ["-h", str(height)]
    subprocess.run(cmd + [str(svg_path)], check=True)


def svg_size(text):
    m = re.search(r'<svg[^>]*width="([\d.]+)"[^>]*height="([\d.]+)"', text)
    return int(float(m.group(1))), int(float(m.group(2)))


def write_marks():
    for cw in COLOURWAYS:
        d = BRAND / "marks" / cw
        d.mkdir(parents=True, exist_ok=True)
        for size in (16, 24, 32, 64, 256, 1024):
            (d / f"{size}.svg").write_text(mark_svg(cw, size))
            render(d / f"{size}.svg", d / f"{size}.png", size, size)
        for kind in ("horizontal", "signed"):
            svg = lockup_svg(cw, kind == "signed")
            (d / f"{kind}.svg").write_text(svg)
            render(d / f"{kind}.svg", d / f"{kind}.png", height=400)


def rewrite_composites():
    """Composite artwork keeps its layout, type and legal line; only the frame of every mark in it is redrawn."""
    files = [BRAND / "Identity.svg", *sorted((BRAND / "applications").glob("*.svg"))]
    for f in files:
        text = f.read_text()
        for old, new in RETIRED.items():
            text = text.replace(f'd="{old}"', f'd="{new}"')
        f.write_text(text)
        w, h = svg_size(text)
        render(f, f.with_suffix(".png"), w, h)


def write_readme_lockups():
    out = ROOT / "docs/assets/readme"
    (out / "lockup-dark.svg").write_text(lockup_svg("Lilac-Nights", False))
    (out / "lockup-light.svg").write_text(lockup_svg("Day", False))


# ---- proofs ----
def text_svg(face, text, x, base, cap, fill, anchor="start", track=0.0):
    if anchor == "middle": x -= face.width(text, cap, track) / 2
    elif anchor == "end": x -= face.width(text, cap, track)
    return face.paths(text, x, base, cap, fill, track)


def proof_arc(tmp):
    """Axis-Arc: the primary mark, the pixel-grid sizes at 1x on white and black, the colourways, the lockups."""
    W, H = 840, 840
    p = [f'<rect width="{W}" height="{H}" fill="#0D0D10"/>',
         text_svg(GROTESK, "Nocten / Axis", 36, 45, 15, "#F1E9FF"),
         text_svg(PLEX, "FROZEN AXIS · DEPTH 2.8 · WEIGHT 4.5 · CENTRE 45 · RADIUS 12.5", 804, 43, 8.5, "#B9A0E7", "end")]
    # primary, optical frame and the frozen Axis alone
    for i, (label, grp) in enumerate([
            ("Primary", mark_group("Lilac-Nights", x=40, y=70, scale=2.0)),
            ("Optical, 32 px and less", mark_group("Lilac-Nights", x=320, y=70, scale=2.0, optical=True)),
            ("Frozen Axis", f'<g transform="translate(600 70) scale(2)"><path fill="#F1E9FF" d="{CORE} {BASE}"/></g>')]):
        p.append(grp)
        p.append(text_svg(PLEX, label, 140 + 280 * i, 262, 10, "#B9A0E7" if i != 1 else "#F1E9FF", "middle"))
    # 1x rows
    for row, (bg, cw) in enumerate([("#FFFFFF", "Ink"), ("#000000", "White")]):
        y0 = 290 + row * 122
        p.append(f'<rect y="{y0}" width="{W}" height="122" fill="{bg}"/>')
        p.append(mark_group(cw, x=40, y=y0 + 6, scale=1.1))
        for i, size in enumerate((16, 24, 32, 64)):
            cx = 300 + i * 140
            scale = 1 if size in PIXEL else size / 100
            p.append(mark_group(cw, size, x=cx - size / 2, y=y0 + 50 - size / 2, scale=scale))
            p.append(text_svg(PLEX, f"{size} px", cx, y0 + 104, 9, "#0D0D10" if row == 0 else "#FFFFFF", "middle"))
    # colourways on their own surfaces (Paper on paper)
    names = [("Lilac-Nights", "Lilac Nights"), ("Ember", "Ember"), ("Tide", "Tide"), ("Orchard", "Orchard"), ("Paper", "Paper")]
    for i, (cw, label) in enumerate(names):
        x0 = 8 + i * 165
        p.append(f'<rect x="{x0}" y="548" width="160" height="132" rx="6" fill="{SURFACE[cw]}" stroke="#2A2533"/>')
        p.append(mark_group(cw, x=x0 + 45, y=556, scale=0.7))
        p.append(text_svg(PLEX, label, x0 + 80, 664, 10, COLOURWAYS[cw][2], "middle"))
    # lockups
    hz = lockup_svg("Lilac-Nights", False)
    sg = lockup_svg("Lilac-Nights", True)
    inner = lambda s: re.sub(r"^<svg[^>]*>(<title>.*?</title>)?|</svg>\s*$", "", s)
    p.append(f'<g transform="translate(40 720) scale(1.05)">{inner(hz)}</g>')
    p.append(f'<g transform="translate(440 720) scale(1.05)">{inner(sg)}</g>')
    svg = tmp / "Axis-Arc.svg"
    svg.write_text(f'<svg xmlns="http://www.w3.org/2000/svg" width="{W}" height="{H}" viewBox="0 0 {W} {H}">{"".join(p)}</svg>')
    render(svg, BRAND / "proofs/Axis-Arc.png", W, H)


def proof_world(tmp):
    """Axis-World: the 24 px artwork over the prototype's original scenes (fog: Ink, night: White), at 1x."""
    out = Image.new("RGB", (600, 368))
    for i, (scene, cw, y) in enumerate([("snow", "Ink", 0.35), ("night", "White", 0.62)]):
        src = Image.open(ROOT / f"product/prototype/bg/{scene}.jpg").convert("RGB")
        w, h = src.size
        ch = round(w * 184 / 600)
        top = max(0, min(h - ch, round(h * y) - ch // 2))
        crop = src.crop((0, top, w, top + ch)).resize((600, 184), Image.LANCZOS)
        d = ImageDraw.Draw(crop)
        cx, cy = 300, 92
        d.rectangle([cx - 8, cy, cx + 8, cy], fill="#FFFFFF")
        d.rectangle([cx, cy - 8, cx, cy + 8], fill="#FFFFFF")
        icon_svg = tmp / f"world-{cw}.svg"
        icon_svg.write_text(mark_svg(cw, 32).replace('width="32" height="32"', 'width="32" height="32"'))
        icon_png = tmp / f"world-{cw}.png"
        render(icon_svg, icon_png, 32, 32)
        icon = Image.open(icon_png).convert("RGBA")
        crop.paste(icon, (380, cy - 16), icon)
        out.paste(crop, (0, i * 184))
    out.save(BRAND / "proofs/Axis-World.png")


# ---- in-game masks ----
def white_mask(svg_body, w, h, view, out):
    """Renders the shapes white on transparency; every texel is white (only alpha varies) so linear filtering and
    mipmaps never pull in a dark fringe."""
    with tempfile.TemporaryDirectory() as t:
        svg = Path(t) / "m.svg"
        png = Path(t) / "m.png"
        svg.write_text(f'<svg xmlns="http://www.w3.org/2000/svg" width="{w}" height="{h}" viewBox="{view}" fill="#FFFFFF">{svg_body}</svg>')
        render(svg, png, w, h)
        a = Image.open(png).convert("RGBA").getchannel("A")
    img = Image.new("RGBA", (w, h), (255, 255, 255, 0))
    img.putalpha(a)
    img.save(out, optimize=True)


def write_game_masks():
    brand = RES / "textures/gui/brand"
    sprites = RES / "textures/gui/sprites"
    brand.mkdir(parents=True, exist_ok=True)
    frame = f'<path d="{FRAME}"/><path transform="translate(100 0) scale(-1 1)" d="{FRAME}"/>'
    optical = f'<path d="{FRAME_OPTICAL}"/><path transform="translate(100 0) scale(-1 1)" d="{FRAME_OPTICAL}"/>'
    axis = f'<path d="{CORE} {BASE}"/>'
    white_mask(frame, 1024, 1024, "0 0 100 100", brand / "frame.png")
    white_mask(axis, 1024, 1024, "0 0 100 100", brand / "axis.png")
    white_mask(optical, 256, 256, "0 0 100 100", brand / "frame_optical.png")
    # The name for the opening: 1024 x 256, cap height 192 px, baseline at y = 216, centred (Ui/BrandArt rely on it).
    cap, base, tw, th = 192, 216, 1024, 256
    x = (tw - GROTESK.width("Nocten", cap, NAME_TRACK)) / 2
    white_mask(GROTESK.paths("Nocten", x, base, cap, "#FFFFFF", NAME_TRACK), tw, th, f"0 0 {tw} {th}", brand / "wordmark.png")
    # Atlas fallback (used only if the texture above cannot be created).
    white_mask(frame, 256, 256, "0 0 100 100", sprites / "mark_frame.png")
    white_mask(axis, 256, 256, "0 0 100 100", sprites / "mark_axis.png")
    for old in ("mark.png", "mark_arcs.png", "mark_core.png", "mark_base.png"):
        (sprites / old).unlink(missing_ok=True)


# ---- tokens and guidelines ----
def lum(hex_):
    c = [int(hex_[i:i + 2], 16) / 255 for i in (1, 3, 5)]
    c = [v / 12.92 if v <= 0.04045 else ((v + 0.055) / 1.055) ** 2.4 for v in c]
    return 0.2126 * c[0] + 0.7152 * c[1] + 0.0722 * c[2]


def contrast(a, b):
    la, lb = sorted((lum(a), lum(b)), reverse=True)
    return round((la + 0.05) / (lb + 0.05), 2)


def write_tokens():
    f = BRAND / "tokens.json"
    t = json.loads(f.read_text())
    t["modes"]["Paper"] = {"surface": "#F8F7F5", "structure": "#6B5E46", "selection": "#25211B", "text": "#25211B", "danger": "#AF2141"}
    t["contrastOnSurface"] = {m: {k: contrast(v, c["surface"]) for k, v in c.items() if k != "surface"} for m, c in t["modes"].items()}
    t["symbol"].update({"frame": {"outerRadius": 38, "innerRadius": 27, "centre": [50, 52], "crownOpening": 14,
                                  "feetY": 52, "note": "two open brackets; only the frame was redrawn, the Axis is frozen"}})
    f.write_text(json.dumps(t, indent=2) + "\n")
    return t


def write_guidelines(tokens):
    f = BRAND / "brand-guidelines.html"
    html = f.read_text()
    rows = ["<tr><th>Mode</th><th>Surface</th><th>Structure</th><th>Selection</th><th>Text</th><th>Danger</th></tr>"]
    for m, c in tokens["modes"].items():
        k = tokens["contrastOnSurface"][m]
        cells = "".join(f'<td style="color:{c[r]}">{c[r]}<br>{k[r]:.2f}:1</td>' for r in ("structure", "selection", "text", "danger"))
        rows.append(f'<tr style="background:{c["surface"]};color:{c["text"]}"><td>{m}</td><td>{c["surface"]}</td>{cells}</tr>')
    html = re.sub(r"<table>.*?</table>", "<table>" + "".join(rows) + "</table>", html, flags=re.S)
    old_small = "<p>Choose the exact 16, 24 or 32 px artwork for small displays."
    new_small = ("<p>The symbol, Axis, is two open brackets around the selected diamond, above the Subtle Arc. The Axis "
                 "geometry is frozen: base depth 2.8, weight 4.5, diamond centre 45 on the 100 grid, radius 12.5. Only the "
                 "brackets around it may be redrawn. Choose the exact 16, 24 or 32 px artwork for small displays.")
    if new_small not in html:
        html = html.replace(old_small, new_small)
    html = html.replace("<p>Dark is Lilac Nights. Use Day artwork on pale backgrounds.",
                        "<p>Dark is Lilac Nights. Paper is the light theme: warm ink on paper. Use Paper or Day artwork on pale backgrounds.")
    html = html.replace("Use the 256 master for other large sizes.", "Use the 256 or 1024 master for other sizes.")

    def embed(m):
        png = BRAND / f"{m.group(1)}.png"
        return f'<img alt="{m.group(1)}" src="data:image/png;base64,{base64.b64encode(png.read_bytes()).decode()}"'
    html = re.sub(r'<img alt="([^"]+)" src="data:image/png;base64,[A-Za-z0-9+/=]+"', embed, html)
    f.write_text(html)


if __name__ == "__main__":
    write_marks()
    rewrite_composites()
    write_readme_lockups()
    with tempfile.TemporaryDirectory() as t:
        proof_arc(Path(t))
        proof_world(Path(t))
    write_game_masks()
    write_guidelines(write_tokens())
    print("brand marks written")
