# Next

Open work, most valuable first. Nothing here is claimed as done; see docs/status.md for what is verified.

1. **Staggered entrance** on Theme, Prism and HUD Studio (Pulse, Echo and the introduction already have it).
2. **Hotbar thread anti-aliasing**: the thread and node edges are still drawn from quads.
3. **Minimap**: waypoints of other dimensions are not shown on the map (could be converted for Overworld/Nether); cave mode needs 8 blocks of roof.
4. **Inventory**: re-lay-out widgets of other mods (they keep their vanilla position), fade the item icons on close, extras in the creative inventory tab.
5. **Signals test**: the hit check is exact again; the rare timeout (2 in about 16 runs, two different server states) is instrumented but its cause is still unknown (docs/status.md, 2026-12-30).
6. **LabyMod**: only the 26.3 dev client was looked at (docs/labymod.md); the packaged addon in a normal launcher profile is unverified.
7. **Sounds were never listened to; GPU time was never measured** (CPU profile only, see docs/status.md).
8. From the review: mouse-bound keys in the introduction, seen items when Shift changes profile, `finishClose` screen check, per-pack Prism scan errors, lazy config paths on LabyMod.
9. From the art critique: glass depth on panels, a richer README hero scene, grouping of the pause rail entries, thread presence in Inventory and Settings.
10. **Sound levels**: measured in `docs/sounds.md`, OPEN, BACK and the APPLY chime are 22 to 29 dB below CLICK by RMS. Listen, then raise the event volumes in `Fx.sound` if they are too quiet.
