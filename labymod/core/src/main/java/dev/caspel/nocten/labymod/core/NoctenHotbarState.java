package dev.caspel.nocten.labymod.core;

import dev.caspel.nocten.core.HotbarLayout;
import dev.caspel.nocten.core.LoreModel;
import dev.caspel.nocten.core.SeenItems;
import dev.caspel.nocten.core.SlotSwitchController;
import java.util.List;
import net.labymod.api.Laby;
import net.labymod.api.client.entity.player.ClientPlayer;
import net.labymod.api.client.entity.player.Inventory;
import net.labymod.api.client.gui.screen.key.Key;
import net.labymod.api.client.world.item.ItemStack;
import net.labymod.api.util.time.TimeUtil;

/**
 * Bridges live LabyMod player inventory state into Nocten's pure-Java {@link SlotSwitchController}.
 */
public final class NoctenHotbarState {

  private static final int FADE_OUT_MS = 300;
  private static final LoreModel EDITOR_PREVIEW = LoreModel.parse(
      new LoreModel.Segment("Nocten Blade", 0xB9A0E7, true, false),
      List.of(
          List.of(
              new LoreModel.Segment("Damage: ", 0xA8A0B8, false, false),
              new LoreModel.Segment("+7 Attack", 0xF1E9FF, true, false)
          ),
          List.of(
              new LoreModel.Segment("Speed: ", 0xA8A0B8, false, false),
              new LoreModel.Segment("1.6", 0xF1E9FF, false, false)
          ),
          List.of(
              new LoreModel.Segment("Forged along the lilac thread", 0x9C8CC4, false, true)
          ),
          List.of(
              new LoreModel.Segment("Durability: ", 0xA8A0B8, false, false),
              new LoreModel.Segment("1561 / 1561", 0xE9E4F4, false, false)
          )
      )
  );

  private final NoctenConfiguration configuration;
  private final ItemStack[] cachedStacks = new ItemStack[HotbarLayout.SLOT_COUNT];
  private SlotSwitchController controller;
  private boolean initializedFromInventory;
  private long lastFrameNs;
  private long previewStartMs;
  private int previewLifetimeMs;

  public NoctenHotbarState(NoctenConfiguration configuration) {
    this.configuration = configuration;
    this.controller = this.createController(1);
    this.bindConfigurationListeners();
  }

  private void bindConfigurationListeners() {
    this.configuration.reducedMotion().addChangeListener(reduced ->
        this.controller.setReducedMotion(Boolean.TRUE.equals(reduced))
    );
    this.configuration.loreDurationMs().addChangeListener(duration -> this.rebuildController());
  }

  private SlotSwitchController createController(int initialSlot) {
    return new SlotSwitchController(
        initialSlot,
        this.configuration.durationPolicy(),
        new SeenItems(0),
        Boolean.TRUE.equals(this.configuration.reducedMotion().get())
    );
  }

  private void rebuildController() {
    int selected = this.controller != null ? this.controller.selectedSlot() : 1;
    SlotSwitchController rebuilt = this.createController(selected);
    long now = TimeUtil.getMillis();
    if (this.controller != null) {
      for (int slot = 1; slot <= HotbarLayout.SLOT_COUNT; slot++) {
        LoreModel existing = this.controller.item(slot);
        if (existing != null) {
          rebuilt.setItem(slot, existing, now);
        }
      }
      rebuilt.select(selected, now);
    }
    this.controller = rebuilt;
    this.recordPreviewWindow(now, rebuilt.visibleItem(now), rebuilt.changedLine(now) != null);
  }

  public void syncFromPlayer(long nowMs) {
    ClientPlayer player = Laby.labyAPI().minecraft().getClientPlayer();
    if (player == null) {
      this.resetPlayerCache();
      return;
    }

    Inventory inventory = player.inventory();
    if (inventory == null) {
      this.resetPlayerCache();
      return;
    }

    for (int i = 0; i < HotbarLayout.SLOT_COUNT; i++) {
      this.updateSlotFromStack(i, inventory.itemStackAt(i), nowMs);
    }

    int selectedIndex = Math.clamp(inventory.getSelectedIndex(), 0, HotbarLayout.SLOT_COUNT - 1);
    int selectedSlot = selectedIndex + 1;
    if (!this.initializedFromInventory) {
      this.initializedFromInventory = true;
      this.controller = this.createController(selectedSlot);
      for (int i = 0; i < HotbarLayout.SLOT_COUNT; i++) {
        ItemStack stack = this.cachedStacks[i];
        if (stack != null) {
          this.controller.setItem(i + 1, LoreComponentMapper.fromItemStack(stack), nowMs);
        }
      }
      this.controller.select(selectedSlot, nowMs);
      this.recordPreviewWindow(nowMs, this.controller.visibleItem(nowMs), false);
    } else if (this.controller.selectedSlot() != selectedSlot) {
      this.controller.select(selectedSlot, nowMs);
      this.recordPreviewWindow(nowMs, this.controller.visibleItem(nowMs), false);
    }
  }

