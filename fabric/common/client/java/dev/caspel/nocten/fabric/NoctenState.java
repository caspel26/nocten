package dev.caspel.nocten.fabric;

import dev.caspel.nocten.core.LoreModel;
import dev.caspel.nocten.core.Settings;
import dev.caspel.nocten.core.SeenItems;
import dev.caspel.nocten.core.SlotSwitchController;
import java.io.IOException;
import java.nio.file.Path;
import dev.caspel.nocten.core.WidgetOffsets;
import dev.caspel.nocten.core.EchoSessions;
import dev.caspel.nocten.core.EchoStore;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;

/** Process-wide Nocten state: settings (persisted atomically) and the slot controller. */
public final class NoctenState {
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("nocten.properties");
	private static Settings settings = Settings.defaults();
	private static SlotSwitchController controller;
	/** One error per concern, so a good save of one file never hides the failure of another. */
	private static String settingsError, layoutError, seenError;
	private static final Path LAYOUT = FabricLoader.getInstance().getConfigDir().resolve("nocten-layout.properties");
	private static final Path ECHO = FabricLoader.getInstance().getConfigDir().resolve("nocten-echo.properties");
	private static final Path ONBOARDED = FabricLoader.getInstance().getConfigDir().resolve("nocten-onboarded");
	private static final Path SEEN = FabricLoader.getInstance().getConfigDir().resolve("nocten-seen.properties");
	private static SeenItems seen;
	private static WidgetOffsets offsets = new WidgetOffsets();
	private static final List<EchoSessions.Session> echo = new ArrayList<>(); // newest first
	private static String echoLabel;
	private static long echoStart;

	private NoctenState() {}

	static void load() {
		try {
			settings = Settings.load(FILE);
		} catch (IOException e) {
			settingsError = "Could not read settings, using defaults: " + e.getMessage();
			settings = Settings.defaults();
		}
		controller = null;
		try { offsets = WidgetOffsets.load(LAYOUT); } catch (IOException e) { offsets = new WidgetOffsets(); layoutError = "Could not read layout: " + e.getMessage(); }
		loadEcho();
		ClientPrefs.load();
		if (!onboarded() && ClientPrefs.pulseSeen() == null) ClientPrefs.pulseSeen(Pulse.release());
	}

	// ---- Seen items: content hashes only, kept across sessions in config/nocten-seen.properties (bounded, atomic).
	private static SeenItems seen() {
		int cap = settings.active().seenCapacity();
		if (seen == null || seen.capacity() != cap) {
			SeenItems s = new SeenItems(cap);
			try { s.restore(dev.caspel.nocten.core.SeenStore.load(SEEN, cap)); }
			catch (IOException e) { seenError = "Could not read seen items: " + e.getMessage(); }
			if (seen != null) s.restore(seen.snapshot());
			seen = s;
		}
		return seen;
	}

	/** Writes the seen-items list; called when leaving a world and when the game closes. */
	public static void saveSeen() {
		if (seen == null || !settings.active().trackSeen()) return;
		try { dev.caspel.nocten.core.SeenStore.save(SEEN, seen.snapshot(), seen.capacity()); seenError = null; }
		catch (IOException e) { seenError = "Could not save seen items: " + e.getMessage(); }
	}

	/** Forget every seen item (Settings > Item lore). */
	public static void clearSeen() {
		if (seen != null) seen.clear();
		try { java.nio.file.Files.deleteIfExists(SEEN); } catch (IOException ignored) { /* nothing to forget */ }
		controller = null;
	}

	public static int seenCount() { return seen == null ? 0 : seen.size(); }

	public static WidgetOffsets offsets() { return offsets; }

	public static void saveOffsets() {
		try { offsets.save(LAYOUT); layoutError = null; } catch (IOException e) { layoutError = "Could not save layout: " + e.getMessage(); }
	}

	public static boolean onboarded() { return java.nio.file.Files.exists(ONBOARDED); }

	public static void markOnboarded() {
		try { java.nio.file.Files.createDirectories(ONBOARDED.getParent()); java.nio.file.Files.writeString(ONBOARDED, "1\n"); } catch (IOException ignored) { /* shown again next launch */ }
	}

	// ---- Echo: local play sessions, never leave the machine.
	public static List<EchoSessions.Session> echo() { return java.util.Collections.unmodifiableList(echo); }

	public static void echoStart(String label) { echoLabel = label; echoStart = System.currentTimeMillis(); }

	public static void echoEnd() {
		if (echoLabel == null) return;
		echo.add(0, new EchoSessions.Session(echoLabel, Math.max(0, echoStart), Math.max(echoStart, System.currentTimeMillis())));
		while (echo.size() > EchoStore.CAPACITY) echo.remove(echo.size() - 1);
		echoLabel = null;
		saveEcho();
	}

	public static void echoClear() { echo.clear(); saveEcho(); }

