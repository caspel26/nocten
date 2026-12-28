package dev.caspel.nocten.fabric;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Small client-only preferences that are not part of a HUD profile: the Shift override, the per-server profile
 * overrides (Settings > Server), and the last version Pulse showed. Stored in config/nocten-client.properties,
 * written atomically, never sent anywhere.
 */
final class ClientPrefs {
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("nocten-client.properties");
	/** Server address (lower case) to profile id, or "auto". Insertion ordered. */
	private static final Map<String, String> servers = new LinkedHashMap<>();
	private static String shiftOverride, pulseSeen;

	private ClientPrefs() {}

	static void load() {
		servers.clear();
		Properties p = new Properties();
		try (var in = Files.newInputStream(FILE)) { p.load(in); } catch (IOException | IllegalArgumentException e) { return; }
		shiftOverride = blank(p.getProperty("shift.override"));
		pulseSeen = blank(p.getProperty("pulse.seen"));
		for (int i = 0; i < 200; i++) {
			String v = p.getProperty("server." + i);
			if (v == null) break;
			int eq = v.lastIndexOf('=');
			if (eq > 0) servers.put(v.substring(0, eq), v.substring(eq + 1));
		}
	}

	private static String blank(String s) { return s == null || s.isBlank() ? null : s.strip(); }

	static void save() {
		Properties p = new Properties();
		if (shiftOverride != null) p.setProperty("shift.override", shiftOverride);
		if (pulseSeen != null) p.setProperty("pulse.seen", pulseSeen);
		int i = 0;
		for (var e : servers.entrySet()) p.setProperty("server." + i++, e.getKey() + "=" + e.getValue());
		try {
			Files.createDirectories(FILE.getParent());
			Path tmp = Files.createTempFile(FILE.getParent(), ".nocten-client-", ".tmp");
			try (var out = Files.newOutputStream(tmp)) { p.store(out, "Nocten client preferences (local only)"); }
			Files.move(tmp, FILE, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException ignored) { /* preferences are a convenience */ }
	}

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
}
