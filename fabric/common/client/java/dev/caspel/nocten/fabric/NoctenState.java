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

/** Process-wide Nocten state: settings (persisted atomically) and the slot controller. */
public final class NoctenState {
	private static Path FILE() { return NoctenClient.loader().getConfigDir().resolve("nocten.properties"); } // lazy: LabyMod's config dir needs Minecraft, which may not exist yet
	private static Settings settings = Settings.defaults();
	private static SlotSwitchController controller;
	/** One error per concern, so a good save of one file never hides the failure of another. */
	private static String settingsError, layoutError, seenError;
	/** The settings file could not be read safely (newer version, or damaged and not backed up): never write over it. */
	private static boolean settingsReadOnly;
	/** Files that could not be read and could not be backed up either: never written over this session. */
	private static boolean layoutReadOnly, echoReadOnly, seenReadOnly;
	private static Path LAYOUT() { return NoctenClient.loader().getConfigDir().resolve("nocten-layout.properties"); } // lazy: LabyMod's config dir needs Minecraft, which may not exist yet
	private static Path ECHO() { return NoctenClient.loader().getConfigDir().resolve("nocten-echo.properties"); } // lazy: LabyMod's config dir needs Minecraft, which may not exist yet
	private static Path ONBOARDED() { return NoctenClient.loader().getConfigDir().resolve("nocten-onboarded"); } // lazy: LabyMod's config dir needs Minecraft, which may not exist yet
	private static Path SEEN() { return NoctenClient.loader().getConfigDir().resolve("nocten-seen.properties"); } // lazy: LabyMod's config dir needs Minecraft, which may not exist yet
	private static SeenItems seen;
	private static WidgetOffsets offsets = new WidgetOffsets();
	private static final List<EchoSessions.Session> echo = new ArrayList<>(); // newest first
	private static String echoLabel, echoAddress;
	private static long echoStart;

	private NoctenState() {}

	static void load() {
		Settings.Loaded loaded = Settings.loadGuarded(FILE());
		settings = loaded.settings();
		settingsReadOnly = loaded.readOnly();
		settingsError = loaded.error();
		if (loaded.backup() != null) notice("settings", loaded.backup(), true);
		else if (loaded.readOnly()) notice("settings", null, false);
		controller = null;
		layoutReadOnly = echoReadOnly = seenReadOnly = false;
		try { offsets = WidgetOffsets.load(LAYOUT()); }
		catch (IOException e) {
			offsets = new WidgetOffsets();
			layoutReadOnly = !damaged(LAYOUT(), "HUD Studio layout");
			layoutError = "Could not read layout: " + e.getMessage() + (layoutReadOnly ? "; it is not saved over" : "");
		}
		loadEcho();
		ClientPrefs.load();
		if (!onboarded() && ClientPrefs.pulseSeen() == null) ClientPrefs.pulseSeen(Pulse.release());
	}

	// ---- Seen items: content hashes only, kept across sessions in config/nocten-seen.properties (bounded, atomic).
	private static SeenItems seen() {
		int cap = settings.active().seenCapacity();
		if (seen == null || seen.capacity() != cap) {
			SeenItems s = new SeenItems(cap);
			try { s.restore(dev.caspel.nocten.core.SeenStore.load(SEEN(), cap)); }
			catch (IOException e) {
				if (seen == null) seenReadOnly = !damaged(SEEN(), "seen items list"); // once, not on every capacity change
				seenError = "Could not read seen items: " + e.getMessage();
			}
			if (seen != null) s.restore(seen.snapshot());
			seen = s;
		}
		return seen;
	}

	/**
	 * Writes the seen-items list; called when leaving a world and when the game closes (both loaders). Settings still
	 * waiting for their debounced save (slider drags, audit #24) are written first, so nothing is lost on disconnect
	 * or shutdown.
	 */
	public static void saveSeen() {
		flush();
		if (seen == null || !settings.anyTracksSeen() || seenReadOnly) return; // Shift may have left Exploration before this
		try { dev.caspel.nocten.core.SeenStore.save(SEEN(), seen.snapshot(), seen.capacity()); seenError = null; }
		catch (IOException e) { seenError = "Could not save seen items: " + e.getMessage(); }
	}

	/** Forget every seen item (Settings > Item lore). */
	public static void clearSeen() {
		if (seen != null) seen.clear();
		try { java.nio.file.Files.deleteIfExists(SEEN()); } catch (IOException ignored) { /* nothing to forget */ }
		controller = null;
	}

	public static int seenCount() { return seen == null ? 0 : seen.size(); }

