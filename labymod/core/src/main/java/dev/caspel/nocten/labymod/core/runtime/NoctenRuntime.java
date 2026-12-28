package dev.caspel.nocten.labymod.core.runtime;

import net.labymod.api.reference.annotation.Referenceable;

/**
 * The full Nocten client (HUD in place of the vanilla hotbar, Nexus, Studio, Theme, Settings, Prism, Echo screens),
 * implemented per Minecraft version in game-runner. Versions without an implementation fall back to the
 * version-independent LabyMod HUD widgets.
 */
@Referenceable
public interface NoctenRuntime {

  void init();

  void setEnabled(boolean enabled);

  void tick();

  void openMenuFromSettings();

  void shutdown();
}
