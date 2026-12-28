# Status (2026-12-28)

Nothing has been verified in game yet. Mock and browser results are never in-game results.

| Area | State |
|---|---|
| core (Java 21, no MC deps) | Spring, HotbarLayout, LoreModel, SeenItems, SlotSwitchController, Themes, Settings (versioned, atomic), Nexus, Shift, StudioLayout, PrismOrder, EchoSessions. 23 JUnit tests pass (`./gradlew :core:test`). API in docs/core.md. |
| Fabric 26.4.1 / 26.3 | Compile and package. HUD slice: curved thread, nine slots, diamond node on a spring, lore pennant with fade, vanilla hotbar and item tooltip hidden. Drawn in GUI units, not yet wired to core layout/settings/themes. |
| In-game screenshots | Client game test written (`:fabric-XX:runClientGameTest -Pnocten.eula=true`), not yet run: it needs the user to accept the Minecraft EULA. |
| LabyMod 4 | Separate LabyGradle build in `labymod/` (Neon agent). `./gradlew build` and `createReleaseJar` pass; HUD thread and lore widgets, settings category. Not launched in a LabyMod client; vanilla hotbar suppression not implemented. See docs/labymod.md. |
| Other modules UI (Studio, Theme, Nexus, Prism, Echo, menus) | Logic in core only; no Fabric screens yet. |
| PoCs (shared blur, Pennant shader, ribbon mesh, async luminance, MSDF) | Not started. |
| Design polish | Not started. Notes: settings mock shows an orphan "Default." help line and large empty areas. |
