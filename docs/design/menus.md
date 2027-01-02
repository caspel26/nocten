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
- Settings > Accessibility > **Menu size** (Small / Medium / Large / Extra large, default Large) is a global client preference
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

## Phase B: Settings, the rail and the hub

Phase B recomposes Settings (spec 5, 6.2), the pause rail and the hub (spec 6.1) on the phase A kit.

### 1. Settings: registry and pages (spec 5)

- **One registry.** `SettingsScreen.register()` declares every row once: a stable id (`widgets.compass`,
  `keys.arrange`...), its page, label, one-sentence help, search words, kind (switch, slider, choice, dropdown, link,
  action, key, fact) and scope. Values are whole numbers (a switch 0 / 1, a choice its index, a slider its step), so
  one path applies, compares with the default, resets, undoes and narrates every row. Label, help and search words
  live nowhere else.
- **Eight categories, four to nine rows each**: Hotbar 5, Widgets 9, Screens 4, Map 8, Item lore 4, Profiles 4, Keys 9,
  Accessibility 5 (the game test asserts 4 to 9). Two subviews open from a link row and show their path
  (`Profiles › Server profiles`, `Keys › Nexus commands`); Esc, Back and the path go up one level, to the row that
  opened them.
- **Moved**: Theme and the Theme editor leave Settings (the hub and the rail open Theme; search still finds it);
  Replay introduction and What's new are footer links; Nexus slots become the Nexus commands subview; the Server page
  is Profiles › Server profiles. Reduced motion appears once (Accessibility).
- **New rows**: Active profile (a fact, with why: kept by hand, set for this server, chosen by Shift), Shift mode
  (Automatic / Exploration / Combat, the same preference as the rail), Return delay (0 to 30 s, default 8, a global
  preference in `ClientPrefs`, read by `ShiftController` every tick through `CombatWindow.hold`).
- **Copy** (spec 7): every label in sentence case and every help one sentence under 95 characters, with no marketing
  words; the replacements of spec 7 (Highlight selected slot, Match world colours, FPS and ping, Inventory and
  containers, Biome title style, Display time, Show full lore once, Low-health border, Restore default order).
- **Scope**: profile rows follow `Editing [All profiles ▾]` (shown only when the page has a profile row; its menu
  explains each choice). Editing one profile shows a strip `Editing Combat only · Edit all profiles` and captions the
  rows that still reach every profile (player rows, core `Settings.GLOBAL`, and this computer's preferences) with
  `All profiles`. With All profiles, a value the profiles disagree on reads **Mixed** (no underline, an indeterminate
  switch, `Mixed` on sliders and dropdowns) and the help lists each profile's value; choosing a value writes it to
  every profile. The help column's `Applies to` says where a change lands.
- **Defaults and reset**: a changed row carries a 3.4-u thread diamond in the gutter every row reserves; the category
  in the nav carries one too. The help shows `Default` and, only when changed, `Reset to default` (inline: `Reset`).
  Delete on a row resets it; a double click on a slider too. The list heading offers `Reset n changes` for the page
  (one undo step), and the Nexus commands subview `Restore default order`. Every reset, Forget seen items
  (`NoctenState.seenSnapshot/seenRestore`) and Restore default order (`ClientPrefs.nexusOrder`) gives a 6-s Undo toast.
- **Search**: typing anywhere or Ctrl+F; every word must match the label, search words, category or help; results rank
  exact label, label or label-word prefix, search word, then the rest, in registry order within a rank. Results are
  two-line rows with their path above the label, the match underlined in the label, hit counts in the nav, and the
  pages' subview rows and other screens (Theme, Prism, HUD Studio switches, Replay introduction, What's new, Restore
  default Nexus order) as jump rows. No result: `Nothing matches “query”`, three close labels (edit distance on label and
  search words) as links, and Clear search. Esc clears the search first.
- **Help**: on wide windows (W ≥ 660 u) a column beside the list, plain text on the panel (never a card): the label,
  the help sentence, key conflicts, and a small fact table (Profiles, Default, Applies to) with Reset. On medium and
  narrow windows the help unfolds under the row the keyboard focused or the player clicked (120 ms outCubic, at once
  with Reduced motion); hover never unfolds it, so nothing reflows under the pointer.
