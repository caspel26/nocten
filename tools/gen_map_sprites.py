# /// script
# dependencies = ["pillow"]
# ///
"""Generates the minimap's sprites: white, anti-aliased shapes that the mod tints at draw time.

map_disc         filled circle (the round map's glass, radar dots)
map_ring         thin circle outline (the round map's ring)
map_square       rounded square with 20% corners (the square map's glass; same corners as core MapRaster.mask)
map_square_ring  its outline
map_shadow       soft round shadow: a blurred disc, 68 gu of map inside 86 gu of sprite (margin 9 gu)
map_square_shadow the same for the rounded square
map_arrow        the player's arrowhead, pointing up

Run: uv run tools/gen_map_sprites.py
"""
from pathlib import Path
from PIL import Image, ImageDraw, ImageFilter

OUT = Path(__file__).resolve().parent.parent / "fabric/common/resources/assets/nocten/textures/gui/sprites"
N, SS = 256, 4  # sprite size, supersampling
# the ring is 1.1 gu wide on the 68-gu map
RING = N * 1.1 / 68


def white(alpha):
    img = Image.new("RGBA", alpha.size, (255, 255, 255, 0))
    img.putalpha(alpha)
    return img


def shape(draw_fn, n=N):
    big = Image.new("L", (n * SS, n * SS), 0)
    draw_fn(ImageDraw.Draw(big), n * SS)
    return white(big.resize((n, n), Image.LANCZOS))


def disc(d, s):
    d.ellipse([SS * 0.5, SS * 0.5, s - SS * 0.5, s - SS * 0.5], fill=255)


def ring(d, s):
    w = RING * SS
    d.ellipse([SS * 0.5, SS * 0.5, s - SS * 0.5, s - SS * 0.5], fill=255)
    d.ellipse([SS * 0.5 + w, SS * 0.5 + w, s - SS * 0.5 - w, s - SS * 0.5 - w], fill=0)


def square(d, s):
    d.rounded_rectangle([SS * 0.5, SS * 0.5, s - SS * 0.5, s - SS * 0.5], radius=s * 0.2, fill=255)


def square_ring(d, s):
    w = RING * SS
    d.rounded_rectangle([SS * 0.5, SS * 0.5, s - SS * 0.5, s - SS * 0.5], radius=s * 0.2, fill=255)
    d.rounded_rectangle([SS * 0.5 + w, SS * 0.5 + w, s - SS * 0.5 - w, s - SS * 0.5 - w], radius=s * 0.2 - w, fill=0)


def arrow(d, s):
    k = s / 64
    d.polygon([(32 * k, 5 * k), (55 * k, 57 * k), (32 * k, 45 * k), (9 * k, 57 * k)], fill=255)


def shadow(rounded):
    """Blurred silhouette; the map (68 gu) sits in the middle of an 86-gu sprite, the blur fades out by the edge."""
    k = 68 / 86
    big = Image.new("L", (N * SS, N * SS), 0)
    d = ImageDraw.Draw(big)
    m = N * SS * (1 - k) / 2
    box = [m, m, N * SS - m, N * SS - m]
    if rounded:
        d.rounded_rectangle(box, radius=(N * SS - 2 * m) * 0.2, fill=255)
    else:
        d.ellipse(box, fill=255)
    img = big.resize((N, N), Image.LANCZOS).filter(ImageFilter.GaussianBlur(N * 3.2 / 86))
    # taper to zero at the sprite's border so no edge shows
    a = img.load()
    for yy in range(N):
        for xx in range(N):
            e = min(xx, yy, N - 1 - xx, N - 1 - yy) / (N * 0.12)
            a[xx, yy] = int(a[xx, yy] * min(1.0, e))
    return white(img)


if __name__ == "__main__":
    shadow(False).save(OUT / "map_shadow.png")
    shadow(True).save(OUT / "map_square_shadow.png")
    shape(disc).save(OUT / "map_disc.png")
    shape(ring).save(OUT / "map_ring.png")
    shape(square).save(OUT / "map_square.png")
    shape(square_ring).save(OUT / "map_square_ring.png")
    shape(arrow, 64).save(OUT / "map_arrow.png")
    print("wrote", OUT)
