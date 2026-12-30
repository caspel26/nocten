# Release checklist, first pre-release

Nothing here has been done. Nothing was published, tagged, version-bumped or uploaded while preparing these files.

## Decide first

- [ ] Version string. The build says `0.1.0-dev` (`nocten_version` in gradle.properties). Pulse strips the part after `-` and reads the `## 0.1.0` section of the changelog, so `0.1.0-beta.1` or similar works without touching the changelog. The jar names, `fabric.mod.json` and the bundled core jar follow the property.
- [ ] Final text for the project pages (docs/release/modrinth.md, curseforge.md) and the changelog (CHANGELOG.md).

## Build

```sh
export JAVA_HOME=$(echo ~/.local/jdk/jdk-25*)
export PATH=$JAVA_HOME/bin:$PATH
./gradlew :core:test :fabric-26.4:build :fabric-26.3:build
```

Optional but the only in-game evidence (needs you to accept the Minecraft EULA, `-Pnocten.eula=true`):

```sh
./gradlew :fabric-26.4:runClientGameTest -Pnocten.eula=true
./gradlew :fabric-26.3:runClientGameTest -Pnocten.eula=true
```

## Files to upload

Names from the last local build (version `0.1.0-dev`; they change with `nocten_version`):

| File | Minecraft | Notes |
|---|---|---|
| `fabric/v26_4/build/libs/fabric-26.4-0.1.0-dev.jar` | 26.4.1 | upload this one |
| `fabric/v26_3/build/libs/fabric-26.3-0.1.0-dev.jar` | 26.3 | upload this one |
| `fabric/v26_4/build/libs/fabric-26.4-0.1.0-dev-sources.jar` | | do not upload as the mod file |
| `fabric/v26_3/build/libs/fabric-26.3-0.1.0-dev-sources.jar` | | do not upload as the mod file |

Each jar declares `minecraft: ~26.4.1` or `~26.3`, `fabricloader >= 0.20.1`, `java >= 25` and `fabric-api *`, and nests the core jar. Loader and Fabric API versions to name on the pages: Loader 0.20.1+, Fabric API `0.170.1+26.4.1` and `0.170.0+26.3`.

- [ ] Check the jar names and fabric.mod.json: `unzip -p <jar> fabric.mod.json`.
- [ ] Record SHA-256 of each uploaded jar (`sha256sum`) in the release notes.
- [ ] Install both jars in a clean profile with Fabric API and launch once each.

## Licences

- Code: MIT (`LICENSE`). The jar declares `"license": "MIT"`.
- Fonts: Space Grotesk, IBM Plex Sans Condensed and Grenze are under the SIL Open Font License. The texts are in `fabric/common/resources/licenses/` (`OFL-SpaceGrotesk.txt`, `OFL-IBMPlexSansCondensed.txt`, `OFL-Grenze.txt`) and are inside both jars under `licenses/` (checked). Keep them in the jar and link them on the project pages.
- Brand assets in `brand/` are all rights reserved (README). They are not in the jars. Banner and icon images for the project pages (`brand/applications/modrinth.*`, `curseforge.*`, `project-banner.*`) are yours to upload by hand.
- No Mojang assets are bundled; the interface sounds use vanilla sound events and ship no audio file (docs/sounds.md).
- The legal line must appear on both pages: NOT AN OFFICIAL MINECRAFT PRODUCT. NOT APPROVED BY OR ASSOCIATED WITH MOJANG OR MICROSOFT.

## Unverified, say so on the page

- Sounds: never listened to; levels only measured (docs/sounds.md).
- GPU cost: never measured; CPU profile only.
- LabyMod: dev client on 26.3 only; the packaged addon in a normal profile is unverified and is not part of this release. Do not list LabyMod as supported.
- Multiplayer on real servers, mounts, long sessions, other mods that draw on the HUD or inventory.
- Hotbar anti-aliasing, entrance animations watched live (only frozen frames were reviewed).
- Known: Nexus can select a hotbar slot for one tick; the game test's signals check rarely times out.
- Fabric 26.4.1 and 26.3 are the only supported versions; other versions are untested.

## Before pressing publish (yours to do)

- [ ] Final `git status` clean, tag chosen, `git tag` and push yourself.
- [ ] Project pages created on Modrinth and CurseForge, text from docs/release, screenshots from docs/assets/ingame (real captures).
- [ ] Mark the files as pre-release / beta.
- [ ] Re-read both pages for claims not backed by docs/status.md.
