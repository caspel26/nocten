# Accessibility: measured contrast

Numbers come from `core/src/test/java/dev/caspel/nocten/core/ContrastReportTest.java` (WCAG 2.x relative luminance,
run with `./gradlew :core:test`, written to `core/build/reports/contrast.md`). Nothing here is estimated by eye.

Grounds measured, for each of the five themes in core `Themes`:
- **Background**: the theme `background` colour (opaque).
- **Deep**: the theme `deep` colour (the selection node interior, panel tint).
- **Pennant on snow**: the pennant glass (`mix(background, deep, 0.4)` at 83%) over pure white, the worst case in game.
- **Menu veil on snow**: the menu veil (`mix(background, deep, 0.25)` at 63%, Settings / Pulse / Echo) over pure white.
  The vanilla blur under it does not darken, so this is the worst case for any Nocten menu opened over snow or a white sky.

Thresholds: 4.5:1 for text, 3:1 for graphics and large accents (WCAG 1.4.3 / 1.4.11).

| Theme | Role | Background | Deep | Pennant on snow | Menu veil on snow |
|---|---|---|---|---|---|
| Lilac Nights | Text (white) (needs 4.5:1) | 19.4 | 15.2 | 10.7 | 5.3 |
| Lilac Nights | Secondary text (needs 4.5:1) | 10.0 | 8.3 | 6.2 | 3.4 **fail** |
| Lilac Nights | Structure (thread, links) (needs 3.0:1) | 8.5 | 6.7 | 4.7 | 2.3 **fail** |
| Lilac Nights | Selection (needs 3.0:1) | 16.5 | 12.9 | 9.1 | 4.5 |
| Lilac Nights | Highlight (needs 3.0:1) | 6.7 | 5.3 | 3.7 | 1.8 **fail** |
| Lilac Nights | Danger (graphic) (needs 3.0:1) | 7.1 | 5.5 | 3.9 | 1.9 **fail** |
| Lilac Nights | Danger text (needs 4.5:1) | 9.6 | 7.6 | 5.3 | 2.7 **fail** |
| Ember | Text (white) (needs 4.5:1) | 19.5 | 15.4 | 10.8 | 5.4 |
| Ember | Secondary text (needs 4.5:1) | 10.5 | 8.6 | 6.5 | 3.6 **fail** |
| Ember | Structure (thread, links) (needs 3.0:1) | 10.5 | 8.3 | 5.8 | 2.9 **fail** |
| Ember | Selection (needs 3.0:1) | 17.4 | 13.8 | 9.7 | 4.8 |
| Ember | Highlight (needs 3.0:1) | 9.3 | 7.3 | 5.2 | 2.6 **fail** |
| Ember | Danger (graphic) (needs 3.0:1) | 7.1 | 5.6 | 3.9 | 2.0 **fail** |
| Ember | Danger text (needs 4.5:1) | 9.7 | 7.6 | 5.4 | 2.7 **fail** |
| Tide | Text (white) (needs 4.5:1) | 19.3 | 13.3 | 10.1 | 5.2 |
| Tide | Secondary text (needs 4.5:1) | 10.6 | 7.8 | 6.3 | 3.5 **fail** |
| Tide | Structure (thread, links) (needs 3.0:1) | 11.6 | 8.0 | 6.1 | 3.1 |
| Tide | Selection (needs 3.0:1) | 18.4 | 12.7 | 9.7 | 5.0 |
| Tide | Highlight (needs 3.0:1) | 9.7 | 6.7 | 5.1 | 2.6 **fail** |
| Tide | Danger (graphic) (needs 3.0:1) | 7.0 | 4.8 | 3.7 | 1.9 **fail** |
| Tide | Danger text (needs 4.5:1) | 9.6 | 6.6 | 5.0 | 2.6 **fail** |
| Orchard | Text (white) (needs 4.5:1) | 19.2 | 15.2 | 10.7 | 5.2 |
| Orchard | Secondary text (needs 4.5:1) | 10.6 | 8.8 | 6.6 | 3.6 **fail** |
| Orchard | Structure (thread, links) (needs 3.0:1) | 11.7 | 9.3 | 6.5 | 3.2 |
| Orchard | Selection (needs 3.0:1) | 18.6 | 14.8 | 10.3 | 5.1 |
| Orchard | Highlight (needs 3.0:1) | 6.6 | 5.3 | 3.7 | 1.8 **fail** |
| Orchard | Danger (graphic) (needs 3.0:1) | 7.0 | 5.5 | 3.9 | 1.9 **fail** |
| Orchard | Danger text (needs 4.5:1) | 9.5 | 7.6 | 5.3 | 2.6 **fail** |
| Paper | Text (white) (needs 4.5:1) | 18.9 | 15.2 | 10.4 | 5.2 |
| Paper | Secondary text (needs 4.5:1) | 10.7 | 9.0 | 6.6 | 3.6 **fail** |
| Paper | Structure (thread, links) (needs 3.0:1) | 12.7 | 10.2 | 7.0 | 3.5 |
| Paper | Selection (needs 3.0:1) | 18.9 | 15.2 | 10.4 | 5.2 |
| Paper | Highlight (needs 3.0:1) | 6.5 | 5.3 | 3.6 | 1.8 **fail** |
| Paper | Danger (graphic) (needs 3.0:1) | 6.9 | 5.5 | 3.8 | 1.9 **fail** |
| Paper | Danger text (needs 4.5:1) | 9.4 | 7.6 | 5.2 | 2.6 **fail** |

## Reading the results

- On the theme background, the theme deep tone and the pennant (even on snow) **every role passes in every theme**.
  White text never drops below 10.1:1, danger text never below 5.0:1, the selection ring never below 9.1:1.
- **Failures are all in the last column**: a menu opened over a pure white world. White primary text still passes
  (5.3:1 or better in every theme, raised from 3.2:1 by darkening the menu veil from 47% to 63% in this change),
  but secondary text (3.4 to 3.6:1), danger text (2.6 to 2.7:1), the highlight tone and some structure tones do not.
- The palette was **not changed**: the colour values are part of the approved design (DESIGN_SPEC, ui/09) and the Theme
  editor owns them. The failing cases are a property of the veil over a bright world, not of the palette on its own
  grounds. Known fix options, not applied: a luminance-adaptive veil (DESIGN_SPEC already does this for the HUD thread,
  `0.28 + 0.40 * need`) once the async luminance probe from TECH_NOTES exists, or a stronger veil when the world is bright.
- Settings > Accessibility offers Reduced motion and the low-health red edges; the critical-health number is always shown.