- **Layout**: one content-sized surface, 620 u at most (nav 100, list 300, help 166); 438 u on medium windows;
  below 480 u the nav becomes a category dropdown. The surface keeps the height of the tallest category, so moving
  between categories never resizes it, and ends above the HUD band (the hotbar stays in view) unless the window is too
  short. The frame thread runs from the title's node to the footer; the current category's bar sits on it. Footer:
  `← Back [Esc]` left, `Replay introduction`, `What's new` and the version right, the keys hint between them only after
  keyboard use.
- **Keys page**: the keycap is the control (click or Enter listens; Esc cancels, Backspace unbinds, Delete restores the
  default, said in the help); a conflict is a danger caption under the label. The game's F3 debug keys (26.4 made them
  key mappings) are not conflicts.
- **Performance**: changed and mixed marks are worked out in one pass when the settings, the scope or an undo step
  change (at most every 500 ms otherwise), not per row per frame; labels, counts and the strip are cached.

### 2. The rail and the hub (spec 6.1)

- Both list the same nine modules in the same order, in four groups 6 u apart: Nexus (↗: it leaves the menu),
  Waypoints; Theme, HUD Studio, Prism; Settings, Shift; Pulse, Echo. Waypoints and Echo are on the pause rail now.
  Outside a world, Nexus, Waypoints and HUD Studio stay in place, unavailable, with `In a world` and a reason in their
  description; Enter on them does nothing.
- **Shift is a state**, not a row that navigates: its modes (`Auto · Explore · Combat`) sit at the end of its row, the
  mode underlined and the profile in use in ink; Enter steps, Left / Right step back and forth, a click picks a mode,
  and the description says what Shift is doing (`Automatic follows the fight. Now: Exploration.`).
- Rows 13 u, labels at the body size (8 u), values in the caption size in a right-aligned column at the end of a
  172-u band; Back to game with its Esc keycap and hairline; Pulse reads `Up to date` instead of `Nothing new`.
- Vanilla actions are unchanged and pressed on our behalf (Options, Advancements, Statistics, World options, Social and
  Other mods sub-rails with Open to LAN, Friends, reporting, server links and other mods' buttons, Save and quit or
  Disconnect), so singleplayer pause and vanilla confirmations behave as in the game. Entrance and exit are phase A's
  (two groups, 120-ms exit).
- **Nexus slot 9** is Waypoints (was a Reduced-motion switch). The order file keeps command numbers, so a player who had
  moved Motion finds Waypoints in its place; every other slot is unchanged.

### 3. Evidence

`nocten-settings-only` (also in the full run) runs `mouse`, `settingsInput`, `railVanilla`, `settingsMore` and the new
`settingsPages`, which captures `b-settings-*`: every category and both subviews at 1920 x 1080 (Medium) and 854 x 480,
Paper (Hotbar, Keys), High contrast (Widgets, Accessibility), search results and the empty state, the Undo toast, the
reset states (row, help column, page), inline help at 1280 x 720, Combat only and Mixed, the narrow layout and its
category dropdown, a Nexus slot's dropdown; and `b-rail*` / `b-hub` (dark, Paper, High contrast, 854 x 480, Shift
stepped). It asserts: every label unique and found first by its own name, 4 to 9 rows per category, a change shows an
Undo toast and the changed marker, the toast's Undo, Delete and `Reset to default` reset, `Reset n changes` resets two
rows in one step and one Ctrl+Z brings both back, a Combat-only change reaches Combat only and reads Mixed under All
profiles, Restore default order with Undo, slot 9 is Waypoints, Esc and Back leave a subview for its row, Esc clears the
search then leaves, the rail and the hub list the same modules, Down walks them in order, Left / Right on Shift change
the mode without leaving the rail, and Esc on the rail returns to the game.

## Deviations from the spec (phase B)

- **No row counts in the nav.** The spec's sketch shows `Hotbar 5`; a count of rows tells the player nothing. The nav
  shows a changed diamond instead, and hit counts while searching.
- **A list heading.** Each page has a heading (the page, the path into a subview, or the result count) that carries the
  page reset and the Editing strip; the spec puts page actions in the footer, which already holds Back and the links.
- **Stable surface height.** The surface is as tall as the tallest category rather than each page; short pages leave
  room below their rows instead of resizing the panel on every category change.
- **Labels in Space Grotesk** (spec 2.2), not Plex as the audit suggested; values, captions and help stay in Plex.
- **Waypoint markers** instead of the spec's `World markers` (the markers are of waypoints); **Cave view** stays on the
  Map page (8 rows), it was added after the spec.
