package dev.caspel.nocten.core;

/**
 * The clock widget's arithmetic: the world's clock time (ticks; 0 is 06:00 of day 1, 24000 ticks a day) as a minute
 * of the day and a day count, and minutes as {@code HH:MM} or {@code h:MM AM}. The strings come from tables filled on
 * first use, so a frame never builds one.
 */
public final class GameClock {
	private GameClock() {}

	public static final int TICKS_PER_DAY = 24000, MINUTES_PER_DAY = 1440;

	private static final String[] H24 = new String[MINUTES_PER_DAY], H12 = new String[MINUTES_PER_DAY];

	/** Minute of the day, 0..1439 (0 = midnight), for a clock time in ticks; tick 0 is 06:00. */
	public static int minuteOfDay(long ticks) {
		long tod = Math.floorMod(ticks, (long) TICKS_PER_DAY);
		return (int) ((tod * 60 / 1000 + 6 * 60) % MINUTES_PER_DAY);
	}

	/** The day count the pause menu shows: day 1 from the first tick. */
	public static long day(long ticks) { return Math.floorDiv(ticks, (long) TICKS_PER_DAY) + 1; }

	/** True from 06:00 to 18:00, when the widget shows the sun; the moon otherwise. */
	public static boolean daytime(int minute) { return minute >= 6 * 60 && minute < 18 * 60; }

	/** {@code minute} (0..1439, wrapped) as {@code 07:05}, or {@code 7:05 AM} with {@code twelve}. */
	public static String format(int minute, boolean twelve) {
		int m = Math.floorMod(minute, MINUTES_PER_DAY);
		String[] table = twelve ? H12 : H24;
		String v = table[m];
		if (v != null) return v;
		int hh = m / 60, mm = m % 60;
		String min = (mm < 10 ? "0" : "") + mm;
		if (twelve) v = (hh % 12 == 0 ? 12 : hh % 12) + ":" + min + (hh < 12 ? " AM" : " PM");
		else v = (hh < 10 ? "0" : "") + hh + ":" + min;
		return table[m] = v;
	}
}
