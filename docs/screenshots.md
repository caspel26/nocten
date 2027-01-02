# In-game screenshots

Only real captures from a running Minecraft client are used as evidence. `ui/*.png` are design mockups.

```sh
export JAVA_HOME=$(ls -d ~/.local/jdk/jdk-25*)
export PATH=$JAVA_HOME/bin:$PATH
./gradlew :fabric-26.4:runClientGameTest   # and :fabric-26.3:runClientGameTest
```
Launching the game needs the Minecraft EULA accepted (https://www.minecraft.net/eula). The test creates a throwaway
singleplayer world under `fabric/v26_x/build/run/` and saves PNGs from the client framebuffer.
Both 26.4.1 and 26.3 were run for this set; the files below are the 26.4.1 captures (26.3 looks the same).

## `docs/assets/ingame/` (1920x1080, GUI scale 3)

| File | What it shows | Reference |
|---|---|---|
| `day-slot5-lore.jpg`, `day-slot9.jpg`, `day-slot1-switching.jpg` | HUD with Nocten hearts and food, pennant | ui/01 |
| `night-slot5-lore.jpg` | HUD at night | ui/01 |
| `combat-shift.jpg` | After a hit: Shift switched to Combat, compass hidden, pennant name only | ui/04 |
| `critical-health.jpg` | 5 HP: large number, red left thread, red edges, shaking hearts | DESIGN_SPEC |
| `absorption-poison.jpg` | Absorption row above, poison hearts, short effects beside the food | DESIGN_SPEC |
| `more-than-20hp.jpg` | 40 max health compacted to ten hearts with `31 / 40`, damage flash | DESIGN_SPEC |
| `pause-menu.jpg` | Pause rail (compact: 0.82 labels, values dim at the band's end), partial blur, Theme focused | ui/02 |
| `hub-compact-854x480.jpg`, `hub-compact-2560x1440.jpg` | The compact rail at the smallest window and at 1440p GUI scale 4, Settings focused with its description | owner feedback |
| `pause-social.jpg`, `pause-other-mods.jpg` | The two groups holding the other vanilla buttons | ui/02 |
| `pulse.jpg` | Pulse, what's new from the bundled changelog | ui/06 layout |
| `settings.jpg` | Settings, HUD, Hotbar curve focused | ui/08 |
| `settings-lore.jpg`, `settings-keys.jpg`, `settings-keys-listening.jpg`, `settings-accessibility.jpg`, `settings-server.jpg`, `settings-search.jpg` | Other categories, rebinding, search | ui/08 |
| `hub.jpg`, `hub-title.jpg`, `title.jpg` | Hub (N) and the title screen entry | ui/02 |
| `onboarding.jpg`, `onboarding-step2.jpg`, `onboarding-theme.jpg` | First-run introduction (three steps: theme cards, layout and spacing, try it) | none |
| `studio.jpg`, `echo.jpg`, `nexus.jpg` | Other screens | none, ui/03 |
| `theme.jpg`, `theme-shape.jpg`, `theme-type.jpg`, `theme-motion.jpg` | Theme editor, each tab (Material / Shape / Type / Motion), enchanted diamond sword preview, live contrast on the four scenes | ui/09 |
| `theme-custom.jpg` | Thread hue set to 300° by a real mouse click on the Hue track: the theme becomes Custom, HUD and thumbnails follow live | ui/09 |
| `theme-match.jpg` | "Match others to this hue" clicked: Selection, Glass and Shade take hue 300°, Danger keeps its own | ui/09 |
| `theme-custom-shape.jpg` | Shape tab: square slot and sharp corners (keyboard), drawn by the real HUD and pennant | ui/09 |
| `theme-custom-hud.jpg` | After Enter: the saved custom theme on the plain HUD (afterwards the test resets it with Reset theme) | ui/09 |
| `prism-world-meadow.jpg` | Test packs selected (Ember, Meadow, Quiet Rain, Softline): Meadow's checker grass, Softline's sword and potion | ui/07 |
| `prism.jpg` | Prism with those packs: columns, compatibility ("For 26.3"), resolution (16×, 32×), Sounds, Server pack Locked, previews from the real textures, Not in use with "needs newer than 26.4" | ui/07 |
| `prism-try.jpg`, `prism-kept.jpg` | Mouse pointing at the game's Blocks diamond (tried), then pressed (kept): "Reload to apply" | ui/07 |
| `prism-reloaded.jpg`, `prism-world-default-blocks.jpg` | After R (the client's real resource reload): Blocks come from the game again, the world grass is vanilla, items stay Softline | ui/07 |

### Design audit wave 1 (menus), new captures (JPEG, quality 92)

All taken by the client game test with real input (key presses, typed characters, clicks, double clicks and drags at
window coordinates); every state below is also asserted by the test.

| File | What it shows | Audit |
|---|---|---|
| `settings.jpg`, `settings-*.png` (updated PNGs) | Compact 640-gu Settings: switches, label beside control, active-row band, search field, help with `Now:`; the HUD stays crisp under the veil | #21, #22 |
| `settings-search-focused.jpg`, `settings-search-alias.jpg`, `settings-search-empty.jpg` | Ctrl+F focuses the field (caret, clear button); `hp` finds "Red edges at low health" with an `Accessibility ›` breadcrumb and hit counts per category; the zero-result help | #23 |
| `settings-scope-menu.jpg` | "Change for" opened and moved by keyboard (Tab, Enter, Down) | #11 |
| `settings-keyboard-focus.jpg` | The 1-gu focus outline on a row after Tab | #11 |
| `settings-undo-toast.jpg` | A switch clicked: applied at once, `Compass: Off  Undo  Ctrl+Z` | #09 |
| `settings-high-contrast.jpg`, `pause-high-contrast.jpg`, `theme-high-contrast.jpg` | High contrast on: 90% veil, near-white secondary text, opaque panels | #03 |
| `pause-menu.jpg`, `pause-description.jpg` | Pause rail hierarchy (85% inactive, focused indented), separator before Save and quit, the focused module explained after 350 ms | #36 |
| `theme.jpg`, `theme-*.png` (updated) | Panels with depth, upper shade, swatch shadows, thumbnails drawn by the real HUD with sampled contrast (`≈6.9:1`) | #25, #28 |
| `theme-leave-modal.jpg` | Esc with changes: Save / Discard / Continue editing | #09 |
| `theme-hex-edit.jpg`, `theme-picker.jpg` | Typing a hex; the saturation / light square, hue strip, Before / Now, recent colours, Reset Thread | #27 |
| `theme-keyboard-focus.jpg` | Focus on the inspector after Tab | #11 |
| `theme-preview-combat.jpg` | Scope Combat: the HUD previews Combat ("Previewing Combat") | #26 |
| `theme-scene-expanded.jpg` | A scene enlarged with the production HUD in it | #28 |
| `prism.jpg`, `prism-kept.jpg`, `prism-reloaded.jpg` (updated) | Darker veil under a crisp HUD, four-state markers, legend, "1 change pending", Apply & reload | #02, #29, #31 |
| `prism-tooltip.jpg` | Pointing at a cell: Preview tag and a tooltip naming the supplier | #29, #31 |
| `prism-pending.jpg` | Draft with Undo / Discard / Apply & reload and the before / after line | #31 |
| `prism-drawer.jpg`, `prism-drawer-search.jpg` | The Not in use drawer: icons, resolution, compatibility, source, search, Open resource packs folder | #30 |
| `prism-reload-failed.jpg` | A forced reload failure: previous mix kept, Retry / Restore previous / Details | #05 |
| `prism-leave-modal.jpg` | Esc with pending changes: Apply & reload / Discard / Continue editing | #31 |
| `prism-many-packs.jpg`, `prism-many-scrolled.jpg`, `prism-many-drawer.jpg` | 20 more packs with long names: 62-gu columns scrolling sideways, pinned names and results, the drawer with 17 packs | #30 |
| `onboarding.jpg`, `onboarding-theme.jpg`, `onboarding-theme-ember.jpg`, `onboarding-layout.jpg`, `onboarding-layout-detailed.jpg`, `onboarding-step2.jpg`, `onboarding-nexus.jpg` | The introduction in three steps: five theme cards, each a miniature HUD, the HUD behind follows the pick (Lilac Nights, Ember, a click on Tide); layout cards, Spacing, HUD size and Motion; slots, full lore and the Nexus preview tried with the real keys | #33 |
| `docs/assets/readme/reel.apng` (and `reel.jpg`, the still for reduced motion) | README reel: the opening frames, then a lap round the theme cards. Built by `tools/readme_reel.sh` from `motion-intro-*` and `reel-theme-*` captures (the animation clock is frozen and stepped, so each frame is a real framebuffer capture at an exact time) | none |
| `nexus.jpg` | Slot numbers under the icons and every command name over its slot (first uses) | #32 |
| `font-before-1080p.png`, `font-after-1080p.png` | Settings labels at 1080p, 2x nearest crop: oversample 6 (minified with nearest sampling) and the density-matched oversample 3 | #01 |

Test packs are written by `fabric/common/gametest/.../TestPacks.java` into the run's `resourcepacks/` folder and are
selected only inside the test; at the end the test puts the original selection back and empties the Prism mix.
The test also asserts real left clicks (`InputConstants.MOUSE_BUTTON_LEFT`, SDL numbering on 26.x) on a pause-rail entry,
a Settings toggle and the Theme Tint slider, and that Esc reverts the Theme draft (`mouse-settings-toggle.png`,
`mouse-theme-slider.png` in the run folder).

## Refreshed in the hotbar spacing and design review (2026-12-28)

Every root capture that the test still takes was re-captured on 26.4.1 and stored as JPEG (quality 90); the files that
were PNG before are now `.jpg` with the same name (references below updated). Everything now shows the default
Comfortable spacing. `settings-map.jpg` is new (Settings > Map). Kept as they were: `font-before-1080p.png`,
`font-after-1080p.png` (historical crops). The old `hero-*.png` README candidates were removed: they predated the
switch to vanilla sample items and showed a custom-named item.

## `docs/assets/ingame/spacing/` (hotbar spacing, JPEG)

Real captures from `NoctenClientGameTest.spacing` (26.4.1; 26.3 runs the same scenario and passes):
`<compact|comfortable|airy>-<width>x<height>-s<gui scale>.jpg` at 1280x720 s2, 1920x1080 s3, 2560x1440 s4,
3440x1440 s3, 854x480 s2 and 1024x768 s2 (4:3: Airy narrows to about 25.5 gu so the equipment keeps its margin), each
with lore, absorption, a short effect pill beside the food row, the offhand and the boots at 11%; `airy-nexus.jpg`
(Nexus labels and stem on the wider pitch) and `airy-studio.jpg` (Studio boxes for offhand and equipment follow it);
`compare-1920x1080.jpg` stacks the bottom of Compact, Comfortable and Airy at 1080p.

The Ward states (`NoctenClientGameTest.wardStates`, 1920x1080, 854x480 s2 and 854x480 s3 as `-854x480-s3`): `equipment-layout-ward-full-set-*` (the
resting emblem alone), `-one-weak-*` (chestplate at 40%: the detail card is open), `-detail-*` (chestplate at 12%:
amber bar, outline diamond, highlighted row), `-critical-*` (boots at 2%: red, solid diamond) and `-nothing-worn-*`.
The detail card opens beside the Ward on the hotbar's row; `equipment-layout-ward-detail-{compact,airy,paper,hc,left,studio}`
show it at 1080p with the other spacings, Paper, High contrast, Main Hand = Left and HUD Studio open.
`ward-detail-1920x1080.jpg` is the stored copy of the detail state (vanilla diamond set, chestplate at 12%).

The same marker (`nocten-spacing-only`) first captures the held item in the selector diamond
(`NoctenClientGameTest.heldFit`, vanilla diamond sword, bow, diamond pickaxe and diamond shovel in slot 5):
`held-fit-<item>` settled and `motion-held-<item>-<ms>` through the arrival (the accent peaks near 115 ms).

## `docs/assets/ingame/resolutions/`

`<width>x<height>-s<gui scale>-{hud,pause,settings,hub}.jpg` (JPEG, quality 90, to keep the repository small) for
1280x720 s2, 1920x1080 s3 and s2, 2560x1440 s4 and s3, 3440x1440 s3 and 854x480 s2. The Settings composition stays
640 gu wide and is centred on 3440x1440.

## `docs/assets/ingame/motion/` (impact pass: motion contact sheets)

Real framebuffer captures from `NoctenClientGameTest.motion` (26.4.1, 1920x1080, GUI scale 3 unless named): the test
freezes Nocten's animation clock (`Fx.freeze`), triggers the event, then steps the clock by the milliseconds in each
tile's label and saves one frame per step. `uv run tools/contact_sheet.py fabric/v26_4/build/run/clientGameTest/screenshots docs/assets/ingame/motion`
crops and tiles them.

| Sheet | What to look for |
|---|---|
| `slot.jpg` | Slot 1 → 5: the knot glides without overshoot, comet light on the thread behind it, the pulse ring, the pennant unfurling from the centre, the first line widening the bar |
| `lines.jpg`, `retract.jpg` | Lines settled; the pennant retracting (rise and reveal reversed) |
| `rail-in.jpg`, `rail-move.jpg`, `rail-out.jpg` | Pause rail: blur and veil ramp, the rail drawing down, entries 22 ms apart, selector and band gliding, the exit on the HUD layer |
| `settings-in.jpg`, `toggle.jpg`, `toggle-back.jpg` | Settings choreography; a switch snapping with its small overshoot |
| `theme-base.jpg`, `theme.jpg`, `theme-back.jpg` | Lilac Nights → Ember crossfade on rail and HUD together (250 ms) |
| `levelup.jpg`, `pickup.jpg`, `heartbeat.jpg`, `heal.jpg`, `settle.jpg` | Level-up sweep, slot breathing, low-health glow, healed hearts popping |
| `intro.jpg`, `intro-out.jpg`, `intro-1280x720.jpg`, `intro-3440x1440.jpg` | The introduction's opening (900 ms): the symbol fades in with a 4-unit lift, then the name (a mipmapped wordmark texture) and the slogan, then the card; the settled opening at two other window sizes |
| `slot-1280x720.jpg`, `slot-3440x1440.jpg`, `rail-in-1280x720.jpg`, `rail-in-3440x1440.jpg` | Key frames at other window sizes: nothing clips mid-animation |

The README hero and reel are rebuilt from a current run with `tools/readme_reel.sh` (motion and onboarding runs): the hero is the README lockup over the bottom of `motion-lines-0700` (the vanilla diamond sword, a full vanilla diamond armour set in good condition, so the Ward shows its calm emblem). Both scenarios put that armour on for their captures and put the test world's own equipment back afterwards.

## `docs/assets/ingame/signals/` (quality-of-life signals, JPEG)

Real captures from `NoctenClientGameTest.signals` (26.4.1, 1920x1080, GUI scale 3 unless named; 26.3 was run with the
same scenario and passes). It runs at the end of the full test; `touch fabric/v26_4/build/nocten-signals-only` runs it
alone. Sequences use the frozen animation clock (tile labels are milliseconds after the event) and are tiled by
`uv run tools/contact_sheet.py`.

| File | What to look for |
|---|---|
| `world-accent.jpg` | Follow the world: the same HUD at noon (no tint), dawn and dusk (warmer), midnight (cooler) next to midnight with the switch off, rain and thunder (greyer, slower shimmer), the Nether roof and the End. Deliberately subtle: at most 12% blend, contrast kept. The test logs the tint (`FFA45C@0.120` at dawn, `6F9DFF@0.102` at midnight, `9BA1AB@0.096 shimmer 0.60` in thunder) and asserts it is off with the switch off and with High contrast |
| `durability-60.jpg`, `durability-low.jpg`, `durability-critical.jpg`, `durability-critical-reduced.jpg` | The knot's upper edges as a gauge: 60% left (lilac inlay centred on the top vertex), 12% (amber, soft breath), 4% (danger colour, faster pulse), the same steady with Reduced motion. Boots at 11% on the left use the same thresholds (amber percentage) |
| `rare.jpg` | Selecting the enchanted diamond sword (it is enchanted): light sweeping through the diamond (80 to 160 ms), then one sheen across the pennant's first line (200 to 360 ms) |
| `hit.jpg` | 6 damage: hearts solid white until 140 ms, then a translucent ghost draining until about 520 ms; the 200-ms shiver is 1.2 gu and barely visible in stills |
| `vignette.jpg`, `vignette-reduced.jpg`, `vignette-contrast.jpg` | Low health: the soft vignette breathing (strongest in the corners), static with Reduced motion, crisp borders with High contrast |
| `direction-left.jpg`, `direction-right.jpg`, `direction-behind.jpg`, `direction-reduced.jpg` | `/damage ... at` a point to the east (left), west (right) and behind while facing south: the arc on that edge (behind: above the hotbar), fading in 250 ms; Reduced motion: a brief tint on that side |
| `pills.jpg`, `pills-contrast.jpg`, `pills-studio-offset.jpg`, `pills-1280x720.jpg` | Effect pills (old JPEGs: short pills beside the food row; since 2026-12-31 every pill stays in the named top-right stack, see `hud-features/`). The scenario now gives the effects visible: given hidden they have no HUD icon, so recent full runs captured no pills here |
| `record-out.jpg`, `record-in.jpg` | Recording mode: the whole Nocten HUD fading out over 200 ms with the first-use toast (crosshair and hand stay), and back |
| `death-ahead.jpg`, `death-side.jpg`, `death-near.jpg`, `death-1280x720.jpg` | Death marker after a respawn 13 blocks away: on the compass (ticks make room) with the distance, the floating diamond over the spot, clamped to the left edge when looking away, faded at 4 blocks, and at 1280x720 |

## `docs/assets/ingame/hud-features/` (tester review, 2026-12-31, JPEG; marker `nocten-hudfeatures-only`, also in the full run)

Captured on 26.4.1 and 26.3 (they look the same; these are the 26.4.1 files), 1920x1080 s3 and 854x480 s2.

| File | What it shows |
|---|---|
| `held-durability-40-picked-*`, `held-durability-40-*` | Diamond pickaxe at 40%: just picked, the tag (diamond, gauge, `40%`) under the pennant; settled, the tag gone and the knot's edges dark except the lit 40% round the top vertex |
| `held-durability-8-*`, `held-durability-8-picked-*` | 8%: amber tag with outlined diamond stays; picked again, the pennant sits on it |
| `held-durability-8-off`, `-40-whenlow`, `-4-whenlow` | Off: no tag or gauge; When low: nothing at 40%, red tag with solid diamond at 4% |
| `held-durability-8-contrast`, `-8-paper`, `-8-reduced` | High contrast, Paper, Reduced motion |
| `effects-timers-*` | Six effects: Slowness II 0:08 (harmful, running out, alarm colour) on top, Strength II, Weakness (harmful badge), Speed 10:00, Night Vision `2h 01m`, Haste III `∞` last |
| `effects-timers-overflow-*`, `-contrast`, `-paper` | Nine effects: five rows and `+4 more`; the minimap moves under the stack; High contrast; Paper |
| `clock-game-*`, `clock-game-night-*`, `clock-game-12h-*`, `clock-real-*` | 07:00 Day 1 (solid diamond), 20:30 (hollow), `8:30 PM`, real time with the clock icon |
| `clock-studio` | HUD Studio with the Clock box beside (not inside) the Compass box |

## `docs/assets/ingame/minimap/` (minimap and waypoints, JPEG)

Real captures from `NoctenClientGameTest.minimap` (26.4.1, 1920x1080, GUI scale 3 unless named; 26.3 runs the same
scenario and passes). The superflat world is covered first by a small landscape built with `/fill` and `/setblock`: a
grass plateau, a cliff 12 blocks high to the north, a round hill, a lake whose bed slopes from 1 to 7 blocks deep with a
sand shore, a sand patch, a dirt path, a lava pool and oak trees. Waypoints are made with the real keys (B, typing, Tab,
Enter, Esc); the list is opened from the Hub with a real click. `touch fabric/v26_4/build/nocten-map-only` runs this part
alone. `uv run tools/contact_sheet.py fabric/v26_4/build/run/clientGameTest/screenshots docs/assets/ingame/minimap` tiles
the turning and zoom sequences.

| File | What to look for |
|---|---|
| `default.jpg`, `turned-west.jpg` | The disc in the top right: the lake (darker toward its middle), the shore, the hill in relief, trees darker than the grass, the path, the lava pool, the cliff's edge; north as a diamond on the ring with an N; facing south, then west (the map turns with you) |
| `zoom-4x.jpg`, `zoom-1x.jpg` | The zoom key (bound to Z for the test): 4× with the `4×` pill under the map, then 1× (136 blocks across; the plateau's edge shows) |
| `north-up.jpg`, `square-north-up.jpg`, `square.jpg` | Keep north up (the arrow turns instead), the rounded square, the square turning with you |
| `prompt-suggested.jpg`, `prompt-typed.jpg` | B: the prompt beside the map with `Waypoint 1` selected; after typing Home and two Tabs (third colour) |
| `waypoints.jpg`, `far-clamped.jpg` | Home, Lake and Hilltop on the map; Far tower (about 430 blocks away) held on the ring with its tick, also on the compass |
| `world-markers.jpg`, `world-markers-off.jpg` | Floating diamonds with name and distance over Lake, Home and Hilltop, sized by distance; the compass names the waypoint you face; the same with Waypoints in the world off |
| `radar-off.jpg`, `radar-on.jpg` | Default: no dots. Opted in: a creeper and a spider in coral, a pig and a cow muted |
| `high-contrast.jpg`, `reduced-motion.jpg` | Opaque glass and a white doubled ring; Reduced motion (same picture, no glide or bob) |
| `list.jpg`, `list-rename.jpg`, `list-edited.jpg`, `list-deleted.jpg` | Hub > Waypoints: colour diamond, name, dimension, distance, the focused waypoint's coordinates with its Nether side (×8); R renaming in place; a recoloured and a hidden waypoint; Delete with the Undo toast (Ctrl+Z then brings it back, asserted) |
| `death.jpg` | After a death and respawn: the automatic Death waypoint (pink, with a dark centre) on the map and in the world |
| `1280x720.jpg`, `3440x1440.jpg` | The same HUD at 1280x720 GUI scale 2 and 3440x1440 GUI scale 3 |
| `nether.jpg` | In the Nether, inside a room and two tunnels cut into a block of netherrack: the room and tunnels read from head height down, the rock around them darkened, the open cavern with the lava sea beyond; `Overworld 8, 8` under the map |
| `map-turn.jpg`, `map-zoom.jpg` | Contact sheets: the map while the player turns 0° to 150° in 30° steps, and the three zooms |

## `docs/assets/ingame/inventory/` (Nocten inventory, Fabric 26.4.1; 26.3 captured in the same run and looks the same)

Captured by `NoctenClientGameTest.inventory` with real keys and clicks (each step also asserts the item counts it
moved). Reference: `docs/design/inventory.md` and its studies.

| File | What it shows | Reference |
|---|---|---|
| `inventory.jpg` | E pressed: card, pills, armour column, portal with the real player, offhand, crafting, Recipes, storage, hotbar on the lifted thread (default Comfortable spacing) | none |
| `tooltip.jpg`, `spacing-compact.jpg`, `spacing-airy.jpg` | The pickaxe inspected: ring, diamond, thread to the knot, Grenze tooltip with enchantments and lore; Compact matches the study 1:1 | none |
| `carry.jpg`, `drag.jpg` | A stack on the cursor; drag-spread over three wells with the native split counts and remainder | spec "Slots and input" |
| `crafting.jpg` | One log in the 2×2 grid, the result offered | none |
| `recipe-book.jpg` | The native recipe book docked left of the card | spec "Recipes" |
| `keyboard-focus.jpg` | Keyboard focus on a storage well: double ring, diamond, thread | spec "Tab and Shift+Tab" |
| `theme-paper.jpg`, `theme-ember.jpg`, `theme-tide.jpg`, `theme-orchard.jpg` | The other themes (Paper with the light mapping) | none |
| `high-contrast.jpg`, `paper-high-contrast.jpg`, `reduced-motion-first-frames.jpg` | High contrast (dark and Paper); Reduced motion caught right after E (no entrance) | spec "Motion and access" |
| `1280x720-s2.jpg`, `1920x1080-s2.jpg`, `1920x1080-s4.jpg`, `2560x1440-s4.jpg`, `3440x1440-s3.jpg`, `854x480-s2.jpg` | Window sizes and GUI scales (the layout is in gu, so it keeps its proportions) | spec "Player layout" |
| `creative.jpg`, `creative-tab.jpg`, `creative-search.jpg`, `creative-player.jpg` | Creative: Building Blocks with tabs, pages and scroll thumb; another tab; native search for `diamond`; the player tab with the destroy slot and Back to blocks | inventory-creative |
| `setting-off.jpg` | Settings > HUD > Nocten inventory off: the plain vanilla screen | none |

| `inventory/model-rest.jpg`, `model-turned.jpg`, `model-settled.jpg` | The inventory character at rest, turned by a drag, and settled front after the release | game test `inventory()` (26.4) |
| `inventory/double-click.jpg` | After a double click gathers three stone piles on the cursor | game test `inventoryInput` (26.4) |
| `inventory/creative-delete.jpg` | Creative player tab after the destroy slot deleted the carried stack | game test `inventoryInput` (26.4) |

## Container skins (`docs/assets/ingame/inventory/container-*.jpg`, Fabric 26.4.1, 2026-12-31)

Captured by `NoctenClientGameTest.containers` (marker `nocten-containers-only` under `fabric/v26_x/build/` runs only
this scenario). The blocks are placed with `setblock` and opened through `MultiPlayerGameMode.useItemOn`, as a right
click would; the recipe is laid and the stack shift-clicked with real mouse input through vanilla's own handlers.
Reference: `docs/design/inventory.md`, "Containers".

| File | What it shows |
|---|---|
| `container-crafting.jpg` | Crafting table: four planks laid by clicks, the crafting table offered (lit chevron, output well), the sword hovered with the Nocten tooltip |
| `container-crafting-paper.jpg`, `container-crafting-high-contrast.jpg` | The same on Paper, and with High contrast |
| `container-crafting-book.jpg` | The native recipe book, tinted to the card |
| `container-chest.jpg`, `container-chest-double.jpg` | Single chest (sword hovered) and a large chest (6 rows, first well hovered), slots exactly where vanilla puts them |
| `container-furnace.jpg` | Furnace lit and part-way through: flame and progress as thread gauges |
| `container-brewing.jpg` | Brewing stand brewing: fuel, bubbles and progress gauges |
| `container-crafting-854x480.jpg` | 854x480 at GUI scale 2 |
| `container-anvil.jpg`, `container-anvil-paper.jpg`, `container-anvil-high-contrast.jpg`, `container-anvil-paper-high-contrast.jpg` | Anvil: an iron axe and a Sharpness III book laid by clicks, the rename field (vanilla's edit box) on the Nocten field, the lit arrow, the cost pill; Paper, High contrast, both |
| `container-anvil-854x480.jpg` | The anvil at 854x480, GUI scale 2 |
| `container-enchanting-options.jpg`, `container-enchanting.jpg` | Enchanting table with the axe and lapis at 6 levels: three option tiles (lapis diamonds, glyphs, level costs in numerals); then the second option hovered (wash and link edge, vanilla's clue tooltip) |
| `container-enchanting-ember.jpg`, `container-enchanting-paper.jpg` | The same on Ember and Paper |
| `container-smithing.jpg` | Smithing table on Tide: a netherite upgrade offered, vanilla's armour-stand preview on its stage |
| `container-stonecutter.jpg` | Stonecutter: stone, a recipe chosen by a click (selected tile), another hovered |
| `container-loom.jpg` | Loom on Orchard: banner and dye, a pattern chosen by a click, the scrollable pattern grid, vanilla's banner preview |
| `container-cartography.jpg` | Cartography table: an explored map and paper (zoom out), the map in the Nocten frame |
| `container-merchant.jpg`, `container-merchant-paper.jpg`, `container-merchant-854x480.jpg` | A summoned librarian with eight offers: the first chosen by a click (vanilla moves the emeralds in), the third hovered, one out of stock, the level bar, the scroll thumb; Paper; 854x480 |
| `container-beacon.jpg` | Beacon on a one-level pyramid: an iron ingot paid, Speed chosen (selected tile), the tier pyramids, confirm and cancel |
| `container-crafter.jpg` | Crafter powered (lit redstone diamond), four planks offering a crafting table, one empty slot switched off by a click |

Each work station is opened as vanilla opens it (a right click through `useItemOn`, or `MultiPlayerGameMode.interact` on the villager); the test asserts that the exact vanilla class opened and that `ContainerSkin.openKind()` reports it skinned, and checks the result of the real clicks (anvil and smithing results, the chosen recipe, pattern and trade, the beacon's levels, the crafter's disabled slot). The same scenario passes on Fabric 26.3. The anvil, enchanting table and villager trades were also opened in the LabyMod 26.3 dev client (automation bridge): skinned, the rename field typing and updating the cost, no mixin failures in the log; there the trade offers keep LabyMod's themed buttons.

## Death screen and chat (2026-12-31)

`NoctenClientGameTest.screens` (marker `nocten-screens-only` under `fabric/v26_x/build/`, read like the other
`*-only` markers) ran alone on 26.4.1 and 26.3 and passed: `/kill` opens `NoctenDeathScreen` (still a vanilla
`DeathScreen`); a click before the one-second delay does nothing; a click on Respawn respawns; Right focuses Title
Screen, Enter opens vanilla's quit question (Nocten veil), its own Respawn answer respawns; Enter, Space and a click at
854x480 respawn; `setScreen(null)` for a dead player builds the skinned screen too (no cause); with Death screen:
Vanilla the exact vanilla class opens and its button respawns; T opens the chat, typed text is sent with Enter and
comes back into the chat; `/t` shows vanilla's suggestions and Tab completes. Captures in
`docs/assets/ingame/screens/` (26.4.1 unless named, 1920x1080 GUI scale 3 unless named):

| File | What it shows |
|---|---|
| `death-screen.jpg`, `death-screen-26.3.jpg` | The Nocten death screen after the delay: tracked Grenze title, the thread and its hollow knot, the cause, the score, Respawn lit and Title Screen |
| `death-screen-entrance.jpg` | 300 ms in: the veil arriving, the title rising, the thread drawing with the light at its head, actions not yet in |
| `death-screen-hover.jpg`, `death-screen-keyboard.jpg` | The backlight under the pointer on Respawn; keyboard focus on Title Screen (backlight and the one ring) |
| `death-screen-confirm.jpg` | Vanilla's quit question over the Nocten veil (instead of the red gradient) |
| `death-screen-paper.jpg`, `death-screen-paper-high-contrast.jpg`, `death-screen-high-contrast.jpg`, `death-screen-ember.jpg` | Paper (pale sheet, ink), Paper with High contrast, High contrast, Ember |
| `death-screen-854x480.jpg` | 854x480, GUI scale 2 |
| `death-screen-hardcore.jpg` | The hardcore variant (the screen a hardcore world builds, constructed in the test): Game Over! in the danger tone, red thread and knot, Spectate World, a long cause wrapped onto two lines |
| `death-screen-reduced-motion.jpg` | Reduced motion, 100 ms after death: no entrance, everything already there, actions still asleep |
| `death-screen-vanilla.jpg` | Death screen: Vanilla, the game's own screen |
| `chat-messages.jpg`, `chat-messages-854x480.jpg` | The HUD chat: a server `say`, a long message wrapped over three lines with a link, a client system message, a gold message, the player's own message; glass strips with the thread |
| `chat-open.jpg`, `chat-open-854x480.jpg` | The chat open: the glass field with the focus ring, text being typed; at 854x480 with suggestions |
| `chat-suggestions.jpg`, `chat-suggestions-26.3.jpg` | `/t`: vanilla's suggestion list in the same glass, teammsg selected |
| `chat-open-high-contrast.jpg`, `chat-open-paper.jpg`, `chat-open-vanilla.jpg` | High contrast, Paper (the chat stays dark), and Chat style: Vanilla |
| `labymod-death-screen.jpg`, `labymod-chat-suggestions.jpg` | The LabyMod 26.3 dev client (automation bridge screenshots, 930x966 window at GUI scale 2, stored at the bridge's scaled size): the death screen after `/kill`; the chat open with `/t` (Nocten field and suggestion list; the messages are LabyMod's own chat) |

## Third-party pack check (2026-12-30)

`nocten-pack-only` is a marker file under `fabric/v26_4/build/` whose first line is the path of a resource pack zip. The
game test copies that zip into its own `resourcepacks` folder (never the player's), selects it, reloads, and captures the
HUD, the lore pennant, the inventory, the pause rail, Settings, Theme and the introduction as `pack-*.png` in the test's
screenshot folder. Run with a 64× pack that also replaces the default font: all screens drew correctly (Nocten uses its
own fonts and sprites; the pack's item and armour icons showed through where the game draws them). These captures are
not stored in the repository.

## Brand images

`brand/applications/HUD.png` is built from a real night capture (vanilla diamond sword). The held-item and offhand
sprites of the older design previews (Pulse, Shift, `ui/*`) were painted over with a blurred continuation of the world;
the `night-full` and `snow-full` proofs, which showed invented item names, were removed.

## Robustness captures (2027-01-01; marker `nocten-robust-only`)

`NoctenClientGameTest.robustness`, under `build/run/clientGameTest/screenshots/` (not copied to `docs/assets`):
`robust-hidden-tooltip` (a hide_tooltip compass selected: no pennant, no crash), `robust-hidden-tooltip-chest` (no
tooltip card over a hidden filler pane), `robust-guard-container` (a failing container skin: the vanilla chest),
`robust-guard-minimap` (only the minimap off), `robust-guard-vanilla-hotbar` (the game's own hotbar back),
`robust-combat-kept-navigation` (Combat kept by hand: compass and minimap stay), `robust-spectator` and
`robust-spectator-menu` (no Nocten thread under the spectator menu), `robust-reduced-debug-compass` (no coordinates),
`robust-horse-jump-bar` (the game's jump bar over the mount's health), `robust-damaged-file-toast`. Ran alone on 26.4.1
and 26.3 and passed.
