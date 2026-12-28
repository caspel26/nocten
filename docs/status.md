# Status (2026-12-28)

In-game evidence exists only for Fabric 26.4.1 (client game test, real framebuffer captures in docs/assets/ingame). Mock and browser results are never in-game results.

| Area | State |
|---|---|
| core (Java 21, no MC deps) | Spring, HotbarLayout, LoreModel, SeenItems, SlotSwitchController, Themes, Settings (versioned, atomic), Nexus, Shift, StudioLayout, PrismOrder, EchoSessions. 23 JUnit tests pass (`./gradlew :core:test`). API in docs/core.md. |
| Fabric 26.4.1 | Verified in game: thread on the 360 gu grid from core HotbarLayout, nine slots with items scaled to 16 gu, diamond node on a critical spring, lore pennant (core LoreModel views: compact, footer, combat name-only, colours kept), vanilla status rows lifted to the design row height, XP stroke on the thread, theme level number. Vanilla hotbar, held-item tooltip, XP bar and level number are replaced. Settings load from `config/nocten.properties`. |
| Fabric 26.3 | Compiles and packages with the same code and its own `HudBridge`. Not launched. |
| Fabric settings | Verified in game: keyboard-first settings screen (key N, rebindable; Profile, Theme, Item lore, Lore time, Hotbar curve, Seen items, Reduced motion), persisted to `config/nocten.properties`. |
| Fabric gaps | no critical-health red borders (core Settings has no such field yet); offhand/armour/effects/compass/biome title not implemented; no seen-item persistence across sessions; UI text uses the vanilla font, not Grenze/Plex. |
| In-game screenshots | `./gradlew :fabric-26.4:runClientGameTest -Pnocten.eula=true` writes to `fabric/v26_4/build/run/clientGameTest/screenshots`. |
| LabyMod 4 | Separate LabyGradle build in `labymod/` (Neon agent). `./gradlew build` and `createReleaseJar` pass; HUD thread and lore widgets, settings category. Not launched in a LabyMod client; vanilla hotbar suppression not implemented. See docs/labymod.md. |
| Other modules UI (Studio, Theme, Nexus, Prism, Echo, menus) | Logic in core only; no Fabric screens yet. |
| PoCs (shared blur, Pennant shader, ribbon mesh, async luminance, MSDF) | Not started. |
| Design polish | Not started. Notes: settings mock shows an orphan "Default." help line and large empty areas. |
