# In-game screenshots

Only real captures from a running Minecraft client are used as evidence. `ui/*.png` are design mockups.

```sh
export JAVA_HOME=~/.local/jdk/jdk-25.0.5.1+2 PATH=$JAVA_HOME/bin:$PATH
./gradlew :fabric-26.4:runClientGameTest -Pnocten.eula=true
```
`-Pnocten.eula=true` means you accept the Minecraft EULA (https://www.minecraft.net/eula). It opens a real game window,
creates a throwaway singleplayer world under `fabric/v26_4/build/run/` and saves PNGs from the client framebuffer.

The same test runs on 26.3 with `:fabric-26.3:runClientGameTest`.

## Captures in `docs/assets/ingame/` (Minecraft 26.4.1, 1920×1080, GUI scale 3)

| File | What it shows | Design reference |
|---|---|---|
| `pause.png` | Pause menu as the Nocten rail, Theme focused | `ui/02-pause.png` |
| `hub.png` | Nocten menu opened with N in game | `ui/02-pause.png` |
| `title.png` | Branded Nocten entry on the title screen | none |
| `settings.png` | Settings, HUD category | `ui/08-settings.png` |
| `theme.png` | Theme editor with role diamonds, inspector and scene thumbnails | `ui/09-theme.png` |
| `prism.png` | Prism: which pack wins per kind of asset (vanilla + mods only in the test world) | `ui/07-prism.png` |
| `echo.png` | Echo sessions on a thread (two zero-length test sessions) | `ui/06-pulse.png` layout |
| `onboarding.png` | First-run welcome with three glass cards and a theme picker | none |
| `studio.png` | HUD Studio on the live world | none |
| `nexus.png` | Nexus open: module icons in the hotbar, panel above | `ui/03-nexus.png` |
| `day-slot5-lore.png`, `day-slot9.png`, `night-slot5.png` | HUD with the compact pennant | `ui/01-hud-exploration.png` |
| `critical-health.png` | Low health: red edges, red left thread, large number | `ui/04-hud-combat.png` |

The test also saves states that are not copied here (settings search, lore category, Tide preview, Theme Shape tab,
Ember picked in onboarding, Nexus after scrolling, the title-screen hub).
