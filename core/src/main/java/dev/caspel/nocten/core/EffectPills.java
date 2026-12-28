package dev.caspel.nocten.core;

/**
 * Status effects as small glass pills: icon, remaining time, a thin ring around the icon that empties as the effect
 * runs out, and the amplifier as a small Roman numeral. Under {@link #SHORT_TICKS} the pill moves beside the food row
 * and breathes gently. Pure maths, no allocation.
 */
public final class EffectPills {
	private EffectPills() {}

	/** Ten seconds: under this an effect counts as running out. */
	public static final int SHORT_TICKS = 200;
	/** Gap between pills, in gu. */
	public static final double GAP = 4;
	/** Pill height, in gu. */
	public static final double HEIGHT = 15;

	private static final String[] ROMAN = {"", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};

	/** Level as a Roman numeral, nothing for level I; amplifier 0 is level I. Past X, the plain number. */
	public static String roman(int amplifier) {
		if (amplifier <= 0) return "";
		if (amplifier < ROMAN.length) return ROMAN[amplifier];
		return Integer.toString(amplifier + 1);
	}

	/** Share of the ring left: remaining over the longest duration seen for this effect, 0..1; 1 for an infinite one. */
	public static double ring(int remaining, int longest, boolean infinite) {
		if (infinite) return 1;
		if (longest <= 0) return 1;
		return Ease.clamp01(remaining / (double) longest);
	}

	public static boolean runningOut(int remaining, boolean infinite) { return !infinite && remaining <= SHORT_TICKS; }

	/** The gentle breath of a pill that is running out, 0..1, 1 Hz; none with Reduced motion. */
	public static double breath(double seconds, boolean reduced) {
		if (reduced) return 0;
		return 0.5 - 0.5 * Math.cos(2 * Math.PI * seconds);
	}

	/** Top of pill {@code index} in the top-right stack, starting at {@code top} gu. */
	public static double stackY(int index, double top) { return top + index * (HEIGHT + GAP); }

	/** Pill width in gu for a time text {@code textW} wide and a numeral {@code numeralW} wide (0 for none). */
	public static double width(double textW, double numeralW) {
		return 4 + 13 + 3 + textW + (numeralW > 0 ? 3 + numeralW : 0) + 6;
	}
}
