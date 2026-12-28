# Next
Env: `export JAVA_HOME=~/.local/jdk/jdk-25.0.5.1+2; export PATH=$JAVA_HOME/bin:$PATH`
1. Run `./gradlew :fabric-26.4:runClientGameTest -Pnocten.eula=true`, look at the real screenshots, fix the HUD.
2. Wire Fabric HUD to core (HotbarLayout, SlotSwitchController, LoreModel, Settings, Themes).
3. Fabric screens: settings, Studio, Theme, Nexus, Prism, Echo; keybinds.
4. labymod/: separate LabyGradle build (see docs/compatibility.md).
5. PoCs from product/TECH_NOTES.md in disabled-by-default branches.
