# Compatibility (verified 2026-12-28)

| Target | Minecraft | Java | Loader / plugin | API | Status |
|---|---|---|---|---|---|
| Fabric | 26.4.1 | 25 | Loader 0.20.1, Loom 1.20-SNAPSHOT, Gradle 9.9.4 | Fabric API 0.170.1+26.4.1 | builds; the full Nocten client; client game test passes |
| Fabric | 26.3 | 25 | same | Fabric API 0.170.0+26.3 | builds; the full Nocten client; client game test passes |
| LabyMod 4 | 26.3 | 21 (addon compile) | LabyGradle 0.11.0 | addon template | builds; the same client code as Fabric, checked in the dev client only (docs/labymod.md); the template does not list 26.4 |

(The table was first written on 2026-12-28, when the Fabric modules drew a stub HUD and the addon had not been started;
the status column was brought up to date on 2027-01-01.)

Sources: piston-meta.mojang.com version manifest, meta.fabricmc.net, maven.fabricmc.net,
FabricMC/fabric-example-mod and fabric-docs (reference/26.3 vs latest), LabyMod/addon-template.
API difference found: the HUD callback takes `(GuiGraphicsExtractor, DeltaTracker)` on 26.3 and `(GuiGraphicsExtractor)` on 26.4.x. It is isolated in `HudBridge`.
