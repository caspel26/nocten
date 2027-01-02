package dev.caspel.nocten.fabric;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;

/**
 * Small client-only preferences that are not part of a HUD profile: the Shift override and return delay, the
 * per-server profile overrides (Settings > Profiles > Server profiles), and the last version Pulse showed. Stored in config/nocten-client.properties,
 * written atomically, never sent anywhere.
 */
final class ClientPrefs {
	private static Path FILE() { return NoctenClient.loader().getConfigDir().resolve("nocten-client.properties"); } // lazy: LabyMod's config dir needs Minecraft, which may not exist yet
	/** Server address (lower case) to profile id, or "auto". Insertion ordered. */
	private static final Map<String, String> servers = new LinkedHashMap<>();
	private static String shiftOverride, pulseSeen;
	private static boolean highContrast;
	/** Settings > Accessibility > Interface sounds: quiet clicks, ticks and chimes in Nocten menus. On by default. */
	private static boolean interfaceSounds = true;
	/** Settings > Screens > Inventory and containers: the Nocten skin of the inventory and creative screens. On by default. */
	private static boolean inventory = true;
	/** Settings > Accessibility > Menu size: 0 Small, 1 Medium, 2 Large (default), 3 Extra large (core MenuMetrics.Size). This computer, every profile. */
	static final int DEFAULT_MENU_SIZE = 2;
	private static int menuSize = DEFAULT_MENU_SIZE;
	/** Settings > Profiles > Return delay: seconds Combat stays after the last sign of a fight (0..30, default 8). */
	static final int DEFAULT_RETURN_DELAY = 8;
	private static int returnDelay = DEFAULT_RETURN_DELAY;
	/** Nexus command names above the slots: 0 the first few times, 1 always, 2 never. */
	private static int nexusLabels, nexusUses;
	/** Which command each Nexus slot runs (a permutation of 0..8). */
	private static final int[] nexusOrder = {0, 1, 2, 3, 4, 5, 6, 7, 8};
	/** The Theme editor's recent colours, newest first (RGB). */
	private static final java.util.List<Integer> recent = new java.util.ArrayList<>();
	/** Nocten key mappings (ids) moved off a default another mod also uses (KeyDefaults): never moved again. */
	private static final java.util.Set<String> keysMoved = new java.util.TreeSet<>();

	/**
	 * The file could not be read and no copy of it could be made: it is never written over this session. When the copy
	 * was made, the defaults are saved from the next change on (as for the settings file) and {@link #error} says so.
	 */
	private static boolean loadFailed;
	private static String error;
	/** LabyMod's "Enabled" switch: off, no Nocten skin takes over a vanilla screen (inventory, containers, chat, death). */
	private static boolean skinsAllowed = true;

	private ClientPrefs() {}

	static void load() {
		servers.clear();
		Properties p = new Properties();
		loadFailed = false;
		error = null;
		try (var in = Files.newInputStream(FILE())) { p.load(in); }
		catch (java.nio.file.NoSuchFileException missing) { return; }
		catch (IOException | IllegalArgumentException e) {
			loadFailed = !NoctenState.damaged(FILE(), "client preferences");
			error = "Could not read client preferences, using defaults: " + e.getMessage()
				+ (loadFailed ? "; they are not saved to protect the file" : "");
			return;
		}
		shiftOverride = blank(p.getProperty("shift.override"));
		pulseSeen = blank(p.getProperty("pulse.seen"));
		highContrast = "true".equals(p.getProperty("a11y.highContrast"));
		interfaceSounds = !"false".equals(p.getProperty("a11y.interfaceSounds"));
		inventory = !"false".equals(p.getProperty("inventory.nocten"));
		menuSize = Math.clamp(parse(p.getProperty("menu.size"), DEFAULT_MENU_SIZE), 0, 3);
		returnDelay = Math.clamp(parse(p.getProperty("shift.returnDelay"), DEFAULT_RETURN_DELAY), 0, 30);
		nexusLabels = Math.clamp(parse(p.getProperty("nexus.labels"), 0), 0, 2);
		nexusUses = Math.max(0, parse(p.getProperty("nexus.uses"), 0));
		order(p.getProperty("nexus.order"));
		keysMoved.clear();
		for (String k : String.valueOf(p.getProperty("keys.moved", "")).split(",")) if (!k.isBlank()) keysMoved.add(k.strip());
		recent.clear();
		for (String v : String.valueOf(p.getProperty("theme.recent", "")).split(",")) {
			try { if (!v.isBlank() && recent.size() < 8) recent.add(Integer.parseInt(v.strip(), 16) & 0xFFFFFF); }
			catch (NumberFormatException ignored) { /* skip a bad entry */ }
		}
		for (int i = 0; i < 200; i++) {
			String v = p.getProperty("server." + i);
			if (v == null) break;
			int eq = v.lastIndexOf('=');
			if (eq > 0) servers.put(v.substring(0, eq).toLowerCase(java.util.Locale.ROOT), v.substring(eq + 1));
		}
	}

