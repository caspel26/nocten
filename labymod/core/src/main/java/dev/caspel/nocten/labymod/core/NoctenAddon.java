package dev.caspel.nocten.labymod.core;

import dev.caspel.nocten.labymod.core.hud.NoctenHotbarHudWidget;
import dev.caspel.nocten.labymod.core.hud.NoctenLoreHudWidget;
import dev.caspel.nocten.labymod.core.listener.NoctenStateListener;
import net.labymod.api.addon.LabyAddon;
import net.labymod.api.client.gui.hud.binding.category.HudWidgetCategory;
import net.labymod.api.models.addon.annotation.AddonMain;

@AddonMain
public class NoctenAddon extends LabyAddon<NoctenConfiguration> {

  private HudWidgetCategory widgetCategory;
  private NoctenHotbarState hotbarState;

  @Override
  protected void enable() {
    this.registerSettingCategory();

    this.hotbarState = new NoctenHotbarState(this.configuration());
    this.widgetCategory = new HudWidgetCategory("nocten");
    this.labyAPI().hudWidgetRegistry().categoryRegistry().register(this.widgetCategory);

    this.labyAPI().hudWidgetRegistry().register(new NoctenHotbarHudWidget(this));
    this.labyAPI().hudWidgetRegistry().register(new NoctenLoreHudWidget(this));

    this.registerListener(new NoctenStateListener(this));
    this.logger().info("Enabled Nocten");
  }

  @Override
  protected Class<NoctenConfiguration> configurationClass() {
    return NoctenConfiguration.class;
  }

  public HudWidgetCategory widgetCategory() {
    return this.widgetCategory;
  }

  public NoctenHotbarState hotbarState() {
    return this.hotbarState;
  }
}
