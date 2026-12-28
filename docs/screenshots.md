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
| `day-slot5-lore.png`, `day-slot9.png`, `day-slot1-switching.png` | HUD with Nocten hearts and food, pennant | ui/01 |
| `night-slot5-lore.png` | HUD at night | ui/01 |
| `combat-shift.png` | After a hit: Shift switched to Combat, compass hidden, pennant name only | ui/04 |
| `critical-health.png` | 5 HP: large number, red left thread, red edges, shaking hearts | DESIGN_SPEC |
| `absorption-poison.png` | Absorption row above, poison hearts, short effects beside the food | DESIGN_SPEC |
| `more-than-20hp.png` | 40 max health compacted to ten hearts with `31 / 40`, damage flash | DESIGN_SPEC |
| `pause-menu.png` | Pause rail, partial blur, Theme focused | ui/02 |
| `pause-social.png`, `pause-other-mods.png` | The two groups holding the other vanilla buttons | ui/02 |
| `pulse.png` | Pulse, what's new from the bundled changelog | ui/06 layout |
| `settings.png` | Settings, HUD, Hotbar curve focused | ui/08 |
| `settings-lore.png`, `settings-keys.png`, `settings-keys-listening.png`, `settings-accessibility.png`, `settings-server.png`, `settings-search.png` | Other categories, rebinding, search | ui/08 |
| `hub.png`, `hub-title.png`, `title.png` | Hub (N) and the title screen entry | ui/02 |
| `onboarding.png`, `onboarding-step2.png`, `onboarding-theme.png` | First-run card carousel | none |
| `studio.png`, `echo.png`, `nexus.png` | Other screens | none, ui/03 |
| `theme.png`, `theme-shape.png`, `theme-type.png`, `theme-motion.png` | Theme editor, each tab (Material / Shape / Type / Motion), Haunted Scythe preview, live contrast on the four scenes | ui/09 |
| `theme-custom.png` | Thread hue set to 300° by a real mouse click on the Hue track: the theme becomes Custom, HUD and thumbnails follow live | ui/09 |
| `theme-match.png` | "Match others to this hue" clicked: Selection, Glass and Shade take hue 300°, Danger keeps its own | ui/09 |
| `theme-custom-shape.png` | Shape tab: square slot and sharp corners (keyboard), drawn by the real HUD and pennant | ui/09 |
| `theme-custom-hud.png` | After Enter: the saved custom theme on the plain HUD (afterwards the test resets it with Reset theme) | ui/09 |
| `prism-world-meadow.png` | Test packs selected (Ember, Meadow, Quiet Rain, Softline): Meadow's checker grass, Softline's sword and potion | ui/07 |
| `prism.png` | Prism with those packs: columns, compatibility ("For 26.3"), resolution (16×, 32×), Sounds, Server pack Locked, previews from the real textures, Not in use with "needs newer than 26.4" | ui/07 |
| `prism-try.png`, `prism-kept.png` | Mouse pointing at the game's Blocks diamond (tried), then pressed (kept): "Reload to apply" | ui/07 |
| `prism-reloaded.png`, `prism-world-default-blocks.png` | After R (the client's real resource reload): Blocks come from the game again, the world grass is vanilla, items stay Softline | ui/07 |

Test packs are written by `fabric/common/gametest/.../TestPacks.java` into the run's `resourcepacks/` folder and are
selected only inside the test; at the end the test puts the original selection back and empties the Prism mix.
The test also asserts real left clicks (`InputConstants.MOUSE_BUTTON_LEFT`, SDL numbering on 26.x) on a pause-rail entry,
a Settings toggle and the Theme Tint slider, and that Esc reverts the Theme draft (`mouse-settings-toggle.png`,
`mouse-theme-slider.png` in the run folder).

## `docs/assets/ingame/resolutions/`

`<width>x<height>-s<gui scale>-{hud,pause,settings,hub}.png` for 1280x720 s2, 1920x1080 s3 and s2, 2560x1440 s4 and s3,
3440x1440 s3 and 854x480 s2.
