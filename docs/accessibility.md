# Accessibility: measured contrast

The table uses the formulas in `core/src/test/java/dev/caspel/nocten/core/ContrastReportTest.java` (WCAG 2.x relative luminance,
run with `./gradlew :core:test`, written to `core/build/reports/contrast.md`). The opaque High contrast column was recalculated directly from the theme RGB values.

Grounds measured, for each of the five themes in core `Themes`:
- **Background**: the theme `background` colour (opaque).
- **Deep**: the theme `deep` colour (the selection node interior, panel tint).
- **Pennant on snow**: the pennant glass (`mix(background, deep, 0.4)` at 83%) over pure white, the worst case in game.
- **Menu veil on snow**: the menu veil (`mix(background, deep, 0.25)` at 69%, `Ui.VEIL`, used by Settings and Prism) over
  pure white. The vanilla blur under it does not darken, so this is the worst case for any Nocten menu over snow or sky.
- **Veil + label backing on snow**: the same, plus the local Shade backing `Ui.protect()` draws under labels that sit
  straight on the world (Theme role names, Prism warnings), at 44% (`Ui.BACKING`).
- **High contrast on snow**: Settings > Accessibility > High contrast: the opaque veil (`Ui.VEIL_HC`); secondary text is
  drawn near white (`#F0EEF6`) in this mode.

