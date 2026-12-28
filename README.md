<p align="center"><img src="brand/applications/project-banner.png" alt="Nocten" width="720"></p>

<h3 align="center">Your world, in focus.</h3>

<p align="center">A client-side HUD suite for Minecraft Java. Fabric and LabyMod 4.<br>
<b>Early development: no release exists yet.</b></p>

---

## What it is
Nocten replaces the hotbar area with a curved thread, a diamond selection node and a short-lived item
lore pennant that keeps the crosshair free. It is a mod, not a resource pack.

## Status
| Target | Minecraft | State |
|---|---|---|
| Fabric | 26.4.1 | builds, stub HUD only |
| Fabric | 26.3 | builds, stub HUD only |
| LabyMod 4 | up to 26.3 | not started |

Versions and sources: [docs/compatibility.md](docs/compatibility.md). Progress: [docs/status.md](docs/status.md).

## Build
Requires Java 25.
```sh
./gradlew :core:test :fabric-26.4:build :fabric-26.3:build
./gradlew :fabric-26.4:runClient
```

## Design
Brand assets are in [`brand/`](brand), mockups in [`ui/`](ui). The mockups are design references, not in-game screenshots.

## Legal
NOT AN OFFICIAL MINECRAFT PRODUCT. NOT APPROVED BY OR ASSOCIATED WITH MOJANG OR MICROSOFT.
Code is MIT. Brand assets (`brand/`) are all rights reserved. The name has not been checked for conflicts.
