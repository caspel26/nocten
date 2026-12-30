package dev.caspel.nocten.labymod.core;

import dev.caspel.nocten.core.LoreModel;
import net.labymod.api.addon.AddonConfig;
import net.labymod.api.client.gui.screen.widget.widgets.input.ButtonWidget.ButtonSetting;
import net.labymod.api.client.gui.screen.widget.widgets.input.SliderWidget.SliderSetting;
import net.labymod.api.client.gui.screen.widget.widgets.input.SwitchWidget.SwitchSetting;
import net.labymod.api.client.gui.screen.widget.widgets.input.dropdown.DropdownWidget.DropdownSetting;
import net.labymod.api.configuration.loader.annotation.ConfigName;
import net.labymod.api.configuration.loader.property.ConfigProperty;
import net.labymod.api.configuration.settings.Setting;
import net.labymod.api.configuration.settings.annotation.SettingSection;
import net.labymod.api.util.MethodOrder;

/**
 * LabyMod settings of Nocten. On Minecraft versions with the full Nocten client (26.3), every Nocten option lives
 * in Nocten's own Settings / Theme / Studio screens (shared with the Fabric build), and its keys are vanilla key
 * mappings (Controls); this category only switches Nocten on and off and opens the Nocten menu. The "widget" section configures the
 * version-independent HUD widgets used on the other versions.
 */
@ConfigName("settings")
public class NoctenConfiguration extends AddonConfig {

  @SwitchSetting
  private final ConfigProperty<Boolean> enabled = new ConfigProperty<>(true);

  @MethodOrder(after = "enabled")
  @ButtonSetting
  public void openMenu(Setting setting) {
    NoctenAddon addon = NoctenAddon.instance();
    if (addon != null) {
      addon.openMenuFromSettings();
    }
  }

  /**
   * LabyMod's default profile docks Main Hand, Off Hand, armour and Potion Effects widgets next to the vanilla hotbar.
   * Nocten draws its own offhand, equipment and effects modules. It turns LabyMod's copies off by itself when its HUD
   * takes over (once, and back on when Nocten is switched off); this button does the same on request, for widgets
   * turned on again by hand. They can always be turned on again in LabyMod's widget editor.
   */
  @MethodOrder(after = "openMenu")
  @ButtonSetting
  public void hideReplacedWidgets(Setting setting) {
    NoctenAddon addon = NoctenAddon.instance();
    if (addon != null) {
      addon.hideReplacedLabyModWidgets();
    }
  }

  @SettingSection("widgets")
  @SliderSetting(min = 0.0F, max = 1.6F, steps = 0.05F)
  private final ConfigProperty<Float> curvature = new ConfigProperty<>(1.0F);

  @DropdownSetting
  private final ConfigProperty<LoreModel.Mode> loreMode = new ConfigProperty<>(
      LoreModel.Mode.COMPACT
  );

  @SliderSetting(min = 500, max = 6000, steps = 100)
  private final ConfigProperty<Integer> loreDurationMs = new ConfigProperty<>(
      LoreModel.DurationPolicy.DEFAULT.maxMs()
  );

  @SwitchSetting
  private final ConfigProperty<Boolean> reducedMotion = new ConfigProperty<>(false);

  /**
   * LabyMod widgets Nocten switched off by itself when its HUD took over (comma separated ids), so it can switch exactly
   * these on again when Nocten is turned off. Stored, never shown.
   */
  private final ConfigProperty<String> autoHiddenWidgets = new ConfigProperty<>("");

  /** Whether the automatic pass ran for the current "Nocten on" period (a widget re-enabled by hand then stays on). */
  private final ConfigProperty<Boolean> replacedWidgetsHandled = new ConfigProperty<>(false);

  public ConfigProperty<String> autoHiddenWidgets() {
    return this.autoHiddenWidgets;
  }

  public ConfigProperty<Boolean> replacedWidgetsHandled() {
    return this.replacedWidgetsHandled;
  }

  @Override
  public ConfigProperty<Boolean> enabled() {
    return this.enabled;
  }

  public ConfigProperty<Float> curvature() {
    return this.curvature;
  }

  public ConfigProperty<LoreModel.Mode> loreMode() {
    return this.loreMode;
  }

  public ConfigProperty<Integer> loreDurationMs() {
    return this.loreDurationMs;
  }

  public ConfigProperty<Boolean> reducedMotion() {
    return this.reducedMotion;
  }

  public LoreModel.DurationPolicy durationPolicy() {
    int maxMs = Math.clamp(this.loreDurationMs.get(), 500, 6000);
    int baseMs = Math.min(LoreModel.DurationPolicy.DEFAULT.baseMs(), maxMs);
    return new LoreModel.DurationPolicy(
        baseMs,
        LoreModel.DurationPolicy.DEFAULT.perCharacterMs(),
        maxMs
    );
  }
}
