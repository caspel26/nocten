package dev.caspel.nocten.labymod.core.listener;

import dev.caspel.nocten.labymod.core.NoctenAddon;
import net.labymod.api.event.Phase;
import net.labymod.api.event.Subscribe;
import net.labymod.api.event.client.entity.player.ClientHotbarSlotChangeEvent;
import net.labymod.api.event.client.entity.player.inventory.InventorySetSlotEvent;
import net.labymod.api.event.client.lifecycle.GameTickEvent;
import net.labymod.api.util.time.TimeUtil;

public final class NoctenStateListener {

  private final NoctenAddon addon;

  public NoctenStateListener(NoctenAddon addon) {
    this.addon = addon;
  }

  @Subscribe
  public void onGameTick(GameTickEvent event) {
    if (event.phase() != Phase.POST || !this.addon.configuration().enabled().get()) {
      return;
    }
    this.addon.hotbarState().syncFromPlayer(TimeUtil.getMillis());
  }

  @Subscribe
  public void onHotbarSlotChange(ClientHotbarSlotChangeEvent event) {
    if (!this.addon.configuration().enabled().get()) {
      return;
    }
    this.addon.hotbarState().onHotbarSlotChanged(event.toSlot(), TimeUtil.getMillis());
  }

  @Subscribe
  public void onInventorySetSlot(InventorySetSlotEvent event) {
    if (!this.addon.configuration().enabled().get()) {
      return;
    }
    this.addon.hotbarState().onInventorySlotSet(
        event.index(),
        event.itemStack(),
        TimeUtil.getMillis()
    );
  }
}