	private static String blank(String s) { return s == null || s.isBlank() ? null : s.strip(); }

	private static int parse(String s, int def) {
		try { return s == null ? def : Integer.parseInt(s.strip()); } catch (NumberFormatException e) { return def; }
	}

	/** Reads a Nexus order; anything that is not a permutation of 0..8 keeps the default order. */
	private static void order(String v) {
		int[] def = {0, 1, 2, 3, 4, 5, 6, 7, 8};
		System.arraycopy(def, 0, nexusOrder, 0, 9);
		if (v == null) return;
		String[] parts = v.split(",");
		if (parts.length != 9) return;
		int[] o = new int[9];
		boolean[] seen = new boolean[9];
		for (int i = 0; i < 9; i++) {
			int x = parse(parts[i], -1);
			if (x < 0 || x > 8 || seen[x]) return;
			seen[x] = true;
			o[i] = x;
		}
		System.arraycopy(o, 0, nexusOrder, 0, 9);
	}

	static void save() {
		Properties p = new Properties();
		if (shiftOverride != null) p.setProperty("shift.override", shiftOverride);
		if (pulseSeen != null) p.setProperty("pulse.seen", pulseSeen);
		if (highContrast) p.setProperty("a11y.highContrast", "true");
		if (!interfaceSounds) p.setProperty("a11y.interfaceSounds", "false");
		if (!inventory) p.setProperty("inventory.nocten", "false");
		if (menuSize != DEFAULT_MENU_SIZE) p.setProperty("menu.size", Integer.toString(menuSize));
		if (returnDelay != DEFAULT_RETURN_DELAY) p.setProperty("shift.returnDelay", Integer.toString(returnDelay));
		if (nexusLabels != 0) p.setProperty("nexus.labels", Integer.toString(nexusLabels));
		if (nexusUses != 0) p.setProperty("nexus.uses", Integer.toString(nexusUses));
		StringBuilder o = new StringBuilder();
		for (int i = 0; i < 9; i++) o.append(i == 0 ? "" : ",").append(nexusOrder[i]);
		if (!o.toString().equals("0,1,2,3,4,5,6,7,8")) p.setProperty("nexus.order", o.toString());
		StringBuilder r = new StringBuilder();
		for (int c : recent) r.append(r.isEmpty() ? "" : ",").append(String.format(java.util.Locale.ROOT, "%06X", c));
		if (!r.isEmpty()) p.setProperty("theme.recent", r.toString());
		if (!keysMoved.isEmpty()) p.setProperty("keys.moved", String.join(",", keysMoved));
		int i = 0;
		for (var e : servers.entrySet()) p.setProperty("server." + i++, e.getKey() + "=" + e.getValue());
		if (loadFailed) return; // the unreadable file stays as it is
		try {
			dev.caspel.nocten.core.AtomicFiles.write(FILE(), ".nocten-client-", out -> p.store(out, "Nocten client preferences (local only)"));
		} catch (IOException ignored) { /* preferences are a convenience */ }
	}

