# Nocten · Axis review

**Choose A, Close, for the HUD and README.** The current symbol earns its place. The gap between the shoulders points to the same diamond that locates the selected slot in play. The arc below it does more to identify the product than another decorative detail could. The weak point is how quickly the name recedes when the lockup shrinks.

[Open the PNG at 100%](contact.png). The top field is Lilac Nights. The lower field uses the current Day artwork and both proposals on the same warm Paper surface. Heights refer to SVG boxes, so the symbol grid stays comparable across columns. The bottom row shows secondary uses.

![Current and two proposed lockups with native-size icons](contact.png)

## What to keep and what to change

- The current horizontal has a sensible 18-unit gap from shoulder to N. The capital is 41 units high against roughly 59 of visible symbol. The five lowercase letters carry most of the reading, though. At 32 px their bodies are only about 9 px high. The diamond and broad shoulders win attention first.
- The current signed version sets the credit at 15 units against 59 for the name. At the README width of 300 px that works. At a 32 px box height the credit gets less than 5 px of type. Keep the README’s separate slogan when the text needs to reflow.
- The current 16 and 24 px cuts make a pragmatic trade. A straight bar survives rasterisation well, but loses the curve. The 32 px cut restores curvature with a heavier thread. The proposals use the exact horizontal master throughout. At 16 px the 0.72 px thread is softer than the existing bar. No colour choice can entirely recover that edge.

## Two directions

Both use the bundled Space Grotesk Semibold 600 outlines (OFL), with tracking added to natural advances. Measurements use a 100-unit symbol box. The visible mark spans roughly y 20–79 after translation. The diamond sits at y 51. The baseline sits 0.285 em below the visual centre, giving the lowercase more influence than the single capital.

**[A · Close](close/dark/horizontal.svg)** gives the name 68 units, −0.012 em tracking and a 14-unit gap. The lowercase reaches nearly 11 px at 32. The bright diamond, thread and name read together. At equal height it costs about 10% more width than the current file. At fixed width the gain is smaller. The [stack](close/paper/stacked.svg) brings the name close to the thread without touching it.

**[B · Open](open/dark/horizontal.svg)** gives the name 50 units, +0.022 em tracking and a 25-unit gap. The shoulders take the text colour. The diamond and thread carry the theme, echoing selection in the HUD. This works best on a spacious opening card or [stacked cover](open/dark/stacked.svg). At 32 px the lowercase falls to about 8 px and the fine accent thread is less distinct on Paper. Keep this as an alternative for large placements.

Both stacks centre a 40-unit name below the mark. The signed and slogan files lift the name 13 units and align a single 18-unit line to its left edge. The static layout also serves reduced motion.

## Colour proofs

The SVGs are transparent. Use the specified surface underneath. Ratios compare each solid fill with its surface using relative luminance, rounded to one decimal. Thin antialiased edges have lower effective contrast.

| Folder / theme | Surface | Accent | Text | Accent / text contrast |
| --- | --- | --- | --- | --- |
| dark · Lilac Nights (default) | #0D0D10 | #B9A0E7 | #F1E9FF | 8.5 / 16.5 |
| ember · Ember | #100C0A | #F0B27A | #FFF0DF | 10.5 / 17.4 |
| tide · Tide | #0A0F11 | #8FD6CF | #E6FFFB | 11.6 / 18.4 |
| orchard · Orchard | #0C100A | #B7D488 | #F7FFE4 | 11.7 / 18.6 |
| paper · Paper light | #FAF7F1 | #705E49 | #211E1A | 5.8 / 15.5 |
| mono · Single ink | #FFFFFF | #121110 | #121110 | 18.9 / 18.9 |
| contrast · High contrast | #000000 | #FFFFFF | #FFFFFF | 21 / 21 |

The existing Paper entry in `brand/tokens.json` uses #121110 as its surface. Paper light here is a proposed warm inversion for the requested light context. The existing Day variant uses purple. No production tokens change.


> **Decision (2026-12-29, owner):** direction A, Close, is adopted for the four dark themes' `horizontal` and `signed` marks, the README lockups, the hero and the in-game lockup. Paper, Ink, White and the small icons are unchanged. See docs/status.md, follow-up pass.

> **Refinement (2027-01-02, owner feedback "too abstract and pixelated"):** the frame around the Axis is redrawn as two
> open brackets (outer radius 38 and inner 27 around (50, 52), a 14-unit opening at the crown, horizontal feet at y 52),
> so the diamond reads as the subject rather than a badge on a helmet. The Axis itself is unchanged and checked: the
> diamond and the Subtle Arc base are the same path strings in every old and new SVG (73 files compared). 16, 24 and 32 px
> keep their own pixel-grid drawings (same diamond and base as before, new brackets); an optical frame on the 100 grid is
> used in game for draws of 32 physical pixels or less. Paper is now a light colourway (warm ink #25211B, frame #6B5E46
> on #F8F7F5). Every export, the proofs, the composites' marks, the README lockups and the in-game masks come from one
> script, `tools/gen_brand_marks.py`. In game the mark and the opening's name are drawn from their own mipmapped,
> linearly filtered textures (`BrandArt`) instead of nearest-sampled atlas sprites and glyph sheets.
