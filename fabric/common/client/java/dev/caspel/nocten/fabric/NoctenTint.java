package dev.caspel.nocten.fabric;

/**
 * A colour multiplier for vanilla widgets drawn inside Nocten screens (the native recipe book): every textured quad
 * drawn while a tint is set is multiplied by it (GuiTintMixin), so the grey panels take the theme's card colour and keep
 * their bevels. Nothing outside the bracketed draw call is affected.
 */
public final class NoctenTint {
	private NoctenTint() {}

	private static int r = 255, g = 255, b = 255;
	private static boolean on;

	/**
	 * Tint so that vanilla's inner grey (about #8B8B8B, 70 % of the #C6C6C6 frame) lands on {@code target}: the frame comes
	 * out a little lighter than the card, the grid exactly on it.
	 */
	static void set(int target) {
		r = Math.min(255, ((target >> 16 & 255) * 255) / 0x8B);
		g = Math.min(255, ((target >> 8 & 255) * 255) / 0x8B);
		b = Math.min(255, ((target & 255) * 255) / 0x8B);
		on = true;
	}

	static void clear() { on = false; }

	/** Called by the mixin for every quad colour. */
	public static int apply(int argb) {
		if (!on) return argb;
		int a = argb >>> 24;
		int rr = (argb >> 16 & 255) * r / 255, gg = (argb >> 8 & 255) * g / 255, bb = (argb & 255) * b / 255;
		return a << 24 | rr << 16 | gg << 8 | bb;
	}
}
