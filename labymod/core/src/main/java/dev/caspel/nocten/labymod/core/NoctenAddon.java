package dev.caspel.nocten.labymod.core;

import dev.caspel.nocten.labymod.core.generated.DefaultReferenceStorage;
import dev.caspel.nocten.labymod.core.hud.NoctenHotbarHudWidget;
import dev.caspel.nocten.labymod.core.hud.NoctenLoreHudWidget;
import dev.caspel.nocten.labymod.core.listener.NoctenRuntimeListener;
import dev.caspel.nocten.labymod.core.listener.NoctenStateListener;
import dev.caspel.nocten.labymod.core.runtime.NoctenRuntime;
import net.labymod.api.addon.LabyAddon;
import net.labymod.api.client.gui.hud.HudWidgetRegistry;
import net.labymod.api.client.gui.hud.binding.category.HudWidgetCategory;
import net.labymod.api.client.gui.hud.hudwidget.HudWidget;
import net.labymod.api.models.addon.annotation.AddonMain;

@AddonMain
public class NoctenAddon extends LabyAddon<NoctenConfiguration> {

  private static NoctenAddon instance;

  private HudWidgetCategory widgetCategory;
  private NoctenHotbarState hotbarState;
  private NoctenRuntime runtime;

  public static NoctenAddon instance() {
    return instance;
  }

  @Override
  protected void enable() {
    instance = this;
    this.registerSettingCategory();

    // Full Nocten client for this Minecraft version, if game-runner provides one (26.3).
    this.runtime = ((DefaultReferenceStorage) this.referenceStorageAccessor()).noctenRuntime();
    if (this.runtime != null) {
      this.runtime.init();
      this.runtime.setEnabled(this.configuration().enabled().get());
      this.configuration().enabled().addChangeListener(on -> {
        this.runtime.setEnabled(Boolean.TRUE.equals(on));
        this.widgetsSynced = false; // hide or restore LabyMod's equipment widgets on the next tick
      });
      this.registerListener(new NoctenRuntimeListener(this));
    }

    // Version-independent HUD widgets: the fallback on versions without the full client.
    this.hotbarState = new NoctenHotbarState(this.configuration());
    this.widgetCategory = new HudWidgetCategory("nocten");
    this.labyAPI().hudWidgetRegistry().categoryRegistry().register(this.widgetCategory);
    this.labyAPI().hudWidgetRegistry().register(new NoctenHotbarHudWidget(this));
    this.labyAPI().hudWidgetRegistry().register(new NoctenLoreHudWidget(this));
    this.registerListener(new NoctenStateListener(this));

    this.logger().info("Enabled Nocten (" + (this.runtime != null
        ? "full client: " + this.runtime.getClass().getName()
        : "HUD widgets only, no full client for this Minecraft version") + ")");
  }

  @Override
  protected Class<NoctenConfiguration> configurationClass() {
    return NoctenConfiguration.class;
  }

  /** The full Nocten client, or null on Minecraft versions that only get the HUD widgets. */
  public NoctenRuntime runtime() {
    return this.runtime;
  }

  public void openMenuFromSettings() {
    if (this.runtime != null) {
      this.runtime.openMenuFromSettings();
    }
  }

  /** LabyMod widgets that duplicate Nocten's offhand, equipment and effects modules. */
  private static final String[] REPLACED_WIDGETS = {
      "main_hand", "off_hand", "helmet", "chest", "legs", "feet", "potion"
  };

  /** Set once the automatic hide/restore below has run for the current Enabled state. */
  private boolean widgetsSynced;

  public void hideReplacedLabyModWidgets() {
    HudWidgetRegistry registry = this.labyAPI().hudWidgetRegistry();
    for (String id : REPLACED_WIDGETS) {
      HudWidget<?> widget = registry.getById(id);
      if (widget != null) {
        widget.getConfig().setEnabled(false);
      }
    }
    registry.saveConfig();
    registry.updateHudWidgets();
  }

  /**
   * Called every client tick while the full client runs. When Nocten's HUD is active, LabyMod's Main Hand, Off Hand,
   * armour and Potion Effects widgets would stand beside Nocten's thread (they draw what Nocten's offhand, equipment and
   * effects modules already show), so the first tick of an "on" period switches off the ones that are on and remembers
   * them; a widget the user turns on again afterwards is left alone. Switching Nocten off turns exactly the remembered
   * widgets on again. LabyMod's HUD renderer only asks a widget's config whether it is enabled, so the config is the
   * one switch there is; it is saved like a change in the widget editor.
   */
  public void syncReplacedLabyModWidgets() {
    if (this.widgetsSynced || this.runtime == null) {
      return;
    }
    HudWidgetRegistry registry = this.labyAPI().hudWidgetRegistry();
    if (registry.getById("main_hand") == null) {
      return; // LabyMod's widgets are not registered yet: try again next tick
    }
    this.widgetsSynced = true;
    NoctenConfiguration config = this.configuration();
    boolean active = Boolean.TRUE.equals(config.enabled().get());
    boolean changed = false;
    if (active && !Boolean.TRUE.equals(config.replacedWidgetsHandled().get())) {
      java.util.List<String> hidden = new java.util.ArrayList<>();
      for (String id : REPLACED_WIDGETS) {
        HudWidget<?> widget = registry.getById(id);
        if (widget != null && widget.getConfig().isEnabled()) {
          widget.getConfig().setEnabled(false);
          hidden.add(id);
        }
      }
      config.autoHiddenWidgets().set(String.join(",", hidden));
      config.replacedWidgetsHandled().set(true);
      changed = !hidden.isEmpty();
      this.saveQuietly();
    } else if (!active && Boolean.TRUE.equals(config.replacedWidgetsHandled().get())) {
      for (String id : config.autoHiddenWidgets().get().split(",")) {
        HudWidget<?> widget = id.isBlank() ? null : registry.getById(id.strip());
        if (widget != null && !widget.getConfig().isEnabled()) {
          widget.getConfig().setEnabled(true);
          changed = true;
        }
      }
      config.autoHiddenWidgets().set("");
      config.replacedWidgetsHandled().set(false);
      this.saveQuietly();
    }
    if (changed) {
      registry.saveConfig();
      registry.updateHudWidgets();
    }
  }

  private void saveQuietly() {
    try {
      this.saveConfiguration();
    } catch (Exception e) {
      this.logger().warn("Could not save the Nocten settings: " + e.getMessage());
    }
  }

  public HudWidgetCategory widgetCategory() {
    return this.widgetCategory;
  }

  public NoctenHotbarState hotbarState() {
    return this.hotbarState;
  }
}
