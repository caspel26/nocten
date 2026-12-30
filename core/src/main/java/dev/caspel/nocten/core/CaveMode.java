package dev.caspel.nocten.core;

/**
 * Whether the player is underground in a dimension without a ceiling (the Overworld), so the minimap should show the
 * cave around them and not the surface above. The signal is not the height of the surface (a tree, a house or a cliff
 * top fools that) but what is directly above the head: {@code solid}, the count of fully light-blocking blocks in the
 * {@link #SCAN} blocks above (leaves, glass and water do not count), together with the sky light at the head. A
 * tunnel under three blocks of rock counts, a forest canopy never does. It turns on after {@link #HOLD} consecutive
 * qualifying updates (a one-frame glitch or a quick dash under an arch does nothing) and off again, with hysteresis,
 * when the roof is thin ({@link #LEAVE_SOLID}) or sky light is high (a cave mouth), also after {@link #HOLD} updates.
 */
public final class CaveMode {
	/** Blocks above the head that are looked at. */
	public static final int SCAN = 24;
	public static final int ENTER_SOLID = 3, LEAVE_SOLID = 1, ENTER_SKY = 4, LEAVE_SKY = 9, HOLD = 8;
	private boolean on;
	private int streak;

	/**
	 * {@code solid}: light-blocking blocks in the {@link #SCAN} blocks above the head; {@code sky}: sky light at the
	 * head, 0..15 (block light is deliberately ignored: torches make a mine bright without opening it to the sky).
	 */
	public boolean update(int solid, int sky) {
		boolean want = on
			? solid > LEAVE_SOLID && sky < LEAVE_SKY
			: solid >= ENTER_SOLID && sky <= ENTER_SKY;
		if (want == on) { streak = 0; return on; }
		if (++streak >= HOLD) { on = want; streak = 0; }
		return on;
	}

	public boolean on() { return on; }
	public void reset() { on = false; streak = 0; }
}