	/** The seen items, newest first, for an Undo of {@link #clearSeen()}. */
	static long[] seenSnapshot() { return seen().snapshot(); }

	/** Puts back a list from {@link #seenSnapshot()} and writes it (Undo of Forget seen items). */
	static void seenRestore(long[] recentFirst) {
		seen().clear();
		seen().restore(recentFirst);
		controller = null;
		if (seenReadOnly) return;
		try { dev.caspel.nocten.core.SeenStore.save(SEEN(), seen.snapshot(), seen.capacity()); seenError = null; }
		catch (IOException e) { seenError = "Could not save seen items: " + e.getMessage(); }
	}

	public static WidgetOffsets offsets() { return offsets; }

	public static void saveOffsets() {
		if (layoutReadOnly) return; // the unreadable file (no copy could be made) stays as it is
		try { offsets.save(LAYOUT()); layoutError = null; } catch (IOException e) { layoutError = "Could not save layout: " + e.getMessage(); }
	}

	public static boolean onboarded() { return java.nio.file.Files.exists(ONBOARDED()); }

	public static void markOnboarded() {
		try { java.nio.file.Files.createDirectories(ONBOARDED().getParent()); java.nio.file.Files.writeString(ONBOARDED(), "1\n"); } catch (IOException ignored) { /* shown again next launch */ }
	}

	// ---- Echo: local play sessions, never leave the machine.
	public static List<EchoSessions.Session> echo() { return java.util.Collections.unmodifiableList(echo); }

	/** When the current play session started (Echo), or 0 outside a world. */
	static long sessionStart() { return echoLabel == null ? 0 : echoStart; }

	public static void echoStart(String label) { echoStart(label, null); }
	static void echoStart(String label, String address) {
		echoLabel = label;
		echoAddress = address;
		echoStart = System.currentTimeMillis();
	}

	public static void echoEnd() {
		if (echoLabel == null) return;
		echo.add(0, new EchoSessions.Session(echoLabel, Math.max(0, echoStart), Math.max(echoStart, System.currentTimeMillis()),
				echoAddress, echoAddress == null ? null : saved().activeProfile()));
		while (echo.size() > EchoStore.CAPACITY) echo.remove(echo.size() - 1);
		echoLabel = echoAddress = null;
		saveEcho();
	}

	public static void echoClear() { echo.clear(); saveEcho(); }

	/** Puts a cleared history back (Echo's Undo). */
	public static void echoRestore(List<EchoSessions.Session> sessions) { echo.clear(); echo.addAll(sessions); saveEcho(); }

	/** Bad entries are dropped by core {@link EchoStore}; an unreadable file means an empty history. */
	private static void loadEcho() {
		echo.clear();
		try { echo.addAll(EchoStore.load(ECHO())); }
		catch (IOException e) { echoReadOnly = !damaged(ECHO(), "Echo history"); } // history is a convenience, but never lost silently
	}

	private static void saveEcho() {
		if (echoReadOnly) return;
		try { EchoStore.save(ECHO(), echo); } catch (IOException ignored) { /* history is a convenience */ }
	}

	/**
	 * The settings in effect: the Theme editor's uncommitted draft while it is open, otherwise the saved settings. While
	 * the Theme editor previews another profile ({@link #previewProfile}) that profile is the active one for drawing.
	 */
	public static Settings settings() {
		Settings s = draft != null ? draft : settings;
		if (previewProfile != null && !previewProfile.equals(s.activeProfile()) && s.profiles().containsKey(previewProfile)) {
			if (previewBase != s || !previewProfile.equals(previewKey)) { // one Settings per (base, profile), not one per call
				previewCached = new Settings(previewProfile, s.profiles());
				previewBase = s;
				previewKey = previewProfile;
			}
			return previewCached;
		}
		return s;
	}
	private static Settings previewBase, previewCached;
	private static String previewKey;

	/** Profile the Theme editor is previewing (audit #26), or null. Shift keeps switching the real active profile. */
	private static String previewProfile;
	static void previewProfile(String id) {
		if (java.util.Objects.equals(id, previewProfile)) return;
		previewProfile = id;
		controller = null;
	}
	static String previewing() { return previewProfile; }

	// ---- debounced persistence (audit #24): slider drags change the settings in memory and are written once ----
	private static boolean dirty;
	private static long lastLive;

	/** Applies a change in memory only; {@link #flush()} (release, 300 ms idle, closing, disconnect, exit) writes it. */
	public static void updateLive(String id, java.util.function.UnaryOperator<Settings.Profile> change) {
		Settings before = settings;
		var profiles = new java.util.HashMap<>(settings.profiles());
		profiles.replaceAll((k, v) -> id == null || id.equals(k) ? change.apply(v) : v);
		Settings next = Settings.shareGlobals(before, new Settings(settings.activeProfile(), profiles));
		if (next.equals(before)) return; // unchanged values are skipped
		settings = next;
		invalidate(before, next);
		dirty = true;
		lastLive = System.currentTimeMillis();
	}