- **Server profiles rows** are the saved servers with a segmented profile choice (3 options); there is no search inside
  the subview (it is short), the Settings search finds servers by name and address.
- **Keys: no Swap.** A conflict is shown and explained; rebinding resolves it.
- **Social and Other mods** still open their sub-rail instead of expanding inline (spec 6.1); their behaviour is the
  vanilla one either way.
- **Shift on the rail** is a state control (the brief for this phase), not a link to Settings › Profiles as spec 6.1
  says; Settings › Profiles holds the same mode plus Return delay and Server profiles.
- **Reset theme and clear history**: Theme resets inside its draft (Discard brings the saved theme back, phase C);
  Echo's Clear already had a 6-s Undo toast.

## What phase C must know

- Theme's Motion tab still has its own "Reduced" switch: remove it (Reduced motion lives in Accessibility) and link
  there when it is on (audit #4, #13). Onboarding step 4 also offers motion.
- Settings test hooks: `category(String)`, `focus(String)`, `row(label)`, `rowValue(i)`, `rowChanged(i)`,
  `search(q)`, `allLabels()`, `categorySizes()`, `resetPoint()`, `pageResetPoint()`, `categoryPoint(i)`,
  `categoryDropPoint()`, `backPoint()`, `activateForTest(label)`; Canvas: `toastText()`, `toastHasUndo()`,
  `toastUndoPoint()`. Rows are found by label, never by index.
- The popover list (`SettingsScreen.popover`) with icons and second-line notes is the pattern for Theme's presets and
  scope and for Prism's presets; the fact table (`fact`) and inline help are reusable for Theme's inspector.
- The Paper rail thread is still faint over bright worlds (audit #38); Theme's and Studio's footers should use the same
  `← Back [Esc]` left and primary right as Settings.

## Phase C: the editors, the reading screens, Nexus and the introduction

Phase C recomposes Theme, Prism, HUD Studio, Nexus, Pulse, Echo, Waypoints and onboarding on the phase A kit and the
phase B surface.

### 1. One surface: `Sheet`

`Sheet` is the Settings surface as a helper: a content-sized panel (`layout(W, H, margin, maxW, bodyH, aboveHud)` or
`at(x, y, w, h)`), the frame thread from the title's node to the footer, the title at `TITLE_K`, a header hairline, a
footer hairline, `back(...)` (`← Back [Esc]`), `button(...)` (one primary, or quiet / danger), `footerNote`, `meta`,
`headerRight` and `heading`. Pulse, Echo, Waypoints, Prism, Theme's editor and Studio's inspector use it, so every screen
has the same title, thread, rules and footer as Settings.

### 2. Screens

- **Theme**: editor sheet (Preset and Editing dropdowns whose items carry a note; Reset to the preset inside the
  draft, with Undo; tabs Material / Shape & motion / Type as a segmented choice; material as offsets, core
  `ThemeStyle.offset`; Shape & motion ends with a `Reduced motion · Accessibility →` link: with a dirty draft the
  shared modal settles it first, and on return the draft restarts from the saved settings). The roles hang on the
  thread over one inspector (hex with a tooltip for Ctrl+C / Ctrl+V, the picker folded into the same surface, Before /
  Now / Recent as diamonds, Match other hues, Reset role, the safe-range note inline). Scenes column "How your lore
  reads": real-HUD thumbnails with Clear / Readable / Hard to read (core `ThemeStyle.Check.verdict`), the ratio on
  hover, click to enlarge. Narrow windows: the verdict line in the editor opens the scenes as an opaque drawer. The
  sample pennant hides when the picker is open or an editor reaches it.
- **Prism**: see docs/status.md. The wheel scrolls the matrix (eased like `Scroll`), it never moves the focus; the
  drawer is opaque (`modalSurface`) over a 35% dim and uses a `Scroll` area; the failure line replaces the draft line
  and stays until Retry / Restore previous; on short windows the rows shrink to 14 u and the toolbar joins the title row.
- **HUD Studio**: inspector (174 u, menu units inside the HUD-space pose) placed first where it covers no widget, else
  clear of the edited one; name tabs attached to a corner of their box (top left, top right, below, inside), hidden
  widgets dashed (`Ui.dashed`) with the name inside. Draft: `WidgetOffsets.snapshot/differs/restore` plus every
  profile's `Features`; Done (or Enter) keeps; Back/Esc asks once. `Canvas.chromeScale()` draws Studio's toast and
  modal at menu size.
- **Nexus**: see docs/status.md. Value commands (Item lore, Shift) step in place.
- **Pulse / Echo / Waypoints**: see docs/status.md. The changelog format gained `### Group` headings and `→ Place` links.
- **Onboarding**: four steps (theme, layout, motion and contrast, try it); Skip intro restores High contrast too.
- **Paper rail thread**: on Paper the rail draws in the theme's deep brown at full strength, 1.3 u, over a pale halo
  (the bottom run used the beige structure colour before).
- **Copy**: Guard's part names follow the current labels (biome title, FPS and ping, low-health border, inventory
  layout); Nexus help sentences say what Enter does; ServerCards' fallback favicon is the server line icon.

### 3. Evidence

`nocten-phasec-only` runs `phaseC`: `c-*` captures of every new state at 1920 x 1080 Medium (Theme each tab, presets,
picker, edited, modal; Prism, pending, drawer, failure; Studio, Equipment inspector, moved, modal; Nexus, steps,
stepped; Pulse; Echo empty, with data, cleared; Waypoints empty, list, hover, delete-undo; onboarding each step and
"You're set"), each screen at 854 x 480 (Medium and Large), Paper for Theme, Pulse and Waypoints, High contrast for
Prism, Studio and Echo. It asserts the modal order in Theme and Studio, Discard restoring the entry state (Theme tint,
Studio compass), the motion link round trip, Prism's pending change, drawer and failure recovery, Nexus value commands
staying open and stepping, Pulse groups, Echo day groups and Clear with Undo, Waypoints Delete with Undo. Existing
tests changed through hooks only: `ThemeScreen.sliderAt` replaces the static `sliderPoint`; the Motion capture shows
Shape & motion; the stale-hover check moved to Shape & motion's fifth row; onboarding has one more Enter.

## Deviations from the spec (phase C)

- **Onboarding order** follows the brief (theme, layout, motion and contrast, try it) rather than spec 6.10's three
  steps; Try it stays (the audit calls it the moment players learn the keys) and Finish sits on it.
- **Nexus value commands stay open** when run (spec 6.9 says preserve activation): a toggle that closes Nexus hides
  its own effect. Tab opens the arrangement; there is no in-overlay drag to reorder (the overlay has no cursor).
- **Theme's contrast ratio** is only in the hover tooltip and the enlarged scene; the column shows the verdict.
- **Waypoints** has no search (the list is short; Settings search finds the screen); dimension is shown, not edited.
- **Prism's "Server / None" placeholder column** is gone: the right column is "In view"; a real server pack is a
  column with its favicon.
- **Echo's Rejoin** shows only outside a world (it would otherwise need a disconnect first).

## Polish pass (after phase C)

Known defects and an anti-slop review of the `c-*`, `b-*` and `kit-*` captures. The rule was to remove rather than add.

- **Studio inspector placement**: spots are tried at 100%, 90% and 80% of the menu scale (floor: 1.5 physical px per
  menu unit) before any spot that covers a widget; only then one that keeps the edited widget clear. Tabs draw at
  `CAPTION × menu scale`, so they match the inspector's captions instead of the HUD's larger unit.
- **Studio Reset** goes through the shared toast: `<Widget> back in its place` with Undo (6 s; Ctrl+Z while it is up).
- **Nexus names**: one row when every pair of neighbours fits with 6 gu between them and the outer names fit over their
  slots; else two staggered lines (odd slots on the lower line); else the focused name alone. Panel type: heading, body
  and caption tokens.
- **Prism title row**: on short windows the toolbar joins the title row; the hold key now measures the toolbar's end
  and shortens to `World` or steps aside. Scrolled-out columns are not hoverable or clickable.
- **`Ui.legible`**: the body floor starts at `TEXT_BODY` (8 u), so every menu body line keeps 8 physical pixels.
- **Copy and decoration removed**: onboarding's corner emblem and the repeated Nexus key (Try it now says it once, in
  its check); the rail's icons on Options / Advancements / Statistics / World options / Social / Other mods (the module
  icons stay: they are the Nexus icons); Echo's kind column and the unfolded line's repeats (it now adds the address,
  profile, end time and exact length only); Waypoints' dimension on rows in your dimension; Pulse's footer note.
- **Kept on purpose**: Settings' list heading (it carries the page reset and subview path), the version in Settings'
  footer (support), Nexus's `↗` on the rail (it leaves the menu), the Theme scenes column heading without a node (it is
  a column of the editor, not a screen).
