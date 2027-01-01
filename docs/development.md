# Development

## Layout

| Path | Purpose |
| --- | --- |
| [core/](../core/) | Java 21 layout, lore, profiles and state, with no Minecraft dependencies |
| [fabric/common/](../fabric/common/) | Shared client screens, rendering, resources and game tests |
| [fabric/v26_4/](../fabric/v26_4/) · [fabric/v26_3/](../fabric/v26_3/) | Version-specific bridges (screens, mixins) |
| [labymod/](../labymod/) | Separate LabyGradle build; the shared client code is synced in at build time |
| [brand/](../brand/) · [product/](../product/) · [ui/](../ui/) | Identity, specifications and design references (a subset, see [ui/README.md](../ui/README.md)) |

## Build and test

Install JDK 25 and point `JAVA_HOME` at it. Both builds ship a Gradle wrapper.

```sh
./gradlew :core:test :fabric-26.4:build :fabric-26.3:build
./gradlew :fabric-26.4:runClient          # or :fabric-26.3:runClient
```

The client game test starts a real Minecraft client, drives the screens and takes the captures described in [screenshots.md](screenshots.md). It needs you to accept the Minecraft EULA (`-Pnocten.eula=true`) and takes about 15 minutes per version.

```sh
./gradlew :fabric-26.4:runClientGameTest -Pnocten.eula=true
./gradlew :fabric-26.3:runClientGameTest -Pnocten.eula=true
```

Run one game test at a time. To run a single scenario, create an empty marker file such as `fabric/v26_4/build/nocten-settings-only` before the run and remove it afterwards.

## LabyMod 4

```sh
cd labymod
./gradlew build
./gradlew createReleaseJar
./gradlew :game-runner:client_v26.3
```

The packaged addon is `labymod/build/libs/nocten-release.jar`. See [labymod.md](labymod.md) for what has and has not been checked.

## Conventions

- Shared client code in `fabric/common/client` has no Fabric-specific imports and no `@Accessor` or `@Invoker` interfaces (LabyMod's annotation processor rejects them).
- Optional mixin injections use `require = 0` and `expect = 0`, so a dropped injection leaves the screen vanilla.
- Sample items in captures are vanilla items with vanilla enchantments.

## Reporting a visual bug

Include the loader, Minecraft version, resolution, GUI scale, active packs and steps to reproduce it. Attach a real capture and say which checks you ran.
