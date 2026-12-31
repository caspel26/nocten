package dev.caspel.nocten.core;

/**
 * Durability shared by the selected-slot ring and the equipment module, so both agree on what "low" and "critical"
 * mean: a warning at {@link #WARN} left and a critical state at {@link #CRITICAL} left.
 */
public final class Durability {
	private Durability() {}

	/** Share left at which the ring warns with a soft pulse and armour appears on the left of the HUD. */
	public static final double WARN = 0.15;
	/** Share left at which the pulse grows stronger and faster. */
	public static final double CRITICAL = 0.05;

	/** Share left under which the Ward opens its per-piece readout on its own (no warning colour yet). */
	public static final double DETAIL = 0.60;

	public static final int OK = 0, LOW = 1, CRIT = 2;

	/** True when a worn piece is far enough down that the Ward shows which one: under {@link #DETAIL} left. */
	public static boolean detail(double left) { return left < DETAIL; }

	/** Share of durability left, 0..1; 1 for anything that cannot be damaged. */
	public static double left(int damage, int max) {
		if (max <= 0) return 1;
		return Ease.clamp01(1 - damage / (double) max);
	}

	/** The ring is drawn only for a damageable item that has taken damage (a fresh tool needs no gauge). */
	public static boolean shown(boolean damageable, int damage, int max) { return damageable && max > 0 && damage > 0; }

	/** How long the held item's tag stays after the item is selected, when it is not low, in ms. */
	public static final long TAG_MS = 2200;

	/**
	 * Whether the knot's gauge is drawn for the held item: never with Off; with When low only at {@link #WARN} or less;
	 * with When damaged whenever it has taken damage ({@link #shown}).
	 */
	public static boolean ringShown(Settings.HeldDurability mode, boolean damageable, int damage, int max) {
		if (mode == Settings.HeldDurability.OFF || !shown(damageable, damage, max)) return false;
		return mode == Settings.HeldDurability.DAMAGED || level(left(damage, max)) != OK;
	}

	/**
	 * Whether the held item's percentage tag shows: at {@link #WARN} or less it stays (both modes but Off); a damaged
	 * item that is not low shows it with When damaged only, for {@link #TAG_MS} after it was selected.
	 */
	public static boolean tagShown(Settings.HeldDurability mode, boolean damageable, int damage, int max, long sinceSelectedMs) {
		if (!ringShown(mode, damageable, damage, max)) return false;
		return level(left(damage, max)) != OK || (sinceSelectedMs >= 0 && sinceSelectedMs < TAG_MS);
	}

	/** Whole percent left for a tag: 1..100 while anything is left (a worn tool never reads 0% before it breaks). */
	public static int percent(double left) {
		if (left <= 0) return 0;
		return (int) Math.clamp(Math.round(left * 100), 1, 100);
	}

	public static int level(double left) { return left <= CRITICAL ? CRIT : left <= WARN ? LOW : OK; }

	/**
	 * Warning pulse 0..1: none when fine; a soft 0.8 Hz breath when low; a stronger 1.6 Hz one when critical. With
	 * Reduced motion the level is steady (0.5 and 1).
	 */
	public static double pulse(int level, double seconds, boolean reduced) {
		if (level == OK) return 0;
		if (reduced) return level == CRIT ? 1 : 0.5;
		double hz = level == CRIT ? 1.6 : 0.8;
		double wave = 0.5 - 0.5 * Math.cos(2 * Math.PI * hz * seconds);
		return level == CRIT ? 0.45 + 0.55 * wave : 0.5 * wave;
	}

	/**
	 * A point along the ring segment: the upper two edges of a diamond of half-diagonal {@code r} centred on (0, 0),
	 * from its left vertex over the top vertex to its right vertex. {@code f} 0..1 along that path. Writes x, y.
	 */
	public static void ringPoint(double f, double r, double[] out) {
		f = Ease.clamp01(f);
		if (f <= 0.5) { double t = f * 2; out[0] = -r + r * t; out[1] = -r * t; }
		else { double t = (f - 0.5) * 2; out[0] = r * t; out[1] = -r + r * t; }
	}
}
