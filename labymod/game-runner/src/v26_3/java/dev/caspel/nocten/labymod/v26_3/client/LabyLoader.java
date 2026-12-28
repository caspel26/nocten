package dev.caspel.nocten.labymod.v26_3.client;

import dev.caspel.nocten.labymod.core.NoctenAddon;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import net.labymod.api.Laby;
import net.minecraft.client.Minecraft;

/**
 * Stands in for the few Fabric Loader calls of the shared client code (the build rewrites {@code FabricLoader}
 * to this class): the config folder, the loaded add-ons, and Nocten's version.
 */
final class LabyLoader {
	private static final LabyLoader INSTANCE = new LabyLoader();

	private LabyLoader() {}

	static LabyLoader getInstance() { return INSTANCE; }

	/** LabyMod keeps add-on settings in labymod-neo/configs/&lt;namespace&gt;. */
	Path getConfigDir() {
		return Minecraft.getInstance().gameDirectory.toPath().resolve("labymod-neo").resolve("configs").resolve("nocten");
	}

	/** LabyMod add-ons in place of Fabric mods (only counted). */
	List<?> getAllMods() { return List.copyOf(Laby.labyAPI().addonService().getLoadedAddons()); }

	/** No Fabric mods (Mod Menu) exist under LabyMod. */
	boolean isModLoaded(String id) { return false; }

	Optional<Mod> getModContainer(String id) {
		NoctenAddon addon = NoctenAddon.instance();
		return "nocten".equals(id) && addon != null ? Optional.of(new Mod(addon.addonInfo().getVersion())) : Optional.empty();
	}

	record Mod(String version) {
		Mod getMetadata() { return this; }
		Mod getVersion() { return this; }
		String getFriendlyString() { return version; }
	}
}
