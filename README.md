<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/assets/readme/lockup-dark.svg">
    <source media="(prefers-color-scheme: light)" srcset="docs/assets/readme/lockup-light.svg">
    <img src="docs/assets/readme/lockup-light.svg" alt="Nocten" width="340">
  </picture>
</p>

<h3 align="center">Your world, in focus.</h3>

<p align="center">
  <img alt="Status: pre-alpha" src="https://img.shields.io/badge/status-pre--alpha-e3c29b?labelColor=1d1a24">
  <img alt="Fabric 26.4.1 and 26.3" src="https://img.shields.io/badge/Fabric-26.4.1%20%7C%2026.3-7a55c4?labelColor=1d1a24">
  <img alt="Java 25" src="https://img.shields.io/badge/java-25-7a55c4?labelColor=1d1a24">
  <a href="LICENSE"><img alt="MIT license" src="https://img.shields.io/badge/license-MIT-7a55c4?labelColor=1d1a24"></a>
</p>

<p align="center">
  <a href="#build-and-run">Build</a> ·
  <a href="#modules">Modules</a> ·
  <a href="#compatibility">Compatibility</a> ·
  <a href="docs/status.md">Status</a> ·
  <a href="docs/compatibility.md">Sources</a> ·
  <a href="#legal">Legal</a>
</p>

Nocten is a client-side HUD suite for Minecraft Java. It replaces the hotbar area with a curved thread and a
diamond selection node, and shows item lore as a short-lived pennant that never covers the crosshair.
It is a mod, not a resource pack, and it draws the items your client and resource packs already provide.

> [!WARNING]
> **Not released.** No build has been published and the LabyMod 4 addon is not finished. Evaluate from a source
> checkout and keep your real worlds out of it.

## In game

<sub>Real captures from Minecraft 26.4.1 with the Fabric build, 1920×1080, GUI scale 3, a throwaway test world. Item lore is a test item, not server data.</sub>

<img src="docs/assets/ingame/day-slot5-lore.png" alt="Nocten HUD in game: curved thread, diamond selection on slot 5 and the item lore pennant" width="900">

| | |
|---|---|
| <img src="docs/assets/ingame/pause.png" alt="Pause menu with the Nocten left rail and thread"> | <img src="docs/assets/ingame/theme.png" alt="Theme screen with presets, colour roles and contrast thumbnails"> |
| **Pause rail** | **Theme** |
| <img src="docs/assets/ingame/settings.png" alt="Settings with search, categories, toggles and a help column"> | <img src="docs/assets/ingame/onboarding.png" alt="First-run onboarding cards"> |
| **Settings** | **Onboarding** |
| <img src="docs/assets/ingame/nexus.png" alt="Nexus command panel"> | <img src="docs/assets/ingame/prism.png" alt="Prism resource pack read-out"> |
| **Nexus** | **Prism** |

## Build and run

Java 25 is required (Minecraft 26.x runs on it). Gradle is provided by the wrapper.

```sh
git clone https://github.com/caspel26/nocten
cd nocten
./gradlew :core:test :fabric-26.4:build :fabric-26.3:build
./gradlew :fabric-26.4:runClient
```

Jars land in `fabric/v26_4/build/libs` and `fabric/v26_3/build/libs`. Real in-game screenshots come from
`./gradlew :fabric-26.4:runClientGameTest -Pnocten.eula=true`; see [docs/screenshots.md](docs/screenshots.md).

## Modules

| | Module | What it does |
|---|---|---|
| <picture><source media="(prefers-color-scheme: dark)" srcset="brand/modules/dark/HUD-24.svg"><img src="brand/modules/light/HUD-24.svg" alt="" width="24"></picture> | **HUD** | Curved thread, nine stable slots, diamond selection node. |
| <picture><source media="(prefers-color-scheme: dark)" srcset="brand/modules/dark/Item-Lore-24.svg"><img src="brand/modules/light/Item-Lore-24.svg" alt="" width="24"></picture> | **Item Lore** | Pennant that fades in on slot change and keeps the crosshair free. |
| <picture><source media="(prefers-color-scheme: dark)" srcset="brand/modules/dark/Studio-24.svg"><img src="brand/modules/light/Studio-24.svg" alt="" width="24"></picture> | **Studio** | Place, snap, resize and undo every widget on the live world. |
| <picture><source media="(prefers-color-scheme: dark)" srcset="brand/modules/dark/Theme-24.svg"><img src="brand/modules/light/Theme-24.svg" alt="" width="24"></picture> | **Theme** | Lilac Nights, Ember, Tide, Orchard and Paper. |
| <picture><source media="(prefers-color-scheme: dark)" srcset="brand/modules/dark/Nexus-24.svg"><img src="brand/modules/light/Nexus-24.svg" alt="" width="24"></picture> | **Nexus** | Nine commands on the hotbar keys. |
| <picture><source media="(prefers-color-scheme: dark)" srcset="brand/modules/dark/Shift-24.svg"><img src="brand/modules/light/Shift-24.svg" alt="" width="24"></picture> | **Shift** | Priority rules with a manual override. |
| <picture><source media="(prefers-color-scheme: dark)" srcset="brand/modules/dark/Pulse-24.svg"><img src="brand/modules/light/Pulse-24.svg" alt="" width="24"></picture> | **Pulse** | State travelling along the thread. |
| <picture><source media="(prefers-color-scheme: dark)" srcset="brand/modules/dark/Prism-24.svg"><img src="brand/modules/light/Prism-24.svg" alt="" width="24"></picture> | **Prism** | Resource pack order and compatibility. |
| <picture><source media="(prefers-color-scheme: dark)" srcset="brand/modules/dark/Echo-24.svg"><img src="brand/modules/light/Echo-24.svg" alt="" width="24"></picture> | **Echo** | Local-only play sessions. |

Each row is a design target. Implementation state per module lives in [docs/status.md](docs/status.md).

## Compatibility

| Platform | Minecraft | State |
|---|---|---|
| Fabric | 26.4.1 | HUD, lore pennant and settings file verified in game (client game test) |
| Fabric | 26.3 | builds; not launched yet |
| LabyMod 4 | up to 26.3 | builds and packages, not verified in a client; the official addon template does not list 26.4 yet |

Version sources and the one API difference between 26.3 and 26.4 are in [docs/compatibility.md](docs/compatibility.md).

## Architecture

`core` holds state, layout, springs, themes and lore logic in plain Java 21 with no Minecraft dependency.
Each platform and version family has a thin renderer adapter on top, so a new Minecraft release touches one small file.

## Design

Brand assets are in [`brand/`](brand) and mockups in [`ui/`](ui). The mockups are design references, not in-game screenshots.
Nocten ships no telemetry and no Mojang assets.

## Legal

NOT AN OFFICIAL MINECRAFT PRODUCT. NOT APPROVED BY OR ASSOCIATED WITH MOJANG OR MICROSOFT.

Code is MIT. Brand assets in `brand/` are all rights reserved. The name has not been checked for conflicts.
