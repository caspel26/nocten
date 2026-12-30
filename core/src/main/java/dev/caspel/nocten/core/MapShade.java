package dev.caspel.nocten.core;

/**
 * Colours of the minimap's terrain and of waypoints. The terrain starts from the game's own map colour of the top
 * block (the colours of a vanilla map, tinted by the biome for grass, leaves and water); Nocten then adds soft relief
 * (lighter where the ground rises toward the north-west light, darker where it falls), deepens water with its depth
 * and calms the colours a little so the map sits in the HUD instead of shouting over it. Pure, no allocation.
 */
public final class MapShade {
	private MapShade() {}

	/** Relief strength per block of height difference, and its limits. */
	static final double RELIEF = 0.11, RELIEF_MIN = 0.62, RELIEF_MAX = 1.3;

	/**
	 * Relief: the column at height {@code h} against its north and west neighbours ({@code hN}, {@code hW}); light
	 * comes from the north-west. A flat column keeps its colour.
	 */
	public static int relief(int rgb, int h, int hN, int hW) {
		double d = (h - hN) * 0.6 + (h - hW) * 0.4;
		double k = Math.clamp(1 + Math.clamp(d, -4, 4) * RELIEF, RELIEF_MIN, RELIEF_MAX);
		return scale(rgb, k);
	}

	/**
	 * Relief from all four neighbours (central differences, still lit from the north-west): smoother than
	 * {@link #relief(int, int, int, int)} and subtle, with a softer cap, so a hillside reads as form and a one-block
	 * step does not look like an outline. An unknown neighbour should be passed as {@code h}.
	 */
	public static int relief4(int rgb, int h, int hN, int hS, int hW, int hE) {
		double d = (hS - hN) * 0.5 * 0.6 + (hE - hW) * 0.5 * 0.4;
		d += (h - hN) * 0.25 + (h - hW) * 0.15; // keep a little of the one-sided edge so ridges still have a lit side
		double k = Math.clamp(1 + Math.clamp(d, -3.5, 3.5) * 0.135, 0.7, 1.26);
		return scale(rgb, k);
	}

	/**
	 * Water seen from above: shallow water lets the bed's warmth through and is lighter at the shore (depth 1), deep
	 * water darkens toward navy; past 12 blocks it stays the same.
	 */
	public static int water(int waterRgb, int depth) {
		double t = Ease.clamp01((depth - 1) / 11.0);
		int deep = mix(waterRgb, 0x0B1638, 0.62);
		int c = mix(mix(waterRgb, 0xFFFFFF, depth <= 1 ? 0.22 : 0.06), deep, Math.sqrt(t));
		return c;
	}

	/**
	 * Calms a terrain colour: 8% less saturated, a little deeper overall (so pale plains grass does not glare against the
	 * dark glass), and its darkest tones lifted a touch so caves are not black holes.
	 */
	public static int tone(int rgb) {
		int r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
		double l = 0.2126 * r + 0.7152 * g + 0.0722 * b;
		double s = 0.92;
		r = lift(l + (r - l) * s);
		g = lift(l + (g - l) * s);
		b = lift(l + (b - l) * s);
		return (r << 16) | (g << 8) | b;
	}

	private static int lift(double v) { return (int) Math.round(Math.clamp(12 + v * 0.88, 0, 255)); }

	/**
	 * A faint, fixed per-block grain (about 3%), so a field of one block type reads as ground rather than a flat fill.
	 * Deterministic: the same block always gets the same grain.
	 */
	public static int grain(int rgb, int x, int z) {
		int h = x * 0x45D9F3B ^ z * 0x2C1B3C6D;
		h ^= h >>> 15;
		h *= 0x2C1B3C6D;
		h ^= h >>> 13;
		return scale(rgb, 0.97 + ((h & 255) / 255.0) * 0.06);
	}

	/**
	 * Height tint for the cave view: ground above the player's feet is lifted and warmed, ground below is darkened and
	 * cooled, so a ramp, a step or a pit reads without a legend. {@code dy}: the column's height minus the feet's,
	 * limited to six blocks either way. Level ground keeps its colour.
	 */
	public static int levelTint(int rgb, int dy) {
		int d = Math.clamp(dy, -6, 6);
		if (d == 0) return rgb;
		if (d > 0) return mix(scale(rgb, 1 + 0.045 * d), 0xFFE2B0, 0.03 * d);
		return mix(scale(rgb, 1 + 0.1 * d), 0x1A2A5A, -0.05 * d);
	}

	/** Separate cool rock from traversable floors even in pale stone or dark deepslate. */
	public static int caveWall(int rgb) {
		return mix(scale(rgb, 0.18), 0x202035, 0.65);
	}

	public static int caveFloor(int rgb, int dy) {
		double lift = Math.max(0, 105 - luma(rgb));
		int base = mix(rgb, 0xE2DFEF, lift / 225);
		return levelTint(base, dy);
	}

	/** Multiplies a colour's channels by {@code k}, clamped. */
	public static int scale(int rgb, double k) {
		int r = (int) Math.round(Math.clamp(((rgb >> 16) & 255) * k, 0, 255));
		int g = (int) Math.round(Math.clamp(((rgb >> 8) & 255) * k, 0, 255));
		int b = (int) Math.round(Math.clamp((rgb & 255) * k, 0, 255));
		return (r << 16) | (g << 8) | b;
	}

	public static int mix(int a, int b, double t) {
		t = Ease.clamp01(t);
		int r = (int) Math.round(((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
		int g = (int) Math.round(((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
		int bb = (int) Math.round((a & 255) * (1 - t) + (b & 255) * t);
		return (r << 16) | (g << 8) | bb;
	}

	/** RGB to the ABGR int an RGBA texture holds in memory (little endian), with alpha {@code a}. */
	public static int abgr(int rgb, int a) {
		return (a << 24) | ((rgb & 255) << 16) | (rgb & 0xFF00) | ((rgb >> 16) & 255);
	}

	/** Saturation-free brightness 0..255, for tests and contrast checks. */
	public static double luma(int rgb) {
		return 0.2126 * ((rgb >> 16) & 255) + 0.7152 * ((rgb >> 8) & 255) + 0.0722 * (rgb & 255);
	}

	/**
	 * Fixed waypoint colours next to the theme's two: sky, coral, teal and amber. Sky took the place of the theme's
	 * highlight ("Glow"), which was almost the thread's own colour in several themes.
	 */
	public static final int SKY = 0x7FB8FF, CORAL = 0xFF7F6E, TEAL = 0x4FD6C6, AMBER = 0xFFC45E;
	public static final String[] COLOUR_NAMES = {"Thread", "Light", "Sky", "Coral", "Teal", "Amber"};

	/**
	 * The six waypoint colours: the theme's structure (thread) and selection, then sky, coral, teal and amber. The
	 * theme's colours follow theme changes, so a waypoint keeps its place in the palette, not a fixed RGB.
	 */
	public static int waypointColour(int index, Themes.Colors c) {
		return switch (Math.floorMod(index, Waypoint.COLOURS)) {
			case 0 -> c.structure();
			case 1 -> c.selection();
			case 2 -> SKY;
			case 3 -> CORAL;
			case 4 -> TEAL;
			default -> AMBER;
		};
	}
}