	/** Why the file could not be read this session, or null. */
	static String error() { return error; }

	/** LabyMod's switch (see {@link #skinsAllowed}); the Fabric build never turns it off. */
	public static void skinsAllowed(boolean on) { skinsAllowed = on; }
	public static boolean skinsAllowed() { return skinsAllowed; }

	static String shiftOverride() { return shiftOverride; }
	static void shiftOverride(String profile) { shiftOverride = profile; save(); }
	static String pulseSeen() { return pulseSeen; }
	static void pulseSeen(String version) { pulseSeen = version; save(); }

	/** Profile id fixed for this server, or null for automatic. */
	static String serverProfile(String address) {
		String v = address == null ? null : servers.get(address.toLowerCase(java.util.Locale.ROOT));
		return v == null || "auto".equals(v) ? null : v;
	}

	static void serverProfile(String address, String profileOrNull) {
		servers.put(address.toLowerCase(java.util.Locale.ROOT), profileOrNull == null ? "auto" : profileOrNull);
		save();
	}

	static Map<String, String> servers() { return servers; }

	static boolean highContrast() { return highContrast; }
	static void highContrast(boolean v) { highContrast = v; save(); }

	static boolean interfaceSounds() { return interfaceSounds; }
	static void interfaceSounds(boolean v) { interfaceSounds = v; save(); }

	static boolean inventory() { return inventory; }
	static void inventory(boolean v) { inventory = v; save(); }

	static int menuSize() { return menuSize; }
	static void menuSize(int v) { menuSize = Math.clamp(v, 0, 3); save(); }

	static int returnDelay() { return returnDelay; }
	static void returnDelay(int seconds) { returnDelay = Math.clamp(seconds, 0, 30); save(); }

	static int nexusLabels() { return nexusLabels; }
	static void nexusLabels(int v) { nexusLabels = Math.clamp(v, 0, 2); save(); }
	static int nexusUses() { return nexusUses; }
	static void countNexusUse() { if (nexusUses < 5) { nexusUses++; save(); } } // only the first uses matter

	/** The command (0..8) on a Nexus slot (0..8). */
	static int nexusCommand(int slot) { return nexusOrder[Math.clamp(slot, 0, 8)]; }

	/** Puts {@code command} on {@code slot}; the slot that had it takes the one this slot had, so every command stays. */
	static void nexusAssign(int slot, int command) {
		int was = nexusOrder[slot];
		for (int i = 0; i < 9; i++) if (nexusOrder[i] == command) nexusOrder[i] = was;
		nexusOrder[slot] = command;
		save();
	}

	static void nexusResetOrder() { for (int i = 0; i < 9; i++) nexusOrder[i] = i; save(); }

	/** A copy of the Nexus order (Undo of Restore default order). */
	static int[] nexusOrder() { return nexusOrder.clone(); }

	/** Puts back an order from {@link #nexusOrder()}; anything that is not a permutation of 0..8 is ignored. */
	static void nexusOrder(int[] order) {
		if (order == null || order.length != 9) return;
		boolean[] seen = new boolean[9];
		for (int v : order) { if (v < 0 || v > 8 || seen[v]) return; seen[v] = true; }
		System.arraycopy(order, 0, nexusOrder, 0, 9);
		save();
	}

	static boolean nexusDefaultOrder() { for (int i = 0; i < 9; i++) if (nexusOrder[i] != i) return false; return true; }

	static boolean keyMoved(String id) { return keysMoved.contains(id); }
	static void keyMoved(String id, boolean v) { if (v ? keysMoved.add(id) : keysMoved.remove(id)) save(); }

	static java.util.List<Integer> recentColours() { return java.util.Collections.unmodifiableList(recent); }

	static void addRecent(int rgb) {
		recent.remove(Integer.valueOf(rgb & 0xFFFFFF));
		recent.add(0, rgb & 0xFFFFFF);
		while (recent.size() > 8) recent.remove(recent.size() - 1);
		save();
	}
}
