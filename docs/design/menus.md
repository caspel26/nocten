# Menus: redesign notes

The menu redesign follows the art direction spec (sections 1 to 4 and 7 to 8 are the phase A contract) and the
independent UX audit. This file records what each phase built, where it deviates from the spec and why, and what the
next phase must know. Code paths are relative to `fabric/common/client/java/dev/caspel/nocten/fabric/` unless noted.

## Phase A: the shared foundation

Phase A changes what every menu is built from. Screens are only adapted so nothing breaks; they are recomposed in the
later phases (P1.1 Settings, P1.2 rail and hub, P1.3 Theme and Prism, P1.4 Studio, Nexus and onboarding, P2 Pulse,
Echo and Waypoints).

### 1. Menu units (spec 2.1)

- `core/.../MenuMetrics` holds the rule: `ppu = clamp(guiScale x 0.75, 4/3, 3) x size` physical pixels per unit,
  `W = framebuffer width / ppu`, `H = framebuffer height / ppu`, with Small 0.85, Medium 1.0, Large 1.25. It also
  holds the responsive bands (`tier`: wide at 660 u and over, medium 480 to 659 u, narrow below) and the short-window
  rule (`isShort` below 310 u, `margin` 24 u or 8 u) and `snap` to whole physical pixels.
- `MenuSpace` applies it with the effective GUI scale (Minecraft resolves Auto) and the new preference.
  `guiPerUnit()` is the Canvas pose scale; `windowPerUnit(screen)` converts mouse positions (the game test uses it);
  `fromHud` / `toHud` convert between HUD gu and menu units, because the HUD keeps its own scale (Size) and menus meet
  it in places: the pause rail joins the hotbar thread, the Paper veil thins over the HUD band, Theme's live
  thumbnails crop the real HUD, the Settings list ends above the hearts.
- `Canvas` no longer has a fixed `H = 360`: `W` and `H` are read every frame and mouse input arrives in the same
  units. `tier()`, `isShort()` and `margin()` expose the responsive rules to screens.
- Settings > Accessibility > **Menu size** (Small / Medium / Large, default Medium) is a global client preference
  (`ClientPrefs.menuSize`, `menu.size` in `nocten-client.properties`), not per profile, with Undo like the other rows.
- `Ui.legible` keeps its floors; `Ui.menuDensity()` picks the font raster for the menus' density (it differs from the
  HUD's now). Styles are cached per face and density, so switching within a frame keeps the measured runs.
- The menu type and geometry tokens of spec 2.2 and 2.3 are in `Ui` (`CAPTION`, `TEXT_BODY`, `HEADING`, `TITLE_K`,
  `DISPLAY_K`, `SPACE_1..7`, `R_SMALL`, `R_CONTROL`, `R_PANEL`, stroke widths). Screens still use their old sizes until
  they are recomposed; only the unit changed in phase A.

What this does to the size: at 1920 x 1080 with GUI scale 3 a unit was 3 px and is now 2.25 px (853 x 480 units); at
GUI scale 2 it is 1.5 px (1280 x 720 units), half the old size. At GUI scale 4 (Auto at 1080p) the size is what it was,
on purpose: the spec ties menus to the GUI scale the player chose, and Menu size covers the rest.

### 2. Selection language and controls (spec 2.5, 2.6)

- Removed from every menu: `Canvas.aurora` (drifting lights), the rail's travelling streak and glow line, the
  backlight wash and its glow core, tab halos, glowing underlines and slider fills, the toggle's glow and overshoot,
  the lit card sheen, the diamond and lit thread stamped on every panel's top edge, the glowing progress and theme
  card lights in the introduction, the legend glow in Prism, the role glow in Theme.
- `Ui.hoverFill` (6% ink, 7% on Paper, radius 3 u), `Ui.pressFill` (10% / 12%), `Ui.quietFill`, `Ui.selectBar`
  (2 x 12 u thread bar) and `Ui.focusRing` (1 u, 1.5 u outside, 1.5 u with High contrast, immediate) are the only
  state cues. High contrast draws an opaque band and keeps the bar. The old names (`backlight`, `halo`, `underline`,
  `litFace`, `band`, `selectedRow`, `menuItem`) now draw these, so every caller (death screen included) changed at
  once.
