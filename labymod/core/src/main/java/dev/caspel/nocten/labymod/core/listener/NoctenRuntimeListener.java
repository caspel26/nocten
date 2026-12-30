package dev.caspel.nocten.labymod.core.listener;

import dev.caspel.nocten.labymod.core.NoctenAddon;
import dev.caspel.nocten.labymod.core.runtime.NoctenRuntime;
import net.labymod.api.event.Phase;
import net.labymod.api.event.Subscribe;
import net.labymod.api.event.client.lifecycle.ShutdownEvent;
import net.labymod.api.event.client.lifecycle.GameTickEvent;

/** Drives the full Nocten client: client tick (keys, Nexus, Shift, Echo, first-join welcome) and shutdown. */
public final class NoctenRuntimeListener {

  private final NoctenAddon addon;

  public NoctenRuntimeListener(NoctenAddon addon) {
    this.addon = addon;
  }

  @Subscribe
  public void onGameTick(GameTickEvent event) {
    NoctenRuntime runtime = this.addon.runtime();
    if (event.phase() == Phase.POST && runtime != null) {
      runtime.tick();
      this.addon.syncReplacedLabyModWidgets();
    }
  }

  @Subscribe
  public void onShutdown(ShutdownEvent event) {
    NoctenRuntime runtime = this.addon.runtime();
    if (runtime != null) {
      runtime.shutdown();
    }
  }
}
