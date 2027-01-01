<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/assets/readme/lockup-dark.svg">
    <source media="(prefers-color-scheme: light)" srcset="docs/assets/readme/lockup-light.svg">
    <img src="docs/assets/readme/lockup-light.svg" alt="Nocten" width="300">
  </picture>
</p>

<p align="center">
  <strong>Your world, in focus.</strong><br>
  <sub>A client-side HUD suite for Minecraft Java Edition</sub>
</p>

<p align="center">
  <a href="#compatibility"><img alt="Minecraft 26.4.1 and 26.3" src="https://img.shields.io/badge/Minecraft-26.4.1%20%7C%2026.3-B9A0E7?labelColor=291F43"></a>
  <a href="#quick-start"><img alt="Java 25" src="https://img.shields.io/badge/Java-25-B9A0E7?labelColor=291F43"></a>
  <a href="#quick-start"><img alt="Fabric Loader 0.20.1+" src="https://img.shields.io/badge/Fabric-0.20.1%2B-B9A0E7?labelColor=291F43"></a>
  <a href="docs/labymod.md"><img alt="LabyMod 4 on 26.3" src="https://img.shields.io/badge/LabyMod%204-26.3-B9A0E7?labelColor=291F43"></a>
  <a href="#licence"><img alt="Code licence MIT" src="https://img.shields.io/badge/code-MIT-F1E9FF?labelColor=291F43"></a>
  <a href="#status-and-roadmap"><img alt="Status: pre-release" src="https://img.shields.io/badge/status-pre--release-FF687C?labelColor=0E0D12"></a>
</p>

<p align="center">
  <a href="#modules">Modules</a> ·
  <a href="#screenshots">Screenshots</a> ·
  <a href="#five-themes-one-thread">Themes</a> ·
  <a href="#shortcuts">Shortcuts</a> ·
  <a href="#quick-start">Quick start</a> ·
  <a href="#compatibility">Compatibility</a> ·
  <a href="#status-and-roadmap">Status</a> ·
  <a href="#accessibility">Accessibility</a>
</p>

<p align="center">
  <picture>
    <source media="(prefers-reduced-motion: reduce)" srcset="docs/assets/readme/reel.jpg">
    <img src="docs/assets/readme/reel.apng" alt="The Nocten opening: the mark draws itself, a thread sweeps across, then the first-run card offers five themes. The HUD behind the card changes to Ember, Tide, Orchard and Paper as each one is picked." width="840">
  </picture>
</p>
<p align="center"><sub>Real client captures from the first-run card on Fabric 26.4.1, stepped by the game test's frozen animation clock (<a href="tools/readme_reel.sh"><code>tools/readme_reel.sh</code></a>).</sub></p>

> [!NOTE]
> Pre-release. No build is published yet; run it from source in a separate client profile. Nocten is client-side only: it sends no telemetry and bundles no Mojang assets. It keeps its own preferences in `config/nocten*.properties`; the only game file it writes is `options.txt`, and only for its own key bindings (a key you change in Settings → Keys, or a default key moved because another mod uses it). On LabyMod it also switches off LabyMod's own hotbar-area widgets that it replaces, in LabyMod's config.

<a href="docs/assets/ingame/night-slot5-lore.jpg"><img src="docs/assets/readme/hero.jpg" width="100%" alt="Nocten by Caspel. At night the diamond marks slot five, a thread curves under the hotbar, and the enchantments of the selected diamond sword appear above it."></a>
<p align="center"><sub>Real in-game capture · Fabric 26.4.1 · Comfortable spacing · Night HUD cropped with a lilac gradient and the lockup</sub></p>

## Why Nocten

**Keep your bearings.** Nine slots stay put while a diamond tracks your selection along a curved thread. Three spacings (Compact, Comfortable, Airy) fit it to your screen.<br>
**Read your gear.** Switch slots for a brief lore preview above the item. Hold Left Alt for the full text.<br>
**Make room for combat.** While you fight, the compass, minimap and clock step aside and lore trims to the item name; Shift can also switch you to a Combat profile.

## Modules