	/** Writes changes made with {@link #updateLive} now. */
	public static void flush() {
		if (!dirty) return;
		dirty = false;
		saveSettings();
	}

	/** Writes live changes once nothing changed for {@code ms}. */
	static void flushIfIdle(long ms) { if (dirty && System.currentTimeMillis() - lastLive >= ms) flush(); }

	/** Test hook: true while a live change waits to be written. */
	public static boolean pendingWrite() { return dirty; }

	/** Puts back an earlier copy of every profile (Undo in Settings), keeping the profile in use, and saves. */
	static void restore(Settings earlier) {
		Settings before = settings;
		settings = new Settings(settings.activeProfile(), earlier.profiles());
		invalidate(before, settings);
		dirty = false;
		saveSettings();
	}

	/** The slot controller is rebuilt only when what it is made from changed (audit #24). */
	private static void invalidate(Settings a, Settings b) {
		Settings.Profile p = a.active(), q = b.active();
		if (!p.loreDuration().equals(q.loreDuration()) || p.reducedMotion() != q.reducedMotion() || p.trackSeen() != q.trackSeen()
			|| p.seenCapacity() != q.seenCapacity() || !a.activeProfile().equals(b.activeProfile())) controller = null;
	}

	/** The saved settings, ignoring any draft. */
	public static Settings saved() { return settings; }

	/**
	 * Theme editor draft: shown live on the HUD and in every screen, never written until {@link #commitDraft()}.
	 * {@link #cancelDraft()} (Esc) brings the saved settings back.
	 */
	private static Settings draft;

	static void draft(Settings s) {
		s = Settings.shareGlobals(settings, s); // Reduced motion is the player's, whichever profile the editor previews
		boolean rebuild = draft == null || s == null || !draft.active().loreDuration().equals(s.active().loreDuration())
			|| draft.active().reducedMotion() != s.active().reducedMotion();
		draft = s;
		if (rebuild) controller = null;
	}

	static void commitDraft() {
		if (draft == null) return;
		settings = Settings.shareGlobals(settings, new Settings(settings.activeProfile(), draft.profiles())); // the profile in use stays the one Shift chose
		draft = null;
		controller = null;
		dirty = false;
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
		if (preview == null || preview == s.base()) return s;
		if (styleSrc != s || styleBase != preview) { styleSrc = s; styleBase = preview; styleCached = s.withBase(preview); }
		return styleCached;
	}

	private static dev.caspel.nocten.core.ThemeStyle styleSrc, styleCached;
	private static dev.caspel.nocten.core.Themes styleBase;

	/** Theme name for the pause rail and the hub: the preset's name, or "Custom". */
	static String themeName() { return style().displayName(); }
	/** The theme's colours as they are (editors and tests read these). */
	public static dev.caspel.nocten.core.Themes.Colors colors() {
		var st = style();
		if (st != colorsOf) { colorsCached = st.colors(); colorsOf = st; } // ThemeStyle is immutable: derive the palette once per instance
		return colorsCached;
	}
	private static dev.caspel.nocten.core.ThemeStyle colorsOf;
	private static dev.caspel.nocten.core.Themes.Colors colorsCached;

	/** The colours to draw with: {@link #colors()}, crossfading for 250 ms after a theme change. */
	static dev.caspel.nocten.core.Themes.Colors shownColors() { return Crossfade.colors(colors()); }

	/**
	 * Theme changes crossfade over 250 ms on the HUD and in every screen (impact pass). Continuous edits (a hue drag,
	 * changes less than 120 ms apart) follow at once, so sliders never lag. A mixed palette is allocated only while a
	 * crossfade runs, at most once per millisecond.
	 */
	private static final class Crossfade {
		static final int MS = 250;
		private static dev.caspel.nocten.core.Themes.Colors from, to, shown;
		private static long start, lastChange, shownAt = -1;

		static dev.caspel.nocten.core.Themes.Colors colors(dev.caspel.nocten.core.Themes.Colors target) {
			long now = Fx.millis();
			if (to == null) { to = shown = from = target; return target; }
			if (target != to && !target.equals(to)) { // identity first: called by every colour lookup, many times a frame
				boolean continuous = now - lastChange < 120;
				from = continuous ? target : current(now);
				to = target;
				start = now;
				lastChange = now;
				shownAt = -1;
			}
			if (now - start >= MS || from == to) return to;
			if (shownAt != now) { shown = current(now); shownAt = now; }
			return shown;
		}

