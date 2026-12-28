# Nocten for LabyMod 4

Standalone LabyGradle addon project in [`labymod/`](../labymod/), based on `LabyMod/addon-template`.

> **Verification status:** Verified by compilation (`./gradlew build`) and local release packaging (`./gradlew createReleaseJar`) only. **Nothing has been verified in game yet.** Visual appearance, Widget Editor behavior, item tooltip extraction, and runtime event firing have not been tested inside a live Minecraft / LabyMod 4 client.

## Toolchain and Compatibility

| Item | Value |
| --- | --- |
| Addon namespace / name / author | `nocten` / `Nocten` / `Caspel` |
| Main class | `dev.caspel.nocten.labymod.core.NoctenAddon` |
| Gradle plugin | `net.labymod.labygradle.settings` `0.11.0` |
| Gradle wrapper | `9.7.1` (`labymod/gradlew`) |
| Build JDK | Java 25 (`$HOME/.local/jdk/jdk-25.0.5.1+2`) |
| Compiled bytecode target | Java 21 (`sourceCompatibility = targetCompatibility = VERSION_21`, classfile major version 65) |
| Resolved LabyMod 4 API | `net.labymod.labymod4:api:51.7-internal-ff02b0f3` (`requiredLabyModBuild: 3837`) |
| Registered Minecraft versions | `1.8.9` through `26.3` (from `LabyMod/addon-template`; `26.4` is not listed by the template) |
| Version-dependent code / Mixins | None currently (`compatibleMinecraftVersions: "*"`, `permissions: []`) |

### Build commands

```bash
export JAVA_HOME="$HOME/.local/jdk/jdk-25.0.5.1+2"
export PATH="$JAVA_HOME/bin:$PATH"
cd labymod
./gradlew build
./gradlew createReleaseJar   # optional local release bundle: labymod/build/libs/nocten-release.jar
```

Note on clean builds: run `./gradlew clean` and `./gradlew build` as two separate commands. In LabyGradle 0.11.0, running `clean build` in a single Gradle invocation deletes project metadata written during configuration before `:core:compileJava` runs.

## Shared `dev.caspel.nocten.core` Reuse

The LabyMod addon reuses the pure-Java core from `../core` (`dev.caspel.nocten.core`) **without forking source files into `labymod/core/src` and without modifying `../core`**:

