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
      this.configuration().enabled().addChangeListener(on -> this.runtime.setEnabled(Boolean.TRUE.equals(on)));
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

  public HudWidgetCategory widgetCategory() {
    return this.widgetCategory;
  }

  public NoctenHotbarState hotbarState() {
    return this.hotbarState;
  }
}