- Controls: toggle 22 x 10 u, 3-u corners, 7-u diamond knob, 12-u travel, outCubic, outlined when off and solid
  thread when on; slider 0.8 u / 1.6 u lines with an 8-u knob; segmented choice without baseline or glow, a 1.2-u
  underline that slides 120 ms between options (`choices(..., shown)`); dropdown trigger with a hairline and chevron;
  keycap as a 3-u-radius cap with a hairline (no pill); `Ui.button` for primary / quiet / danger buttons with pressed
  and hover states; `Ui.backLink` is the one `← Back [Esc]`.
- Surfaces: `Ui.panel` (92% glass, one hairline, one shadow, no sheen), `Ui.popover` (98%, dropdowns, drawers,
  tooltips, toasts, the "n more" counts) and `Ui.modalSurface` (opaque). Dropdowns and drawers in Settings, Theme and
  Prism use them; `popoverOpen()` keeps the wheel from reaching lists under them.
- `Ui.chip` no longer draws a capsule (facts are plain text with their icon); `Ui.marker` draws nothing (no diamond
  bullet lists). Hover is silent (`Fx.Sound.HOVER` is a no-op).

### 3. Motion (spec 3)

- `core/.../MenuMotion` holds every token (veil 160, entrance 200 in three groups 30 ms apart, settled by 260, Reduced
  motion one 120-ms fade; exit 120 inCubic, 80 reduced; hover 80 / 120; focus 100; press 60 / 100; toggle 120;
  underline 120; scroll 120; tab 140; popover 140 / 90; modal 180 with a 140-ms scrim; toast 180 / 160, 2.5 s or 6 s
  with Undo; tooltip 350 + 100; onboarding step 220 with 10 u). `Ui.*_MS` read from it.
- `Canvas.group(GROUP_HEADER | GROUP_NAV | GROUP_CONTENT)` and `enterGroup` replace the per-screen `reveal(i, first,
  step, dur)` staggers. Every group travels 6 u from the thread side (the left). No row staggers anywhere.
- Replaced durations: Settings 590 ms (rows staggered 28 ms, two directions), Pulse 930 ms (700-ms thread drawing,
  50-ms line stagger), Studio about 650 ms (45-ms box stagger), the rail 480 ms (22-ms row stagger), Theme 460 ms (two
  directions), Prism 440 ms, onboarding intro 1500 ms (now 900, 300 reduced) and "You're set" 900 ms with an outBack
  bounce (now 600 / 200, no bounce, no bloom, no ring).
- The rail's focus moves 100 ms outCubic instead of a spring; the toggle uses outCubic instead of outBack.
- Toasts use the `Fx` clock (they froze with the rest in tests), pause while hovered, coalesce repeats of the same
  text, sit bottom centre above the HUD's status rows, and are opaque popovers.

### 4. Scrolling (spec 4)

- `core/.../ListScroll` is the pure model (target, shown offset easing 120 ms outCubic from where it is, wheel one row
  per notch and a page with Shift, page keeps one row of context, Home / End, reveal, proportional thumb).
- `Scroll` is one list on a Canvas: `begin(...)` measures and clips, `end(...)` draws the 12-u fades only at edges
  with more content, the 0.6-u scroll thread with a diamond grip (10-u hit area) and clickable `↑ n more` / `↓ n more`
  counts. `Canvas` routes the wheel, thumb drags, track and count clicks to the areas drawn that frame (a modal or a
  popover keeps them). Areas are keyed per list and page, so a page keeps its position.
- Lists on it: Settings (one area per category and one for search), Waypoints, Echo (every session now, not the first
  12), Pulse (the changes of each release). Prism's drawer and matrix keep their own wheel handling (they move the
  focus), dropdowns are short.
- Keys: Page Up / Down page the Settings and Waypoints lists (the focus follows); Home / End go to the ends; Settings
  changes category with Ctrl+Page Up / Down, or Page Up / Down while the categories have the focus.

### 5. Focus, Esc and Back

- Esc closes the topmost interaction first (modal, picker, dropdown, search), then leaves one level.
- The modal (`Canvas.modal(title, body, buttons, primary, danger, pick)`): buttons left to right, the first is the safe
  way back (Continue editing), focused initially and picked by Esc; width 260 u clamped to 220 to 300; Discard in
  danger text; one primary. Theme: Continue editing / Discard / Save. Prism: Continue editing / Discard / Apply and
  reload, and Continue editing / Discard and switch.
- Back is one control everywhere it appears (`← Back` with its Esc keycap). Theme's footer is now `← Back` (asks
  when there are changes) and a primary `Save`; Reset theme moved into Presets (R still resets).
- The keyboard ring is immediate and shows only after keyboard use; Tab / Shift+Tab move between regions as before.

