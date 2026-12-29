package dev.caspel.nocten.core;

/**
 * The four read-only pills in the inventory header: health in points, food points, armour points and the experience
 * level, in that order. Absorption is a separate gold addend ("20+4"). Pills grow toward the title for long values and
 * move to a row above the card when the title would collide.
 */
public final class InventoryStats {
	private InventoryStats() {}

	public static final int HEALTH = 0, FOOD = 1, ARMOUR = 2, LEVEL = 3;
	/** Pill width at rest and per extra character beyond two. */
	public static final double PILL_W = 33, PILL_STEP = 37, CHAR_W = 5;

	/** Health points shown in the pill: rounded up, so a sliver of health never reads as 0. */
	public static int healthPoints(float health) { return health <= 0 ? 0 : (int) Math.ceil(health - 1e-4); }

	/** The absorption addend, or 0. */
	public static int absorptionPoints(float absorption) { return absorption <= 0 ? 0 : (int) Math.ceil(absorption - 1e-4); }

	/** Width of a pill for a value text {@code chars} characters long (grows by {@link #CHAR_W} per char after two). */
	public static double pillWidth(int chars) { return PILL_W + Math.max(0, chars - 2) * CHAR_W; }

	/**
	 * Lays the pills out right to left from {@code right}, each {@code widths[i]} wide with a 4-gu gap. Writes the left
	 * edges into {@code lefts} and returns true when they all clear {@code titleRight} by 6 gu (else the caller moves them
	 * to their own row above the card).
	 */
	public static boolean layout(double right, double[] widths, double titleRight, double[] lefts) {
		double x = right;
		for (int i = widths.length - 1; i >= 0; i--) {
			x -= widths[i];
			lefts[i] = x;
			x -= PILL_STEP - PILL_W;
		}
		return lefts[0] >= titleRight + 6;
	}

	/** Narration for one pill: stat, value, maximum where it has one, and the experience progress. */
	public static String narration(int stat, int value, int max, int extra, float progress) {
		return switch (stat) {
			case HEALTH -> "Health " + value + (extra > 0 ? " plus " + extra + " absorption" : "") + " of " + max;
			case FOOD -> "Food " + value + " of " + max;
			case ARMOUR -> "Armour " + value + " of " + max;
			default -> "Experience level " + value + ", " + Math.round(Math.clamp(progress, 0f, 1f) * 100) + " percent to the next";
		};
	}
}