  public void onHotbarSlotChanged(int toSlotIndex, long nowMs) {
    if (toSlotIndex < 0 || toSlotIndex >= HotbarLayout.SLOT_COUNT) {
      return;
    }
    int slot = toSlotIndex + 1;
    if (this.controller.selectedSlot() != slot) {
      this.controller.select(slot, nowMs);
      this.recordPreviewWindow(nowMs, this.controller.visibleItem(nowMs), false);
    }
  }

  public void onInventorySlotSet(int slotIndex, ItemStack stack, long nowMs) {
    if (slotIndex < 0 || slotIndex >= HotbarLayout.SLOT_COUNT) {
      return;
    }
    this.updateSlotFromStack(slotIndex, stack, nowMs);
  }

  private void updateSlotFromStack(int slotIndex, ItemStack stack, long nowMs) {
    ItemStack normalized = (stack == null || stack.isAir() || stack.getSize() <= 0) ? null : stack;
    ItemStack previous = this.cachedStacks[slotIndex];
    if (normalized == null && previous == null) {
      return;
    }
    if (normalized != null && previous != null && ItemStack.matches(previous, normalized)) {
      return;
    }

    boolean sameItemKind = normalized != null && previous != null
        && ItemStack.isSameItem(previous, normalized);
    this.cachedStacks[slotIndex] = normalized != null ? normalized.copy() : null;

    int slot = slotIndex + 1;
    LoreModel model = LoreComponentMapper.fromItemStack(normalized);
    if (sameItemKind) {
      this.controller.updateItem(slot, model, nowMs);
      if (slot == this.controller.selectedSlot()) {
        this.recordPreviewWindow(
            nowMs,
            this.controller.visibleItem(nowMs),
            this.controller.changedLine(nowMs) != null
        );
      }
    } else {
      this.controller.setItem(slot, model, nowMs);
      if (slot == this.controller.selectedSlot()) {
        this.recordPreviewWindow(nowMs, this.controller.visibleItem(nowMs), false);
      }
    }
  }

  private void recordPreviewWindow(long nowMs, LoreModel item, boolean isLineUpdate) {
    this.previewStartMs = nowMs;
    if (item == null) {
      this.previewLifetimeMs = 0;
    } else if (isLineUpdate) {
      this.previewLifetimeMs = SlotSwitchController.UPDATE_MS;
    } else {
      long chars = this.controller.nameOnly() ? item.nameCharacters() : item.characters();
      this.previewLifetimeMs = this.configuration.durationPolicy().milliseconds(chars);
    }
  }

  private void resetPlayerCache() {
    if (!this.initializedFromInventory) {
      return;
    }
    this.initializedFromInventory = false;
    for (int i = 0; i < HotbarLayout.SLOT_COUNT; i++) {
      this.cachedStacks[i] = null;
      this.controller.setItem(i + 1, null, TimeUtil.getMillis());
    }
    this.previewLifetimeMs = 0;
  }

  public void stepFrame() {
    long nowNs = TimeUtil.getNanoTime();
    if (this.lastFrameNs != 0L) {
      double dt = Math.min(0.1, Math.max(0.0, (nowNs - this.lastFrameNs) / 1_000_000_000.0));
      this.controller.step(dt);
    }
    this.lastFrameNs = nowNs;
  }

  public SlotSwitchController controller() {
    return this.controller;
  }

  public ItemStack slotStack(int slot1Based) {
    int index = slot1Based - 1;
    if (index < 0 || index >= HotbarLayout.SLOT_COUNT) {
      return null;
    }
    return this.cachedStacks[index];
  }

  public boolean hasVisibleLore(long nowMs) {
    return this.controller.visibleItem(nowMs) != null;
  }

  public float loreFadeAlpha(long nowMs, boolean reducedMotion) {
    if (this.controller.visibleItem(nowMs) == null || this.previewLifetimeMs <= 0) {
      return 0.0F;
    }
    if (reducedMotion) {
      return 1.0F;
    }
    long remaining = (this.previewStartMs + this.previewLifetimeMs) - nowMs;
    if (remaining >= FADE_OUT_MS) {
      return 1.0F;
    }
    return Math.clamp(remaining / (float) FADE_OUT_MS, 0.0F, 1.0F);
  }

  public boolean isAltHeld() {
    return Key.L_ALT.isPressed() || Key.R_ALT.isPressed();
  }

  public LoreModel editorPreviewModel() {
    return EDITOR_PREVIEW;
  }
}
