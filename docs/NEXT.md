# Next

Open work, most valuable first. Nothing here is claimed as done; see docs/status.md for what is verified.

1. **Staggered entrance** on Theme, Prism and HUD Studio (Pulse, Echo and the introduction already have it).
2. **Hotbar thread anti-aliasing**: the thread and node edges are still drawn from quads.
3. **Minimap**: waypoints of other dimensions are not shown on the map (could be converted for Overworld/Nether); End: outer islands and chorus plants unchecked; very steep mines still read as wall.
4. **Inventory**: re-lay-out widgets of other mods (they keep their vanilla position); the close fade veils item icons instead of fading them (the item API takes no alpha); the recipe book's own ghost-recipe tooltips are vanilla's and not repositioned.
5. **Signals test**: the hit check is exact again; the rare timeout (2 in about 16 runs, two different server states) is instrumented but its cause is still unknown (docs/status.md, 2026-12-30).
6. **LabyMod**: only the 26.3 dev client was looked at (docs/labymod.md); the packaged addon in a normal launcher profile is unverified.
7. **Sounds were never listened to; GPU time was never measured** (CPU profile only, see docs/status.md).
8. From the art critique: glass depth on panels, a richer README hero scene, grouping of the pause rail entries, thread presence in Inventory and Settings.
9. **Sound levels**: balanced on the RMS numbers in `docs/sounds.md` (every sound now plays at -44.6 to -53.8 dBFS, the APPLY shimmer layer at -63). Computed, not heard: listen, and retune the event volumes in `Fx.sound` by ear.
