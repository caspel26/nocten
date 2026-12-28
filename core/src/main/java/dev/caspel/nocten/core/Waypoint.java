package dev.caspel.nocten.core;

/**
 * A saved place: the world it belongs to ({@link WorldKey}), its dimension id, a block position, a colour from the
 * six-colour waypoint palette ({@link MapShade#waypointColour}), whether it is shown, and whether it is the automatic
 * Death waypoint. Names are cleaned: no control characters, trimmed, at most {@link #NAME_MAX} characters.
 */
public record Waypoint(String world, String dimension, int x, int y, int z, int colour, boolean visible, boolean death, String name) {
	public static final int NAME_MAX = 32, KEY_MAX = 160, COLOURS = 6;
	/** Coordinates beyond the world border (30 million) are rejected when reading. */
	public static final int COORD_MAX = 30_000_000;

	public Waypoint {
		world = clip(world == null ? "" : world.strip(), KEY_MAX);
		dimension = clip(dimension == null || dimension.isBlank() ? "minecraft:overworld" : dimension.strip(), KEY_MAX);
		colour = Math.floorMod(colour, COLOURS);
		name = cleanName(name);
		x = Math.clamp(x, -COORD_MAX, COORD_MAX);
		z = Math.clamp(z, -COORD_MAX, COORD_MAX);
		y = Math.clamp(y, -4096, 4096);
	}

	/** The name with control characters removed, trimmed and clipped; "Waypoint" when nothing is left. */
	public static String cleanName(String s) {
		if (s == null) return "Waypoint";
		StringBuilder b = new StringBuilder(s.length());
		s.codePoints().filter(cp -> !Character.isISOControl(cp) && cp != 0x2028 && cp != 0x2029).forEach(b::appendCodePoint);
		String t = b.toString().strip();
		if (t.isEmpty()) return "Waypoint";
		return clip(t, NAME_MAX);
	}

	private static String clip(String s, int max) {
		if (s.codePointCount(0, s.length()) <= max) return s;
		return s.substring(0, s.offsetByCodePoints(0, max)).strip();
	}

	public Waypoint withName(String v) { return new Waypoint(world, dimension, x, y, z, colour, visible, death, v); }
	public Waypoint withColour(int v) { return new Waypoint(world, dimension, x, y, z, v, visible, death, name); }
	public Waypoint withVisible(boolean v) { return new Waypoint(world, dimension, x, y, z, colour, v, death, name); }

	/** Distance in blocks from a point to the centre of the waypoint's block. */
	public double distance(double px, double py, double pz) {
		double dx = x + 0.5 - px, dy = y + 0.5 - py, dz = z + 0.5 - pz;
		return Math.sqrt(dx * dx + dy * dy + dz * dz);
	}
}
