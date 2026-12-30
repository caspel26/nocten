package dev.caspel.nocten.core;

/**
 * Whether the player is deep underground in a dimension without a ceiling (the Overworld), so the minimap should show
 * the cave around them and not the surface above. Hysteresis keeps it from flickering: it turns on with at least
 * {@link #ENTER_ROOF} blocks of ground above the player and little sky light, and off again below {@link #LEAVE_ROOF}
 * blocks of roof or with plenty of sky light (a cave mouth). A porch, a tree or a house roof never turns it on.
 */
public final class CaveMode {
	public static final int ENTER_ROOF = 8, LEAVE_ROOF = 5, ENTER_SKY = 4, LEAVE_SKY = 9;
	private boolean on;

	/** {@code roof}: surface height minus the player's height (blocks); {@code sky}: sky light at the player, 0..15. */
	public boolean update(int roof, int sky) {
		if (on) { if (roof < LEAVE_ROOF || sky >= LEAVE_SKY) on = false; }
		else if (roof >= ENTER_ROOF && sky <= ENTER_SKY) on = true;
		return on;
	}

	public boolean on() { return on; }
	public void reset() { on = false; }
}
