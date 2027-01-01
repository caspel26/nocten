package dev.caspel.nocten.fabric;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Pulse: what changed in Nocten, from the changelog bundled in the mod jar (assets/nocten/pulse/changelog.txt).
 * Local only: nothing is fetched or sent. The first time a new version runs the pause rail says "What's new";
 * after Pulse has been opened once it says "Up to date". A fresh install starts at "Up to date".
 */
final class Pulse {
	private static Map<String, List<String>> log;
	private static Map<String, List<Change>> grouped;

	/** One change of a release: its group (New, Improved, Fixed), the sentence, and where it lives (or null). */
	record Change(String group, String text, String link) {}

	private Pulse() {}

	static String version() {
		return NoctenClient.loader().getModContainer("nocten").map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("dev");
	}

	/** Version without a pre-release suffix ("0.1.0-dev" reads the "0.1.0" section). */
	static String release() {
		String v = version();
		int dash = v.indexOf('-');
		return dash > 0 ? v.substring(0, dash) : v;
	}

	/** Releases newest first, each with its lines (the sentences only). */
	static Map<String, List<String>> changelog() {
		if (log != null) return log;
		log = new LinkedHashMap<>();
		for (var e : changes().entrySet()) {
			List<String> lines = new ArrayList<>();
			for (Change c : e.getValue()) lines.add(c.text());
			log.put(e.getKey(), lines);
		}
		return log;
	}

	/** Releases newest first, each with its changes in file order (grouped by the "### Group" headings). */
	static Map<String, List<Change>> changes() {
		if (grouped != null) return grouped;
		grouped = new LinkedHashMap<>();
		try (var in = Pulse.class.getResourceAsStream("/assets/nocten/pulse/changelog.txt")) {
			if (in == null) return grouped;
			String cur = null, group = "New";
			for (String line : new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)).lines().toList()) {
				if (line.startsWith("### ")) group = line.substring(4).strip();
				else if (line.startsWith("## ")) { cur = line.substring(3).strip(); group = "New"; grouped.put(cur, new ArrayList<>()); }
				else if (cur != null && line.startsWith("- ")) {
					String t = line.substring(2).strip(), link = null;
					int arrow = t.lastIndexOf(" → ");
					if (arrow > 0) { link = t.substring(arrow + 3).strip(); t = t.substring(0, arrow).strip(); }
					grouped.get(cur).add(new Change(group, t, link));
				}
			}
		} catch (IOException ignored) { /* an empty Pulse is honest */ }
		return grouped;
	}

	static List<String> current() { return changelog().getOrDefault(release(), List.of()); }

	static boolean hasNew() { return !release().equals(ClientPrefs.pulseSeen()) && !current().isEmpty(); }

	static void markSeen() { if (!release().equals(ClientPrefs.pulseSeen())) ClientPrefs.pulseSeen(release()); }

	static String hint() { return hasNew() ? "What's new" : "Up to date"; }
}
