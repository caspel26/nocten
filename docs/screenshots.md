# In-game screenshots

Only real captures from a running Minecraft client are used as evidence. `ui/*.png` are design mockups.

```sh
export JAVA_HOME=~/.local/jdk/jdk-25.0.5.1+2 PATH=$JAVA_HOME/bin:$PATH
./gradlew :fabric-26.4:runClientGameTest -Pnocten.eula=true
```
`-Pnocten.eula=true` means you accept the Minecraft EULA (https://www.minecraft.net/eula). It opens a real game window,
creates a throwaway singleplayer world under `fabric/v26_4/build/run/` and saves PNGs from the client framebuffer.