- **Why not `includeBuild` or a sibling Gradle project dependency?**
  1. `../core/build.gradle` is not a standalone Gradle build (it has no `settings.gradle` and reads `junit_version` from the root Fabric/Loom build's `gradle.properties`).
  2. Including the root build (`..`) would couple `labymod/` to Fabric Loom `1.20-SNAPSHOT` and Gradle `9.9.4`.
  3. LabyGradle packages `:api`, `:core`, and `:game-runner` into the addon JAR while expecting external dependencies to be published Maven artifacts declared via `addonMavenDependency`.
- **How it works (`syncNoctenCore`):**
  `labymod/core/build.gradle.kts` defines a Gradle `Sync` task `syncNoctenCore` that copies the six pure-Java core files used by the addon from `../core/src/main/java` into `labymod/core/build/generated/sources/noctenCore/java` (a gitignored build directory) and registers that task output on `:core`'s `main` Java source set:
  - `HotbarLayout.java`
  - `LoreModel.java`
  - `SeenItems.java`
  - `SlotSwitchController.java`
  - `Spring.java`
  - `Themes.java`
- Unused core files such as `Settings.java` (which uses `java.nio.file.Files`) are intentionally excluded because LabyMod manages configuration via `AddonConfig`; excluding them keeps LabyGradle's static permission scanner clean (`"permissions": []` in `addon.json` instead of triggering `file_system`).

## Addon Components and Verified LabyMod 4 APIs

All LabyMod APIs used were verified against the resolved `net.labymod.labymod4:api` JAR (`51.7-internal-ff02b0f3`) and `LabyMod/labymod4-api-wiki`.

### Settings Category (`NoctenConfiguration`)

Registered via `LabyAddon#registerSettingCategory()` (`@ConfigName("settings")`):

- **Enabled** (`@SwitchSetting`, `ConfigProperty<Boolean>`, default `true`)
- **Curvature** (`@SliderSetting(min = 0.0F, max = 1.6F, steps = 0.05F)`, `ConfigProperty<Float>`, default `1.0F`)
- **Lore Mode** (`@DropdownSetting`, `ConfigProperty<LoreModel.Mode>`, default `COMPACT`: Compact, Expanded, Original, Structured, Disabled)
- **Lore Duration (ms)** (`@SliderSetting(min = 500, max = 6000, steps = 100)`, `ConfigProperty<Integer>`, default `4000`, configures `LoreModel.DurationPolicy`)
- **Reduced Motion** (`@SwitchSetting`, `ConfigProperty<Boolean>`, default `false`)

Translations live in `labymod/core/src/main/resources/assets/nocten/i18n/en_us.json`.

### Shared State (`NoctenHotbarState`, `LoreComponentMapper`, `NoctenStateListener`)

- Subscribes to `GameTickEvent` (`Phase.POST`), `ClientHotbarSlotChangeEvent`, and `InventorySetSlotEvent`.
- Reads `ClientPlayer#inventory()` (`Inventory#getSelectedIndex()` and `Inventory#itemStackAt(0..8)`), caches per-slot `ItemStack` snapshots using `ItemStack.matches(...)` / `ItemStack.isSameItem(...)`, and feeds `SlotSwitchController`.
- Converts LabyMod `Component` trees into `LoreModel.Segment` runs via `ComponentFlattener.BASIC` while preserving inherited RGB color, bold, and italic decorations.
- Steps `SlotSwitchController` smoothly per frame with `TimeUtil.getNanoTime()` (clamped `dt <= 0.1s`) and updates `reducedMotion` / `loreDurationMs` live via `ConfigProperty#addChangeListener(...)`.

### HUD Widgets (category `HudWidgetCategory("nocten")`)

1. **`NoctenHotbarHudWidget` (`nocten_hotbar`, extends `SimpleHudWidget<HudWidgetConfig>`):**
   - Renders the hyperbolic curved thread using `HotbarLayout#base(double)` via `ScreenCanvas#submitLine(...)` with edge alpha fade, shadow under-stroke, and a peak bump under the spring selection node.
   - Renders 9 curved slot seats (`HotbarLayout.slotX(1..9)` / `slotY`) using `ScreenCanvas#submitRelativeRoundedRect(...)` and draws live hotbar `ItemStack`s via `ScreenCanvas#submitItem(stack, x, y, true)` (with stack count and durability decorations).
   - Renders a translucent arrival seat marker when `SlotSwitchController#arrivalSeatOpacity() > 0`, and draws the spring-animated selection diamond around `SlotSwitchController#nodeX()` in the `Themes.DEFAULT` (Lilac Nights) palette.
   - In LabyMod's Widget Editor (`isEditorContext == true`), renders styled placeholder slot markers with slot 5 selected so the curved thread and diamond remain visible while positioning.

2. **`NoctenLoreHudWidget` (`nocten_lore`, extends `SimpleHudWidget<HudWidgetConfig>`):**
   - Renders a rounded dark glass pennant card (`ScreenCanvas#submitRelativeRoundedRect(...)`) with a leading-edge accent bar positioned by `LoreModel.View#direction()`.
   - Uses `SlotSwitchController` (`visibleItem`, `changedLine`, `linesReady`, `nameOnly`) and `LoreModel#view(...)` to render item name, lore rows, single-line update previews, two-column key/value alignment in `STRUCTURED` mode, WCAG 5.2:1 contrast lifting via `LoreModel.lift(...)`, Alt-held expansion (`Key.L_ALT` / `Key.R_ALT`), `"Alt · N more"` footer hints, and 300 ms fade-out (disabled under `reducedMotion`).
   - In LabyMod's Widget Editor (`isEditorContext == true`), renders a deterministic sample `LoreModel` card (or a small disabled placeholder when `loreMode == DISABLED`) so changing `loreMode` updates the preview immediately.

## Known Limits, Stubs, and What Could Not Be Verified

1. **Not verified in game (critical limit):**
   - Neither a live LabyMod 4 client nor Minecraft `runClient` was launched.
   - Visual proportions, `ScreenCanvas#submitLine` thickness/anti-aliasing, `RoundedData` border appearance, `ScreenCanvas#submitItem` layering relative to the diamond outline, `Icon.svg` loading in the Widget Editor, and actual in-game `ClientHotbarSlotChangeEvent` / `InventorySetSlotEvent` ordering are **unverified in game**.
2. **Vanilla hotbar and held-item tooltip are NOT hidden:**
   - LabyMod 4's version-independent API does not expose a cancellable vanilla hotbar render event, and `SelectedItemNameRenderEvent` is not cancellable.
   - Consequently, the Nocten widgets currently render as draggable LabyMod HUD widgets alongside vanilla's hotbar unless the user hides/moves them or version-dependent Mixins are later added under `labymod/game-runner/`.
3. **Lore line availability depends on LabyMod's per-version `ItemStack#getTooltipLines(boolean)` implementation:**
   - On `net.labymod.api.client.world.item.ItemStack`, `getTooltipLines(boolean)` has a default method returning an empty list unless overridden by LabyMod's version bridge.
   - If a given Minecraft version returns empty tooltip lines, `LoreComponentMapper` falls back to `ItemStack#getDisplayName()` (so only the item name renders, with no lore lines). This behavior has not been verified across versions in game.
4. **Widget-local layout rather than full-screen 360 gu grid:**
   - `NoctenHotbarHudWidget` maps `HotbarLayout` (`PITCH = 24 gu`) to a 20 px slot pitch inside a draggable `224 px`-wide HUD widget so it works naturally with LabyMod's Widget Editor positioning and built-in widget scale slider, rather than pinning to screen-bottom 360 gu coordinates.
5. **Features from `core` / Fabric design not yet wired in LabyMod (stubs / omitted):**
   - **Theme selection:** Uses `Themes.DEFAULT` (Lilac Nights) only; no theme dropdown yet.
   - **Combat state & Alt-scroll:** Passes `combat = false` and `scroll = 0` to `LoreModel#view(...)` (holding Alt expands Compact lore, but scroll-wheel paging is not wired).
   - **Seen-items LRU:** `SlotSwitchController` is initialized with `new SeenItems(0)` (disabled).
   - **Original font flag:** `LoreModel.Mode.ORIGINAL` renders all lines, but LabyMod's `RenderableComponent` uses the active LabyMod text renderer rather than explicitly forcing a separate Minecraft resource-pack font.
   - **Other Nocten HUD & UI modules:** Hearts/food/XP rows along the curve, Nexus, Shift, Studio, Prism, and Echo screens are not implemented in the LabyMod addon.
   - **Minecraft 26.4:** Not included because `LabyMod/addon-template` (LabyGradle `0.11.0`) lists Minecraft versions up to `26.3`.
