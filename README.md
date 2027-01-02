<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/assets/readme/lockup-dark.svg">
    <source media="(prefers-color-scheme: light)" srcset="docs/assets/readme/lockup-light.svg">
    <img src="docs/assets/readme/lockup-light.svg" alt="Nocten" width="300">
  </picture>
</p>

<p align="center">
  <strong>Your world, in focus.</strong><br>
  <sub>A client-side HUD for Minecraft Java Edition</sub>
</p>

<p align="center">
  <img alt="Minecraft 26.4.1 and 26.3" src="https://img.shields.io/badge/Minecraft-26.4.1%20%7C%2026.3-B9A0E7?labelColor=291F43">
  <img alt="Fabric" src="https://img.shields.io/badge/Fabric-0.20.1%2B-B9A0E7?labelColor=291F43">
  <img alt="Status: pre-release" src="https://img.shields.io/badge/status-pre--release-FF687C?labelColor=0E0D12">
</p>

<a href="docs/assets/readme/hero.jpg"><img src="docs/assets/readme/hero.jpg" width="100%" alt="The Nocten lockup over a real capture: a diamond marks the selected vanilla diamond sword on a curved thread under the hotbar, its enchantments above it, and the armour emblem at rest on the left."></a>

Nocten replaces the parts of the vanilla interface you look at most: the hotbar, health and armour, the item you are holding, the inventory and the menus around the game. It draws everything itself, stays out of your way in a fight, and sends nothing anywhere.

## What you get

- **A hotbar that follows you.** A diamond tracks your slot along a curved thread. Three spacings fit it to your screen.
- **Lore you can read.** Switching slots shows a short preview above the item, and <kbd>Left Alt</kbd> shows all of it.
- **Gear that tells you its condition.** One armour emblem; when a piece wears down, a card shows each piece with its own bar. Held tools show their durability when it gets low.
- **Menus over the live world.** A pause rail, Settings with search and undo, HUD Studio to place every widget, and a Nexus of nine commands on your hotbar keys.
- **Your look, five ways.** Lilac Nights, Ember, Tide, Orchard and Paper recolour the HUD, the menus and the inventory together.
- **A minimap and waypoints**, local to your machine, plus a title card when you enter a new place.
- **Inventory, chests, crafting table, anvil and the other stations** in the same glass, with every vanilla click unchanged. A death screen and chat to match, both optional.
- **Prism** to mix blocks, items and sounds from different resource packs, and **Echo** to compare your recent play sessions.

## Screenshots

Real captures from a Fabric 26.4.1 test world. Select one for the full 1920 × 1080 image.

<table>
  <tr>
    <td width="33%"><a href="docs/assets/ingame/day-slot5-lore.jpg"><img src="docs/assets/ingame/day-slot5-lore.jpg" alt="Item lore above the selected slot" width="100%"></a><br><sub><strong>Lore</strong> · above the selected slot</sub></td>
    <td width="33%"><a href="docs/assets/ingame/pause-description.jpg"><img src="docs/assets/ingame/pause-description.jpg" alt="The pause rail" width="100%"></a><br><sub><strong>Pause rail</strong> · tools with the world in view</sub></td>
    <td width="33%"><a href="docs/assets/ingame/settings.jpg"><img src="docs/assets/ingame/settings.jpg" alt="Settings" width="100%"></a><br><sub><strong>Settings</strong> · search, reset, undo</sub></td>
  </tr>
  <tr>
    <td width="33%"><a href="docs/assets/ingame/studio.jpg"><img src="docs/assets/ingame/studio.jpg" alt="HUD Studio" width="100%"></a><br><sub><strong>HUD Studio</strong> · place widgets over the world</sub></td>
    <td width="33%"><a href="docs/assets/ingame/inventory/inventory.jpg"><img src="docs/assets/ingame/inventory/inventory.jpg" alt="Inventory" width="100%"></a><br><sub><strong>Inventory</strong> · you, under a night sky</sub></td>
    <td width="33%"><a href="docs/assets/ingame/world/crafting.jpg"><img src="docs/assets/ingame/world/crafting.jpg" alt="Crafting table" width="100%"></a><br><sub><strong>Crafting table</strong> · and every other station</sub></td>
  </tr>
</table>

### Five themes

