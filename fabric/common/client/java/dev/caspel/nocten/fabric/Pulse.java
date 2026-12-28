package dev.caspel.nocten.fabric;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Pulse: what changed in Nocten, from the changelog bundled in the mod jar (assets/nocten/pulse/changelog.txt).
 * Local only: nothing is fetched or sent. The first time a new version runs the pause rail says "What's new";
 * after Pulse has been opened once it says "Nothing new". A fresh install starts at "Nothing new".
 */
final class Pulse {
	private static Map<String, List<String>> log;

	private Pulse() {}

	static String version() {
		return FabricLoader.getInstance().getModContainer("nocten").map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("dev");
	}

	/** Version without a pre-release suffix ("0.1.0-dev" reads the "0.1.0" section). */
	static String release() {
		String v = version();
		int dash = v.indexOf('-');
		return dash > 0 ? v.substring(0, dash) : v;
	}

	/** Releases newest first, each with its lines. */
	static Map<String, List<String>> changelog() {
		if (log != null) return log;
		log = new LinkedHashMap<>();
		try (var in = Pulse.class.getResourceAsStream("/assets/nocten/pulse/changelog.txt")) {
			if (in == null) return log;
			String cur = null;
			for (String line : new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)).lines().toList()) {
				if (line.startsWith("## ")) { cur = line.substring(3).strip(); log.put(cur, new ArrayList<>()); }
				else if (cur != null && line.startsWith("- ")) log.get(cur).add(line.substring(2).strip());
			}
		} catch (IOException ignored) { /* an empty Pulse is honest */ }
		return log;
	}

	static List<String> current() { return changelog().getOrDefault(release(), List.of()); }

	static boolean hasNew() { return !release().equals(ClientPrefs.pulseSeen()) && !current().isEmpty(); }

	static void markSeen() { if (!release().equals(ClientPrefs.pulseSeen())) ClientPrefs.pulseSeen(release()); }

	static String hint() { return hasNew() ? "What's new" : "Nothing new"; }
}
