# Nocten for LabyMod 4

Standalone LabyGradle addon project in [`labymod/`](../labymod/), based on `LabyMod/addon-template`.

> **Verification status (2026-12-28):** `./gradlew build` and `./gradlew createReleaseJar` pass. The addon was
> **run in LabyMod's dev client** (`./gradlew :game-runner:client_v26.3`, offline dev account, singleplayer
> world) and checked with screenshots: onboarding, HUD (thread, slots, node, XP level, hearts/food, lore
> pennant, compass), Nexus, Nocten pause rail, Settings, Theme, the LabyMod "Enabled" switch (vanilla hotbar
> comes back when off; since 2027-01-01 the switch also gives back the vanilla inventory, containers, chat and death
> screen, and ends the Echo session as leaving a world would: compile-checked, not yet looked at in the dev client) and the Nocten key mappings (N, V). Not checked in game: HUD Studio, Prism, Echo, Pulse,
> Shift switching, combat state, critical health, mounts, the release jar installed in a real LabyMod launcher
> profile, and every Minecraft version other than 26.3.

## What runs where

| Minecraft | What Nocten does under LabyMod |
| --- | --- |
| **26.3** | The full Nocten client, the same code as the Fabric build: vanilla hotbar, XP bar/level, held-item name, hearts, armour and food rows are removed; Nocten draws the thread, nine slots, diamond node, XP on the thread, status rows, offhand/equipment/effects/compass/biome modules, lore pennant, Nexus, and opens its own screens (pause rail, Settings, Theme, HUD Studio, Prism, Echo, Pulse, onboarding). Brand fonts and sprites are the Fabric build's. |
| other registered versions (1.8.9 to 26.1.2) | Only the two version-independent LabyMod HUD widgets (`Nocten Hotbar`, `Nocten Item Lore`), placed by the user in LabyMod's widget editor. The vanilla hotbar stays. |

## Toolchain and Compatibility

| Item | Value |
| --- | --- |
| Addon namespace / name / author | `nocten` / `Nocten` / `Caspel` |
| Main class | `dev.caspel.nocten.labymod.core.NoctenAddon` |
| Gradle plugin | `net.labymod.labygradle.settings` `0.11.0` |
| Gradle wrapper | `9.7.1` (`labymod/gradlew`) |
| Build JDK | Java 25 (`$HOME/.local/jdk/jdk-25.0.5.1+2`) |
| Compiled bytecode target | Java 21 |
| Resolved LabyMod 4 API | `net.labymod.labymod4:api:51.7-internal-ff02b0f3` (`requiredLabyModBuild: 3837`) |
| Registered Minecraft versions | `1.8.9` through `26.3` (from `LabyMod/addon-template`; `26.4` is not listed by the template) |
| Version-dependent code / Mixins | `game-runner/src/v26_3` (mixins in `dev.caspel.nocten.labymod.v26_3.mixins`, picked up by LabyMod automatically) |
| `addon.json` permissions | `["file_system"]` (Nocten's own settings, layout, Echo and seen-items files) |

### Build and run

```bash
export JAVA_HOME="$HOME/.local/jdk/jdk-25.0.5.1+2"
export PATH="$JAVA_HOME/bin:$PATH"
cd labymod
./gradlew build
./gradlew createReleaseJar                      # labymod/build/libs/nocten-release.jar
./gradlew :game-runner:client_v26.3             # LabyMod dev client, offline account
./gradlew :game-runner:client_v26.3 -Pnocten.quickPlay="World"   # dev only: opens run/client/saves/World
```

The dev client starts LabyMod's automation bridge (`run/client/labymod-neo/laby-client-mcp.json`, local HTTP,
bearer token), which was used for the screenshots (`op: screenshot`, `key`, `chat`, `setting_set`).

Run `./gradlew clean` and `./gradlew build` as two separate commands (LabyGradle 0.11.0 deletes metadata written
during configuration if both run in one invocation).

## Shared code, never forked

Nothing from `../core` or `../fabric` is copied into `labymod/**/src`. Gradle `Sync` tasks copy it into `build/`
at build time:

| Task | From | To | Notes |
| --- | --- | --- | --- |
| `:core:syncNoctenCore` | `core/src/main/java/dev/caspel/nocten/core/**` | `:core` main sources | all of core (Settings, Themes, LoreModel, Nexus, StudioLayout, ...) |
| `:core:syncNoctenAssets` | `fabric/common/resources` (`assets/nocten/font`, `textures/gui`, `lang`, `licenses`) | `:core` main resources | fonts (Space Grotesk, IBM Plex Sans Condensed, Grenze) and GUI sprites |
| `:game-runner:syncNoctenClientV26_3` | `fabric/common/client/java/dev/caspel/nocten/fabric/*.java` and `mixin/*.java`, `fabric/v26_3/.../mixin/*.java`, `fabric/v26_3/.../NoctenScreen.java` | `v26_3` sources, package `dev.caspel.nocten.labymod.v26_3.client` (mixins: `...v26_3.mixins`) | `import net.fabricmc.*` lines are dropped and `FabricLoader` becomes `LabyLoader`; `NoctenScreen` is renamed `NoctenScreenBase` |

Fabric-only pieces are replaced by LabyMod code in `labymod/game-runner/src/v26_3`:

| Fabric | LabyMod 26.3 |
| --- | --- |
| `NoctenClient` (entry point, Fabric API events, key mappings) | `client/NoctenLaby` (tick, join/leave, Echo, Shift, onboarding), `client/NoctenClient` (the same five `KeyMapping`s), `mixins/MixinOptions` (adds them to `Options.keyMappings`, like Fabric API's `KeyMappingHelper`), core listeners (`GameTickEvent`, `ShutdownEvent`) |
| `v26_3/HudBridge` (Fabric `HudElementRegistry`) | `client/HudBridge` (same plain-Minecraft helpers) + `mixins/MixinHud` |
| `mixin/GuiMixin` (pause menu becomes the Nocten rail) | `mixins/MixinGui` (same, but only while Nocten is enabled) |
| `FabricLoader` (config dir, mod list, version) | `client/LabyLoader` (`labymod-neo/configs/nocten`, LabyMod add-ons, add-on version) |
| `v26_3/NoctenScreen` | synced as `NoctenScreenBase`; `client/NoctenScreen` adds the LabyMod theme-background fix below |

The core addon talks to the version code through a `@Referenceable` interface
(`core/runtime/NoctenRuntime`, implemented by `v26_3/VersionedNoctenRuntime` with `@Implements`), obtained from
`DefaultReferenceStorage#noctenRuntime()`; it is `null` on versions without an implementation.

Because the Fabric client code is compiled as is, a change in `fabric/common/client` that adds a new Fabric-only
call (Fabric API, a new `HudBridge` method, a new field on `NoctenClient`) breaks the LabyMod build until the
matching shim is added in `labymod/game-runner/src/v26_3`. This happened twice while this port was written
(`HudBridge.blitView`, `NoctenClient.expandLore`, `FabricLoader` in `Pulse`/`ModList`/`ClientPrefs`).

## Hiding the vanilla hotbar

LabyMod 4's version-independent API cannot hide the hotbar: `IngameOverlayElementRenderEvent.OverlayElementType`
has `CROSSHAIR, SCOREBOARD, OFFHAND_*, BOSS_BAR, POTION_EFFECTS, ATTACK_INDICATOR, TITLE, ACTION_BAR, FOOD, HEARTS,
HOTBAR_ATTACK_INDICATOR, ARMOR` but no hotbar, `HotbarSlotRenderEvent` and `SelectedItemNameRenderEvent` are not
cancellable, and `HotbarRenderer` only draws LabyMod's own hotbar copy. The documented route for such cases is
version-dependent code with Mixins ([labymod4-api-wiki: version-dependent.md](https://github.com/LabyMod/labymod4-api-wiki/blob/master/docs/pages/addon/features/version-dependent.md)).
`mixins/MixinHud` (target `net.minecraft.client.gui.Hud`, 26.3 names) does what the Fabric build does with
`HudElementRegistry`:

| Fabric element | LabyMod 26.3 mixin |
| --- | --- |
| `HOTBAR` removed | `@Inject` HEAD `extractItemHotbar`, cancel |
| `HELD_ITEM_TOOLTIP` removed | `@Inject` HEAD `extractSelectedItemName`, cancel |
| `INFO_BAR`, `EXPERIENCE_LEVEL` removed | `@WrapWithCondition` on `ContextualBar.extractBackground/extractRenderState/extractExperienceLevel` in `extractHotbarAndDecorations` |
| `HEALTH_BAR`, `ARMOR_BAR`, `FOOD_BAR` removed (Nocten's StatusRows) | `@WrapWithCondition` on `extractHearts`, `extractArmor`, `extractFood` in `extractPlayerHealth` |
| `AIR_BAR`, `MOUNT_HEALTH` lifted | `@WrapOperation` around `extractAirBubbles` and `extractVehicleHealth`, pose translated by `NoctenHud.statusLift` |
| `MOB_EFFECTS` replaced when the effects module is on | `@Inject` HEAD `extractEffects`, cancel |
| `CROSSHAIR` hidden under screens | `@Inject` HEAD `extractCrosshair`, cancel |
| Nocten layer before `CHAT` | `@Inject` before `extractChat` in `extractRenderState` -> `NoctenHud.extract` |
| Backdrop after `MISC_OVERLAYS` | `@Inject` before `extractCrosshair` in `extractRenderState` -> `Backdrop.hud` |

Every injection checks `NoctenLaby.active()`, so LabyMod's **Enabled** switch brings the vanilla HUD back at
once (checked in game). All mixins applied without conflicts with LabyMod's own `Hud` mixins
(`Mixing MixinHud from 26.3-nocten-0.mixins.json into net.minecraft.client.gui.Hud`).

## LabyMod-specific fixes

- **Theme background.** In game, LabyMod's theme (`MixinScreen#renderThemeBackground` ->
  `VanillaScreenBackgroundRenderer`) draws a dark gradient behind every screen and cancels vanilla's
  `extractBackground`, so Nocten screens greyed out the whole world and HUD. `client/NoctenScreen` overrides
  `extractBackground` with vanilla's sequence; the pause rail now matches ui/02 (blurred rail, sharp world).
  Users can get the same with LabyMod's *Hide Menu Background*, but Nocten does not change that setting.
- **Resource index.** LabyMod only exposes files listed in `assets/nocten/resources_index.json` to Minecraft's
  resource manager. LabyGradle builds that index from `src/main/resources` only, so fonts and sprites showed as
  missing glyphs / magenta squares. `:core:processResources` now rewrites the index over everything in
  `assets/nocten`.
- **Keys on 26.3 are SDL scancodes.** `InputConstants.KEY_N` is 17, not GLFW 78; "unbound" is
  `InputConstants.UNKNOWN` (0). `-1` crashes `KeyMapping.setAll` (`IndexOutOfBoundsException` in
  `InputConstants.isKeyDown`, reproduced). LabyMod's `NoctenClient` uses the vanilla constants.
- **LabyMod's own HUD widgets.** LabyMod's default profile docks Main Hand, Off Hand, armour and Potion Effects
  widgets next to the vanilla hotbar position, beside Nocten's thread. LabyMod's HUD renderer only asks a widget's
  config whether it is enabled, so on the first tick with Nocten enabled `NoctenAddon.syncReplacedLabyModWidgets`
  switches off those of them that are on and stores their ids (`autoHiddenWidgets`, hidden config); a widget turned
  on again by hand afterwards stays on. Switching Nocten's **Enabled** off turns exactly the stored ones on again.
  The settings button still turns all of them off on request. (Not yet checked in game.)

## Settings

LabyMod's add-on settings (`NoctenConfiguration`): **Enabled**, **Nocten menu** (button, opens the Nocten rail),
**LabyMod widgets Nocten replaces** (button), and a *HUD widgets (other Minecraft versions)* section (curvature,
lore mode, lore duration, reduced motion) used only by the fallback widgets. On 26.3 every Nocten option is in
Nocten's own Settings / Theme / Studio screens and stored in `labymod-neo/configs/nocten/` (`nocten.properties`,
`nocten-layout.properties`, `nocten-echo.properties`, `nocten-client.properties`, `nocten-onboarded`). The five
keys (`key.nocten.settings` N, `key.nocten.nexus` V, `key.nocten.expand` Left Alt, `key.nocten.shift` unbound,
`key.nocten.record` unbound)
are vanilla key mappings: Controls and Nocten's Settings > Keys, saved in `options.txt`.

## Fallback HUD widgets (versions other than 26.3)

`NoctenHotbarHudWidget` (`nocten_hotbar`) and `NoctenLoreHudWidget` (`nocten_lore`) in category `nocten`,
built on `SimpleHudWidget` and `ScreenCanvas` only (no Minecraft classes). They are hidden where the full client
runs. They draw the thread, slots, node and a lore card in the Lilac Nights colours with LabyMod's text renderer;
they are not a match for the Fabric look and do not hide the vanilla hotbar.

## Known problems and open points

1. **Mouse buttons on 26.3 (shared Fabric code).** 26.3 reads the mouse through SDL: left is
   `InputConstants.MOUSE_BUTTON_LEFT` = 1, right = 3. `HubScreen.click` returns early for `button != 0`, so a
   left click only moves the focus in the pause rail and does not open the entry (seen in the LabyMod client:
   `mouseClicked 40.0 79.0 1`); `SettingsScreen`/`ThemeScreen` treat `button == 1` as a right click. Keyboard
   works. This is in `fabric/common/client` and affects the Fabric 26.3 build the same way; LabyMod picks up the
   fix with the next build.
2. Other Minecraft versions only get the fallback widgets. Porting the full client to another version needs a
   `src/<version>` with `HudBridge`, `NoctenScreen`, `NoctenClient` and `MixinHud`/`MixinGui`/`MixinOptions`
   for that version's names (or the experimental `shared` source set).
3. `26.4` (Fabric's other target) is not registered in the LabyMod template; LabyMod builds for it were not
   available.
4. LabyMod's main menu replaces vanilla's title screen, so Fabric's title-screen "Nocten" entry is not added;
   the Nocten menu is reachable with N, from the pause menu, and from the add-on settings.
5. Not run in game: HUD Studio, Prism, Echo, Pulse, Shift, combat, critical health, mounts, multiplayer, the
   release jar in a normal LabyMod installation.

## Dev client start (2026-12-29)

`cd labymod && ./gradlew :game-runner:client_v26.3` was started once with a 110 s timeout (the process was ended by the
timeout, nothing else was touched). The client starts without credentials; the log shows `Initializing Addon nocten
v0.1.0-dev` and no Nocten error, with LabyMod's own unrelated warnings (launcher not running, Discord, a missing asset
index). **Nothing was looked at or clicked in that window**, so this only shows that the addon loads in a real LabyMod
dev client; the three-step introduction, the new Pulse and Echo entrances and the thread change are not verified there.

## Dev client check in game (2026-12-30)

Started with `./gradlew :game-runner:client_v26.3 -Pnocten.quickPlay="World"` (that world does not exist, so the client
stopped on a disconnect screen; the world `NoctenTest` was then opened with the bridge op `join_world`). Run dir:
`labymod/run/client` only; offline dev account; nothing under `~/.minecraft`. The client was stopped by killing the PID
from `laby-client-mcp.json` (about 20 minutes in total); Gradle daemons and the Fabric processes that were already
running were not touched. Screenshots: bridge `{"op":"screenshot"}` (returns base64 PNG, GUI-scaled, 470x502 here) and
`grim -g` on the window (native 940x1004). The window was **940x1004 px at GUI scale 2 = 470x502 gu, a near-square tiled
window**. That is far from 16:9 and explains several clipped things below; it was not resized (it is tiled next to
other windows on the user's desktop). The code used was the working tree of that moment (the generated sources in
`labymod/game-runner/build` carried the plate commit `5e50d97`; the working tree also had other uncommitted edits by
someone else, which Gradle's up-to-date check did not rebuild, so what ran may differ from them).

Bridge notes: `key` takes `state: press|release|tap` (hold Left Alt = `press`, then `release`); `chat` sends commands;
`click` takes GUI coordinates (screenshot pixel / 2); `join_world {name}`; `setting_set/get` for LabyMod settings.
The world paused itself at once because the window was not focused (vanilla "pause on lost focus"); F3+P (key `p` with
modifier `f3`) turned that off, after which Esc closed the pause rail. Used `/gamerule send_command_feedback false` so
chat did not cover the HUD, and `/item replace` to set up armour, offhand and lore items.

### Seen and working
- **Pause rail** (Esc, window unfocused so it opened by itself): sharp world on the right, blurred rail left, the
  entries Back to game, Nexus, HUD Studio, Theme, Settings, Shift, Pulse, Prism, Options, Advancements, Statistics,
  Social, Other mods, Save and quit; focus hint line under the selection. Arrow keys and Enter work; N opens the same
  rail in game (with Waypoints and Echo entries added). Esc closes it.
- **HUD**: thread with curve, nine slots, diamond node around the selected slot, hearts left, XP level on the thread,
  food right, compass with coordinates, minimap (circular, rotates with the view, N marker follows, own player arrow up),
  selected-item name pill ("UNCRAFTABLE POTION | No Effects"), vanilla hotbar/hearts/XP gone.
- **Item lore**: a named netherite sword with two lore lines gave the pennant "DAWNBRINGER | Forged at the edge of
  night. +4"; holding Left Alt (bridge `press`) expanded it to a card with the name, both lore lines (second one
  italic grey) and the attribute lines "8 Attack Damage / 1.6 Attack Speed". Colours and type read well.
- **Armour and offhand plates**: an offhand torch/shield and armour pieces showed the new glass pill plates; a worn-down
  piece got the warning ring and "0%" (my test piece was over-damaged, so it is really "broken", not 0 of a healthy one).
  The plates were only visible after I made them fit (see below).
- **Inventory (E)**: Nocten's panel with stat chips (20 hearts, 20 food, 17 armour, 27 level), armour slots, player card
  with the worn set, offhand slot, 2x2 crafting, Recipes, 27 storage slots; hotbar remains drawn below. Looks coherent.
- **Prism**: opens, shows the pack columns (`labymod`, `nocten`), rows Blocks/Items/Interface/Mobs/Sounds/Text with
  diamonds, the "Not in use (0)" list and the legend.
- **Introduction** (Settings > Accessibility > Replay introduction): all three steps. Step 1 theme cards (picking Ember
  recoloured the live HUD and the card), step 2 presets/spacing/size/motion, step 3 "Try it": pressing 3 and 7 ticked
  "Switch slots", Left Alt ticked the lore step, V showed the nine-icon Nexus preview and pressing 4 ticked the third
  step ("Theme would open now. In the game it does."). Skip put the theme back to Lilac Nights and returned to Settings.
- **Settings**: search field, "Applies to: All profiles", category sidebar (HUD, Map, Item lore, Keys, Accessibility,
  Server, Nexus); arrows move, Left/Right changed Size, a **mouse click on a sidebar entry and on a row worked** (left
  click through the bridge opened Accessibility and the Replay row), so the SDL left-button problem in "Known problems"
  point 1 is not visible with this build (HubScreen in the working tree uses `LEFT`; I did not test every screen).

### Seen and not right (shared code, not changed; labymod/ has no local bug)
1. **Armour and offhand are off screen in a narrow window.** At 470 gu wide with Size = Auto the armour plates are not
   visible at all and the offhand plate sits at the very edge (clipped); LabyMod's own armour/hand widgets (a column of
   helmet/chestplate/torch icons without plates at the left and the main-hand/leggings pieces right of the thread) are
   what is visible there. With HUD Size = 2x the plates appeared (offhand, a warning plate with "0%") but the leftmost
   one was still cut by the window edge. Likely `HotbarLayout.equipmentX` (-214 gu minus spread) and `offhandX` (-166)
   have no clamp for aspect ratios narrower than about 16:10. Not verified at 16:9 here (previous captures at
   854x480 / 1920x1080 are in docs/status.md). The full-set mode (Studio F) was not looked at.
2. **Settings page is clipped on the right** at 470 gu: the value controls (Size "Au...", Hotbar curve slider,
   Hotbar spacing "Com...") run off the window and Theme's arrow is at the edge. Same cause (narrow window).
3. **Pulse header overlap**: "Nocten 0.1.0-dev" collides with the subtitle "Read from the mod, never online"
   (`Nocten 0.1.0-Read from the mod...`), and the page shows an empty area plus "No changelog in this build" (expected
   in a dev build, so only the overlap is a defect). `PulseScreen`, shared.
4. **Prism**: both packs are flagged "For before 26.3" in red (the `labymod` pack and Nocten's own `nocten` pack, which
   the user cannot use for anything else); a third column is cut off at the right edge ("I"); the "Hold to see the world"
   chip sits on top of its focus diamond.
5. LabyMod's own widgets (Main Hand, Off Hand, Armor, Potion Effects) still show next to the thread by default, as the
   existing note says; the Nocten "turn off LabyMod widgets" button was not used.

### NOT checked
HUD Studio, Theme screen, Nexus, Echo, Shift switching, Pulse with a real changelog, combat state, critical health,
mounts, multiplayer, the release jar in a normal LabyMod launcher profile, any version other than 26.3, the "full
equipment set" option, other themes/High contrast on the HUD, the title screen, and a 16:9 window. No fix was made in
`labymod/`; `./gradlew build` was not run. Side effects inside the dev run dir only: `options.txt` (pause on lost focus
now off), the `NoctenTest` world (gamerule, time, items, armour), LabyMod `guiScale` set to 1 and back to 2, and the
Nocten HUD size set to 2x and back to Auto.
