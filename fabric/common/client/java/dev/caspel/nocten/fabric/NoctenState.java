package dev.caspel.nocten.fabric;

import dev.caspel.nocten.core.LoreModel;
import dev.caspel.nocten.core.Settings;
import dev.caspel.nocten.core.SeenItems;
import dev.caspel.nocten.core.SlotSwitchController;
import java.io.IOException;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;

/** Process-wide Nocten state: settings (persisted atomically) and the slot controller. */
public final class NoctenState {
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("nocten.properties");
	private static Settings settings = Settings.defaults();
	private static SlotSwitchController controller;
	private static String lastError;

	private NoctenState() {}

	static void load() {
		try {
			settings = Settings.load(FILE);
		} catch (IOException e) {
			lastError = "Could not read settings, using defaults: " + e.getMessage();
			settings = Settings.defaults();
		}
		controller = null;
	}

	public static Settings settings() { return settings; }
	public static String lastError() { return lastError; }

	/** Replaces the active profile and saves. The controller is rebuilt on the next frame. */
	public static void update(Settings.Profile profile) {
		var profiles = new java.util.HashMap<>(settings.profiles());
		profiles.put(settings.activeProfile(), profile);
		settings = new Settings(settings.activeProfile(), profiles);
		controller = null;
		try {
			settings.save(FILE);
			lastError = null;
		} catch (IOException e) {
			lastError = "Could not save settings: " + e.getMessage();
		}
	}

	public static void select(String profileId) {
		settings = new Settings(profileId, settings.profiles());
		controller = null;
		try { settings.save(FILE); lastError = null; } catch (IOException e) { lastError = "Could not save settings: " + e.getMessage(); }
	}

	static SlotSwitchController controller(int selected) {
		if (controller == null) {
			Settings.Profile p = settings.active();
			controller = new SlotSwitchController(selected + 1, p.loreDuration(),
				new SeenItems(p.trackSeen() ? p.seenCapacity() : 0), p.reducedMotion());
		}
		return controller;
	}

	static LoreModel.Mode mode() { return settings.active().loreMode(); }
}