		private static dev.caspel.nocten.core.Themes.Colors current(long now) {
			if (from == null || to == null) return to;
			double t = dev.caspel.nocten.core.Ease.inOutSine((now - start) / (double) MS);
			return dev.caspel.nocten.core.Ease.mix(from, to, t);
		}
	}
	/** The menu blur radius to render with: the theme's Blur while a Nocten screen is open, vanilla's otherwise. */
	public static int menuBlur(int vanilla) {
		if (vanilla < 1) return vanilla;
		var mc = net.minecraft.client.Minecraft.getInstance();
		if (mc == null || mc.gui == null) return vanilla;
		if (InventorySkin.owning()) return Math.max(1, style().material().blur());
		if (DeathSkin.owning()) return DeathSkin.blur(style().material().blur());
		if (mc.gui.screen() instanceof Canvas cv) return cv.rampedBlur(style().material().blur());
		Canvas closing = mc.gui.screen() == null ? Canvas.Exit.active() : null;
		if (closing == null || closing.sharpWorld() != null || closing.frosted() != null) return vanilla;
		// the exit: the blur ramps back down as the menu fades away
		return Math.max(1, Math.round(closing.blur(style().material().blur()) * (1 - Canvas.Exit.progress())));
	}

	/** Gui.setScreen: the vanilla inventory screens become their Nocten skins while Settings > HUD > Nocten inventory is on. */
	public static net.minecraft.client.gui.screens.Screen inventoryScreen(net.minecraft.client.gui.screens.Screen screen) {
		return InventorySkin.replace(screen);
	}

	/** True while the Nocten inventory is the open screen. */
	public static boolean inventoryOpen() { return InventorySkin.owning(); }

	/** Test hooks: Settings > HUD > Nocten inventory. */
	public static boolean inventorySkin() { return ClientPrefs.inventory(); }
	public static void inventorySkin(boolean on) { ClientPrefs.inventory(on); }

	/** The first problem to show (settings, then layout, then client preferences, then seen items), or null. */
	public static String lastError() {
		return settingsError != null ? settingsError : layoutError != null ? layoutError
			: ClientPrefs.error() != null ? ClientPrefs.error() : seenError;
	}

	// ---- damaged files: a copy is kept, the player is told once (a toast), nothing is lost silently ----
	private static final java.util.ArrayDeque<String[]> notices = new java.util.ArrayDeque<>();

	/**
	 * A Nocten file could not be read: a timestamped copy ({@code <file>.bak-<time>}) is made before anything can be
	 * saved over it, and a one-time notice is queued. Returns true when the copy exists (saving may go on, starting
	 * fresh), false when it could not be made (the file is then left untouched for the session).
	 */
	static boolean damaged(Path file, String what) {
		Path bak = dev.caspel.nocten.core.AtomicFiles.backupCopy(file);
		notice(what, bak, bak != null);
		return bak != null;
	}

	private static void notice(String what, Path backup, boolean copied) {
		if (notices.size() >= 6) return;
		notices.add(new String[] {"Nocten could not read its " + what,
			copied ? "A copy was kept as " + backup.getFileName() + "; defaults are in use."
				: "The file is left as it is and not saved over."});
	}

	/** Shows the queued notices as the game's own toasts, once each (the client tick calls it; no-op when none). */
	static void showNotices(net.minecraft.client.Minecraft mc) {
		if (notices.isEmpty() || mc.gui == null || mc.gui.toastManager() == null) return;
		String[] n = notices.poll();
		net.minecraft.client.gui.components.toasts.SystemToast.add(mc.gui.toastManager(),
			net.minecraft.client.gui.components.toasts.SystemToast.SystemToastId.PERIODIC_NOTIFICATION,
			net.minecraft.network.chat.Component.literal(n[0]), net.minecraft.network.chat.Component.literal(n[1]));
	}

	/** KeyDefaults moved Nocten keys off defaults another mod uses: said once, as a toast. */
	static void keysMoved(String what) {
		notices.add(new String[] {"Nocten moved a key another mod also uses", what.length() > 120 ? what.substring(0, 117) + "…" : what});
		keysMovedNote = what;
	}

	private static String keysMovedNote;

	/** What KeyDefaults moved this session (Settings > Keys says it), or null. */
	static String keysMovedNote() { return keysMovedNote; }

