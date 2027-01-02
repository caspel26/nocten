# Status (2027-01-01)

In-game evidence: Fabric 26.4.1 and 26.3, client game test, real framebuffer captures in `docs/assets/ingame/`
(see docs/screenshots.md). Mock and browser results are never in-game results. LabyMod: see docs/labymod.md.

| Area | State |
|---|---|
| core (Java 21, no MC deps) | HotbarLayout spacing (Compact / Comfortable / Airy, fitted to the screen), WorldTint, Durability, HitFeedback, WorldMarker, EffectPills (quality-of-life signals), Spring, HotbarLayout, LoreModel, SeenItems (+ snapshot/restore), SeenStore (atomic, bounded persistence), SlotSwitchController, Themes, Settings (versioned, atomic; Features now include performance, strong selection, size), Nexus, Shift, CombatWindow, StudioLayout, PrismOrder, EchoSessions, Contrast. `./gradlew :core:test` passes, including the contrast report (docs/accessibility.md). |
| Fabric 26.4.1 / 26.3 | Same shared code, verified in game on both. Version-specific code only in `fabric/v26_x` (HudBridge, NoctenScreen, GuiBlitInvoker). |
| HUD vs ui/01, ui/04 | Thread, diamond node, items, XP stroke, level number as before. **Hearts and food are now drawn by Nocten** with the prototype's own 9x9 sprites (pink hearts, bread food) on the design row (x = -92 / x = 20, step 8). Damage flash (solid white 140 ms, then a translucent ghost draining over 380 ms, see the signals section below), shake at 4 HP or less (not with Reduced motion), absorption on a second row 8 gu higher, more than 20 HP compacted to ten hearts with `31 / 40`, poison and wither sprites, frost as a tint, Hunger as the pale food sprite. Vanilla health, armour and food rows are removed; air bubbles and mount health stay vanilla, lifted. Critical health: large Grenze number, red left thread, a soft red vignette (crisp edges with High contrast). |
| Armour | As in the prototype: no armour-points row. A piece shows on the left only when critical or just changed (boots 11% in the captures); HUD Studio can switch on the full set. Armour points are therefore not shown as a number; this is the prototype's choice. |
| Pennant | Follows the **images** (ui/01, ui/04, ui/09), not DESIGN_SPEC: a rounded glass bar centred over the slot, name in capitals in the server colour after a small diamond, a divider, the first lore line, `+n` hidden lines, and a short stem in the name colour under it. DESIGN_SPEC describes a swallowtail flag on a stem with an opacity fade; the approved images show the bar, so the images win. The name uses IBM Plex Sans Condensed caps as in the images, not Grenze as DESIGN_SPEC says. Lore glyphs missing from the Nocten fonts (for example the ➡ arrow) fall back to the Minecraft font. |
| Pause menu vs ui/02 | **Menu redesign phase B (docs/design/menus.md):** the pause rail and the hub list the same nine modules in the same order and groups: Nexus (↗, opens over the game), Waypoints; Theme, HUD Studio, Prism; Settings, Shift; Pulse (`Up to date` / `What's new`), Echo; then Options / Advancements / Statistics / World options, Social / Other mods, then Disconnect or Save and quit. Shift is a state control on its row (Auto · Explore · Combat; Enter and Left / Right step, a click picks). Outside a world Nexus, Waypoints and HUD Studio stay in place, unavailable, and say why. Social and Other mods open the same rail with the remaining vanilla buttons (Friends, Other Players, Open to LAN, reporting, server links; Give Feedback, Report Bugs, custom server dialogs, buttons from other mods, and Mod Menu's list when installed). Every vanilla action stays reachable and is pressed on our behalf. **The blur covers only the rail side**: the world frame is copied before the GUI draws (GameRendererMixin + SharpWorld) and laid back sharp on the right with a ramped fade; the dark veil sits under the HUD, so the HUD stays crisp. Esc while Nexus is open closes Nexus instead of pausing. |
| Shift | Core `Shift` wired: Combat while fighting (taking or dealing damage, or a hostile mob within 6 blocks), held after the last sign for Settings > Profiles > Return delay (0 to 30 s, default 8 s, ui/05 "Stays 8 s"), otherwise Exploration. Manual override from the rail's Shift control, Settings > Profiles > Shift mode, a key (unbound by default) and Nexus; a per-server fixed profile (Settings > Profiles > Server profiles). Switching does not rewrite the settings file. Verified in game (`combat-shift.jpg`: compass hidden, Shift shows Combat). |
| Pulse | Local only, no network: reads `assets/nocten/pulse/changelog.txt` (now also synced into the LabyMod build). **Phase C (docs/design/menus.md):** the standard sheet: "What's new" with the installed version once in the header, changes grouped under New / Improved / Fixed (empty groups left out), one factual sentence each with a link to where the feature lives (Settings category or screen), earlier releases under their own heading, a scroll area and `← Back` (the footer note "Included with Nocten" was removed in the polish pass). The release timeline and the duplicate version card are gone. |
| Settings vs ui/08 | **Menu redesign phase B (docs/design/menus.md):** one registry declares every row (id, page, label, one-sentence help, search words, kind, scope, default). Eight categories of 4 to 9 rows (Hotbar, Widgets, Screens, Map, Item lore, Profiles, Keys, Accessibility) and two subviews (Profiles › Server profiles, Keys › Nexus commands); Theme, Replay introduction and What's new left the categories (hub, footer links, search). One content-sized glass surface (620 u at most; nav, list, help column on wide windows, inline help elsewhere, a category dropdown below 480 u). Editing All profiles / one profile with a strip and `All profiles` captions on shared rows; values the profiles disagree on read Mixed. Changed rows carry a diamond; Delete, `Reset to default` and `Reset n changes` reset; every change, reset, Forget seen items and Restore default order has a 6-s Undo toast (Ctrl+Z / Ctrl+Y). Search: typing or Ctrl+F, ranked (exact, prefix, search word, help), path above each result, match underlined, nav hit counts, jump rows to Theme, Prism and HUD Studio, an empty state with three close labels and Clear search; Esc clears the search, leaves a subview, then leaves. New rows: Active profile, Shift mode, Return delay. Sliders stay live in memory and are written once (release, 300 ms after the last key, closing, disconnect, exit). |
| Keyboard | Scancodes translated in Canvas (as before; Home, End, PageUp, PageDown added). **Shared focus model (#11)**: every Nocten menu has focus areas reached with Tab / Shift+Tab and arrows inside them, Enter / Space act, Esc goes back; a 1-gu focus outline 2 gu outside the control (white with High contrast) appears only after a key moved the focus and fades out when the mouse moves; dropdowns (Settings scope, Theme presets and scope, Prism presets), the Prism drawer, modals and the Settings search are fully keyboard-driven. Minecraft's narrator (when on) reads the focused control, its value and modal choices. |
| Lore after settings changes | **Fixed a real bug**: any settings or profile change rebuilt the slot controller without refilling it, so lore stopped appearing until items changed. |
| Seen items | Persisted across sessions in `config/nocten-seen.properties` (content hashes only, at most the profile's seen capacity, atomic write) on disconnect and on game exit. "Forget seen items" in Settings > Item lore. |
| Fonts | Space Grotesk titles, IBM Plex Sans Condensed data and lore, Grenze for the biome title and the critical-health number, the Minecraft font for the Original lore mode and as fallback for missing glyphs. |
| Onboarding | **Phase C:** four steps on a 300-u card at the top: Choose a theme (five live cards, one selection cue), Choose a layout (Minimal / Balanced / Detailed, slot spacing, HUD size), Motion and contrast (Reduced motion, High contrast, the rest of Settings › Accessibility named), Try it (slot keys, the full-lore key, a harmless Nexus preview with the real command icons) and Finish. One "Skip intro" (Esc at any time) keeps everything as it was (High contrast included); Use defaults is gone; "You're set" 600 ms (200 reduced), no bloom. |
| Studio, Echo | **Phase C:** HUD Studio has a compact inspector (widget dropdown, Shown, position relative to its place with Reset, Equipment layout and full armour set), the keys said once in a quiet line, boxes with attached name tabs, dashed boxes with "· hidden" inside for hidden widgets, the inspector placed clear of the widgets; edits are a draft (Done keeps, Back/Esc with changes asks Continue editing / Discard / Save, Discard restores offsets and switches exactly; core `WidgetOffsets.snapshot/restore/differs`). Shift nudges 10. Echo lists real sessions only, grouped Today / Yesterday / date, `42 s` / `12 min` / `1 h 05`, the selected session unfolds (address, profile, exact time and length, Rejoin through Minecraft's connect screen when outside a world), Clear history with a 6-s Undo. Waypoints: sort Nearest / Name / Newest, hover actions in a reserved column (Show/Hide, Rename, colour popover, Delete with Undo), unfolded coordinates with the Nether/Overworld match, Add here, an empty state with the real Add waypoint key. |
| Resolutions | Captured and reviewed: 1280x720 s2, 1920x1080 s3 and s2, 2560x1440 s4 and s3, 3440x1440 s3, 854x480 s2 (HUD, pause rail, settings, hub), plus each hotbar spacing at those sizes and 1024x768. The Settings list used to run down over the hearts and hotbar once the HUD category grew (fixed in the design review below). |
| Accessibility | docs/accessibility.md, recomputed by `ContrastReportTest`: secondary text is now opaque and passes over a white world in every theme; labels on the world get a local backing (`Ui.protect`), with which every role passes; **High contrast** (Settings > Accessibility, kept per computer): 90% veil, opaque panels, brighter secondary text, stronger separators, white focus outlines; everything passes. Reduced motion now also removes travel and slide animations in every menu (fades stay short). |
| Theme editor vs ui/09 | **Phase C:** the editor on the standard sheet (Preset and Editing dropdowns with notes, Reset to the preset inside the draft, tabs Material / Shape & motion / Type, material as offsets `+60%`, Reduced motion as a link to Settings › Accessibility instead of a switch, `← Back` and Save); the five roles on the thread over one inspector (hue / colour / light, hex with its copy/paste tooltip, the picker folded in with Before / Now / Recent diamonds, Match other hues, Reset role); a scenes column "How your lore reads" with Clear / Readable / Hard to read (core `ThemeStyle.Check.verdict`, ratio on hover), an opaque scenes drawer on narrow windows. Drafts, undo, scope preview, real-HUD thumbnails and the Continue editing / Discard / Save modal are kept. |
| Prism vs ui/07 | Real mixes applied on the client reload (pack list and options.txt never written), reload state machine, failure recovery, server transitions as before. **Phase C:** the standard sheet; toolbar (preset, Save as new, Applies to with the server's favicon); column heads name + `resolution · kind`, a compatibility warning only as a danger diamond explained on hover; 24-u rows (shrinking and folding the toolbar on short windows); the wheel scrolls the matrix sideways (eased), fades and clickable `‹ n more` / `n more ›` at the edges, focus moves only by keyboard or click; the focused pack line with ‹ Move / Move › / Remove pack; the draft line (+ Add pack, pending count and diff, Undo, Discard, or the hint and legend; a failed reload stays there with Retry / Restore previous / Details); footer `← Back` and Apply and reload (inert when nothing to apply); the Add a pack drawer is opaque over a 35% dimmed sheet, 24-u two-line rows with icons, a scroll area. |
| Pause rail (#36) | Inactive entries at 85% opacity, the focused one white and indented 2 gu over 120 ms, 18.5-gu rows, 8-gu gaps between the small links (Social / Other mods on their own line again), a restrained fading separator before Save and quit / Disconnect, and a description of the focused module under the rail after 350 ms. The rail bend and its run into the hotbar are drawn as rotated strokes instead of 1-gu steps. High contrast darkens the rail side. |
| Nexus (#32) | Slot number (the player's binding) under every icon. **Phase C:** one aligned row of measured short names over the slots when names are on; when they do not fit (Comfortable and Airy at every size) two staggered lines, odd slots below and even above, so all nine stay readable; the focused name alone only if even that does not fit; Item lore and Shift step in place (their values shown, the current one underlined, Nexus stays open: no hidden toggles); the keys hint (`1 to 9 run · ← → move · V close · Tab arrange`) for the first five opens; Tab opens Settings › Keys › Nexus commands (arrange, Restore default order with Undo). Slot 9 is Waypoints. |
| Motion (#38) | One set of timings in `Ui`: hover 80 ms, focus 100, toggle 120, dropdown 140, panels and toasts 200, descriptions after 350; `Canvas.anim` animates them; travel and scale jump with Reduced motion, opacity keeps a short fade. |
| Mouse | **Fixed a real bug**: Minecraft 26.x numbers mouse buttons the SDL way (left = 1, right = 3). The rail ignored every button but 0 and Settings/Theme treated 1 as right click, so real left clicks did nothing on the rail and stepped backwards in Settings. Canvas now translates buttons (LEFT/RIGHT/MIDDLE); the game test clicks a rail entry, a Settings toggle and a Theme slider with `MOUSE_BUTTON_LEFT`. |

## Remaining differences from the references
- The reference scenes (lake, ruins, golem, custom item sprites such as the purple shield, purple potion and custom sword) are mock art; captures use a superflat test world and vanilla items, so backgrounds and item icons differ.
- The pause rail's Prism hint now shows the Prism preset in effect ("Everyday"), as ui/02.
- ui/07 reads "For 26.2" and "needs 26.5": Nocten only names versions whose pack format it knows from the game jars (26.3, 26.4), so other formats read "For before 26.3" or "needs newer than 26.4".
- ui/09's hue reads 300° for #B9A0E7; the real hue of #B9A0E7 is 261°, which is what the editor shows.
- ui/09's slider knobs sit at uneven places for 100%; Nocten's Material sliders run 0-200% (Blur 0-10), so 100% and 5 sit in the middle.
- LabyMod: Prism reload and theme blur are now ported as `MixinPackRepository` / `MixinOptionsBlur` next to the other LabyMod mixins (compiled; never run in a LabyMod window, so whether LabyMod applies them is unverified).
- The selection node is a diamond on the thread; the prototype draws the thread itself rising into the diamond ("knot"). At 1080p the difference is about one pixel at the bottom tip.
- "Search 27 settings" in ui/08 is a count; Nocten now counts every row you can search (33 with one saved server).
- The Settings toggles are now 24 x 10 gu switches (audit #22) instead of the bare line-and-diamond of ui/08; the
  diamond knob stays, so they still read as Nocten.
- Theme thumbnails: the Combat scene shows the player's real health (the production HUD path draws the real player),
  not the low-health sample of ui/09; scene sprites and sampled contrast stay independent of the world.

## Design audit, wave 1 (menus)

Implemented from docs/design-audit.md: #02, #03, #04, #05, #09, #11, #21, #22, #23, #24, #25, #26, #27, #28, #29, #30,
#31, #32, #33, #36, #38 (rows above), and the menu side of #01 and #13:

- **#01 typography.** Investigated in the game jars: Minecraft's TrueType provider takes `size`, `oversample`, `shift`
  and `skip` only, and `FontTexture` samples glyph sheets with `FilterMode.NEAREST` and no mipmaps. The old
  `oversample: 6` rasterised glyphs at about twice the 1080p screen density and then *minified* them with nearest
  sampling, which drops texels: uneven stems and jagged diagonals. Each face now also exists at oversample 2, 3 and 4
  (`font/*_o2.json` ... ) and `Ui.sync()` picks the one closest to the window's physical pixels per gu (720p 2, 1080p 3,
  1440p 4, 4K 6), so glyphs are drawn close to 1:1. This applies to everything that draws with Ui's faces (menus and
  the HUD). Not done: a dedicated anti-aliased or SDF glyph renderer with linear filtering, and the 0.6-gu soft text
  shadow; both need a custom text pipeline and belong with the HUD work (wave 3). Before/after crops:
  `docs/assets/ingame/font-before-1080p.png`, `font-after-1080p.png`.
- **#13 geometry.** `Ui.line` / `Ui.polyline` draw strokes as one rotated quad per segment with a faint wider quad under
  it, instead of staircases of 1-gu rectangles. Used for the pause-rail bend and its run into the hotbar, the Theme
  thread and the onboarding progress line. The GUI pipeline still has no multisampling, so edges are cleaner but not
  truly anti-aliased; the HUD thread and node are wave 3.
- **Not in wave 1 (other agents):** Studio, profiles and presets (#06-#08, #18-#20, #34, #39), HUD rendering (#12,
  #14-#17, #35, #37), configuration recovery (#10), capture fixtures (#40). NoctenHud, HudExtras, StatusRows,
  StudioScreen and SharpWorld were not edited.
- **Known limits:** the Nexus hotbar keys still go through vanilla first (the selected slot changes for one tick before
  Nexus restores it; avoiding that needs a mixin into the key handling). The narrator reads focus changes through
  `GameNarrator.saySystemNow`; Nocten screens do not expose a widget tree to Minecraft's own narration.

## Impact pass (signature, motion, sound)

The owner's verdict was "correct, but no wow". This pass gives Nocten one coherent signature instead of more features:
**the thread is alive and the diamond is its knot.** Everything else (menus, rail, introduction) borrows that light,
that thread and that spring. Nothing was removed; no new settings except Interface sounds.

| Area | What changed |
|---|---|
| Knot (audit #12) | The thread breaks 9 gu either side of the node and rises into the diamond in two cubic hairpins; one 1.8-gu Selection stroke with a dark keyline runs round rounded corners (core `Knot`, tested for symmetry and continuity). Square slot shape keeps the old ring. |
| Light | Layered tinted sprites only (`glow`, `glow_line`, `glow_diamond`, generated by `tools/gen_fx_sprites.py`), no shader pipeline: a soft lilac band under the experience part of the thread, a fainter one under the rest, a halo behind the node (stronger with Strong selection), a slow shimmer that runs the thread every 8 s. |
| Slot change | The node keeps its critically damped spring (no overshoot); a comet trail (core `Trail`, a softer ω 13 spring) lights the thread between the tail and the node; a diamond pulse ring leaves the node (380 ms). |
| Pennant | Unfurls from the slot's centre (clip reveal + rise from the stem, 180 ms), lines fade in 30 ms apart after the 110 ms dwell, the compact bar widens with ω 26 as the first line arrives, and it retracts in 150 ms when its time is up. Scrolling between items swaps at once (MOTION.md: names are readable while scrolling). The `+n` count waits for the lines. |
| Health, XP, pickup | Healed hearts pop once, 35 ms apart; the `31 / 40` number counts; low health beats a soft red glow behind the hearts at 1 Hz (with "Red edges at low health"); a level-up sends two lights out along the thread and swells the number; a pickup makes the slot breathe once with a glow. |
| Menus | Every Nocten screen enters: the blur ramps in over 160 ms (the theme radius, via the existing Options mixin), the veil with it, content fades and rises 8 gu over 220 ms; Settings and the rail stagger their parts 22 to 28 ms apart. Closing to the game plays the exit on the HUD layer (veil and rail fade, full-screen blur ramps down, 150 ms) while the game is already back: state changes at once, motion follows. Coming back from a child screen replays a shorter entrance. |
| Controls | Settings has one focus band that glides to the selected row on a spring (lit left edge, soft glow); switches snap with a 6% overshoot (core `Ease.outBack`) over a soft glow; sliders show a glowing filled track and a halo on the focused knob; slider values count to their new number; the help column crossfades between rows. Toasts fade in properly every time. |
| Theme crossfade | Colour changes crossfade over 250 ms on the HUD and every screen (`NoctenState.shownColors`); drags (changes under 120 ms apart) follow at once; editors and tests read the real colours. |
| Pause rail / Hub | Rail draws itself down, then entries slide in; main entries larger (1.34) on 20.5-gu rows; one gliding focus band and a growing underline; the selector has a halo and appears after the rail; a slow light travels down the rail; an aurora drifts behind; a quiet world-status line on top (day, time, weather, session length). Shorter descriptions. |
| Introduction | A 1.5 s opening before the card: the Axis base opens from the centre, the arcs grow up from their feet, the diamond lands with a small overshoot and halo, the thread sweeps out both ways, then "Nocten" and "Your world, in focus.". Any key or click skips it and still acts; Esc skips the whole introduction. |
| Sounds | Vanilla events only, quiet with small pitch variation: hover tick, click, switch on/off, slider tick, a soft whoosh when the rail or hub opens, back, and an amethyst chime on Theme save, Prism apply and Finish. Settings > Accessibility > **Interface sounds** (on by default, kept per computer). 26.3 and 26.4 differ in `SimpleSoundInstance.forUI`, so it goes through `HudBridge.uiSound`. |
| Accessibility | Reduced motion: no travel, scale, trail, shimmer or sweep; entrances and the pennant are short fades, the heartbeat is a steady glow. High contrast: no soft light at all (glows, aurora, shimmer, halos), strokes and panels as before. |
| Clock | `Fx` owns one animation clock; the game test freezes it and steps it by exact milliseconds, so every motion frame is reproducible. |

**Performance.** All effects are tinted sprite quads: the thread light is about 20 quads, the knot about 110, the
comet 16, the shimmer 2; nothing allocates per frame in the HUD path (knot points in static arrays, springs and
bursts are fields, sprite identifiers are cached now, which also removes an allocation per sprite that existed
before). A crossfaded palette is allocated at most once per millisecond and only during its 250 ms. The blur ramp
only changes the existing blur radius uniform. Not profiled with a frame timer; the HUD adds roughly 150 quads.

**Showcase.** `NoctenClientGameTest.motion` captures frame sequences with the frozen clock (slot change, lines,
retract, rail in / move / out, Settings in, switch, theme crossfade, level up, pickup, heartbeat, heal, introduction,
and key frames at 1280x720 and 3440x1440); `uv run tools/contact_sheet.py <screenshots> docs/assets/ingame/motion`
tiles them. See docs/screenshots.md.

**Known weaknesses.** The GUI pipeline has no anti-aliasing, so the knot's rotated segments still show faint steps at
1080p; the exit cannot ramp the rail's partial blur (the sharp-world copy belongs to the open screen), so the rail
side un-blurs at once while its veil fades; Theme, Prism, Pulse, Echo and Studio use the generic entrance, not a
staggered one; sounds were not heard in the headless test, only exercised.

## Quality-of-life signals (world, durability, hits, effects, recording, death)

Eight small HUD behaviours, no new screens or panels: two new switches in Settings > HUD (**Follow the world**,
**Damage direction**, both on by default), one new key (**Hide HUD (recording)**, unbound by default, Settings > Keys
and Controls), and the existing **Red edges at low health** switch now drives the vignette. Pure logic lives in core
(`WorldTint`, `Durability`, `HitFeedback`, `WorldMarker`, `EffectPills`, tested in `HudSignalsTest`); the client side
is `HudSignals` (world tint, recording mode, death marker, damage source), `NoctenHud`, `HudExtras`, `StatusRows`, and
one read-only mixin (`LivingEntityMixin` on `LivingEntity.handleDamageEvent`, the same in 26.3 and 26.4, picked up by
the LabyMod build automatically). Evidence: `NoctenClientGameTest.signals` (26.4.1 and 26.3), sheets and frames in
`docs/assets/ingame/signals/` (docs/screenshots.md).

| Feature | What it does | Fallbacks |
|---|---|---|
| Follow the world | The accent roles (structure, selection, highlight, secondary: thread light, knot, glows, shimmer, the menus' aurora) lean toward a world colour: warm amber at dawn and dusk (cosine windows ±1900 ticks round 0 and 12000), cool blue at night, grey in rain and thunder, ember in the Nether, violet in the End. Never more than 12% of the way, and the blend is halved (up to three times, then dropped) whenever it would lower a colour's contrast against its ground below 96% of the theme's own ratio (unit-tested over every theme, dimension, time and weather). Rain and thunder slow the shimmer to 0.7 / 0.6 of its speed. The tinted palette is cached and rebuilt only when the theme or the quantised tint changes. Never in the Theme editor. | Off with High contrast; off with the switch. |
| Durability ring | The knot's own upper edges become the gauge for the held item (damageable and already damaged only; a fresh tool or a block shows nothing): the durability left is inlaid in the theme's structure colour, centred on the top vertex and shrinking toward it, the used part dims. At 15% left it turns amber and a soft light breathes along the edges (0.8 Hz), at 5% the danger colour with a faster, stronger pulse (1.6 Hz). The equipment module uses the same core thresholds: armour appears on the left at 15% (was 20%), its percentage is amber, and red with the same pulse at 5%. No new geometry next to the hearts and food rows. | Reduced motion: steady glow. High contrast: no glow, the inlay stays. |
| Damage vignette | "Red edges at low health" is now a soft inward vignette: four bands in the danger colour reaching 28 gu in from every edge, 12..18% at the middle of an edge and up to about 32% in the corners (crossing bands plus a corner light, `HitFeedback.cornerExtra`), breathing over 1.8 s. On every hit the hotbar group shivers for 200 ms (1.2 gu, decaying), and lost hearts hold solid white for 140 ms, then drain as a translucent ghost over 380 ms (audit #16/#17; was 350 ms then 22 HP/s). | Reduced motion: static vignette (14% / 24%), no shiver, no ghost. High contrast: the previous crisp 3-gu borders. |
| Effect pills (2026-12-31, tester review) | One stack in the top right, all pills one width: icon with a ring that empties against the longest duration seen, the effect's name (game language, capped at 62 gu with an ellipsis) and level numeral, the time left right-aligned (`m:ss`, `2h 01m` past an hour, `99h+`, `∞` for endless/beacon effects). Ordered by time left: ending first on top, endless last (core `EffectPills.order`, ties by registry id so nothing swaps). At most six rows; more effects end in a `+N more` row. Harmful effects: ring in the danger text colour plus a small diamond badge on the ring (shape, not only colour); the time turns to the alarm colour only for a harmful effect under 10 s. Under 10 s a pill breathes in place: it no longer moves beside the food row (unnamed there, it was confused with Shift's countdown). Effects given hidden (`/effect ... true`) have no icon, as in vanilla: the old `signal-pills` / spacing captures gave them hidden and showed none; the scenarios now give them visible. Strings from core tables, names cached per effect. | Reduced motion: no breath (steady ring tone). High contrast: opaque pill, stronger edge and track. |
| Held item durability (2026-12-31) | Settings > HUD > **Held item durability** Off / When low / When damaged (default). The knot's gauge (above) follows it, and a small glass tag on the pennant's stem over the selected slot shows a diamond, a 16-gu gauge and the percentage: for 2.2 s after a damaged item is picked, and always at 15% or less (amber, outlined diamond, amber rim breathing) or 5% (red, solid diamond, faster). The pennant rises 12 gu over the tag while both show. Core `Durability.ringShown / tagShown / percent` (shared thresholds). | Reduced motion: steady light. High contrast: opaque tag, no glow. Paper: the HUD's dark glass. |
| Clock (2026-12-31) | Settings > HUD > **Clock** Off (default) / Game time / Real time, plus **Clock format** 24-hour / 12-hour. Left of the compass (right edge 126 gu left of centre, clear of the compass's Studio box), level with its letters, white text with shadow like the compass: game time after a diamond (solid by day, hollow at night) and `Day N`; real time (this computer's clock, read once a minute) after the clock icon. Hidden in fights and under a skinned container like the compass, moves below boss bars with it. HUD Studio widget `clock` (H shows game time / hides). Core `GameClock`. | No motion. |
| Recording mode | The key fades the whole Nocten HUD (thread, items, rows, pills, compass, pennant, vignette, arcs) out over 200 ms and back; the hand, the crosshair and vanilla's chat stay. Items cannot fade, so they leave at half opacity. The first time in a session a small toast says how to bring the HUD back. Session only, nothing saved. | Fades are kept with Reduced motion (opacity only). |
| Death marker | On death the position and dimension are kept in memory (session only; the marker itself is never written, but the Death *waypoint* with the same position is saved in `nocten-waypoints.properties`, see Waypoints). After the respawn a small diamond marks the spot on the compass strip (ticks and letters make room for it; held at the strip's edge when outside it) with the distance under the coordinates, and a faint diamond floats 1.3 blocks over the spot in the world: projected with the camera's real position, rotation and field of view (core `WorldMarker.project`), clamped to the screen edges (18 gu at the sides, 44 gu at the top under the compass, 112 gu at the bottom above the hotbar) when off screen or behind. It fades out within 6 blocks, is dismissed on arrival (2 blocks) or 15 minutes after the respawn, and only shows in the dimension of the death. No version-specific code was needed (Camera.position, xRot, yRot and getFov exist in both 26.3 and 26.4). | Reduced motion: no bob. High contrast: no halo. |
| Damage direction | When the damage event carries a position (an attacker, a shooter, an explosion, `/damage ... at`), a thin arc of 26° appears on an ellipse near the screen edge toward the source (above the hotbar when it is behind) and fades in 250 ms; it follows the view while it fades. | Reduced motion: a brief soft tint on that side instead. High contrast: the arc without its glow. Off with the switch. |
| Rare item glint | Selecting an enchanted item or one with lore sends a light across the inside of the diamond (250 ms, each slice exactly as tall as the diamond there) with a small star on the top vertex, then, once the pennant has unfurled and its width settled, one diagonal sheen across its first line (250 ms). Once per selection. | None with Reduced motion or High contrast. |

**Performance.** Per frame without events: the tint update (a few trigonometric calls, no allocation; the tinted
palette is a cached record), and for a damaged held item 2 to 4 rotated strokes. Events add for their duration only:
vignette 4 bands + 4 corner lights (at low health), arc 8 strokes + 8 glows (250 ms), glint about 8 quads (250 ms).
Each pill is 2 nine-slice sprites, the effect icon, 2 rings of at most 20 strokes and 2 texts. The death marker is 4
sprites, a text and a projection (a handful of sin/cos). New code allocates nothing per frame (static point arrays,
cached strings for times, seconds, distances and dimension ids, a `HashMap` entry only when an effect is (re)applied);
the existing text path (`Ui.text` / `Ui.width` build a `Component` per call) still allocates, as before. Not profiled
with a frame timer.

**Weaknesses.** The world tint is deliberately small: on Lilac Nights it moves the thread's lilac by about 8 to 17 in a
channel (#B9A0E7 → #C1A0D6 at dawn), which reads as a mood rather than a colour change, and on the near-white
selection it is barely visible. The durability inlay is now 1.5 gu with a dark 1.9-gu cut for the used part (the 60%
state did not read before); vanilla's own durability bar under the item is still drawn. The damage arc needs a source
position: fall damage, drowning, starving and most magic have none, so only the vignette and shiver show. Recording mode cannot fade item models (they leave at half
opacity), and vanilla air bubbles and mount health stay. The death marker uses Minecraft's field of view (dynamic FOV
from sprinting is included, a zoom mod's is not) and is not occluded by terrain. The shiver is hard to see in still
captures by design (1.2 gu).

## Minimap and waypoints

A small minimap and local waypoints, built to read like the rest of Nocten: one 68-gu glass disc in the top right (its drop shadow is a round blurred sprite, or a rounded square for the square shape: `map_shadow`, `map_square_shadow`), no
panels on the HUD. Client only: no network, no telemetry, nothing is sent anywhere. Pure logic in core (`MapOptions`,
`MapMath`, `MapShade`, `MapCache`, `MapRaster`, `SpiralScan`, `Waypoint`, `WaypointStore`, `WorldKey`, tested in
`MinimapTest`); the client side is `MapTerrain` (scanner + texture), `Minimap` (the widget), `Waypoints` (store, world,
markers), `WaypointPrompt`, `WaypointsScreen`, one read-only mixin (`ClientLevelMixin` on `ClientLevel.sendBlockUpdated`,
same in 26.3 and 26.4) and one new version shim (`HudBridge.upload`). Evidence: `NoctenClientGameTest.minimap` (26.4.1 and
26.3, `touch fabric/v26_x/build/nocten-map-only` runs it alone), captures in `docs/assets/ingame/minimap/`
(docs/screenshots.md).

| Feature | What it does | Fallbacks |
|---|---|---|
| Minimap | On by default (Settings > Map > Minimap), under the effect pills (it glides down when pills appear), movable and hideable in HUD Studio (`minimap` widget, H hides). Hidden while you fight, like the compass. Soft shadow, glass in the theme's background/deep mix, a thin ring in the structure colour, a diamond in the highlight colour on the ring for north with a small N inside, the player as a white arrowhead. Round or rounded square (Map shape), turns with you or north up (Keep north up), zoom 1× / 2× / 4× (136 / 68 / 34 blocks across; Map zoom, or the **Minimap zoom** key, unbound by default; a `2×` pill shows for 1.4 s). | High contrast: opaque glass, white doubled ring, no glow. Reduced motion: the map does not glide when pills change. |
| Terrain | Only what the client has loaded. Top block's `MapColor` (WORLD_SURFACE heightmap, walking down past blocks without a map colour), biome grass / foliage / water colours (read once per 4 × 4 cell), soft relief from all four neighbours' heights (`MapShade.relief4`, central differences, light from the north-west, capped at -30% / +26%), water darkened with depth (counted down to 14), lava orange, a fixed 3% per-block grain, colours calmed (12% less saturated, a little deeper) and tinted 18% toward the theme's selection colour when drawn. Leaves are darker than grass so trees read. **Ceilings** (the Nether): each column is read from head height down to the floor; where the rock is solid at head and feet height the wall is shown, darkened, so tunnels and rooms read as you walk them. **Caves** (Overworld): decided by what is directly above the head, not by the surface height (`CaveMode`): the count of fully light-blocking blocks in the 24 above (leaves, glass, water do not count) and the sky light at the head. On with at least 3 such blocks and sky light 4 or less, held for 8 consecutive updates; off again with 1 or fewer or sky light 9, also held 8 updates. A shallow tunnel under 3 blocks turns it on, a forest canopy or a house roof never does (game test: under trees stays on the surface, a tunnel under 3 blocks is a cave). `Underground` shows under the map, the cache is rebuilt on each switch. The cave view is a slice around the feet: the floor is searched down only 6 blocks (a deeper drop is a dark pit), solid rock at head height is drawn as dark wall, ground above the feet is lifted and warmed and ground below darkened and cooled (`MapShade.levelTint`, six blocks either way), lava is a bright orange without shading and water a clearer blue. **The End** (no cave view, ever): the void is a deep violet, island columns touching it get a lighter rim, so islands have an edge. Dimension or world changes reset the cache. | If the GPU texture cannot be made, a 48 × 48 grid of filled cells is drawn instead (`MapTerrain.grid`); not used on 26.3 or 26.4, and the game test asserts that. |
| Waypoints | **Add a waypoint** key (B by default, Settings > Keys): a small prompt next to the minimap with `Waypoint N` selected (typing replaces it), the six colours (theme structure, selection, highlight, then coral, teal, amber; Tab / ↑ ↓ cycle), the position; Enter saves, Esc cancels. Stored per world (`server:<host>` without the default port, or `local:<save folder>`) and dimension in `config/nocten-waypoints.properties`: atomic writes, at most 200, bad lines skipped and counted, an unreadable file moved to `.bak`. One automatic **Death** waypoint per world, moved on each death, removable. Shown as diamonds on the minimap (held on the ring with a tick when farther), on the compass strip (the one you face also gets its name and distance under the coordinates) and, with **Waypoints in the world** (on), as a floating diamond with name and distance: smaller with distance, held at the screen's sides, hidden when behind you, fading within 6 blocks. The session-only death marker of the signals pass is not drawn when a Death waypoint exists. | Reduced motion: no bob. High contrast: no halo. |
| Waypoints screen | Hub (N) > **Waypoints** (in a world), or Settings > Map > Waypoints: the Settings language (gliding band, diamonds, keycaps). ↑ ↓ move, Enter shows / hides, R renames in place (name selected), ← → colour, Delete removes with an Undo toast (Ctrl+Z). Under the list: the focused waypoint's coordinates and the other side of a portal (`Nether -24, 5 (×8)`); in the Nether the minimap shows `Overworld x, z` under it. | Keyboard focus outline as in every Nocten menu. |
| Radar | Off by default: **Show mobs and players** in Settings > Map, whose help starts with "Some servers forbid radar. Off by default." When on: small dots within the map, hostile mobs coral, other creatures muted, players in the selection colour, fainter more than 12 blocks above or below. | |

Settings search finds all of it (map, minimap, waypoint, radar, north, zoom...). Keys are added in the Fabric build
through Fabric API and in LabyMod through its `NoctenClient` (now seven mappings).

**Performance (measured, not estimated).** The scanner reads columns within a 0.3 ms per-frame budget (`System.nanoTime`
checked every 16 columns), nearest chunks first in a spiral of radius 7 chunks (15 × 15, inside the cache's 16 × 16-chunk
window), and looks at a chunk again after 6 s (2.5 s under a ceiling) or when a block in it changes. Logged by the game
test (`[nocten-test] minimap ...`, 1920 × 1080, integrated server, one machine, several runs; noisy, not a benchmark):
**26.4.1: 0.04 to 0.07 ms per frame on average** once the area is known (0.18 ms while it first fills, within the 0.3 ms
budget), **0.17 to 0.32 µs per column**; **26.3: 0.06 to 0.19 ms per frame** (0.27 ms while filling), 0.27 to 0.49 µs per
column (the slower 26.3 numbers come from a run while other work shared the machine). The picture is painted on the CPU
only when the view, zoom or ground changed: core `MinimapTest.rasterCostIsSmall` measures **0.14 ms** for a 204 × 204
picture (JIT warm); in game, paint plus the upload call costs **0.20 to 0.32 ms per picture on 26.4.1, 0.26 to 0.58 ms on
26.3** (CPU side; the GPU upload itself is not timed). Lava flowing near the player keeps changing the ground, so it
repaints every frame there. Standing still: no
painting. Memory: the cache is fixed (about 400 KB), the texture is one RGBA image of the map's physical size (at most
288 × 288). Nothing in the minimap's draw path allocates per frame except one command encoder object per upload (the
vanilla pattern) and the radar's entity iterator when radar is on; the world labels cache their distance strings; the
existing text path (`Ui.text` builds a `Component`) still allocates as before.

**Weaknesses and unverified parts.** The relief compares four neighbours, so a cliff shows as a dark edge
rather than a cast shadow; a flat superflat-style field still reads as a plain green. Biome colours use the biome at the
column's top block without blending, so biome borders are hard edges. A very steep mine (rising more than three blocks a step) still shows its upper floor as wall; a house with a sealed roof thicker than 2 blocks and no sky light counts as a cave. The End view was checked only on the main island (spawn and an edge); outer islands and the void between were not visited. The Nether reading assumes the player
stands on a floor: in a huge open cavern it shows the floor far below (correct, but busy). Waypoints of another dimension
are listed (marked with their dimension) but never drawn on the map, compass or in the world. World labels are spread out by `LabelLayout` (moved down, at most 3 steps, then left off; the diamond stays). Studio's
minimap box assumes the default top (under the pills drawn that frame). LabyMod: the code compiles there (`./gradlew
build`), but the minimap, the new keys and the mixin were not run in LabyMod's client. Sounds were not heard (headless).

## Hotbar spacing and design review (2026-12-28)

### Hotbar spacing

Settings > HUD > **Hotbar spacing**: Compact / **Comfortable** (default) / Airy, per profile (`hotbarSpacing` in each
profile of `config/nocten.properties`; a missing or unknown value reads as Comfortable), found by search (spacing, gap,
room, wide, airy, padding...), with the usual Undo toast. Nothing else of the frozen Axis geometry changes.

| Spacing | Slot pitch | Gap between 16-gu icons | Slots 1 / 9 at | Thread half-length | XP stroke |
|---|---|---|---|---|---|
| Compact (the approved design) | 24 gu | 8 gu | ±96 | 150 | ±106 |
| Comfortable (default) | 28 gu (+16.7%) | 12 gu (+50%) | ±112 | 175 | ±123.7 |
| Airy | 30 gu (+25%) | 14 gu (+75%) | ±120 | 187.5 | ±132.5 |

- **One stretch factor** `k = pitch / 24` (core `HotbarLayout`, now a record with `pitch`): the curve's horizontal scale
  (`base(x)` uses `x / (70k)`), the thread length, the experience stroke, the level-up and shimmer lights, the comet
  and the pause rail's run into the thread all scale by `k`. Every slot therefore sits on the curve at exactly the
  Compact height (unit-tested for every slot and spacing): the knot, its glow, the durability inlay, the pulse ring, the
  selected-slot lift and the level number do not move vertically, and the diamond keeps its size and shape.
- The hearts and food rows keep their 8-gu step; their centres move outward with the slots (`56 (k - 1)` gu), so the
  gap round the level number widens. The critical-health number, `31 / 40`, the gold-heart count and the short-lived
  effect pills follow the rows' ends; offhand and equipment move out with slot 1 (`4 (pitch - 24)` gu), and HUD Studio's
  boxes, Nexus (panel width, labels, cursor) and Theme's thumbnail pennant use the same layout. The slot controller's
  springs stay in Compact units and are scaled when drawn, so an animation in flight survives a spacing change.
- **Narrow screens**: `HotbarLayout.fitted` narrows the chosen pitch (never below Compact) until the equipment module's
  left edge keeps a 12-gu margin. 16:9 (854x480 up to 3440x1440 and 5120x1440) keeps every spacing; 4:3 (1024x768)
  gets about 25.5 gu with Airy; 5:4 and portrait windows fall back to Compact. Tests: `HotbarLayoutTest`
  (`spacingWidensThePitchButKeepsTheCurveShape`, `rowsAndSideModulesFollowTheSlots`,
  `spacingIsKeptOnCommonScreensAndNarrowedOnNarrowOnes` at 1280x720, 1920x1080 s1/s3, 2560x1440, 3440x1440, 5120x1440,
  854x480, 1024x768, 1280x1024, 600x900, NaN and negative input), `SettingsTest.hotbarSpacingIsPerProfileAndPersisted`.
- In game: `NoctenClientGameTest.spacing` (26.4.1 and 26.3; `touch fabric/v26_x/build/nocten-spacing-only` runs it
  alone) picks Airy and Compact with real clicks, searches `gap`, and captures every spacing at 1280x720, 1920x1080,
  2560x1440, 3440x1440, 854x480 and 1024x768 with lore, absorption, a short pill beside the food row, the offhand and
  equipment, plus Nexus and HUD Studio with Airy (`docs/assets/ingame/spacing/`). Read by eye: no overlap between
  counts, rows, pills, pennant, offhand, equipment, minimap or compass at any of them.
- Onboarding's layouts now set it too: Compact uses Compact spacing and hides the compass and the minimap; Balanced and
  Detailed use Comfortable with the minimap.
- LabyMod: its own hotbar widget keeps the Compact pitch (it has its own configuration and was not given the option).

### Design review: what was fixed

Read against `ui/*.png`, the audit and fresh captures of every screen (26.4.1, 1920x1080 s3 and the resolution matrix).

| Area | Problem found | Fix |
|---|---|---|
| Settings | Once the HUD category grew past ten rows the list ran down over the pennant, hearts, food and hotbar (a row's switch sat on the food row, `↓ 4 more` on the hotbar). | The list ends 92 gu above the bottom (10 rows), the scroll hint sits above the HUD; the HUD under the veil stays untouched at every size. |
| Settings | HUD had 17 rows mixing the hotbar with the minimap. | New **Map** category (Minimap, Map shape, Keep north up, Map zoom, Waypoints in the world, Show mobs and players, Waypoints); HUD is ten rows and fits without scrolling. |
| Settings | Help said `Now: On` and `Default.` on two lines. | One line: `Now: Off · default On`, or `Now: On · default`. |
| Settings | Stale or machine-like help: "no frame" (pills have one), "Combat turns it on" (it does not), "A curve set in HUD Studio wins" (Studio has no curve), a docs path and a config file name in player text, `0 →` for no waypoints, "In a world". | Rewritten short and true; `None yet`, `Only in a world`. |
| All screens | The minimap, compass and top pills (HUD chrome) were drawn over full-width screens: the minimap covered Pulse's and Echo's headers and Prism's "Hold to see the world" and result column. | Full-width screens hide the chrome by default (`Canvas.hudChrome`); the rail, HUD Studio and the waypoint prompt keep it. |
| HUD Studio | The Effects and Minimap name tags overlapped (`Effec Minimap`); "moved 0, 0 gu" and "Shift 8 gu" spoke in design units. | A tag that would overlap another moves to its box's bottom edge; `In its place` / `Moved 12, -4`; `Shift faster`; the equipment box is wide enough for `11%`. |
| Echo | Clear (click or C) deleted the history at once; "0 min"; Clear looked like plain text; a duplicate footer "C clears the history.". | Clear has an Undo toast (Ctrl+Z or click); `under a minute`; `Clear  C` in the `Back  Esc` pattern; footer removed; margins and meta text match Pulse. |
| Pulse | Local only, no network: reads `assets/nocten/pulse/changelog.txt` (now also synced into the LabyMod build). **Phase C (docs/design/menus.md):** the standard sheet: "What's new" with the installed version once in the header, changes grouped under New / Improved / Fixed (empty groups left out), one factual sentence each with a link to where the feature lives (Settings category or screen), earlier releases under their own heading, a scroll area and `← Back` (the footer note "Included with Nocten" was removed in the polish pass). The release timeline and the duplicate version card are gone. |
| Prism | Legend "nothing: no marker" explained an absence. | Three keys: focus, in use, available. |
| Theme | The caption under the thumbnails ran off the screen ("≈ estimate behind the pennant text"); "Color" among British spelling. | "≈ contrast behind the pennant", right-aligned to the thumbnails; "Colour". |
| Nexus | The panel's stem stayed under slot 5 whatever the cursor. | The stem points at the command under the cursor, like the pennant over its slot. |
| Pause rail | Its run into the thread joined at the Compact position. | Joins at the thread's own (spaced) position. |
| Waypoints | "4 in this world" / identical singular and plural branches; meta text in a fainter tone than the other screens. | `1 waypoint in this world`, `4 waypoints in this world`; the same dim tone as Echo and Pulse. |
| Onboarding | **Phase C:** four steps on a 300-u card at the top: Choose a theme (five live cards, one selection cue), Choose a layout (Minimal / Balanced / Detailed, slot spacing, HUD size), Motion and contrast (Reduced motion, High contrast, the rest of Settings › Accessibility named), Try it (slot keys, the full-lore key, a harmless Nexus preview with the real command icons) and Finish. One "Skip intro" (Esc at any time) keeps everything as it was (High contrast included); Use defaults is gone; "You're set" 600 ms (200 reduced), no bloom. |
| Captures | Settings and hub captures were taken mid-entrance (rows half faded). | The test waits past the ~700 ms staggered entrance. |

### Not changed, and why

- Five themes, High contrast and Reduced motion paths were not altered; `ContrastReportTest` still passes for every
  theme (Paper is a dark ground with a paper-white thread, not a light theme). No contrast regressions are possible
  from this pass: only positions, wording and which screens show the HUD chrome changed.
- Theme, Prism and Studio still use the generic entrance (fade and rise). Pulse, Echo and the introduction are now staggered (see the 2026-12-29 pass below); the editors are tools used many times, so a longer entrance would cost more than it gives.
- The thread and knot are still drawn without anti-aliasing (GUI pipeline); faint steps remain at 1080p.
- Echo's thread places sessions by time, so sessions in the same minute share one peak.
- GUI scale 1 was covered by the core layout test, not captured in game (the menus and HUD draw in gu, independent of
  the GUI scale).

**Verification (2026-12-29).** `./gradlew :core:test :fabric-26.4:build :fabric-26.3:build` passes; the full client game
test passes on 26.4.1 and 26.3 (`spacing` included), and `cd labymod && ./gradlew build` passes. Two earlier full runs
stopped at the signals scenario's "timed out waiting for the hit" (health still above 14.5 within 40 ticks after
`/damage @p 6 magic`). The hit check is exact again (health and absorption fall by exactly 6, seen within 40 ticks); see
the 2026-12-30 note on the signals test below.

## Inventory (2026-12-29)

The vanilla inventory and creative inventory in Nocten's glass, built from `docs/design/inventory.md` and its three
studies (removed afterwards: their mock items carried non-vanilla names). Settings > HUD > **Nocten inventory**
(on by default, kept per computer in `config/nocten-client.properties`, found by search: inventory, crafting, creative,
armour, recipe book...) turns it off: the game's own screens come back unchanged.

**How it is built.** `Gui.setScreen` swaps exactly `InventoryScreen` / `CreativeModeInventoryScreen` (never modded
subclasses) for `NoctenInventoryScreen` / `NoctenCreativeScreen`, thin version shims in `fabric/v26_x` that **subclass
the vanilla screens**: menus, slots, click handlers, the recipe book, creative tabs and search stay native. The shims
hand the render pass to the shared `InventorySkin` (fabric/common, synced into LabyMod) and map every pointer event
before the native handler sees it: over a Nocten well it becomes the centre of the same vanilla slot, inside the card
(or the band down to the hotbar) a neutral inside point, elsewhere a point far outside. So vanilla still decides every
click, shift-click, drag-split/spread, double-click gather, number-key and offhand swap, drop, crafting result, recipe
placement and creative rule; Nocten never mutates an inventory itself. 26.3 and 26.4 differ a lot here (26.4 renders
without pointer arguments and hit-tests through SlotWidgets): the shims bridge `getHoveredSlot`/`hoveredSlot`, the
render signatures, the effects and recipe-book calls; drag state, the recipe book and the creative tab/scroll/search are
read through duck-interface mixins with `@Shadow` fields (`ContainerScreenMixin`, `RecipeBookScreenMixin`,
`CreativeScreenMixin`; LabyMod's processor rejects `@Accessor`). Pure geometry, palette, keyboard focus and stat pills
are in core (`InventoryLayout`, `InventoryPalette`, `InventoryNav`, `InventoryStats`) with JUnit tests. Sprites:
`uv run tools/gen_inventory_sprites.py` (card, well, portal frame and scenery, star, stat pill, invalid slash, chevron,
page arrows, contact shadow).

| Element (spec) | In game |
|---|---|
| Layout in gu, glass card 198,32,244,232 radius 9 | Same numbers (`InventoryLayoutTest.compactAt16x9MatchesTheStudy`); centred on wider screens; card and grid widen by 4(p-24) with the HUD's hotbar spacing (Comfortable is the default, so the default card is 276 gu wide; captures at Compact match the study 1:1). Uniform scale for windows narrower than 316 gu. |
| Header: title + four pills (health, food, armour, XP level) | Space Grotesk title, pills right-aligned with the native heart/food/armour sprites and a diamond for the level; absorption as a gold `+n`; pills grow with long values and move above the card when they would hit a long title. |
| Armour column, offhand, ghost icons | Wells at the study's positions; empty slots show the native helmet/chest/leggings/boots/shield hints at 13 gu, 58% ink. |
| Portal with the real player | Dusk gradient, stepped ridge, six fixed stars, contact shadow, structure rim; the vanilla entity renderer with its pointer tracking (EntityPortraitWidget on 26.4, InventoryScreen's helper on 26.3), clipped to the portal. On Paper a pale sky over a darker ridge, stars in the secondary (2026-12-30; it stayed dark before). |
| 2×2 crafting, chevron, result | At 356/380 × 108/132 and 416,120; recipe ghosts are vanilla's, drawn per well. |
| Recipes link | Presses the native recipe-book button: filtering, search, paging and ghost placement are vanilla. The open book docks 8 gu left of the card (the card moves right); on windows under 379 GUI units vanilla's overlay mode and slot blocking apply. |
| Storage 27 + hotbar row | Storage at 320+(c-4)p, rows 190/214/238. The hotbar is the HUD's own thread and knot lifted 42 gu; the inventory draws the nine items on it (22-gu hit boxes on the curve). The HUD hides its stats, level, pennant and side modules while the inventory owns them; the first-person hand is hidden (GameRendererMixin). |
| Slot states | Recessed well (21 gu, 3-gu radius, 0.35 rim); hover 16% wash + soft halo (80 ms in, 100 ms out); inspected/focus 1-gu selection ring, 32% wash, small solid diamond under the well (keyboard adds an inset line); drag: visited wells get a structure inset and native split counts (yellow when capped), the cursor shows the remainder; an invalid empty target gets a danger rim and slash; a well that receives items flashes for 90 ms. |
| Thread to the knot | 0.85-gu cubic from the inspected slot's lower edge to the held knot's top vertex, through the gutters for higher rows and round the portal by the margin for the upper group; on the hotbar the arc segment to the knot lights up. Hidden while carrying. |
| Tooltip | Card 12 gu right of the inventory (left when effects take the right, cursor placement when neither side fits, e.g. with the recipe book open): Grenze name (rarity colour kept, plain names in the link tone), every vanilla line in IBM Plex Sans Condensed with its colours made readable on the card, 4 extra gu before the first lore line, wrapped by measured width. Items with picture tooltips (bundles) keep the native tooltip. |
| Creative | Tab title, search field that selects the native Search tab (native EditBox: query, `#tag`, caret, IME), nine category icons per page with tooltips and a 20-gu underline with a hollow diamond, 9×5 catalogue, diamond scroll thumb (wheel and drag, vanilla offset), `‹ 1 / 2 ›` pages over the real tab list (operator and mod tabs included), Inventory button opening the player tab with the native destroy slot at 416,120 and "Back to blocks". |
| Entrance | Veil and glass ease in over 150 ms (cubic), the sheen lifts 3 gu; wells and hit areas are fixed from the first frame. |
| Keyboard | Tab / Shift+Tab through equipment, crafting, Recipes, storage, hotbar (creative: search, tabs, catalogue, pages and Inventory, hotbar); arrows spatial; Enter or Space acts on the focused slot through the native click path, Shift+Enter quick-moves; the carried stack follows the focus; the narrator reads group, slot, item, count and the carried stack. Text fields keep typing. |
| Themes and access | All five themes from resolved colours; Paper uses the light mapping; High contrast: opaque card, 1-gu white well outlines, double focus ring, keyed connector, no glow; Reduced motion: no entrance, flashes or ramps. Contrast is unit-tested (`InventoryPaletteTest`, see docs/accessibility.md). |
| Other containers | Chests, furnaces and the rest stay vanilla (not skinned). |

**Verified in game** (`NoctenClientGameTest.inventory`, 26.4.1 and 26.3, `touch fabric/v26_x/build/nocten-inventory-only`
runs it alone): E opens the skin (still an `InventoryScreen`); hover lands on the pickaxe's well; left click picks up
and places 64 stone; right click splits 64 dirt into 32/32; a drag over three empty wells puts 10 planks in each and
keeps 2 on the cursor; shift-click moves iron to the free hotbar slot; key 3 swaps coal and iron; F swaps diamonds with
the offhand shield; shift-click equips an iron helmet; one log in the grid, the result gives 4 planks; a click outside
the card drops the stack, a click in the band above the hotbar does not; the arc picks up the torches; Recipes opens
and closes the native book and slots still work beside it; four Tabs reach the first storage well, Right moves, Enter
picks up and puts back; captures of the five themes, High contrast (also on Paper), Reduced motion, 1280x720 s2,
1920x1080 s2/s3/s4, 2560x1440 s4, 3440x1440 s3, 854x480 s2 (the pointer lands on the right well at each), the three
spacings; creative: a tab click, a catalogue item into hotbar slot 3, typing `diamond` into the native search, the
Inventory button and Back to blocks; and with the setting off E opens the plain vanilla `InventoryScreen`.
Captures: `docs/assets/ingame/inventory/`.

**Deviations and weak points (honest).**
- The default card is wider than the study because the default HUD spacing is Comfortable (the spec's rule); the
  study matches at Compact.
- Recipe book: the native book is drawn displaced (its pointer mapped back) so that [book + card] is centred, and the
  tooltip then fits on the right of the card. The book itself is vanilla grey (native widget, not re-skinned: a
  re-skin means drawing our own recipe book). On windows too narrow for the pair the old docking applies.
- The creative search text is drawn by the native EditBox in the Minecraft font (kept native on purpose).
- Creative tooltips use the plain item tooltip on 26.4 (vanilla's creative extras such as the tab names in Search are
  missing there); 26.3 uses the creative screen's own lines.
- Ghost-recipe tooltips on 26.4 are vanilla-styled.
- Added later (2026-12-30): a 90 ms **close fade** (glass, text and veil; none with Reduced motion; input is ignored while
  it runs, then the screen's own `onClose` runs). The vanilla item icons themselves do not fade (the item renderer takes
  no alpha), so they stay solid until the screen goes. **Slots other mods add** (menu index above 45) get a small glass
  tray beside the card (left, or right when the recipe book takes the left), clickable through vanilla's own slot
  widgets; checked in game with client-side fake slots (hover, draw; not clicked, the server has no such slots).
  **Widgets other mods add** to the screen (anything that is not vanilla's slot groups, recipe book or toggle) are drawn
  at the position they chose, above the card, and receive clicks, drags and releases unmapped (checked with a button).
  They are not re-laid out, so one placed for vanilla's 176-wide panel may sit over the card. **Tooltips** with no room
  beside the card (recipe book open, narrow windows) now sit centred above the slot (below when there is no room)
  instead of beside the cursor.
- Added (2026-12-30, second pass): **creative inventory** now also shows the extras tray (the player tab wraps every
  slot of the player menu with its menu index, so indices above 45 are other mods' slots) and other mods' widgets
  (drawn and clicked like in survival; the screen's own search box and, on 26.4, its vanilla tab bars are not counted
  as foreign). **Status effects** are drawn by Nocten (`InventorySkin.drawEffects`): glass pills right of the card
  with icon, vanilla's name ("Speed II") and time (`MobEffectUtil.formatDuration`), in vanilla's order, red ring for
  harmful, accent ring for ambient, red time under 10 s; with little room they shrink to icons, and a cut or icon-only
  pill shows vanilla's hover tooltip (name and time). Vanilla's `EffectsInInventory` is no longer drawn. The **close
  fade** now covers the item icons with a veil in the well colour (the card colour on the hotbar and the carried
  stack): `GuiGraphicsExtractor.item`/`fakeItem` take no alpha on 26.3 or 26.4 (checked with javap), so the icons are
  veiled, not truly faded; the veil squares are visible against the fading wells for the last 30 ms or so.
  **Tooltips over a slot** (`InventoryLayout.tooltipOver` with `craftingArea()`) try above, below, right, left and
  never cover the crafting grid, titles or result when one position is clear (unit test); the recipe book's own
  hover tooltips are still vanilla's and were not repositioned. `finishClose` only runs the screen's `onClose` if that
  screen is still the open one.
- Not implemented: the 120 ms focus/thread crossfade (the connector snaps), long-translation
  title/pill collision beyond moving the pills up.
- Double-click gather, Q, creative middle-click clone and the creative destroy slot are now exercised by the game test
  (`inventoryInput`, 26.4). Ctrl+Q (whole stack) is not asserted: the harness's held Control did not reach vanilla's
  drop handler (the stack lost one item), so that case is unproven either way. Number keys and F were tested before.
- LabyMod: compiles with the same shared skin and mixins (`cd labymod && ./gradlew build`), not run in a LabyMod client.

**Verification (2026-12-29, inventory).** `./gradlew :core:test :fabric-26.4:build :fabric-26.3:build` passes (new
`InventoryLayoutTest`, `InventoryPaletteTest`, `InventoryNavTest`, `InventoryStatsTest`); the **full** client game test
passes on 26.4.1 and 26.3 with the inventory scenario at the end (no `error:`, `FAILED` or assertion lines; only the
known Narrator flite trace); `cd labymod && ./gradlew build` passes and its 26.3 jar lists the three inventory mixins.

## Overnight pass (2026-12-29)

Evidence kinds: **game** = client game test on Fabric 26.4.1 (and 26.3 where stated) with captures looked at;
**unit** = `:core:test`; **mock/browser** = none used in this pass.

| Area | What changed | Evidence |
|---|---|---|
| Introduction | Rebuilt as **three steps** (was four): 1 *Pick your night*: five theme cards, each a miniature HUD in that theme (thread, node, slots, hearts), arriving one after the other after the opening; the pick lifts its card, lights a halo and the real HUD behind changes at once; Left / Right or a click. 2 *Shape the HUD*: Compact / Balanced / Detailed cards (a card also sets the spacing it goes with), **Spacing** (Compact, Comfortable, Airy), HUD size, Motion. 3 *Try it*: switch slots, hold the lore key and run a harmless Nexus preview, on one card. Back, Next, Use defaults, Skip (Esc), Enter; choices are a draft until Finish; Skip changes nothing. The opening (mark, thread, name) is unchanged. | game: `onboarding` scenario (real keys and clicks: lap round the cards, click on Tide, Enter, Right, click on Airy, a layout card sets spacing, Next, slot keys, lore key, Nexus, Esc keeps theme and layout), captures `onboarding*.jpg`, `readme/reel.apng` |
| Fixtures | Every server-specific item name, lore and enchantment was removed from code, tests, docs and captures (grep clean). The sample item is a **vanilla diamond sword with vanilla enchantments** (Sharpness V, Looting III, Unbreaking III, Fire Aspect II, Sweeping Edge III, Mending); the pennant shows them as its lines. The inventory fixture's pickaxe is Efficiency IV and Unbreaking III. The mock studies and the reference images that showed the old names (ui/01, 03, 04, 08, 09) left the public tree (`ui/README.md`); earlier commits still contain them. | grep; game |
| README | New first screen: animated reel, pre-release note, hero and the health / blocks pairs regenerated from real captures with the current Comfortable spacing; vanilla item named in captions. | game captures; the reel is stepped frames, not a screen recording |
| Pulse, Echo | Staggered entrance: heading, then the thread draws itself from the newest side, then the focused release or session, then the list rows one after the other (Reduced motion: short fades). | game: `pulse.jpg`, `echo.jpg` (settled frames only; the stagger itself was not captured as a sequence) |
| Thread | One rectangle per screen pixel (about 1.5 thousand columns, two or three fills each, by construction) became joined rotated strokes about 8 gu apart (2.5 gu in the faded ends, extra breaks at the experience ends, the red part and the knot gap). Visually the same or smoother (looked at in `night-slot5-lore.jpg`). | game; profile below |
| Signals test | The hit check was restored to exact: it now waits for the 20-tick damage immunity to end, records the health, damages 6 and waits for health + absorption to drop by about 6. The likely cause of the two old timeouts is the game ignoring damage inside the previous hit's immunity; not proven by a failure, but the wait removes the condition. | game: signals scenario passes on 26.4.1 |
| PoCs | Decided one by one: docs/poc.md. | none needed |

### CPU profile of the HUD (honest numbers)

`NoctenClientGameTest.profile` (also `touch fabric/v26_4/build/nocten-profile-only`) measures **thread CPU time**
(`ThreadMXBean`) and wall time around `NoctenHud.extract` for 360 to 700 frames after a 400-tick warm-up, at 1920 x 1080
in a client on this development machine (a desktop VM with software GL, so absolute numbers are indicative only):

| Case | CPU p50 | p95 | p99 | Primitives a frame |
|---|---|---|---|---|
| HUD at rest (map on) | 2.7 to 2.9 ms | 4.2 to 4.5 ms | 4.5 to 6.8 ms | about 345 fills, 117 sprites, 10 texts |
| Switching slots with the pennant | 4.7 to 4.8 ms | 5.5 ms | 7 to 11 ms | about 357 fills, 130 sprites, 12 texts |

- Calibration in the same process: 470 plain fills with a matrix push each cost 0.44 to 0.50 ms in the game's own GUI
  code. So the Nocten HUD costs roughly **six times the engine floor** for its primitive count: the rest is Nocten's own
  work (layout, state, text, the map), spread thin. Mean split at rest: thread 0.5 ms, node, items and numbers 0.9 to
  1.0 ms, extras (hearts, food, effects, minimap, compass) 1.3 to 1.5 ms, pennant 0.6 ms while switching.
- A JFR sample (1 ms) put the minimap's terrain reading (budgeted at 0.3 ms a frame by design) and its raster at about
  a quarter of the time inside `extract`, and no single other hot spot.
- The thread change saved about 0.3 to 0.4 ms (median 3.2 before, 2.8 after). A theme-palette cache was tried and
  changed nothing measurable, so it was removed.
- **Not measured:** GPU time, memory, frame time of the whole game, a real GPU, other resolutions, LabyMod. At 60 fps
  2.8 ms is 17% of a frame budget on this machine; that is more than it should be, and the next step would be batching
  the minimap rasterisation and caching per-frame text widths. The test only guards against regressions
  (6 ms at rest, 9 ms switching).
- Sounds: still never listened to by a person; the test only asserts the calls happen.


## Follow-up pass (2026-12-29, after the overnight pass)

| Area | Change | Evidence |
|---|---|---|
| Inventory character | Drag in the portal turns the character (`core/ModelPose`: 2.2 deg per GUI unit, flick inertia, critically damped spring back to front, double click faces front); breathing sway of about 3 deg and 1 deg; the head follows the pointer only while the body faces front. Reduced motion: no sway, no inertia, no spring (it stays where it was left; double click resets), the head still follows the pointer. Drawn through `g.entity` with Nocten's own angles on 26.3 and 26.4. | 6 unit tests; game test checks the yaw changes by more than 40 deg, settles under 4 deg after a release and that nothing is picked up; captures `inventory-model-rest/turned/settled` looked at (26.4). |
| Recipe book | Book + card are centred as a pair; the tooltip no longer covers the character. | Capture `inventory-recipe-book` looked at (26.4). The book's own hover tooltips were not checked. |
| Thread | `Ui.bar` draws a `stroke` sprite with a smoothstep edge: bilinear sampling anti-aliases the rotated edge (the pipeline has no multisampling). | 3x zoom before/after looked at (26.4). Cost per frame not re-profiled. |
| Tests | Double-click gather, Q, creative middle-click and destroy slot. | Game test passes on 26.4. |
| LabyMod | Prism and blur mixins ported; HudBridge uses the new character renderer. | `cd labymod && ./gradlew build` passes; not run in a client. |
| Hotbar fit | The item under the node is drawn at 90 % (an icon's corners reach 16 against the diamond's 15) and the neighbours ease up to 2.6 gu outwards; the effect follows the node while it travels. | Capture `spacing-comfortable-1920x1080-s3` before/after looked at (26.4). Not re-profiled. |
| Logo | Astra reviewed the logo and proposed two polishes (A Close, B Open) with the Axis geometry untouched. **A Close is adopted** (owner's request): `horizontal` and `signed` of Lilac Nights, Ember, Tide and Orchard in `brand/marks/` (SVG, PNGs re-rendered at 400 px height), the README lockups (the light one is the same file recoloured #B9A0E7 -> #5F3DA5, #F1E9FF -> #0D0D10), the hero, and the in-game lockup (name 1.5 gu from the mark instead of 5). Not changed: the 16/24/32 px icons, Paper, Ink, White and Day (the Paper token is dark while Astra's Paper is a warm light proposal, so that is left for a decision), the Axis geometry. B Open stays a study. | `docs/design/logo/` read; hero looked at; the in-game Hub lockup was not looked at after the change. |
| Recipe book | The native book is tinted with the theme's card colour: a mixin on the one quad function every GUI texture goes through (`innerBlit`) multiplies the colour while `InventorySkin` draws the book (`NoctenTint`); bevels, tabs and buttons keep their shape. The magnifier and filter icons come out darker. | Capture `inventory-recipe-book` looked at (26.4). Not checked on 26.3 or Paper by eye (Paper uses a light card). |
| Item wells | A soft light in the rarity's colour under uncommon/rare/epic (and enchanted) stacks. | Capture `inventory` looked at (the enchanted pickaxe); other rarities not looked at. |
| Ctrl+Q | Passes: 26.x modifier bits are SDL's (left Control = 64), the earlier attempts used GLFW's 2. | Game test, 26.4 (26.3 in the full run below). |

Still not done: GPU time, LabyMod in a window (the tint, Prism and blur mixins are compiled only), README `health.jpg` / `blocks.jpg` and the motion/signals sheets were not regenerated after the hotbar-fit change.


## Session 2026-12-30

- **Onboarding, step 1**: taller theme cards with a horizon glow in the theme's colour and stars, a hover lift, a light travelling the chosen card's thread, a ring leaving the node on pick. Real frames reviewed on 26.4.1; the continuous motion was not watched live (the test clock is frozen).
- **Staggered entrance** on HUD Studio, Theme and Prism (Pulse, Echo and the introduction already had it). The settled Theme screen was checked in a capture; the entrance itself was not captured frame by frame.
- **Minimap and inventory**: see their sections (four-neighbour relief, label layout, cave mode; tooltip placement, extras tray, foreign widgets, close fade).
- Game test passes on 26.4.1 and 26.3 after the merge of all of the above; `:core:test` and the LabyMod build pass. The shared test no longer names `Slot.Section`, which does not exist on 26.3.
- Not done this session: Theme/Prism/Studio entrance review frame by frame, hotbar anti-aliasing, signals-test tolerance, sounds and GPU time (see docs/NEXT.md).

## Per-frame cost pass (2026-12-30)

- Hotbar tooltip/LoreModel is rebuilt only when a slot's stack changes (`ItemStack.matches`: item, components, count) or the language, advanced-tooltips option or level changes; not every frame for all 9 slots, and not while recording mode hides the HUD. Dead `name` and the duplicate `segments()` call removed.
- `NoctenState.settings()` / `style()` cache the Theme-preview `Settings` and `withBase` style; `colors()` caches the palette per `ThemeStyle` instance (so `Ui.dim/link/faint...` stop re-deriving it); core `Settings.validId` uses a precompiled `Pattern`.
- `InventorySkin.geometry()` reuses `InventoryLayout` (W, pitch, shift) and `InventoryPalette` (colours, paper, High contrast, blur) until an input changes.
- Sprite id strings for `Ui.icon/icon2` and heart/food sprites are precomputed; `Ui.text` builds one Component for draw and measure.
- CPU profile scenario (hud-extract, 26.4, frames on this machine, calibration 0.30 vs 0.34 ms so the second run was on a slightly slower machine state):

| Scenario | Before p50 / p95 / p99 | After p50 / p95 / p99 |
|---|---|---|
| still | 1.971 / 4.574 / 6.351 ms | 1.826 / 4.392 / 6.249 ms |
| switching | 3.138 / 5.679 / 7.760 ms | 3.119 / 5.165 / 7.355 ms |

  Section means (still): thread 0.447 -> 0.206 ms, node+items 0.737 -> 0.798 (noise), extras 1.154 -> 1.200. The gain is small (about 0.15 ms at p50 still); one run each, so differences under ~0.1 ms are noise. CPU only, no GPU time.

## Signals test, hit check (2026-12-30)

The timeout reproduced twice in about 16 signals-only runs on 26.4.1 (and 0 of 2 on 26.3), each time with a different
picture, so there are two separate observations and the cause is **not found**:

- Run A: after 40 ticks the client still showed 20 while the server's player had health 14.0 (damage applied, no effects,
  not invulnerable): the health update had not reached the client in time.
- Run B (the check then waited 400 ticks): the client never saw the hit and the server's player still had 20.0 at the end,
  so the `damage @p 6 magic` had no effect on the server (or was healed within the wait, which regeneration could do).
- Ruled out by the successful runs' state dump: gamemode, death, dimension change, effects and `isInvulnerableTo` for magic
  damage are all normal when it works (hit seen on the client one tick after the command, server hurtTime 9).
- The 20-tick damage immunity (extra 24-tick wait now) stays the likeliest candidate for run B; it cannot be read (the field
  is private; `getInvulnerableTime` is a different counter).

The check is exact again: health + absorption fall by exactly 6, seen within 40 ticks, after the immunity wait. On a miss the
message carries the server's state (health, absorption, effects, invulnerability to magic, mode, dead, dimension change) and
the test prints `[nocten-test] hit seen ...` with the ticks the client needed. Passing: 8 consecutive signals-only runs on
26.4.1 plus one on 26.3 (with the state dump) and the earlier exact-check runs. Since a rare failure remains possible, a
re-run of the scenario is the first thing to try if it fails; the printed state tells A from B.

### Review pass (2026-12-30, later)

An independent code review (Claude Opus, read-only) listed 23 findings; the ones fixed:
- **Data safety** (core `AtomicFiles`, `Settings.loadGuarded`, `WaypointStore`, `ClientPrefs`; since 2027-01-01 also the layout, Prism, Echo and seen-items files, see "Robustness pass"): a failed read never lets the next save overwrite the file without a copy; timestamped backups; a newer `version` stays read-only; fsync before the atomic move with a plain-move fallback; v1 is decided by missing `profile.*` keys. Unit tests: `FileSafetyTest`. `ClientPrefs` / `NoctenState` parts are compile-checked only.
- **Cost per frame**: tooltip models cached per slot, preview settings and palette cached, inventory geometry cached (CPU p50 still 1.97 to 1.83 ms, switching 3.14 to 3.12 ms: a small gain, measured once).
- **Input**: a modal swallows typing, scroll and drag; unmapped keys no longer map to letters or arrows.
- **Map**: the old world is released on disconnect; a failed GPU texture is retried (3 times, 10 s apart).
- **Introduction**: keeps Reduced motion unless touched; opaque cards with High contrast; footer docked inside the card (no more collision with the lore tooltip).
- **Content**: the prototype, the LabyMod editor preview and tests now use vanilla items and enchantments only; a real server name and a real pack name were removed from tests. Git history still holds older prototype content (history is not rewritten).
- **Look**: Orchard (greens) and Paper (warm greys and gold) have their own colours; the thread's light is stronger; every Nocten panel carries a short lit thread with a diamond on its top edge (off with High contrast). Settings wording ("Applies to", "to undo").
- Not fixed from the review: onboarding only knows keyboard bindings (mouse-bound keys cannot tick step 3); seen items are saved only if the active profile tracks them; deferred inventory close does not check the screen; one bad pack in a Prism scan marks its batch; LabyMod resolves config paths from static initialisers.
- Independent critique of the screenshots by Gemini (agy) was used for the footer, theme separation and wording; its other ideas (glass refraction, hero scene, grouping pause entries) are not done.

### Armour and offhand plates (2026-12-30)
Armour pieces and the offhand item now sit on the same glass pill as the effect pills (a warning ring when worn down), with the durability percentage inside it. Pieces are laid out right to left from their real widths with a 5 gu gap, so a wider label can no longer touch its neighbour (the old fixed step was 34 gu). Checked in captures at 854x480 (Comfortable and Airy) and 1920x1080 (Comfortable); the full set (Studio switch) was not captured again.

### Signals test (2026-12-30, later)
The hit check now waits on the server player's own `invulnerableTime` (read by reflection) instead of a fixed 24 ticks. The earlier failure showed the server taking no damage at all, which is what the game does inside the previous hit's immunity; this is the likely cause, not proven. After the change: 5 of 5 isolated runs and the full run on 26.4.1 passed.

### Equipment dock, glass depth, pause descriptions, "You're set" (2026-12-30, evening)
- **Armour and offhand as an RPG equipment bar.** Four framed slots (helmet, chest, legs, boots; empty ones as faint ghosts) and the offhand slot sit on one baseline, each with corner brackets in the thread colour, a small diamond on the top edge, a wear gauge under damageable pieces and the percentage above a piece that is nearly gone (warning colour and pulse; no pulse with Reduced motion). Replaces the per-piece pills of the morning, which were misaligned vertically. Checked in captures at 1920x1080 and 854x480 on 26.4.1, spacing scenario on 26.3 only for the run, not looked at.
- Thread: hot core on the lit (experience) part; softer skirt on every `Ui.line` stroke. Panels: a sheen falling from the top edge and a darker foot. Pause: the description of the focused entry sits beside it. Introduction: after Finish a short "You're set." moment (Esc/N hint) before the card leaves; not with Reduced motion.
- **Game tests**: full 26.4.1 and 26.3 runs passed on the previous commit. The signals "hit reached the client" check failed once in three full 26.4 runs (server health stayed 20.0), so the immunity explanation is incomplete: still intermittent, cause unknown.

### Astra design pass (2026-12-30, night)
Designed by Codex Astra (the owner asked for it), compiled, tested and looked at by me: **armour and offhand** (vertical glass pills on one baseline, gauge under the item, percentage only when worn down; replaces the framed-slot dock the owner disliked), **selected-item animation** (anticipation, lift, small overshoot, landing pulse, shorter tapered trail, quick retargeting when scrolling), **inventory** (glass depth, recessed wells, backlit portrait, thread-arc divider, hover/pick-up/place micro-motion), **minimap** (finer rim with ticks, diamond north marker, sharper arrow and waypoint markers, stronger relief, edge vignette, eased rotation). Full game tests passed on 26.4.1 and 26.3, `:core:test` and the LabyMod build passed. Checked by eye in stills only (HUD, minimap default and cave, inventory); the new motion was not watched live (the test clock is frozen), and the inventory micro-motion and the rotation easing were not looked at.

### Branch removed, cooldown redesign, world entry title card (2026-12-30, late night)
- **Branch equipment layout removed** (owner: unusable, too much screen). The layouts are Ward (default), Thread, Split, Square, Rail, Halo. A settings file that names `BRANCH` (from before the Ward or saved since) loads as the Ward (`SettingsTest.equipmentLayoutIsPerProfileAndMigrationSafe`). The Rail and the narrow-window fallback are a plain column of crests again: the vine, its buds and its growth animation are gone from HudExtras, and `Gear.branching()` / `root()` from core. The `equipment-layout-branch*` captures are no longer taken. `HotbarLayoutTest.railIsAPlainColumnAndBranchIsGone` replaces the branch test.
- **Item cooldown** (ItemOverlay: hotbar, offhand, inventory, armour tags). What is left of the wait is a veil swept clockwise from 12 o'clock and clipped to the slot's shape: the node's diamond for the selected item, a soft rounded tile (superellipse) elsewhere. A thin lit arc in the theme's selection colour, over a dark under-stroke so it reads on light and dark items, runs along that edge over the part still to come and unwinds, led by a small diamond. Waits over 2 s show the seconds left (Plex condensed, dark keyline) in the icon's top-left corner, opposite the count; the length of the wait is told from the speed of the sweep, in game ticks, so a paused game does not skew it. When it ends: a short bloom (diamond halo or soft round light, a small diamond rising), none with Reduced motion. High contrast: opaque veil, hard white edge, no glow. Paper inventory wells use the palette's ink and focus. The veil is pre-cut masks (`tools/gen_cooldown_sprites.py`, 40 wedge frames per quarter turn plus 4 blocks, pieces meeting only on texel-aligned axes): at most two sprites, a few strokes and one short text per cooled item.
- **World entry title, Full**: a title card with no plate or band: transparent pixel art of the place drawn straight over the world (real alpha, soft faded ends and bottoms), on a canvas wider than the name (up to about 60% of the screen) that surrounds it: low ground under the words, tall pieces rising on both sides. Scenes: forest (grove and sun by day; pines, moon, stars and fireflies by night), plains, desert (dunes, cacti, a stepped pyramid), snow (sharp peaks, snowy pines, falling snow), ocean (cliffs, a lighthouse, a sail, foam), mushroom fields, caves (a ceiling that grows down, stalagmites, glowing mushrooms, crystals, drips), Nether (basalt spikes, a fortress skyline, crags with a lava fall, a lava river that glows up, two ghasts drifting in, embers), End (spires with crystals, rising floating islands, stars, a dragon crossing). The art builds itself around the title: the ground grows out from the middle column by column, then the far and the near layers rise row by row in 4-pixel columns (middle first, the tall framing pieces last, eased without overshoot), the sun or moon rises, stars blink in one by one, sprites drift in, effects start; a hold with slow parallax, twinkle and the name's flicker; in the last second the art sinks away in reverse (5.2 s in all). Over it: the caption between two thin neon rules, the name in widely tracked Grenze capitals with a faint shadow hugging the letters and a faint haze right behind them (no scrim), a slow accent glow, a slight red and blue edge bleed, a tube-like ignition and a slow push in. The art is one sheet (`tools/gen_world_entry_sprites.py`, `textures/gui/world_entry/sheet.png`, generic shapes drawn in code) uploaded once into its own texture and drawn with nearest sampling at a whole number of screen pixels per art pixel, origin snapped to the pixel grid; neighbouring columns in the same state merge into one quad. Reduced motion: the art fully built and still, one plain fade. High contrast: plain text on an opaque plate, no art. Simple: name, caption and thread. Game test: `world-entry-{forest,desert,ocean,snow,cave,nether,end}` at 1450 ms, plus `world-entry-{forest,nether}-t0500/t1200/t2200/t4300` through the card.
- Compiled (`:core:test`, both Fabric builds, both game-test source sets). **Not run in game and not looked at in the game**: composition was checked only on a Python mock of the card over earlier captures; the cooldown veil, arc, readout and bloom, the card's timings, the art scale at 854x480 and 4K, and the LabyMod build were not checked.

### State at the end of the 2026-12-30 evening session
- **Equipment**: default layout is the Ward (armour emblem, offhand medallion on the opposite flank); Thread, Split, Square, Rail and Halo are selectable. The Branch tree was removed at the owner's request. **Judgement call to confirm**: for a right-handed player the medallion sits on the right, the opposite of vanilla (flag in `HotbarLayout.ward()`).
- **Menus**: one selection language (backlight, lit underline, filled face), icons, server cards with favicons; **item cooldown** redone; **world-entry title cards** with transparent pixel-art scenes that build around the title (Full), text only (Simple).
- **Tests**: core tests, both Fabric builds and the LabyMod build pass; full game tests passed on 26.4.1 and 26.3 on the code before the last two small commits; after them 26.3 passed in full and 26.4 passed in full once. The signals "hit reached the client" check failed in 2 of about 8 full runs (the server did not apply `/damage` at all); the test now repeats the command once and logs it. The cause of the ignored command is still unknown.
- **Never seen live**: all new animation (build-up of the world entry, cooldown wipe, Ward appear/disappear, backlight glide). Sounds are measured only. LabyMod was checked in game earlier in the day, not after these changes.
- **Tooling note**: Codex Astra hit its usage limit; Opus did the Ward, selectors, cooldown and world entry work.

### Ward detail card (2026-12-31)
The owner could not tell which armour piece was wearing out from the Ward's four edges. The diamond stays as the resting emblem (score inside, on the thread outside slot 1). A **detail card** now opens out of its top vertex when any damageable piece is under 60% (`Durability.DETAIL`), while the pointer of an open screen is on the Ward, while an inventory or HUD Studio is open, or with Full equipment set. It sits straight above the Ward, its inner edge on the Ward's inner edge, so it grows away from the hotbar on either flank (`HotbarLayout.wardDetail`, kept 4 gu inside the screen; in the narrow fallback it folds inward from the edge). `HotbarLayoutTest.wardDetailOpensAboveTheWardAwayFromTheHotbarAndStaysOnScreen` checks that it never overlaps the hotbar, hearts (with absorption) or food row, at every spacing and curvature, on both flanks, from 854x480 to 21:9 and portrait.
- Each row, head to feet, shows the item's own icon (or the game's empty-slot silhouette), a 26-gu bar 2 gu thick (what is left is solid and lit, the worn part a faint track), the percentage, and for a warning a diamond after it: an outline at 15% (amber), solid at 5% (danger colour). The most worn piece gets a soft band and a knot. Pieces that do not wear show a full bar in the structure colour, a small diamond at its end and no number. The small tags are not drawn while the card is open.
- Opening: the link grows up out of the vertex and the card rises 4 gu while growing from 90%, and its bars fill (200 ms, bars 320 ms). Reduced motion: a 120 ms fade only. High contrast: opaque glass, no glow.
- **Offhand medallion**: the durability arc follows the same rule (a faint track, the rest solid and lit, thicker for a warning), and a warning adds a percentage tag beside it with the same diamond mark (above it when the screen edge is too near). The count and cooldown veil were already drawn by `NoctenHud.item`. The position logic is unchanged.
- **Thread, Split, Square, Rail, Halo**: the crest gauge for a healthy piece is now solid and lit (was translucent), and a warning draws it thicker (1.6 gu), next to the existing colour and % tab.
- **Judgement calls to confirm**: Full equipment set keeps the card open (so `equipment-layout-ward` now shows it); `equipment-layout-ward-one-weak-*` (chestplate at 40%) now shows the card too. Nothing worn still hides the Ward entirely.
- Game test: new `equipment-layout-ward-detail-1920x1080` and `-854x480` (chestplate at 12%). Compiled (`:core:test`, both Fabric builds and game-test source sets, LabyMod build). **Not run in game and not looked at.**

### Container skins (2026-12-31)
Crafting table, chests (single, double, barrel, ender chest, every 9 x N menu), shulker box, furnace / blast furnace / smoker, dispenser / dropper, hopper, grindstone and brewing stand now wear the inventory's glass, wells, type, hover and focus language and restyled tooltip, on all five themes, High contrast and Reduced motion (`ContainerSkin`, shared `SkinTooltip`, core `ContainerLayout`; design in `docs/design/inventory.md`, "Containers"). Skinned in place: vanilla's screen, geometry, slots, menu, input and recipe book are untouched, only the background texture, labels, slot highlight and item tooltip are swapped by four small version mixins; the native recipe book is tinted to the card. Exact vanilla classes only; same switch as the inventory. Anvil, smithing, enchanting, beacon, stonecutter, loom, cartography, villager trades, crafter and mount inventories stay vanilla (listed in the design doc).
- Game test `containers` (marker `nocten-containers-only`): ran on 26.4.1 and 26.3, all checks pass (recipe laid by real clicks, shift-click into a chest, 54-slot double chest, setting off gives vanilla); captures looked at, selection in `docs/assets/ingame/inventory/container-*.jpg`. The inventory scenario was re-run on 26.4.1 after the tooltip moved into `SkinTooltip`: passes, tooltip unchanged. LabyMod: built, not run in game.
- Known: stack counts stay vanilla's white-with-shadow (other mods hook them), which reads weaker on Paper's light wells than the inventory's keyed counts. A grindstone shift-click in the test world made the item vanish with the skin on and off alike (not caused by the skin; not investigated).

### State at the end of the night session (2026-12-31)
- **New**: compact pause rail scaled to window height; performance pass (minimap repaint gate, text cache, fewer per-frame allocations); Ward detail card with per-piece wear (opens only when a piece is under 60%, on hover or in menus); skinned containers (crafting table, chests/barrels/ender chest/shulker, furnaces, dispenser/dropper/hopper, grindstone, brewing stand); chat lifted above the hearts; compass kept under boss bars; Paper menus on a pale sheet.
- **Verified**: core tests, both Fabric builds, the LabyMod build and full game tests on 26.4.1 and 26.3 pass on the final commit. In LabyMod (dev client, 26.3) the crafting table, chest and furnace were opened and skinned; the startup log showed no Nocten mixin errors after fixing a miss that LabyMod's injection counting turned into an error.
- **Not verified**: frame rate in a real game (only a game-test profile hook exists: create `nocten-profile-only` to run it); animations seen live; sounds heard; other containers and the tooltip, recipe-book tint and chat lift in LabyMod.
- **Still vanilla**: anvil, smithing, enchanting, beacon, stonecutter, loom, cartography, villager trades, crafter, mount inventories, lectern, Options, advancements (the death screen and chat were redrawn on 2026-12-31, below).
- **Wanted next** (from the tester review in this session): held-tool durability, readable effect timers, optional clock, skins for the remaining containers and the death screen.

### Death screen and chat (2026-12-31)
The two vanilla screens that still clashed are redrawn in Nocten's identity; design and limits in
`docs/design/death-and-chat.md`. Settings > HUD > **Death screen** and **Chat style**, each Nocten (default) or
Vanilla, per profile in core `Settings.Features` (enum `Settings.Skin`; files without the keys read Nocten, unit-tested),
found by search (death, respawn, hardcore, chat, command, suggestions...).
- **Death screen**: the exact vanilla `DeathScreen` becomes `NoctenDeathScreen`, a subclass in `fabric/v26_x` (synced
  into LabyMod) whose behaviour is vanilla's (buttons, the one-second delay, respawn, the quit question, hardcore /
  spectate, reporting draft, cause component and score); the shared `DeathSkin` only draws and routes input: blurred
  world with a grey wash and veil, tracked Grenze title, a thread drawing across with a hollow knot, the cause (links
  and hovers kept), the score, Respawn (primary, lit) and Title Screen as glass actions with the backlight and the one
  focus ring; arrows / Tab / Enter / Space and the mouse; entrance choreography, none with Reduced motion; five themes,
  Paper's pale sheet, High contrast, hardcore in the danger tone. The quit question keeps vanilla's buttons over the
  Nocten veil. Swapped only when the duck mixin applied (`DeathScreenMixin`), via `GuiDeathMixin` (both ways a death
  screen is made), every hook optional: a dropped mixin leaves the vanilla screen.
- **Chat**: three wrap-the-fill hooks (`ChatStripMixin`, `ChatInputMixin`, `ChatSuggestionsMixin`, all
  `require = 0, expect = 0`): message strips as the theme's dark glass at vanilla's opacity with a soft right end and a
  hairline thread, the input as a glass field with the focus ring, suggestion and usage rows in the same glass. Text,
  events, scrolling, trust markers, the EditBox and suggestions stay vanilla; `ChatLiftMixin` unchanged.
- **Verified**: `:core:test`, both Fabric builds and game-test source sets, `cd labymod && ./gradlew build`. Game test
  `screens` (marker `nocten-screens-only`) passed on 26.4.1 and 26.3, with respawn by mouse and keyboard and chat
  sending checked (see docs/screenshots.md); captures looked at. **LabyMod 26.3 dev client**: `/kill` opened the Nocten
  death screen, Respawn by a click and by Right, Left, Enter worked, the chat field took typing and sent ("Typed in the
  Nocten field" reached the server), `/t` showed the restyled suggestions; the log has no "Mixin apply for mod nocten
  failed", no InvalidInjection and no Nocten exception (`ChatStripMixin` is never applied there: LabyMod draws its own
  chat messages, so its message strips stay LabyMod's).
- **Limits**: desaturation is approximated (no colour shader); the quit question's buttons and font are vanilla's;
  26.4's draft-report tooltip is not shown (its icon is); in LabyMod the message strips are LabyMod's own. The full
  game-test suite was not run in this pass (only the `screens` scenario, which the full suite now also runs at its end).

### Final state after the missing-features pass (2026-12-31)
- Added: held-item durability tag, effect timers in one stack, optional clock, skins for anvil, enchanting, smithing, villager/wandering trader, stonecutter, loom, cartography, beacon and crafter, a Nocten death screen and a chat style (Settings > HUD toggles).
- Verified on the final commit: core tests, both Fabric builds, LabyMod build, full game tests on 26.4.1 and 26.3. In the LabyMod 26.3 dev client: crafting table, chest, furnace, anvil, enchanting table, villager trades, death screen and chat were opened with no Nocten mixin errors in the log.
- Known limits: in LabyMod the chat message strips stay LabyMod's own and the trade buttons keep LabyMod's theme; mount inventories, lectern, books and signs are still vanilla; frame rate, animations and sounds were never judged live.

## Robustness pass (2027-01-01)

From the functional QA audit (36 findings). Verified in game on 26.4.1 and 26.3 with `NoctenClientGameTest.robustness`
(marker `nocten-robust-only`, also part of the full run); everything else is compile-checked and unit-tested.

- **Hidden tooltips** (`tooltip_display={hide_tooltip:true}`, used by server menus): vanilla returns no tooltip lines,
  and `NoctenHud.model` called `get(0)` on them, so such an item anywhere in the hotbar ended the game. The model is now
  null (no pennant, as vanilla shows no name), and a modded item whose tooltip code throws gets no pennant. The skinned
  containers and the inventory draw no tooltip card for such a stack (vanilla draws none), and a hidden stack never
  counts against the tooltip fallback. In game: the compass and a filler pane in the hotbar, Theme's preview, a chest.
- **Crash guard** (`Guard`): the HUD, each HUD widget (equipment, status rows, effects, minimap, compass, clock, world
  entry title, performance, waypoint markers, screen edges), Nexus, item lore, the backdrop, the client tick steps
  (keys, signals, Nexus, Shift; Fabric and LabyMod share `ClientLoop`), the join/leave hooks and the screen skins called
  from mixins (containers and work stations, inventory, chat, death screen) catch their exceptions. The first failure is
  logged with its stack trace, later ones at most every 10 s as one line; 3 failures within 10 s turn that part off for
  the session and the game's own drawing returns (`VanillaHud`: hotbar, XP bar, hearts, effect icons, held item name;
  the vanilla container, chat bars; a skinned inventory or death screen gives way to the game's own screen). The pose
  stack is put back to its depth. In game: failures injected into a container, the minimap, the hotbar, the tick and
  the chat each turned only that part off; the game went on.
- **Nexus > Shift** now runs Shift's own cycle (Automatic, Exploration kept, Combat kept); it used to pick a profile
  that the next tick switched back. In game: still on Combat 1.5 s later.
- **Vanilla bars**: while the player rides something that jumps, or the locator bar has waypoints, the game's contextual
  bar (background and foreground) stays, lifted over the status rows (over the mount's health rows when riding). In game:
  a saddled horse.
- **Spectator**: no thread, items, node or pennant under the game's spectator menu; Nexus does not open.
- **Player-wide preferences** (core `Settings.GLOBAL`): Reduced motion, Red edges at low health, Death screen and Chat
  style change in every profile whatever "Applies to" says, so Shift never brings an old value back; a file whose
  profiles disagree keeps the value the player changed from its default. Nexus's Item lore command changes every
  profile. Unit tests in `SettingsTest`; in game: Reduced motion set in Combat holds in Exploration.
- **Combat and navigation**: the compass, minimap and clock hide only during an actual fight, not because Combat is kept
  by hand or by a server. Precedence: a profile kept by hand, until changed back; a server's fixed profile applies on
  joining that server and clears a profile kept by hand; otherwise Automatic. The Server page says it.
- **Server intent**: the compass hides the coordinates under the `reducedDebugInfo` game rule (in game). New Settings >
  Map > **Cave view** (on by default) switches the automatic cave map off.
- **LabyMod Enabled off** also turns off the inventory, container, chat and death-screen skins and ends the Echo
  session (compile-checked). The LabyMod tick now also closes Nexus on join and releases the map on leave.
- **Damaged files**: the client preferences, HUD Studio layout, Prism presets, Echo history and seen items now get the
  same treatment as the settings: a timestamped copy (`<file>.bak-<time>`) before anything is saved over it (the file
  stays untouched when no copy could be made), and a one-time toast names the copy. Client preferences are saved again
  after a successful copy (they used to stop saving for good) and their error shows in Settings.
- **Default keys**: Simple Voice Chat uses V and N, Xaero's Minimap and JourneyMap use B. Once per start, a Nocten key
  still on its default that shares it with another action moves to the first free key (G, H, Y, U, I, J, K, O, Z) or
  is left unbound, once ever per action, with a toast (`KeyDefaults`). Saved to `options.txt` like any key change.
- **Lore time**: the slider's double click resets each profile to its own default (Combat's short one included).
- **Texts**: README (what Nocten writes, telemetry, shortcuts, combat), Status effects (Off brings the game's icons
  back), Hotbar curve (up to 160%), Nocten inventory (every skinned screen, which stay vanilla), Interface sounds, Hide
  HUD (what stays), the Server rows (precedence), the editing contract in SettingsScreen's javadoc, compatibility.md.
- Not changed: the backup name stays `.bak-<time>` (unit-tested, documented), the recording mode still leaves the game's
  overlays (now said in the help), the Studio's H on Clock still brings back Game time, the Keys page still binds
  keyboard keys only, `SettingsScreen.target` stays static.

## Menu redesign, phase B (2027-01-01)

Settings, the pause rail and the hub rebuilt on the phase A kit (docs/design/menus.md, "Phase B"). In game on Fabric
26.4 with `nocten-settings-only` (Settings and rail scenarios) and `nocten-menukit-only`, `nocten-spacing-only`,
`nocten-hudfeatures-only`, `nocten-robust-only` (the scenarios whose code changed); captures `b-settings-*`, `b-rail*`,
`b-hub`. Fixed on the way: **KeyDefaults moved Nocten's N, V and B** on 26.4 because the game's F3 debug combos are now
key mappings (Cycle Spectator on N, Dump Version Info on V, Show Hitboxes on B); debug keys no longer count as
conflicts, the check waits for the first resource load (its toast named `key.nocten.settings`), and Settings > Keys no
longer reports them as conflicts. Core: `CombatWindow.hold` (Return delay), unit-tested.

### Menu redesign and release-candidate state (2027-01-01)
- **Menus** rebuilt in three phases (notes and deviations in `docs/design/menus.md`): menu size follows GUI scale with a Menu size setting (Small/Medium/Large); one selection language (thread bar for selected, faint fill on hover, ring for keyboard focus; no glow); motion tokens (entrances settle within 260 ms, 120 ms fade with Reduced motion); scroll areas with wheel support everywhere; opaque popovers and modals; Settings as a registry with eight categories, search, per-row reset and Undo; pause rail and hub list the same modules; Theme, Prism, HUD Studio, Nexus, Pulse, Echo, Waypoints and onboarding share one sheet.
- **Robustness**: crash guard around every drawing entry point, hidden-tooltip crash fixed, account-wide accessibility preferences, data-safety backups, key-clash handling.
- **Verified on the final commit**: core tests, both Fabric builds, LabyMod build, full game tests on 26.4.1 and 26.3 (710 captures on 26.4.1).
- **Not verified**: frame rate in a real game, live animation feel, sounds by ear, the redesigned menus inside LabyMod, other mods installed together. The Phase C scenario `nocten-phasec-only` is now also the last scenario of the full run (about 100 s more).
- **LabyMod: menus sit over LabyMod's widgets.** The veil of the pause rail and other menus is drawn at the end of the HUD pass (`MixinHudLate`, `Backdrop.late`), after LabyMod's own widgets (twice, so a widget does not run through the text), so Keystrokes, FPS and the like go dimmed under the menu. Seen in the LabyMod 26.3 dev client with the FPS widget; Keystrokes itself was not run.
- **Menu text is rasterised per menu density** (`font/*_m<code>.json`, `tools/gen_menu_fonts.py`, `Ui.menuDensityFor`): Minecraft samples glyph sheets with NEAREST filtering, so the old 2/3/4 oversample sheets drew body text at a fractional ratio and dropped texels. Each GUI scale x Menu size now has a sheet at exactly one texel per screen pixel for body text; captions, headings and display sizes stay slightly off 1:1. The HUD still uses the old levels. **Menu size has a fourth step, Extra large (1.5).**
- **Menu size default is Large** (changed after a first look in a real LabyMod client, where Medium read too small: 1.5 px per unit at GUI scale 2, smaller than vanilla text). Small and Medium stay in Settings > Accessibility > Menu size.

### Menu polish pass (2027-01-01, later)
Known defects closed and an anti-slop review of every menu (details in docs/design/menus.md, "Polish pass").
- **HUD Studio**: at 854x480 with Large menus the inspector covered the Equipment box; it now tries every spot at full
  size, then at 90% and 80% (never below 1.5 physical pixels per menu unit), before it accepts covering a widget. Name
  tabs are at the menus' caption size (they were a third larger at 1080p). Reset (button or R) shows "Compass back in its
  place" with a 6-s Undo; Ctrl+Z runs the toast's Undo while it is up.
- **Nexus**: names in two staggered lines when one row does not fit (see the Nexus row); panel text on the type tokens
  (heading, body, caption) instead of the old 1.1 / 0.92 / 0.86 / 0.62 sizes.
- **Prism**: the hold key can no longer sit on the toolbar when the toolbar joins the title row (short windows): it
  shortens to `World`, or steps aside. Columns scrolled out of the matrix no longer take hover, tooltips or clicks. The
  LabyMod report ("chip on its focus diamond") was made against the pre-phase-C Prism and was not reproduced in
  `c-prism-narrow-short` (720x405); the guard covers the one layout where the two could meet.
- **Type**: `Ui.legible` now treats the menus' body size (8 u) as body text (8 px floor); before, only 0.92 and up did, so
  menu body text could fall to the 7-px caption floor at Small. Onboarding uses the tokens (caption, body, title) and no
  longer shrinks the layout help below the caption size.
- **Removed**: the emblem in the onboarding card's corner, the icons of the pause rail's game links (Options,
  Statistics...), Echo's Server / Singleplayer column and the repeats in its unfolded line, Waypoints' dimension on rows
  in the dimension you are in, Pulse's "Included with Nocten", the third mention of the Nexus key in Try it.
- Evidence: `nocten-phasec-only` (with new Studio Reset/Undo assertions and a `c-prism-narrow-short` capture),
  `nocten-settings-only`, `nocten-onboarding-only`, `nocten-menukit-only` on 26.4.1; see the verification line of the
  final report for 26.3.


## Logo refinement and crisp brand art (2027-01-02)

| Area | Change | Evidence |
|---|---|---|
| Mark | Owner: "too abstract and pixelated". The frame is redrawn as two open brackets (radii 38 / 27 around (50, 52), 14-unit crown opening, horizontal feet); the Axis (diamond, Subtle Arc: depth 2.8, weight 4.5, centre 45, radius 12.5) is unchanged: its path strings are identical in all 73 old and new SVGs. 16/24/32 px keep their pixel-grid diamond and base with new brackets; an optical 100-grid frame serves in-game draws of 32 px or less. Paper is now a light colourway (#6B5E46 / #25211B on #F8F7F5); `tokens.json` and the guidelines' colour table follow. "by Caspel" is now IBM Plex Sans Condensed in every signed mark (it was Space Grotesk in `brand/marks/*/signed`). | `tools/gen_brand_marks.py` writes every export (marks in 8 colourways x 8 sizes, proofs, README lockups, in-game masks), rewrites the mark in `Identity` and `applications/*` in place and re-embeds the guidelines' images; a second run changes no SVG. Exports looked at. |
| In game | `BrandArt`: the mark (frame in structure, Axis in selection) and the opening's name are drawn from their own textures (`textures/gui/brand`, white alpha, 1024 px; wordmark 1024 x 256) with a full mip chain and a linear mipmapped sampler, through the texture-view blit the minimap already uses. GUI atlas sprites and glyph sheets are nearest without mipmaps, which is what stepped. Fallback: 256-px atlas sprites `mark_frame` / `mark_axis`, the title face for the name. Used by the opening, "You're set", the title-screen entry (mark and name) and the Hub lockup. `HudBridge.uploadMip` per version (26.4 NativeImage, 26.3 CommandEncoder). The engine halves each mip side without clamping at 1, so the chain stops at the shorter side. Old `mark*.png` sprites removed. | 26.4 motion captures at 1280x720 s1/s2, 1920x1080 s3, 3440x1440, 3840x2160 s6. The Hub lockup was not captured after the change. |
| Opening | 900 ms: the symbol fades in over 340 ms with a 4-unit lift, the name from 160 ms, the slogan from 240 ms, out from 700 ms; no thread, glow or diamond bounce (there was no completion ring in code). Reduced motion shows the finished composition at once and fades it out in 300 ms. | `motion/intro*.jpg` |
| README | `hero.jpg` (lockup over `motion-lines-0700`, a night scrim behind the lockup) and `reel.apng` / `reel.jpg` rebuilt by `tools/readme_reel.sh` from current runs. The motion and onboarding scenarios now wear a full vanilla diamond set in good condition for these captures (calm Ward emblem, no card) and restore the test world's equipment afterwards. `hero-intro.png` was unused and is deleted. `spacing/ward-detail-1920x1080.jpg` stores the Ward detail state. | hero and both reel files looked at: no "11%" boots text. `readme/blocks.jpg` still shows the old boots text (not regenerated here). |

Verification: `./gradlew :core:test :fabric-26.4:build :fabric-26.3:build` passed; `nocten-motion-only` and
`nocten-onboarding-only` passed on 26.4.1 and 26.3, `nocten-spacing-only` passed on 26.4.1; `labymod ./gradlew build`
passed. No brand-art fallback was logged in any run. The full game test was not run. Not looked at: the Hub lockup, and
the brand art inside a running LabyMod client (it builds; it was not launched).


## Selector fit and the Ward card beside the emblem (2027-01-02)

| Area | Change | Evidence |
|---|---|---|
| Held item in the selector | The item under the node was drawn at up to about 0.98 (rest 0.955 with the lift accent), so a sword's hilt crossed the knot's stroke and its tip touched it. The scale now comes from the geometry (`NoctenHud.heldFit`): the stroke (1.8 gu, 2.3 with Strong selection, times the thread weight) is centred on the diamond of half-diagonal 15, so its inner edge lies at \|x\| + \|y\| = 15 - th / 2 * sqrt 2; an icon's corners reach 16 (measured on the vanilla textures: swords and the trident 16, crossbow 15, bow 14, pickaxe 13, shovel 12). Rest keeps 0.45 gu clear (0.830 with the default stroke), the arrival accent peaks 0.1 gu clear (0.852) and dips 3% while the knot sets off; a slot's breathing is capped at the peak under the node. The item rises with the node (1.35 gu lift, the extra 0.45 gu arrival rise is gone), so it stays centred. Neighbour push, count (scaled with the item) and the durability ring (on the stroke) unchanged; the square node keeps 90%. | Captures `held-fit-{sword,bow,pickaxe,shovel}` and `motion-held-*` at 90 / 115 / 140 ms, cropped and enlarged on 26.4.1 and 26.3: every item inside the white stroke at rest and at the peak; the sword's hilt comes closest at the peak and stays off the stroke. `readme/hero.jpg` rebuilt (the old one showed the hilt on the frame). |
| Ward detail card | Same opening rules and bars. It no longer floats above the Ward with a link: it opens beside it on its outer side, flush against its outer vertex (gap `HotbarLayout.detailGap()`: 4 / 4.7 / 5 gu for Compact / Comfortable / Airy), its bottom on the Ward's bottom (the thread), with a clasp on its inner edge level with the Ward's side vertex. Too narrow for the full card: the bars shorten to 12 gu first (`Ward.fit`); if even that does not fit, the narrow-edge fallback opens it on the Ward's inner side and a Ward on the thread keeps it above itself (`HotbarLayout.DetailPlace`). The Studio Equipment box includes the card, so it moves and clamps with it. | `HotbarLayoutTest.wardDetailOpensBesideTheWardOnTheHotbarRowAndStaysOnScreen`: on screen, never over the Ward, medallion, slots, hearts (with absorption) or food, at every spacing, curvature and flank, from 854x480 (s2, s3) and 800x600 to 21:9 and portrait; every 16:9 or wider window gets the beside placement. Captures `equipment-layout-ward-detail-*` (1080p, 854x480 s2 and s3, Compact, Airy, Paper, High contrast, Main Hand = Left, Studio) looked at on 26.4.1 and 26.3. |
| README | `readme/blocks.jpg` rebuilt from `prism-world-default-blocks` beside `prism-world-meadow` (Softline items, same crop) with the readme armour: calm Ward emblem, no "11%". New marker `nocten-blocks-only`; the full run wears the readme armour around `prism` too. `spacing/ward-detail-1920x1080.jpg` replaced. | Looked at full size and enlarged. |
