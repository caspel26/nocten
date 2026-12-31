package dev.caspel.nocten.core;

/**
 * Status effects as glass pills in one stack: icon with a thin ring that empties as the effect runs out, the effect's
 * name with its level as a small Roman numeral, and the time left (m:ss, hours and minutes when long, infinity for an
 * effect without end). The stack is ordered by time left, the effect ending first on top and endless ones last; it
 * holds at most {@link #MAX_ROWS} rows, the last one a "+N more" for the rest. Under {@link #SHORT_TICKS} a pill breathes
 * gently where it is. Pure maths; the strings come from lazily filled tables, so nothing is allocated per frame.
 */
public final class EffectPills {
	private EffectPills() {}

	/** Ten seconds: under this an effect counts as running out. */
	public static final int SHORT_TICKS = 200;
	/** Gap between pills, in gu. */
	public static final double GAP = 4;
	/** Pill height, in gu. */
	public static final double HEIGHT = 15;
	/** Rows of the stack; with more effects the last row says "+N" for the ones left out. */
	public static final int MAX_ROWS = 6;
	/** The widest an effect's name may be, in gu (longer names end with an ellipsis). */
	public static final double NAME_MAX = 62;
	/** The time of an effect without end. */
	public static final String INFINITE = "\u221E";

	private static final String[] CLOCK = new String[3600], HOURS = new String[100 * 60], MORE = new String[64];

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

	/**
	 * Width in gu of a stack pill: icon cap, the name {@code nameW} wide (at most {@link #NAME_MAX}), the numeral
	 * {@code numeralW} wide (0 for none), 7 gu of air, the time {@code timeW} wide, the right cap.
	 */
	public static double width(double nameW, double numeralW, double timeW) {
		return 4 + 13 + 3 + Math.min(nameW, NAME_MAX) + (numeralW > 0 ? 3 + numeralW : 0) + 7 + timeW + 6;
	}

	/**
	 * Time left as text: {@code m:ss} under an hour, {@code 1h 05m} up to 99 hours, then {@code 99h+}; the infinity sign
	 * for an endless effect. Ticks round up to the second (0:01 until the last tick). From tables: the same string for
	 * the same value, no allocation after the first time.
	 */
	public static String time(int ticks, boolean infinite) {
		if (infinite) return INFINITE;
		int s = Math.max(0, (ticks + 19) / 20);
		if (s < 3600) {
			String v = CLOCK[s];
			return v != null ? v : (CLOCK[s] = (s / 60) + ":" + (s % 60 < 10 ? "0" : "") + (s % 60));
		}
		int m = s / 60;
		if (m >= HOURS.length) return "99h+";
		String v = HOURS[m];
		return v != null ? v : (HOURS[m] = (m / 60) + "h " + (m % 60 < 10 ? "0" : "") + (m % 60) + "m");
	}

	/** How many effects get their own row out of {@code n}: all up to {@link #MAX_ROWS}, else one row fewer for "+N". */
	public static int shown(int n) { return n <= MAX_ROWS ? Math.max(0, n) : MAX_ROWS - 1; }

	/** "+N more" for the effects left out of the stack (as the pennant says it), from a table. */
	public static String more(int n) {
		if (n < 0 || n >= MORE.length) return "+" + n + " more";
		String v = MORE[n];
		return v != null ? v : (MORE[n] = "+" + n + " more");
	}

	/**
	 * Orders the first {@code n} effects for the stack into {@code order} (indices into the arrays): least time left
	 * first, endless effects last, equal times by {@code tie} (a stable id such as the registry id) so the pills never
	 * swap places from frame to frame. Insertion sort in place: a handful of effects, no allocation.
	 */
	public static void order(int[] remaining, boolean[] infinite, int[] tie, int n, int[] order) {
		for (int i = 0; i < n; i++) order[i] = i;
		for (int i = 1; i < n; i++) {
			int v = order[i], j = i - 1;
			while (j >= 0 && after(order[j], v, remaining, infinite, tie)) { order[j + 1] = order[j]; j--; }
			order[j + 1] = v;
		}
	}

	private static boolean after(int a, int b, int[] remaining, boolean[] infinite, int[] tie) {
		if (infinite[a] != infinite[b]) return infinite[a];
		if (!infinite[a] && remaining[a] != remaining[b]) return remaining[a] > remaining[b];
		return tie[a] > tie[b];
	}
}