	/** Test hooks: Shift's profile kept by hand (null: Automatic), and the Shift cycle itself. */
	public static String shiftOverride() { return ClientPrefs.shiftOverride(); }
	public static void shiftOverride(String id) { ClientPrefs.shiftOverride(id); }
	public static void shiftCycle() { ShiftController.cycle(); }
	/** Test hook: runs a Nexus command (0..8) as Enter would. */
	public static void nexusRun(int command) { NexusController.runCommand(command); }

	/** Test hook: the notices still waiting to be shown. */
	public static int pendingNotices() { return notices.size(); }

	/** Test hook: queue the notice for a damaged file (as {@link #load} would), without touching any file. */
	public static void testNotice(String what) { notice(what, null, false); }

	private static void saveSettings() {
		if (settingsReadOnly) return;
		try { settings.save(FILE()); settingsError = null; } catch (IOException e) { settingsError = "Could not save settings: " + e.getMessage(); }
	}

	/** Test hooks for client preferences the test package cannot reach directly. */
	public static void nexusLabels(int mode) { ClientPrefs.nexusLabels(mode); }
	public static boolean nexusLabelsShown() { return NexusController.labelsShown(); }
	public static int nexusCursor() { return NexusController.cursor(); }
	/** Test hooks: the command on a Nexus slot (0..8) and its name. */
	public static int nexusCommand(int slot) { return ClientPrefs.nexusCommand(slot); }
	public static String nexusCommandName(int command) { return NexusController.commandName(command); }
	public static void highContrast(boolean on) { ClientPrefs.highContrast(on); }
	public static boolean highContrast() { return ClientPrefs.highContrast(); }
	public static String previewingProfile() { return previewProfile; }

	/** Test hook: how far the lore pennant is unfurled (1 open, 0 gone). */
	public static float pennantShown() { return NoctenHud.pennantShown; }

	/** Test hooks: Nexus state, and the per-concern errors. */
	public static boolean nexusOpen() { return NexusController.open(); }

	/** Test hook: rows of the effect stack drawn last frame (the "+N" row counts), 0 when none was drawn. */
	public static int effectRows() { return HudExtras.effectRows; }
	public static String settingsError() { return settingsError; }
	public static String layoutError() { return layoutError; }
	public static void settingsError(String e) { settingsError = e; }

	/** Replaces the active profile and saves. The controller is rebuilt on the next frame. */
	public static void update(Settings.Profile profile) {
		Settings before = settings;
		var profiles = new java.util.HashMap<>(settings.profiles());
		profiles.put(settings.activeProfile(), profile);
		settings = Settings.shareGlobals(before, new Settings(settings.activeProfile(), profiles)); // player-wide preferences reach every profile
		invalidate(before, settings);
		dirty = false;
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
		Settings before = settings;
		var profiles = new java.util.HashMap<>(settings.profiles());
		profiles.replaceAll((k, v) -> id == null || id.equals(k) ? change.apply(v) : v);
		settings = Settings.shareGlobals(before, new Settings(settings.activeProfile(), profiles));
		invalidate(before, settings);
		dirty = false;
		saveSettings();
	}

	/**
	 * Applies a change that depends on the profile (reset to each profile's own default), to every profile, and saves:
	 * one write for the whole change.
	 */
	static void updateEach(java.util.function.BiFunction<String, Settings.Profile, Settings.Profile> change) {
		Settings before = settings;
		var profiles = new java.util.HashMap<>(settings.profiles());
		profiles.replaceAll(change);
		settings = Settings.shareGlobals(before, new Settings(settings.activeProfile(), profiles));
		invalidate(before, settings);
		dirty = false;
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

	/** HUD profiling for the game test: start/stop, then the sorted CPU and wall times (ns) of the last frames. */
	public static void profileHud(boolean on) { NoctenHud.profile(on); }

	public static long[] hudCosts() { return NoctenHud.extractionCosts(); }

	public static long[] drawCounts() { return Ui.drawn.clone(); }

	public static long hudFrames() { return NoctenHud.frames(); }

	public static double hudBaseline() { return NoctenHud.baselineMillis(); }

	public static double[] hudSections() { return NoctenHud.sectionMillis(); }

	public static long[] hudWall() { return NoctenHud.extractionWall(); }

	/** Sorted bytes allocated per HUD extraction while profiling, when the test supplied a probe. */
	public static long[] hudAlloc() { return NoctenHud.extractionAlloc(); }

	/** Test hook: a probe returning the render thread's allocated bytes so far (null: off). */
	public static void hudAllocProbe(java.util.function.LongSupplier probe) { NoctenHud.allocProbe(probe); }

	/** Text-run cache lookups and misses since start (Ui.run), for the profile. */
	public static long[] textRuns() { return new long[] {Ui.runHits, Ui.runMisses}; }
}
