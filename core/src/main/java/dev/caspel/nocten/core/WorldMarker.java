package dev.caspel.nocten.core;

/**
 * The death marker: where the player died, kept for this session only. After the respawn it shows on the compass and
 * as a faint diamond over the spot; it fades out within {@link #FADE_FROM} blocks, is dismissed on arrival
 * ({@link #REACHED} blocks) and expires {@link #LIFETIME_MS} after the respawn. Also the screen projection the world
 * diamond uses, with clamping to the screen edges. Pure maths, no allocation.
 */
public final class WorldMarker {
	public static final double FADE_FROM = 6, REACHED = 2;
	public static final long LIFETIME_MS = 15 * 60 * 1000L;

	private double x, y, z;
	private String dimension;
	private boolean died, live;
	private long since;

	/** Records a death at (x, y, z) in {@code dimension}; the marker waits for the respawn. */
	public void died(double x, double y, double z, String dimension) {
		this.x = x; this.y = y; this.z = z; this.dimension = dimension;
		died = true;
		live = false;
	}

	/** The player is alive again: the marker starts its lifetime. Does nothing without a recorded death. */
	public void respawned(long nowMs) {
		if (!died) return;
		died = false;
		live = true;
		since = nowMs;
	}

	public void clear() { died = false; live = false; dimension = null; }

	public boolean waiting() { return died; }

	/** True while the marker should be drawn for a player at (px, pz) in {@code dim}; dismisses itself on arrival or expiry. */
	public boolean active(double px, double py, double pz, String dim, long nowMs) {
		if (!live) return false;
		if (nowMs - since >= LIFETIME_MS) { clear(); return false; }
		if (dimension == null || !dimension.equals(dim)) return false;
		if (distance(px, py, pz) <= REACHED) { clear(); return false; }
		return true;
	}

	public double x() { return x; }
	public double y() { return y; }
	public double z() { return z; }

	public double distance(double px, double py, double pz) {
		double dx = x - px, dy = y - py, dz = z - pz;
		return Math.sqrt(dx * dx + dy * dy + dz * dz);
	}

	/** Opacity by distance: 1 beyond {@link #FADE_FROM}, fading to 0 at {@link #REACHED}. */
	public static double fade(double distance) {
		return Ease.clamp01((distance - REACHED) / (FADE_FROM - REACHED));
	}

	/** The compass bearing of a point {@code dx}, {@code dz} away: 0 north (-Z), 90 east, clockwise, 0..360. */
	public static double compassBearing(double dx, double dz) {
		return Math.floorMod(Math.round(Math.toDegrees(Math.atan2(-dx, dz)) * 1000) + 180_000, 360_000) / 1000.0;
	}

	/**
	 * Projects a point {@code dx, dy, dz} from the camera (world axes) onto a {@code w} x {@code h} screen for a camera
	 * with Minecraft's {@code yaw} and {@code pitch} (degrees, pitch positive looking down) and a vertical field of view
	 * {@code fovY}. A point outside the screen, or behind the camera, is clamped to the screen inset by {@code side}
	 * (left and right), {@code top} and {@code bottom}, in the direction it lies in.
	 *
	 * @param out x, y on screen, then 1 if the point is visible where it is, 0 if clamped to an edge
	 */
	public static void project(double dx, double dy, double dz, double yaw, double pitch, double fovY, double w, double h,
			double side, double top, double bottom, double[] out) {
		double ya = Math.toRadians(yaw), pa = Math.toRadians(pitch);
		double sy = Math.sin(ya), cy = Math.cos(ya), sp = Math.sin(pa), cp = Math.cos(pa);
		// camera basis: right (-cos y, 0, -sin y), up (-sin y sin p, cos p, cos y sin p), forward (-sin y cos p, -sin p, cos y cos p)
		double cx = -cy * dx - sy * dz;
		double cyv = -sy * sp * dx + cp * dy + cy * sp * dz;
		double cz = -sy * cp * dx - sp * dy + cy * cp * dz;
		double half = Math.tan(Math.toRadians(Math.clamp(fovY, 1, 179)) / 2), aspect = w / h;
		double mx = w / 2, my = h / 2;
		double x0 = Math.min(side, mx), x1 = Math.max(w - side, mx), y0 = Math.min(top, my), y1 = Math.max(h - bottom, my);
		if (cz > 1e-3) {
			double sx = mx + cx / (cz * half * aspect) * (w / 2), syy = my - cyv / (cz * half) * (h / 2);
			if (sx >= x0 && sx <= x1 && syy >= y0 && syy <= y1) { out[0] = sx; out[1] = syy; out[2] = 1; return; }
			edge(sx - mx, syy - my, mx, my, x0, x1, y0, y1, out);
			return;
		}
		// behind (or level with) the camera: the direction across the screen it lies in; straight behind reads as down
		double vx = cx, vy = -cyv;
		if (Math.abs(vx) < 1e-6 && Math.abs(vy) < 1e-6) vy = 1;
		edge(vx, vy, mx, my, x0, x1, y0, y1, out);
	}

	/**
	 * How far in front of a camera with {@code yaw} and {@code pitch} the point {@code dx, dy, dz} lies, along the view
	 * direction (negative: behind). Waypoint diamonds use it to hide themselves when behind the player.
	 */
	public static double depth(double dx, double dy, double dz, double yaw, double pitch) {
		double ya = Math.toRadians(yaw), pa = Math.toRadians(pitch);
		return -Math.sin(ya) * Math.cos(pa) * dx - Math.sin(pa) * dy + Math.cos(ya) * Math.cos(pa) * dz;
	}

	/** From the centre (mx, my) along (vx, vy) to the inset rectangle's edge. */
	private static void edge(double vx, double vy, double mx, double my, double x0, double x1, double y0, double y1, double[] out) {
		double t = Double.MAX_VALUE;
		if (vx > 0) t = Math.min(t, (x1 - mx) / vx); else if (vx < 0) t = Math.min(t, (x0 - mx) / vx);
		if (vy > 0) t = Math.min(t, (y1 - my) / vy); else if (vy < 0) t = Math.min(t, (y0 - my) / vy);
		if (t == Double.MAX_VALUE || t < 0) t = 0;
		out[0] = Math.clamp(mx + vx * t, x0, x1);
		out[1] = Math.clamp(my + vy * t, y0, y1);
		out[2] = 0;
	}
}
