# Nocten

**Your world, in focus.**

A client-side HUD suite for Minecraft Java, by Caspel. A thin curved thread under the hotbar, a diamond that glides to your slot, and the information you need close to the item you hold, without covering the crosshair.

> NOT AN OFFICIAL MINECRAFT PRODUCT. NOT APPROVED BY OR ASSOCIATED WITH MOJANG OR MICROSOFT.

**Pre-release.** Expect rough edges and report them.

## What it does

- **HUD**: curved thread hotbar with a gliding diamond, three spacings, hearts and food drawn by Nocten, XP along the thread, a low-health warning, offhand and armour, compass and effect pills.
- **Item lore**: a pennant with the name and first lore line above the selected slot. Hold Left Alt for the full text.
- **Shift**: Exploration and Combat profiles that switch automatically, manually or by server.
- **Themes**: five themes and a live editor that checks contrast. High contrast and Reduced motion are built in.
- **HUD Studio, Nexus and Settings**: move widgets over the live world, run nine commands from your hotbar keys, search every setting.
- **Prism**: choose which resource pack supplies blocks, items or sounds, and apply the mix with a reload.
- **Minimap and waypoints**: shows only the ground your game has loaded; local waypoints; radar off by default.
- **Inventory**: a glass inventory card with your player under a night sky; vanilla clicks and shortcuts work as usual.
- **Echo and Pulse**: a local timeline of recent sessions, and the changelog read from the mod file.
- Quiet interface sounds using vanilla sound events, with a switch in Settings > Accessibility.

## Compatibility

| Minecraft Java | Loader | Needs |
|---|---|---|
| 26.4.1 | Fabric Loader 0.20.1 or newer | Fabric API, Java 25 |
| 26.3 | Fabric Loader 0.20.1 or newer | Fabric API, Java 25 |

Each Minecraft version has its own file; pick the one that matches. A LabyMod 4 addon exists in the source, but it has only been run in a development client (26.3), not in a normal LabyMod install, and it is not part of this release.

## Privacy

Nocten sends **no telemetry** and makes no network requests. It is client-side only, never rewrites your game config, and bundles no Mojang assets. Settings, waypoints and Echo sessions stay on your computer.

## Honest status

Both Fabric versions ran the mod's client game test with real in-game captures. Not yet verified: how the sounds sound, GPU cost, long multiplayer sessions, and the LabyMod addon outside a dev client. Use a separate profile and a disposable world first.

## Links

Source and docs: https://github.com/caspel26/nocten (code under MIT; brand assets all rights reserved; bundled fonts under the SIL Open Font License).
