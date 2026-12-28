package dev.caspel.nocten.labymod.v26_3;

import dev.caspel.nocten.labymod.core.runtime.NoctenRuntime;
import dev.caspel.nocten.labymod.v26_3.client.NoctenLaby;
import javax.inject.Singleton;
import net.labymod.api.models.Implements;

@Singleton
@Implements(NoctenRuntime.class)
public class VersionedNoctenRuntime implements NoctenRuntime {

  @Override
  public void init() {
    NoctenLaby.init();
  }

  @Override
  public void setEnabled(boolean enabled) {
    NoctenLaby.setEnabled(enabled);
  }

  @Override
  public void tick() {
    NoctenLaby.tick();
  }

  @Override
  public void openMenuFromSettings() {
    NoctenLaby.openHubFromSettings();
  }

  @Override
  public void shutdown() {
    NoctenLaby.shutdown();
  }
}