Secondary text is now opaque (`Ui.dim()`: the structure tint mixed toward grey, about `#E2DEEB` for Lilac Nights,
audit #02/#03 asks for at least `#D1CCDF`); before it was white tinted at 78% alpha and lost contrast over bright worlds.

Thresholds: 4.5:1 for text, 3:1 for graphics and large accents (WCAG 1.4.3 / 1.4.11).

| Theme | Role | Background | Deep | Pennant on snow | Menu veil on snow | Veil + label backing on snow | High contrast on snow |
|---|---|---|---|---|---|---|---|
| Lilac Nights | Text (white) (needs 4.5:1) | 19.4 | 15.2 | 10.7 | 6.7 | 11.4 | 18.5 |
| Lilac Nights | Secondary text (needs 4.5:1) | 14.6 | 11.4 | 8.0 | 5.0 | 8.6 | 16.1 |
| Lilac Nights | Structure (thread) (needs 3.0:1) | 8.5 | 6.7 | 4.7 | 2.9 **fail** | 5.0 | 8.2 |
| Lilac Nights | Selection (needs 3.0:1) | 16.5 | 12.9 | 9.1 | 5.7 | 9.7 | 15.7 |
| Lilac Nights | Highlight (needs 3.0:1) | 6.7 | 5.3 | 3.7 | 2.3 **fail** | 4.0 | 6.4 |
| Lilac Nights | Danger (graphic) (needs 3.0:1) | 7.1 | 5.5 | 3.9 | 2.4 **fail** | 4.2 | 6.7 |
| Lilac Nights | Danger text (needs 4.5:1) | 9.6 | 7.6 | 5.3 | 3.3 **fail** | 5.7 | 9.2 |
| Ember | Text (white) (needs 4.5:1) | 19.5 | 15.4 | 10.8 | 6.7 | 11.5 | 18.6 |
| Ember | Secondary text (needs 4.5:1) | 15.0 | 11.8 | 8.3 | 5.2 | 8.9 | 16.2 |
| Ember | Structure (thread) (needs 3.0:1) | 10.5 | 8.3 | 5.8 | 3.6 | 6.2 | 10.1 |
| Ember | Selection (needs 3.0:1) | 17.4 | 13.8 | 9.7 | 6.0 | 10.3 | 16.7 |
| Ember | Highlight (needs 3.0:1) | 9.3 | 7.3 | 5.2 | 3.2 | 5.5 | 8.9 |
| Ember | Danger (graphic) (needs 3.0:1) | 7.1 | 5.6 | 3.9 | 2.5 **fail** | 4.2 | 6.8 |
| Ember | Danger text (needs 4.5:1) | 9.7 | 7.6 | 5.4 | 3.3 **fail** | 5.7 | 9.3 |
| Tide | Text (white) (needs 4.5:1) | 19.3 | 13.3 | 10.1 | 6.5 | 11.2 | 18.1 |
| Tide | Secondary text (needs 4.5:1) | 15.1 | 10.4 | 7.9 | 5.1 | 8.8 | 15.7 |
| Tide | Structure (thread) (needs 3.0:1) | 11.6 | 8.0 | 6.1 | 3.9 | 6.8 | 10.9 |
| Tide | Selection (needs 3.0:1) | 18.4 | 12.7 | 9.7 | 6.2 | 10.7 | 17.2 |
| Tide | Highlight (needs 3.0:1) | 9.7 | 6.7 | 5.1 | 3.3 | 5.7 | 9.1 |
| Tide | Danger (graphic) (needs 3.0:1) | 7.0 | 4.8 | 3.7 | 2.4 **fail** | 4.1 | 6.6 |
| Tide | Danger text (needs 4.5:1) | 9.6 | 6.6 | 5.0 | 3.2 **fail** | 5.6 | 9.0 |
| Orchard | Text (white) (needs 4.5:1) | 19.2 | 14.6 | 10.4 | 6.5 | 11.2 | 18.3 |
| Orchard | Secondary text (needs 4.5:1) | 15.1 | 11.5 | 8.2 | 5.1 | 8.9 | 15.9 |
| Orchard | Structure (thread) (needs 3.0:1) | 11.7 | 8.9 | 6.3 | 4.0 | 6.8 | 11.1 |
| Orchard | Selection (needs 3.0:1) | 18.6 | 14.2 | 10.1 | 6.3 | 10.9 | 17.7 |
| Orchard | Highlight (needs 3.0:1) | 10.9 | 8.3 | 5.9 | 3.7 | 6.4 | 10.4 |
| Orchard | Danger (graphic) (needs 3.0:1) | 7.0 | 5.3 | 3.8 | 2.4 **fail** | 4.1 | 6.7 |
| Orchard | Danger text (needs 4.5:1) | 9.5 | 7.3 | 5.2 | 3.2 **fail** | 5.6 | 9.1 |
| Paper | Text (white) (needs 4.5:1) | 18.9 | 14.6 | 10.2 | 6.4 | 10.9 | 17.9 |
| Paper | Secondary text (needs 4.5:1) | 15.0 | 11.6 | 8.1 | 5.1 | 8.6 | 15.6 |
| Paper | Structure (thread) (needs 3.0:1) | 12.7 | 9.8 | 6.8 | 4.3 | 7.3 | 12.0 |
| Paper | Selection (needs 3.0:1) | 18.9 | 14.6 | 10.2 | 6.4 | 10.9 | 17.9 |
| Paper | Highlight (needs 3.0:1) | 11.7 | 9.0 | 6.3 | 3.9 | 6.7 | 11.1 |
| Paper | Danger (graphic) (needs 3.0:1) | 6.9 | 5.3 | 3.7 | 2.3 **fail** | 4.0 | 6.5 |
| Paper | Danger text (needs 4.5:1) | 9.4 | 7.3 | 5.1 | 3.2 **fail** | 5.4 | 8.9 |

Menu hints use the same opaque secondary colour as descriptions. The minimum menu text scale is 0.86.

**Minimum text size** (2026-12-30, `Ui.legible`): one rule for every Nocten text, in physical pixels of cap height.
Body text (requested at the body size or larger) never drops below 8 px, smaller text (captions, counts, key labels)
never below 7 px; `Ui.width` applies the same rule, so centred and right-aligned text stays aligned. At 854x480, GUI
scale 2 (1.33 px per gu) the body and small sizes sit right on the two floors and the 0.6 to 0.78 captions (Nexus slot
keys and names, effect amplifiers, the minimap N, marker counts, waypoint distances, compass intercardinals) grow by up
to a third. The floor raises a size by at most a third, so a window under 480 px tall gets smaller text rather than
broken layouts. Captions at the floor are drawn in opaque colours (the Nexus slot keys and effect amplifiers used to
be 75 to 80% alpha). The Theme editor's toy HUD on the title screen stays tiny on purpose (`Ui.textFixed`).

**Paper is the light theme** (2026-12-30): Paper's Glass role was a Lilac-like navy (`#2B2238`); it is now a warm ink
(`#2D2820`), so the glass that stays dark in Paper (menus, HUD panels, the lore pennant) reads warm instead of night
blue (the Paper rows above are regenerated; text still passes everywhere it did). Light surfaces take core
`InventoryPalette`'s light mapping through `Ui.light`: the introduction card in Paper is paper with warm ink (ink on
card 14.9:1, secondary 7.7:1, links and focus in the theme's secondary 5.9:1), the inventory's model portal is a pale
sky over a darker ridge (it stayed a night sky before), and the HUD's selected-slot well is the Paper inventory well.
Across the five presets, links (55% white mixed into the thread) reach at least 4.74:1 on the veil over white.
Secondary text reaches 5.58:1 on a regular card and 6.82:1 on a selected card over white.
These calculations cover the preset colours at rest.

## Reading the results

- On the theme background, the theme deep tone and the pennant (even on snow) **every role passes in every theme**.
- **Menu veil on snow** (69%): white text 6.5:1 or better and secondary text 5.0:1 or better in every theme, so all
  regular menu text passes over a pure white world (before this change: secondary 3.4 to 3.6:1, fail). What still fails
  there is danger text (3.2 to 3.3:1) and some accent graphics (highlight, danger, Lilac's thread at 2.9:1).
- **Veil + label backing**: everything passes, danger text included (5.4:1 or better). Nocten draws that backing under
  danger-coloured labels that sit on the world (Prism's compatibility warnings) and uses glass cards for Theme role names.
- **High contrast**: everything passes in every theme (danger text 6.8:1 or better, secondary text 11.9:1 or better).
- `ContrastReportTest` asserts the white and secondary text on a protected label, and secondary text with High contrast,
  for every theme; a palette change that breaks them fails the build.
- The palette was **not changed**: the colour values are part of the approved design (DESIGN_SPEC, ui/09) and the Theme
  editor owns them. The Theme editor's scene thumbnails now measure the weakest text role against 12 colours sampled
  from the scene right behind the pennant text and label the figure as an estimate (`≈`).
- Settings > Accessibility offers Reduced motion, the low-health red edges (a soft vignette; static with Reduced motion, crisp borders with High contrast) and High contrast; the critical-health number
  is always shown. Keyboard: every Nocten menu can be used without a mouse (Tab between areas, arrows inside, Enter or
  Space to act, Esc to go back), with a 1-gu focus outline 2 gu outside the focused control; Minecraft's narrator reads
  the focused control when it is on.
- Minimap and waypoints: with High contrast the minimap's glass is opaque, its ring white and doubled, and no glow or
  halo is drawn; with Reduced motion the map does not glide and world waypoints do not bob. Waypoint names in the world
  and the Nether hint are drawn with a text shadow on the world, like the death marker; their contrast over a bright
  world was looked at in captures, not measured by `ContrastReportTest`. The waypoint prompt and list are keyboard-only
  usable (Enter, Esc, Tab / arrows, R, Delete, Ctrl+Z) and the narrator reads the focused waypoint.

## Nocten inventory

The inventory's colours come from core `InventoryPalette` (docs/design/inventory.md, "Material and type"), tested by
`InventoryPaletteTest.textAndControlsKeepTheirContrastInEveryTheme`: for each of the five themes, with and without High
contrast (and the Paper light mapping), the card is composited over its veil over five grounds (black, mid grey, white,
grass green, pale sky) and the test asserts **4.5:1** for ink, secondary text, links and counts on wells, and **3:1** for
the focus colour. Lilac Nights lands on the study's anchors (card `#201C30` at 93%, well `#141321`, ink `#F7F5FC`,
secondary `#D1CCDF`), Paper on its light targets (card `#F7F4ED`, well `#E7E2DA`, warm ink `#25211B`, secondary `#524E46`).

- Item tooltips keep every line's own colour but move it toward the ink until it reads at 4.5:1 on the card
  (`InventorySkin.readable`), so rarity and server colours survive on both the dark and the Paper card.
- Stack counts are white on a dark 0.8-gu keyline, readable on dark and light wells alike.
- **High contrast**: opaque card, veil at least 90%, white 1-gu outlines on every well, a double focus ring with an
  outer keyline, the connector keyed, no glow (black-on-white on Paper).
- **Reduced motion**: no entrance ease, no hover ramps, no transfer flashes; the static connector and ring stay.
- State is never colour alone: focus has a ring and a diamond, invalid targets a slash, drag targets an inset.
- Keyboard: Tab / arrows / Enter / Space / Shift+Enter reach and act on every slot and control; the narrator reads the
  group, slot, item, count and the carried stack.

## Introduction (first run)

Added in the 2026-12-29 pass; checked in game, not part of the contrast report. Step 1 (theme cards): Left and Right
move between the five cards, a click picks one, Enter goes on. Step 2: Up and Down move between Layout, Spacing, HUD size
and Motion, Left and Right change the value. Step 3: the real slot keys, scroll and the Nexus key. Esc skips and leaves
every setting as it was; each choice is narrated when Minecraft's narrator is on. With Reduced motion the opening is 0.5 s
of fades, the cards do not travel and the thread of Pulse and Echo is drawn at once. The theme-card names are not part of the contrast report (not measured).


## Inventory character

Turning the character is a pointer-only extra: drag in the portal, double click to face front. Nothing depends on it.
With Reduced motion the breathing, the flick inertia and the return spring are off: the character stays where it was
left until a double click. The keyboard cannot turn it (a documented gap; there is no information in the rotation).

## Changes of 2026-12-30

- The introduction no longer overwrites Reduced motion: "Use defaults" and Finish keep each profile's own motion setting
  unless the Motion row was touched in the introduction. Its theme cards use opaque white outlines with High contrast.
- Theme card motion (hover lift, travelling light, ring on pick) and the staggered entrances of Studio, Theme and Prism
  follow Reduced motion (no travel, short fades). The lit signature line on panels is off with High contrast.
- A modal (Save / Discard / Continue editing) now swallows typing, scrolling and dragging, so nothing changes behind it.
- Unmapped keys no longer behave like letters or arrows in Nocten menus.
- Inventory close fade: 90 ms, none with Reduced motion.
- Orchard and Paper have their own colours; the contrast table above is regenerated from them (menu veil over snow still
  fails for a few accent graphics, as before; text passes).