| | Module | What you can do |
|:--:|:--|:--|
| <picture><source media="(prefers-color-scheme: dark)" srcset="brand/modules/dark/HUD-24.svg"><img src="brand/modules/light/HUD-24.svg" alt="" width="24"></picture> | **HUD** | Track XP along the thread and spot low health by the red edge and large health number. |
| <picture><source media="(prefers-color-scheme: dark)" srcset="brand/modules/dark/Item-Lore-24.svg"><img src="brand/modules/light/Item-Lore-24.svg" alt="" width="24"></picture> | **Item lore** | See the first lore line and a count of hidden lines without covering the crosshair. |
| <picture><source media="(prefers-color-scheme: dark)" srcset="brand/modules/dark/Studio-24.svg"><img src="brand/modules/light/Studio-24.svg" alt="" width="24"></picture> | **HUD Studio** | Move widgets over the live world and choose whether to show the full armour set. |
| <picture><source media="(prefers-color-scheme: dark)" srcset="brand/modules/dark/Theme-24.svg"><img src="brand/modules/light/Theme-24.svg" alt="" width="24"></picture> | **Theme** | Start with Lilac Nights or four other presets, edit colours and preview each profile. |
| <picture><source media="(prefers-color-scheme: dark)" srcset="brand/modules/dark/Nexus-24.svg"><img src="brand/modules/light/Nexus-24.svg" alt="" width="24"></picture> | **Nexus** | Put nine commands on your own hotbar keys and rearrange them in Settings. |
| <picture><source media="(prefers-color-scheme: dark)" srcset="brand/modules/dark/Shift-24.svg"><img src="brand/modules/light/Shift-24.svg" alt="" width="24"></picture> | **Shift** | Switch between Exploration and Combat automatically, manually or by server. |
| <picture><source media="(prefers-color-scheme: dark)" srcset="brand/modules/dark/Pulse-24.svg"><img src="brand/modules/light/Pulse-24.svg" alt="" width="24"></picture> | **Pulse** | Read the changelog bundled with the mod and see what changed since your last version. |
| <picture><source media="(prefers-color-scheme: dark)" srcset="brand/modules/dark/Prism-24.svg"><img src="brand/modules/light/Prism-24.svg" alt="" width="24"></picture> | **Prism** | Pick which pack supplies blocks, items or sounds. Apply the mix with a reload on Fabric. |
| <picture><source media="(prefers-color-scheme: dark)" srcset="brand/modules/dark/Echo-24.svg"><img src="brand/modules/light/Echo-24.svg" alt="" width="24"></picture> | **Echo** | Compare recent play sessions by duration on a local timeline. |
| <picture><source media="(prefers-color-scheme: dark)" srcset="brand/modules/dark/HUD-24.svg"><img src="brand/modules/light/HUD-24.svg" alt="" width="24"></picture> | **Minimap and waypoints** | See the loaded ground around you and mark places with <kbd>B</kbd>; stored locally, radar off by default. [Details](docs/status.md#minimap-and-waypoints) |
| <picture><source media="(prefers-color-scheme: dark)" srcset="brand/modules/dark/HUD-24.svg"><img src="brand/modules/light/HUD-24.svg" alt="" width="24"></picture> | **Inventory** | Open <kbd>E</kbd> on a glass card with your player in a night-sky portal and the hotbar on its thread; every vanilla click, shortcut, recipe book and creative tab works as before (Settings → HUD → Nocten inventory). [Details](docs/status.md#inventory-2026-12-29) |

## Screenshots

Real in-game captures from a [Fabric 26.4.1 test world](docs/screenshots.md) with a vanilla enchanted diamond sword. Select a screen for the full 1920 × 1080 capture.

<table>
  <tr>
    <td width="50%"><a href="docs/assets/ingame/day-slot5-lore.jpg"><img src="docs/assets/ingame/day-slot5-lore.jpg" alt="Item lore" width="100%"></a><br><strong>Item lore</strong> · Read enchantments and lore above the selected slot</td>
    <td width="50%"><a href="docs/assets/ingame/pause-description.jpg"><img src="docs/assets/ingame/pause-description.jpg" alt="Pause rail" width="100%"></a><br><strong>Pause rail</strong> · Browse tools with the world still in view</td>
  </tr>
  <tr>
    <td width="50%"><a href="docs/assets/ingame/theme.jpg"><img src="docs/assets/ingame/theme.jpg" alt="Theme" width="100%"></a><br><strong>Theme</strong> · Compare colours across scenes</td>
    <td width="50%"><a href="docs/assets/ingame/settings.jpg"><img src="docs/assets/ingame/settings.jpg" alt="Settings" width="100%"></a><br><strong>Settings</strong> · See help beside the active control</td>
  </tr>
  <tr>
    <td width="50%"><a href="docs/assets/ingame/prism-many-packs.jpg"><img src="docs/assets/ingame/prism-many-packs.jpg" alt="Prism" width="100%"></a><br><strong>Prism</strong> · Trace each asset to its pack</td>
    <td width="50%"><a href="docs/assets/ingame/onboarding.jpg"><img src="docs/assets/ingame/onboarding.jpg" alt="First run" width="100%"></a><br><strong>First run</strong> · Pick a theme, shape the HUD, try it</td>
  </tr>
  <tr>
    <td width="50%"><a href="docs/assets/ingame/nexus.jpg"><img src="docs/assets/ingame/nexus.jpg" alt="Nexus" width="100%"></a><br><strong>Nexus</strong> · Choose a command from the hotbar</td>
    <td width="50%"><a href="docs/assets/ingame/studio.jpg"><img src="docs/assets/ingame/studio.jpg" alt="HUD Studio" width="100%"></a><br><strong>HUD Studio</strong> · Position widgets over the world</td>
  </tr>
  <tr>
    <td width="50%"><a href="docs/assets/ingame/inventory/inventory.jpg"><img src="docs/assets/ingame/inventory/inventory.jpg" alt="Inventory" width="100%"></a><br><strong>Inventory</strong> · Your player under a night sky, every vanilla click intact</td>
    <td width="50%"><a href="docs/assets/ingame/minimap/waypoints.jpg"><img src="docs/assets/ingame/minimap/waypoints.jpg" alt="Minimap and waypoints" width="100%"></a><br><strong>Minimap</strong> · Loaded ground and local waypoints</td>
  </tr>
</table>

### New in this build

<table>
  <tr>
    <td width="50%"><a href="docs/assets/ingame/world/forest.jpg"><img src="docs/assets/ingame/world/forest.jpg" alt="World entry: forest" width="100%"></a><br><strong>World entry</strong> · A title card with transparent pixel-art scenery that builds itself around the name (forest shown; Off, Simple or Full in Settings)</td>
    <td width="50%"><a href="docs/assets/ingame/world/nether.jpg"><img src="docs/assets/ingame/world/nether.jpg" alt="World entry: Nether" width="100%"></a><br><strong>Per dimension</strong> · Nether, End, ocean, snow, desert, caves and more each get their own scene</td>
  </tr>
  <tr>
    <td width="50%"><a href="docs/assets/ingame/world/ward.jpg"><img src="docs/assets/ingame/world/ward.jpg" alt="Armour emblem" width="100%"></a><br><strong>Armour</strong> · One diamond emblem; when a piece wears down a card shows each piece with its own bar. The offhand sits opposite. Five other layouts in Settings</td>
    <td width="50%"><a href="docs/assets/ingame/world/cooldown.jpg"><img src="docs/assets/ingame/world/cooldown.jpg" alt="Item cooldown" width="100%"></a><br><strong>Cooldowns</strong> · A clockwise wipe clipped to the slot, the seconds left and a soft bloom when ready</td>
  </tr>
  <tr>
    <td width="50%"><a href="docs/assets/ingame/world/crafting.jpg"><img src="docs/assets/ingame/world/crafting.jpg" alt="Crafting table" width="100%"></a><br><strong>Containers</strong> · Crafting table, furnaces, shulkers, dispensers, hoppers, grindstone and brewing stand match the inventory (slots and clicks stay vanilla)</td>
    <td width="50%"><a href="docs/assets/ingame/world/chest.jpg"><img src="docs/assets/ingame/world/chest.jpg" alt="Large chest" width="100%"></a><br><strong>Chests</strong> · Single and double chests, barrels and ender chests in the same glass</td>
  </tr>
  <tr>
    <td width="50%"><a href="docs/assets/ingame/world/anvil.jpg"><img src="docs/assets/ingame/world/anvil.jpg" alt="Anvil" width="100%"></a><br><strong>Work stations</strong> · Anvil, enchanting, smithing, stonecutter, loom, cartography, beacon and crafter; the interactive parts keep vanilla's logic</td>
    <td width="50%"><a href="docs/assets/ingame/world/merchant.jpg"><img src="docs/assets/ingame/world/merchant.jpg" alt="Villager trades" width="100%"></a><br><strong>Trades</strong> · Villager and wandering-trader offers in the same glass. Also new: held-item durability, readable effect timers, an optional clock, a death screen and a chat style (each can be switched off)</td>
  </tr>
</table>

<details>
<summary>Compare health states and resource packs</summary>

Real in-game captures, cropped and framed in pairs.

![Absorption and poison on the left, critical health at five HP on the right](docs/assets/readme/health.jpg)

**Health** · [Absorption and poison](docs/assets/ingame/absorption-poison.jpg) beside [critical health](docs/assets/ingame/critical-health.jpg).

![Plain grass on the left and a checkerboard grass texture on the right](docs/assets/readme/blocks.jpg)

**Prism** · [Default blocks](docs/assets/ingame/prism-world-default-blocks.jpg) beside [Meadow blocks](docs/assets/ingame/prism-world-meadow.jpg). Both use Softline items.

</details>

## Five themes, one thread

Pick one on first run or in **Theme**. Each theme recolours the HUD, the menus and the inventory together, and **Theme** lets you edit every colour role within safe contrast limits.

<table>
  <tr>
    <td width="20%" align="center"><a href="docs/assets/ingame/inventory/inventory.jpg"><img src="docs/assets/ingame/inventory/inventory.jpg" alt="Lilac Nights" width="100%"></a><br><strong>Lilac Nights</strong><br><sub>Violet dusk, the default</sub></td>
    <td width="20%" align="center"><a href="docs/assets/ingame/inventory/theme-ember.jpg"><img src="docs/assets/ingame/inventory/theme-ember.jpg" alt="Ember" width="100%"></a><br><strong>Ember</strong><br><sub>Warm embers</sub></td>
    <td width="20%" align="center"><a href="docs/assets/ingame/inventory/theme-tide.jpg"><img src="docs/assets/ingame/inventory/theme-tide.jpg" alt="Tide" width="100%"></a><br><strong>Tide</strong><br><sub>Cold, clear water</sub></td>
    <td width="20%" align="center"><a href="docs/assets/ingame/inventory/theme-orchard.jpg"><img src="docs/assets/ingame/inventory/theme-orchard.jpg" alt="Orchard" width="100%"></a><br><strong>Orchard</strong><br><sub>Orchard green</sub></td>
    <td width="20%" align="center"><a href="docs/assets/ingame/inventory/theme-paper.jpg"><img src="docs/assets/ingame/inventory/theme-paper.jpg" alt="Paper" width="100%"></a><br><strong>Paper</strong><br><sub>Light, for daytime</sub></td>
  </tr>
</table>

Nocten draws its own text and icons, so it keeps its look under resource packs. The main screens were also captured with a third-party 64× pack on Fabric 26.4.1 (not bundled, not shown here).

## Shortcuts

| Default | Action |
| --- | --- |
| <kbd>N</kbd> | Open the Nocten menu, including Echo. |
| <kbd>V</kbd> | Open or close Nexus. Use your hotbar keys (normally 1–9) or ← / → and Enter to run a command. |
| Hold <kbd>Left Alt</kbd> | Read the full lore. |
| <kbd>B</kbd> | Add a waypoint where you stand. |
| Unbound | Assign **Switch profile (Shift)** in Settings → Keys to cycle Automatic, Exploration and Combat. |
| Unbound | Assign **Minimap zoom** (1×, 2×, 4×) and **Hide HUD (recording)** in Settings → Keys. |
| <kbd>Ctrl</kbd> + <kbd>F</kbd> | Search Settings. Try `hp`, `coords` or `contrast`. |
| <kbd>Ctrl</kbd> + <kbd>Z</kbd> / <kbd>Y</kbd> | Undo / redo in Settings, Theme or Prism. |
| <kbd>R</kbd> | Apply and reload a Prism mix on Fabric. |

If another mod already uses one of these defaults (Simple Voice Chat uses V and N; Xaero's Minimap and JourneyMap use B), Nocten moves its own key to a free one (G, H, Y, U, I, J, K, O or Z) once, says so in a toast, and never moves it again; Settings → Keys shows the current keys.

## Quick start

**Pre-release.** No build has been published. Use a separate client profile and a disposable world. Install **JDK 25** and point `JAVA_HOME` at it. Both builds include a Gradle wrapper.

### Fabric

```sh
git clone https://github.com/caspel26/nocten.git
cd nocten
./gradlew :core:test :fabric-26.4:build :fabric-26.3:build
./gradlew :fabric-26.4:runClient
```

For Minecraft 26.3, run `./gradlew :fabric-26.3:runClient` instead.

To install locally, set up Fabric Loader and the matching Fabric API from the table below. Copy the mod JAR from `fabric/v26_4/build/libs/` or `fabric/v26_3/build/libs/` into the profile’s `mods/` folder alongside Fabric API. Skip the `-sources.jar`.

<details>
<summary><strong>LabyMod 4</strong> · Build the addon and run the 26.3 dev client</summary>

From the repository root, switch to the [standalone addon project](docs/labymod.md).

```sh
cd labymod
./gradlew build
./gradlew createReleaseJar
./gradlew :game-runner:client_v26.3
```

The packaged addon is `labymod/build/libs/nocten-release.jar`. Installation in a normal launcher profile remains unverified.

</details>

## Compatibility

| Client | Minecraft Java | Dependencies | In-game checks |
| --- | --- | --- | --- |
| Fabric | 26.4.1 | Loader 0.20.1+, Fabric API `0.170.1+26.4.1` | Client game test |
| Fabric | 26.3 | Loader 0.20.1+, Fabric API `0.170.0+26.3` | Client game test |
| LabyMod 4 | 26.3 | Standalone addon | Dev client only, singleplayer |

On LabyMod, Prism saves mixes but cannot apply them, and Theme uses the vanilla blur radius. The addon template does not list 26.4.

## Status and roadmap

- **Verified in game** · [Both Fabric targets](docs/status.md) ran the client game test. The [capture log](docs/screenshots.md) covers the HUD, menus, combat switching and pack reloads.
- **Verified in the LabyMod dev client** · [26.3 checks](docs/labymod.md) covered onboarding, HUD and lore, Nexus, pause rail, Settings, Theme, the Enabled switch (for the HUD) and N/V bindings.
- **Unit-tested** · The [Java core](docs/core.md) suite passed, including contrast checks and Prism reload failure handling. Simulated server transitions are unit tests.
- **Still to verify** · LabyMod Studio, Prism, Echo, Pulse, Shift, combat, critical health, mounts, multiplayer and the packaged addon in a regular launcher profile.

Known issue on Fabric: Nexus can briefly select a hotbar slot for one tick before restoring it. [Open design work](docs/design-audit.md) includes HUD rendering, Studio controls and configuration recovery.

## Performance and privacy

Nocten sends **no telemetry** and makes no network connections of its own. Pulse reads a bundled file. Echo stores sessions locally. Seen-item history stores bounded content hashes and can be cleared under **Settings → Item lore → Forget seen items**.

Core layout queries and animation steps avoid per-frame allocations. Settings sliders preview changes in memory and save after editing. **Settings → HUD → Performance** shows FPS and server ping.

## Accessibility

Under **Settings → Accessibility**, enable High contrast or Reduced motion, toggle red edges at low health or replay the introduction. The critical-health number stays visible.

The introduction is fully keyboard-driven (Left and Right pick a theme or option, Up and Down move between rows, Enter goes on, Esc skips) and its motion follows Reduced motion (the staggered cards and the opening shorten to short fades). Use Tab or Shift+Tab between areas, arrows within them, Enter or Space to act and Esc to go back. Minecraft’s narrator can read focused controls. The [contrast report](docs/accessibility.md) explains how backgrounds affect readability.

## Contributing

For a visual bug, include the loader, Minecraft version, resolution, GUI scale, active packs and steps to reproduce it. Attach a real capture and note which checks you ran.

<details>
<summary>Project structure and test commands</summary>

| Path | Purpose |
| --- | --- |
| [core/](core/) | Java 21 layout, lore, profiles and state without Minecraft dependencies |
| [fabric/common/](fabric/common/) | Shared client screens, rendering, resources and game tests |
| [fabric/v26_4/](fabric/v26_4/) · [fabric/v26_3/](fabric/v26_3/) | Version-specific bridges |
| [labymod/](labymod/) | Separate LabyGradle build and client integration |
| [brand/](brand/) · [product/](product/) · [ui/](ui/) | Identity, specifications and design references (a subset, see [ui/README.md](ui/README.md)) |

Run `./gradlew :core:test` from the root. For client checks, follow the [capture guide](docs/screenshots.md) and review the Minecraft EULA before launching.

```sh
./gradlew :fabric-26.4:runClientGameTest
./gradlew :fabric-26.3:runClientGameTest
```

</details>

## Licence

Code is licensed under [MIT](LICENSE). All rights reserved for [brand assets](brand/). Bundled fonts are licensed under the SIL Open Font License (OFL).

## Legal

NOT AN OFFICIAL MINECRAFT PRODUCT. NOT APPROVED BY OR ASSOCIATED WITH MOJANG OR MICROSOFT.
