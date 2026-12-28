package dev.caspel.nocten.core;

import java.util.Locale;

/**
 * Which world a waypoint belongs to: {@code server:<host>[:port]} for a multiplayer server (lower case, the default
 * port 25565 dropped, so "Play.Example.net:25565" and "play.example.net" are the same server) and
 * {@code local:<folder>} for a singleplayer world (its save folder name, which stays the same when the world is
 * renamed). Dimensions are kept per waypoint, see {@link Waypoint#dimension()}.
 */
public final class WorldKey {
	private WorldKey() {}

	public static String server(String address) {
		String a = address == null ? "" : address.strip().toLowerCase(Locale.ROOT);
		if (a.endsWith(".")) a = a.substring(0, a.length() - 1);
		if (a.endsWith(":25565") && !a.startsWith("[")) a = a.substring(0, a.length() - 6);
		else if (a.startsWith("[") && a.endsWith("]:25565")) a = a.substring(0, a.length() - 6);
		while (a.endsWith(".")) a = a.substring(0, a.length() - 1);
		return "server:" + (a.isEmpty() ? "unknown" : a);
	}

	public static String local(String folder) {
		String f = folder == null ? "" : folder.strip();
		return "local:" + (f.isEmpty() ? "world" : f);
	}

	/** A short label for the list screen: the host, or the world folder. */
	public static String label(String key) {
		if (key == null) return "";
		int c = key.indexOf(':');
		return c < 0 ? key : key.substring(c + 1);
	}
}
