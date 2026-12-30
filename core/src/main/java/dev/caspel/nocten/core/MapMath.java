package dev.caspel.nocten.core;

/**
 * Minimap geometry: zoom, turning a world offset into map coordinates (north up or turning with the view), holding
 * points that fall outside on the ring's edge, the Nether / Overworld conversion, and the size of waypoint diamonds
 * floating in the world. Pure maths, no allocation.
 *
 * <p>Map coordinates are in gu from the map's centre, x to the right and y down. Minecraft's yaw: 0 faces south (+Z),
 * 90 west (-X), 180 north, 270 east.
 */
public final class MapMath {
	private MapMath() {}

	/** Diameter of the minimap in gu (a 68-gu circle or rounded square). */
	public static final double SIZE = 68;

	/** Blocks per gu at zoom 1, 2 and 4: 1x shows 136 blocks across, 2x 68, 4x 34. */
	public static double blocksPerGu(int zoom) { return 2.0 / Math.max(1, zoom); }

	/**
	 * Turns a world offset ({@code dx}, {@code dz}) from the player into map gu. North up: north is up and east right.
	 * Turning with the view: the way the player faces ({@code yaw}) is up. {@code out} receives x, y.
	 */
	public static void toMap(double dx, double dz, double yaw, boolean northUp, double blocksPerGu, double[] out) {
		double a = Math.toRadians(northUp ? 180 : yaw);
		double fx = -Math.sin(a), fz = Math.cos(a); // facing
		double rx = -Math.cos(a), rz = -Math.sin(a); // the player's right
		out[0] = (dx * rx + dz * rz) / blocksPerGu;
		out[1] = -(dx * fx + dz * fz) / blocksPerGu;
	}

	/** The map's rotation in radians for drawing things that turn with it (north marker): 0 when north is up. */
	public static double rotation(double yaw, boolean northUp) { return northUp ? 0 : Math.toRadians(180 - yaw); }

	/**
	 * Holds a map point inside a circle (or, {@code square}, a rounded square with 20% corners) of {@code radius} gu: points outside move onto
	 * the edge along the line from the centre. Returns true when the point was outside. {@code out} receives x, y.
	 */
	public static boolean clampToEdge(double x, double y, double radius, boolean square, double[] out) {
		double r = square ? Math.max(Math.abs(x), Math.abs(y)) : Math.hypot(x, y);
		if (r == 0) { out[0] = out[1] = 0; return false; }
		double k = radius / r;
		if (square) {
			// In the corner, intersect the bearing (1, slope) with the arc centred at (0.6, 0.6).
			double slope = Math.min(Math.abs(x), Math.abs(y)) / r;
			if (slope > 0.6) {
				double a = 1 + slope * slope, b = 0.6 * (1 + slope);
				k *= (b + Math.sqrt(b * b - a * 0.56)) / a;
			}
		}
		if (k >= 1) { out[0] = x; out[1] = y; return false; }
		out[0] = x * k;
		out[1] = y * k;
		return true;
	}

	/** Follow the shortest turn, dropping stale headings after a pause or a sudden camera change. */
	public static double heading(double previous, double target, double dt) {
		double delta = Math.IEEEremainder(target - previous, 360);
		if (!Double.isFinite(delta) || dt > 0.15 || Math.abs(delta) > 60) return target;
		return Ease.approach(target - delta, target, 36, dt, 0.02);
	}

	/** Overworld block to Nether block (divided by 8, rounded down like the game's portals). */
	public static int toNether(int overworld) { return Math.floorDiv(overworld, 8); }

	/** Nether block to Overworld block. */
	public static int toOverworld(int nether) { return nether * 8; }

	/**
	 * Size factor of a waypoint diamond floating in the world: a little larger close by, smaller far away, between
	 * 0.7 and 1.15, falling smoothly from 8 to 400 blocks (logarithmic, so far waypoints keep a readable size).
	 */
	public static double markerScale(double distance) {
		double t = Ease.clamp01(Math.log(Math.max(8, distance) / 8) / Math.log(400 / 8.0));
		return 1.15 - 0.45 * t;
	}

	/** Human distance: "12 m", "1.2 km" past 1000 blocks, "12 km" past 10 000. */
	public static String distance(double blocks) {
		long m = Math.round(blocks);
		if (m < 1000) return m + " m";
		if (m < 10_000) return (m / 100) / 10 + "." + (m / 100) % 10 + " km";
		return (m / 1000) + " km";
	}
}