<table>
  <tr>
    <td width="20%" align="center"><a href="docs/assets/ingame/inventory/inventory.jpg"><img src="docs/assets/ingame/inventory/inventory.jpg" alt="Lilac Nights" width="100%"></a><br><sub><strong>Lilac Nights</strong> · default</sub></td>
    <td width="20%" align="center"><a href="docs/assets/ingame/inventory/theme-ember.jpg"><img src="docs/assets/ingame/inventory/theme-ember.jpg" alt="Ember" width="100%"></a><br><sub><strong>Ember</strong></sub></td>
    <td width="20%" align="center"><a href="docs/assets/ingame/inventory/theme-tide.jpg"><img src="docs/assets/ingame/inventory/theme-tide.jpg" alt="Tide" width="100%"></a><br><sub><strong>Tide</strong></sub></td>
    <td width="20%" align="center"><a href="docs/assets/ingame/inventory/theme-orchard.jpg"><img src="docs/assets/ingame/inventory/theme-orchard.jpg" alt="Orchard" width="100%"></a><br><sub><strong>Orchard</strong></sub></td>
    <td width="20%" align="center"><a href="docs/assets/ingame/inventory/theme-paper.jpg"><img src="docs/assets/ingame/inventory/theme-paper.jpg" alt="Paper" width="100%"></a><br><sub><strong>Paper</strong> · light</sub></td>
  </tr>
</table>

## Install

Nocten is a pre-release and no build is published yet, so for now you build it yourself. Use a separate client profile and a disposable world.

You need **JDK 25**, Fabric Loader 0.20.1 or newer and the matching Fabric API.

```sh
git clone https://github.com/caspel26/nocten.git
cd nocten
./gradlew :fabric-26.4:build      # Minecraft 26.4.1
./gradlew :fabric-26.3:build      # Minecraft 26.3
```

Copy the jar from `fabric/v26_4/build/libs/` or `fabric/v26_3/build/libs/` (not the `-sources` jar) into your profile's `mods/` folder next to Fabric API. To try it without installing, run `./gradlew :fabric-26.4:runClient`.

| Minecraft | Fabric API |
| --- | --- |
| 26.4.1 | `0.170.1+26.4.1` |
| 26.3 | `0.170.0+26.3` |

A LabyMod 4 addon for 26.3 exists, but it has only been checked in the development client; see [docs/labymod.md](docs/labymod.md).

## Keys

| Default | Action |
| --- | --- |
| <kbd>N</kbd> | Open the Nocten menu |
| <kbd>V</kbd> | Open or close Nexus; run a command with its number, or ← / → and Enter |
| Hold <kbd>Left Alt</kbd> | Read the full lore |
| <kbd>B</kbd> | Add a waypoint where you stand |
| <kbd>Ctrl</kbd> + <kbd>F</kbd> | Search Settings |
| <kbd>Ctrl</kbd> + <kbd>Z</kbd> / <kbd>Y</kbd> | Undo / redo |

Every key can be changed in **Settings → Keys**. If another mod already uses one of Nocten's defaults, Nocten moves its own key once, tells you in a toast and leaves it there.

## Privacy, accessibility, performance

Nocten sends **no telemetry** and makes no network connections. Echo and the seen-item history stay on your machine, and the history can be cleared in **Settings → Item lore**. It bundles no Mojang assets, and the interface sounds use vanilla sound events.

**Settings → Accessibility** has High contrast, Reduced motion, a four-step Menu size (Large by default, up to Extra large) and a switch for the red edges at low health. The first-run introduction works fully from the keyboard. Details: [docs/accessibility.md](docs/accessibility.md).

If a drawing routine fails repeatedly, Nocten turns that part off and the vanilla interface returns; it does not crash the game.

## Status

This is a first pre-release. It is tested in a real client on both Fabric versions with an automated game test, and the [status page](docs/status.md) lists exactly what was checked and what was not: sounds and animations have not been judged by ear, GPU cost has not been measured, and play on real servers and with other HUD mods is untested. Only Minecraft 26.4.1 and 26.3 are supported.

## More

[Development and tests](docs/development.md) · [Screenshots](docs/screenshots.md) · [Status](docs/status.md) · [LabyMod](docs/labymod.md) · [Accessibility](docs/accessibility.md) · [Sounds](docs/sounds.md) · [Changelog](docs/release/CHANGELOG.md)

## Licence

Code is licensed under [MIT](LICENSE). The bundled fonts (Space Grotesk, IBM Plex Sans Condensed and Grenze) are under the SIL Open Font License. All rights reserved for the [brand assets](brand/).

## Legal

NOT AN OFFICIAL MINECRAFT PRODUCT. NOT APPROVED BY OR ASSOCIATED WITH MOJANG OR MICROSOFT.