	/** Bad entries are dropped by core {@link EchoStore}; an unreadable file means an empty history. */
	private static void loadEcho() {
		echo.clear();
		try { echo.addAll(EchoStore.load(ECHO)); } catch (IOException e) { /* history is a convenience */ }
	}

	private static void saveEcho() {
		try { EchoStore.save(ECHO, echo); } catch (IOException ignored) { /* history is a convenience */ }
	}

	/** The settings in effect: the Theme editor's uncommitted draft while it is open, otherwise the saved settings. */
	public static Settings settings() { return draft != null ? draft : settings; }

	/** The saved settings, ignoring any draft. */
	public static Settings saved() { return settings; }

	/**
	 * Theme editor draft: shown live on the HUD and in every screen, never written until {@link #commitDraft()}.
	 * {@link #cancelDraft()} (Esc) brings the saved settings back.
	 */
	private static Settings draft;

	static void draft(Settings s) {
		boolean rebuild = draft == null || s == null || !draft.active().loreDuration().equals(s.active().loreDuration())
			|| draft.active().reducedMotion() != s.active().reducedMotion();
		draft = s;
		if (rebuild) controller = null;
	}

	static void commitDraft() {
		if (draft == null) return;
		settings = draft;
		draft = null;
		controller = null;
		saveSettings();
	}

	static void cancelDraft() {
		if (draft == null) return;
		draft = null;
		controller = null;
	}

	/** A preset being browsed (onboarding), shown live on the HUD until applied or cancelled. */
	private static dev.caspel.nocten.core.Themes preview;
	static void preview(dev.caspel.nocten.core.Themes t) { preview = t; }

	/** The theme in effect: the profile's style, or the browsed preset with the profile's material, shape and type. */
	public static dev.caspel.nocten.core.ThemeStyle style() {
		var s = settings().active().style();
		return preview != null && preview != s.base() ? s.withBase(preview) : s;
	}

	/** Theme name for the pause rail and the hub: the preset's name, or "Custom". */
	static String themeName() { return style().displayName(); }
	public static dev.caspel.nocten.core.Themes.Colors colors() { return style().colors(); }
	/** The menu blur radius to render with: the theme's Blur while a Nocten screen is open, vanilla's otherwise. */
	public static int menuBlur(int vanilla) {
		if (vanilla < 1) return vanilla;
		var mc = net.minecraft.client.Minecraft.getInstance();
		if (mc == null || mc.gui == null || !(mc.gui.screen() instanceof Canvas)) return vanilla;
		return style().material().blur();
	}

	/** The first problem to show (settings, then layout, then seen items), or null. */
	public static String lastError() {
		return settingsError != null ? settingsError : layoutError != null ? layoutError : seenError;
	}

	private static void saveSettings() {
		try { settings.save(FILE); settingsError = null; } catch (IOException e) { settingsError = "Could not save settings: " + e.getMessage(); }
	}

	/** Test hooks: Nexus state, and the per-concern errors. */
	public static boolean nexusOpen() { return NexusController.open(); }
	public static String settingsError() { return settingsError; }
	public static String layoutError() { return layoutError; }
	public static void settingsError(String e) { settingsError = e; }

	/** Replaces the active profile and saves. The controller is rebuilt on the next frame. */
	public static void update(Settings.Profile profile) {
		var profiles = new java.util.HashMap<>(settings.profiles());
		profiles.put(settings.activeProfile(), profile);
		settings = new Settings(settings.activeProfile(), profiles);
		controller = null;
		saveSettings();
	}

	/** Switches the active profile without writing the settings file (Shift does this on its own). */
	static void activate(String profileId) {
		if (profileId.equals(settings.activeProfile()) || !settings.profiles().containsKey(profileId)) return;
		settings = new Settings(profileId, settings.profiles());
		if (draft != null) draft = new Settings(profileId, draft.profiles());
		controller = null;
	}

	/** Applies a change to one profile, or to every profile when {@code id} is null, and saves. */
	public static void update(String id, java.util.function.UnaryOperator<Settings.Profile> change) {
		var profiles = new java.util.HashMap<>(settings.profiles());
		profiles.replaceAll((k, v) -> id == null || id.equals(k) ? change.apply(v) : v);
		settings = new Settings(settings.activeProfile(), profiles);
		controller = null;
		saveSettings();
	}

	public static void select(String profileId) {
		settings = new Settings(profileId, settings.profiles());
		controller = null;
		saveSettings();
	}

	static SlotSwitchController controller(int selected) {
		if (controller == null) {
			Settings.Profile p = settings().active();
			controller = new SlotSwitchController(selected + 1, p.loreDuration(),
				p.trackSeen() ? seen() : new SeenItems(0), p.reducedMotion());
		}
		return controller;
	}

	static LoreModel.Mode mode() { return settings().active().loreMode(); }
}