### 6. Evidence

The `nocten-menukit-only` scenario (`menuKit` in the game test, also part of the full run) captures `kit-*`: every
screen at Small / Medium / Large at 1920 x 1080 GUI 3; Settings and the rail at 854 x 480 (GUI 1 and 2), 1280 x 720
(2, 3), 1920 x 1080 (2, 4), 2560 x 1440 (3, 4), every screen at 854 x 480 GUI 2, 2560 x 1440 GUI 3 and Large at 854
x 480; scrolling (wheel, End, Page Down, Waypoints); hover, keyboard focus, pressed, toast, dropdown and modal;
High contrast and Paper; and `motion-kit-*` stills at 0 / 60 / 120 / 200 / 260 ms of the Settings, rail, Theme and
Pulse entrances, the rail exit, the toggle, a wheel scroll and a Reduced-motion entrance. It asserts equal units at
1080p and 1440p, that the wheel, End, Home and Page Down scroll, the modal order and that Esc in the modal returns.

## Deviations from the spec (phase A)

- **HUD Studio keeps the HUD's space.** Its boxes must sit on the real widgets, so `StudioScreen.k()` returns the
  HUD's 360-tall scale; only its tool panel is drawn at menu size (a nested pose). Phase B's inspector should do the
  same: widget geometry in HUD space, chrome in menu units.
- **Screens keep their old type sizes.** The spec's type tokens exist in `Ui` but rows still draw at 1.0 / 0.92 / 0.86
  of the face. Changing every size is the recomposition itself (phase B); the unit change alone already brings menus to
  75% (GUI 3) or 50% (GUI 2) of their old size.
- **GUI scale 4 (Auto at 1080p) keeps the old size.** That is the spec's formula (clamped at 3 px per unit); Menu size
  Small is the answer for players who want smaller menus at Auto.
- **Settings keeps its 640-u composition, nav and help column.** Only the list became content-sized (at least eight
  rows), scrollable, and ends above the HUD band. The keys hint now shows only after keyboard use, as plain text.
- **Page Up / Down in Settings now page the list** (spec 4); category change moved to Ctrl+Page Up / Down (and Page Up
  / Down while the categories have the focus). The game test's `settingsInput` switches category through the hook.
- **Prism's drawer and matrix keep focus-moving wheels** instead of a `Scroll` area; their lists are recomposed in
  P1.3. Prism is now capped at 720 u wide and centred.
- **Pulse and Echo** are content-sized and their lists scroll, but keep their timeline, featured card and copy (P2).
- **The modal scrim dims the world by 55%**; the separate 35% dim of the panel underneath is not drawn (the scrim
  covers both).
- **Fade masks are gradients in the surface colour**, not alpha masks (the GUI pipeline has no mask); on glass they
  read as a fade.
- **The rail's focus fill moves with a 100-ms outCubic tween** and shows only under the pointer or after keyboard use;
  the thread bar always marks the entry Enter acts on. The same rule applies to the focused rows in Settings and Theme.
- **Theme's footer** is `← Back` + primary `Save`; Reset theme moved into Presets (spec 6.3 places it there too).

## What phase B must know

- Lay out with `W`, `H`, `tier()`, `isShort()`, `margin()`; never assume 360. Anything that meets the HUD goes through
  `MenuSpace.fromHud/toHud` (or draws inside a pose scaled to HUD space, as Theme's pennant preview and thumbnails do).
- Entrances: `enterGroup(g, GROUP_HEADER | GROUP_NAV | GROUP_CONTENT)`; no per-row timing. Other motion values come from
  `MenuMotion`.
- States: `hoverFill`, `pressFill`/`pressed(rect)`, `selectBar`, `ring(...)` (keyboard only), `button`, `backLink`,
  `popover`, `modalSurface`, `modal(title, body, buttons, primary, danger, pick)` with the safe action first.
- Lists: `Scroll area = scrollArea(key)`; `begin` / `end`; `reveal` after keyboard moves; `visible(x, y)` before
  accepting a hit on a row; `key(...)` for Page Up / Down / Home / End. Screens that translate their content (Settings,
  Prism) work because `Scroll` records the pose offset.
- `popoverOpen()` must return true while a dropdown or drawer is up, so the wheel does not reach the list beneath.
- Test hooks: `MenuSpace.windowPerUnit(screen)` converts units to window pixels (the test's `k()`), `MenuSpace.menuSize`,
  `SettingsScreen.listTarget/listOffset`, `Canvas.modalButtons()`.
