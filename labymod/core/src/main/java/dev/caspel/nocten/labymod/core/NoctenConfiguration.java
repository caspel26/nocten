package dev.caspel.nocten.labymod.core;

import dev.caspel.nocten.core.LoreModel;
import net.labymod.api.addon.AddonConfig;
import net.labymod.api.client.gui.screen.widget.widgets.input.SliderWidget.SliderSetting;
import net.labymod.api.client.gui.screen.widget.widgets.input.SwitchWidget.SwitchSetting;
import net.labymod.api.client.gui.screen.widget.widgets.input.dropdown.DropdownWidget.DropdownSetting;
import net.labymod.api.configuration.loader.annotation.ConfigName;
import net.labymod.api.configuration.loader.property.ConfigProperty;

@ConfigName("settings")
public class NoctenConfiguration extends AddonConfig {

  @SwitchSetting
  private final ConfigProperty<Boolean> enabled = new ConfigProperty<>(true);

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
