package dev.caspel.nocten.core;

/**
 * Being hit, as the HUD shows it: the low-health vignette, the hearts' ghost (audit #16/#17), the thread's shiver and
 * the damage direction arc. Pure maths in gu, milliseconds and degrees; no allocation.
 */
public final class HitFeedback {
	private HitFeedback() {}

	// ---- low-health vignette ----
	/** How far the vignette reaches in from each edge, in gu. */
	public static final double VIGNETTE_DEPTH = 28;
	/** Breath period of the vignette in seconds (slow: a calm warning, not an alarm). */
	public static final double VIGNETTE_PERIOD = 1.8;

	private static double breath(double seconds) { return 0.5 - 0.5 * Math.cos(2 * Math.PI * seconds / VIGNETTE_PERIOD); }

	/** Opacity at the middle of an edge: 12..18%, steady 14% with Reduced motion. */
	public static double vignetteEdge(double seconds, boolean reduced) { return reduced ? 0.14 : 0.12 + 0.06 * breath(seconds); }

	/** Opacity at a corner: 18..32%, steady 24% with Reduced motion. */
	public static double vignetteCorner(double seconds, boolean reduced) { return reduced ? 0.24 : 0.18 + 0.14 * breath(seconds); }

	/**
	 * What a corner light must add on top of two crossing edge bands (which already compose to {@code 1-(1-e)²}) to
	 * reach the corner opacity {@code corner}.
	 */
	public static double cornerExtra(double edge, double corner) {
		double crossed = 1 - (1 - edge) * (1 - edge);
		if (corner <= crossed) return 0;
		return (corner - crossed) / (1 - crossed);
	}

	// ---- hearts (audit #16/#17) ----
	/** Lost hearts stay solid white this long... */
	public static final int GHOST_HOLD_MS = 140;
	/** ...then drain as a translucent ghost over this long. */
	public static final int GHOST_DRAIN_MS = 380;

	/** The ghost's health {@code ms} after a hit that took it from {@code from} to {@code to}. */
	public static double ghost(double from, double to, double ms) {
		if (ms <= GHOST_HOLD_MS) return from;
		double t = Ease.clamp01((ms - GHOST_HOLD_MS) / GHOST_DRAIN_MS);
		return from + (to - from) * Ease.outCubic(t);
	}

	/** The ghost hearts' opacity: 0.9 while held, then 0.5 fading to 0.2 as they drain; 0 once drained. */
	public static double ghostAlpha(double ms) {
		if (ms < 0) return 0;
		if (ms <= GHOST_HOLD_MS) return 0.9;
		double t = (ms - GHOST_HOLD_MS) / GHOST_DRAIN_MS;
		return t >= 1 ? 0 : 0.5 - 0.3 * t;
	}

	// ---- the thread's shiver ----
	public static final int SHIVER_MS = 200;

	/** Vertical offset of the hotbar group in gu {@code ms} after a hit: a 24 Hz shiver from 1.2 gu, decaying to 0. */
	public static double shiver(double ms) {
		if (ms < 0 || ms >= SHIVER_MS) return 0;
		double t = ms / SHIVER_MS, k = (1 - t) * (1 - t);
		return 1.2 * k * Math.sin(2 * Math.PI * 24 * ms / 1000.0);
	}

	// ---- damage direction ----
	public static final int ARC_MS = 250;

	/**
	 * Where a damage source is relative to the view, in degrees: 0 ahead, 90 to the right, -90 to the left, ±180
	 * behind. {@code dx}, {@code dz} from the player to the source in world axes; {@code yaw} is Minecraft's (0 faces
	 * +Z, 90 faces -X).
	 */
	public static double relativeAngle(double dx, double dz, double yaw) {
		double bearing = Math.toDegrees(Math.atan2(-dx, dz));
		return wrap(bearing - yaw);
	}

	/** An angle in degrees wrapped to -180..180. */
	public static double wrap(double deg) {
		double d = (deg % 360 + 540) % 360 - 180;
		return d == -180 ? 180 : d;
	}

	/**
	 * Where the arc for {@code angle} sits, relative to the screen centre in gu: on an ellipse {@code rx} wide that
	 * reaches {@code top} gu up and only {@code bottom} gu down (the hotbar and status rows stay clear). Writes x, y.
	 */
	public static void arcPoint(double angle, double rx, double top, double bottom, double[] out) {
		double a = Math.toRadians(angle), c = Math.cos(a);
		double ry = top + (bottom - top) * (1 - c) / 2;
		out[0] = rx * Math.sin(a);
		out[1] = -ry * c;
	}

	/** The arc's opacity {@code ms} after the hit: in over 30 ms, then out by {@link #ARC_MS}. */
	public static double arcAlpha(double ms) {
		if (ms < 0 || ms >= ARC_MS) return 0;
		if (ms < 30) return ms / 30;
		double t = (ms - 30) / (ARC_MS - 30);
		return (1 - t) * (1 - t * 0.5);
	}
}
