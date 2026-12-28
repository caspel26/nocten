package dev.caspel.nocten.fabric;

import dev.caspel.nocten.core.LoreModel;
import dev.caspel.nocten.core.Settings;
import dev.caspel.nocten.core.SeenItems;
import dev.caspel.nocten.core.SlotSwitchController;
import java.io.IOException;
import java.nio.file.Path;
import dev.caspel.nocten.core.WidgetOffsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import net.fabricmc.loader.api.FabricLoader;

/** Process-wide Nocten state: settings (persisted atomically) and the slot controller. */
public final class NoctenState {
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("nocten.properties");
	private static Settings settings = Settings.defaults();
	private static SlotSwitchController controller;
	private static String lastError;
	private static final Path LAYOUT = FabricLoader.getInstance().getConfigDir().resolve("nocten-layout.properties");
	private static final Path ECHO = FabricLoader.getInstance().getConfigDir().resolve("nocten-echo.properties");
	private static final Path ONBOARDED = FabricLoader.getInstance().getConfigDir().resolve("nocten-onboarded");
	private static WidgetOffsets offsets = new WidgetOffsets();
	private static final List<String[]> echo = new ArrayList<>(); // label, start, end (newest first)
	private static String echoLabel;
	private static long echoStart;

	private NoctenState() {}

	static void load() {
		try {
			settings = Settings.load(FILE);
		} catch (IOException e) {
			lastError = "Could not read settings, using defaults: " + e.getMessage();
			settings = Settings.defaults();
		}
		controller = null;
		try { offsets = WidgetOffsets.load(LAYOUT); } catch (IOException e) { offsets = new WidgetOffsets(); lastError = "Could not read layout: " + e.getMessage(); }
		loadEcho();
	}

	public static WidgetOffsets offsets() { return offsets; }

	public static void saveOffsets() {
		try { offsets.save(LAYOUT); lastError = null; } catch (IOException e) { lastError = "Could not save layout: " + e.getMessage(); }
	}

	public static boolean onboarded() { return java.nio.file.Files.exists(ONBOARDED); }

	public static void markOnboarded() {
		try { java.nio.file.Files.createDirectories(ONBOARDED.getParent()); java.nio.file.Files.writeString(ONBOARDED, "1\n"); } catch (IOException ignored) { /* shown again next launch */ }
	}

	// ---- Echo: local play sessions, never leave the machine.
	public static List<String[]> echo() { return echo; }

	public static void echoStart(String label) { echoLabel = label; echoStart = System.currentTimeMillis(); }

	public static void echoEnd() {
		if (echoLabel == null) return;
		echo.add(0, new String[] {echoLabel, Long.toString(echoStart), Long.toString(System.currentTimeMillis())});
		while (echo.size() > 50) echo.remove(echo.size() - 1);
		echoLabel = null;
		saveEcho();
	}

	public static void echoClear() { echo.clear(); saveEcho(); }

	private static void loadEcho() {
		echo.clear();
		Properties p = new Properties();
		try (var in = java.nio.file.Files.newInputStream(ECHO)) { p.load(in); } catch (IOException | IllegalArgumentException e) { return; }
		for (int i = 0; i < 50; i++) {
			String v = p.getProperty("s." + i);
			if (v == null) break;
			String[] parts = v.split("\\|");
			if (parts.length == 3) echo.add(parts);
		}
	}

	private static void saveEcho() {
		Properties p = new Properties();
		for (int i = 0; i < echo.size(); i++) p.setProperty("s." + i, String.join("|", echo.get(i)));
		try {
			java.nio.file.Files.createDirectories(ECHO.getParent());
			Path tmp = java.nio.file.Files.createTempFile(ECHO.getParent(), ".nocten-", ".tmp");
			try (var out = java.nio.file.Files.newOutputStream(tmp)) { p.store(out, "Nocten Echo: local sessions"); }
			java.nio.file.Files.move(tmp, ECHO, java.nio.file.StandardCopyOption.ATOMIC_MOVE, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException ignored) { /* history is a convenience */ }
	}

	public static Settings settings() { return settings; }

	/** Theme being browsed in the Theme screen, shown live on the HUD until applied or cancelled. */
	private static dev.caspel.nocten.core.Themes preview;
	static void preview(dev.caspel.nocten.core.Themes t) { preview = t; }
	static dev.caspel.nocten.core.Themes theme() { return preview != null ? preview : settings.active().theme(); }
	public static dev.caspel.nocten.core.Themes.Colors colors() { return theme().colors(); }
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
