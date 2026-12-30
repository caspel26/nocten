# Changelog

Nocten by Caspel. Written from `git log` (50 commits, 2026-12-28 to 2026-12-30) and docs/status.md. Nothing is published yet.

## 0.1.0 (first pre-release, not yet published)

Client-side only. Fabric on Minecraft 26.4.1 and 26.3. Current build version string: `0.1.0-dev`.

### What is in it

- **HUD**: a curved thread under the hotbar with a diamond that glides to your slot; three hotbar spacings (Compact, Comfortable by default, Airy); hearts, absorption and food drawn by Nocten; low-health warning (red edge, large number); XP along the thread; offhand and armour; compass and biome title; effect pills.
- **Signals**: world-aware accent, durability on the knot, damage flash and direction, hit feedback, rare-item glint, a marker where you died.
- **Item lore**: a pennant above the slot with the name and first lore line; hold Left Alt for the full text. Seen items are kept as bounded hashes and can be forgotten in Settings.
- **Shift** (profiles): Exploration and Combat switch automatically, manually or by server.
- **Themes**: five themes (Lilac Nights, Ember, Tide, Orchard, Paper) and a live editor with contrast checks; High contrast and Reduced motion.
- **HUD Studio, Nexus, Settings** (with search), a pause rail that keeps every vanilla button in reach, a first-run introduction.
- **Prism**: pick the pack that supplies blocks, items or sounds; apply a mix with a reload on Fabric.
- **Echo** (local session timeline) and **Pulse** (this changelog, read from the jar).
- **Minimap and waypoints**: loaded ground only, local waypoints, radar off by default.
- **Inventory**: the Nocten inventory and creative inventory skin.
- **Interface sounds**: quiet vanilla sound events, with a switch in Settings > Accessibility.

### Privacy

No telemetry and no network access. Settings, waypoints and Echo stay on your computer. A failed read never lets a later save overwrite your file; saves are atomic with timestamped backups.

### Verified and not verified

- Verified in game by the client game test on Fabric 26.4.1 and 26.3 (real framebuffer captures); the Java core has unit tests (`./gradlew :core:test` passes).
- LabyMod 4 (26.3): checked only in the dev client, not in a normal launcher profile, and not released with this version. Prism cannot apply mixes there.
- Not verified: sounds were never listened to (see docs/sounds.md), GPU time was never measured (CPU profile only), motion was reviewed from frozen test frames rather than watched live, multiplayer and mounts were not exercised on a real server.
- Known issues: Nexus can briefly select a hotbar slot for one tick before restoring it; the game test's signals check times out rarely (about 2 in 16 runs, cause unknown); waypoints of other dimensions are listed but not drawn on the map.
