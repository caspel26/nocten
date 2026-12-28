package dev.caspel.nocten.core;

/**
 * "Follow the world": a small, bounded tint that the HUD accent (glows, shimmer, aurora, the selection and structure
 * colours) takes from the world: warmer at dawn and dusk, cooler at night, slightly greyer and with a slower shimmer
 * in rain and thunder, warmer in the Nether and more violet in the End.
 *
 * <p>The tint never blends more than {@link #MAX_BLEND} into a theme colour, and {@link #apply} backs the blend off
 * whenever it would lower the colour's contrast against its ground below {@link #MIN_KEEP} of the theme's own ratio.
 * One mutable instance, updated once per frame without allocating.
 */
public final class WorldTint {
	/** The largest share of the world colour in any theme colour. */
	public static final double MAX_BLEND = 0.12;
	/** The tinted colour keeps at least this share of the theme colour's contrast ratio against its ground. */
	public static final double MIN_KEEP = 0.96;

	public static final int WARM = 0xFFA45C, COOL = 0x6F9DFF, GREY = 0x9BA1AB, NETHER_TINT = 0xFF6E42, END_TINT = 0xB57BFF;

	public enum Dimension { OVERWORLD, NETHER, END, OTHER }

	private int rgb = WARM;
	private double amount, shimmer = 1;

	/** The colour the accent leans toward (meaningful while {@link #amount()} is above 0). */
	public int rgb() { return rgb; }

	/** How far toward {@link #rgb()} the accent leans, 0..{@link #MAX_BLEND}. */
	public double amount() { return amount; }

	/** Shimmer speed factor: 1 in clear weather, down to 0.6 in a thunderstorm. */
	public double shimmer() { return shimmer; }

	/** No tint (the switch is off, High contrast is on, or there is no world). */
	public WorldTint off() { amount = 0; shimmer = 1; return this; }

	/**
	 * @param dayTime the level's time of day in ticks (0 = sunrise, 6000 noon, 12000 sunset, 18000 midnight); any
	 *                value, only its position in the 24000-tick day counts
	 * @param rain    rain level 0..1
	 * @param thunder thunder level 0..1
	 */
	public WorldTint update(long dayTime, double rain, double thunder, Dimension dim) {
		rain = Ease.clamp01(rain);
		thunder = Ease.clamp01(thunder);
		double hueW;
		int hue;
		switch (dim) {
			case NETHER -> { hue = NETHER_TINT; hueW = 1; rain = 0; thunder = 0; }
			case END -> { hue = END_TINT; hueW = 1; rain = 0; thunder = 0; }
			case OTHER -> { hue = WARM; hueW = 0; }
			default -> {
				double t = Math.floorMod(dayTime, 24000L);
				double warm = Math.max(window(circular(t, 0), 1900), window(circular(t, 12000), 1900));
				double cool = smooth(12500, 14000, t) * (1 - smooth(22200, 23600, t));
				double w = warm + cool;
				hue = w <= 0 ? WARM : Ease.mixRgb(WARM, COOL, cool / w);
				hueW = Math.max(warm, cool * 0.85);
			}
		}
		double grey = Ease.clamp01(rain * 0.75 + thunder * 0.25);
		double total = hueW + grey;
		rgb = total <= 0 ? hue : Ease.mixRgb(hue, GREY, grey / total);
		amount = MAX_BLEND * Ease.clamp01(Math.max(hueW, grey * 0.8));
		shimmer = Math.clamp(1 - 0.3 * rain - 0.1 * thunder, 0.6, 1);
		return this;
	}

	/**
	 * {@code themeRgb} leaned toward the world colour by {@link #amount()}, halving the blend (up to three times, then
	 * the theme colour itself) while the result's contrast against {@code ground} is below {@link #MIN_KEEP} of the
	 * theme colour's.
	 */
	public int apply(int themeRgb, int ground) {
		return apply(themeRgb, ground, rgb, amount);
	}

	public static int apply(int themeRgb, int ground, int tintRgb, double amount) {
		themeRgb &= 0xFFFFFF;
		amount = Math.min(MAX_BLEND, Math.max(0, amount));
		if (amount <= 0) return themeRgb;
		double floor = Contrast.ratio(themeRgb, ground) * MIN_KEEP;
		for (int i = 0; i < 4; i++, amount /= 2) {
			int out = Ease.mixRgb(themeRgb, tintRgb, amount);
			if (Contrast.ratio(out, ground) >= floor) return out;
		}
		return themeRgb;
	}

	/** Distance in ticks between two times of day, the short way round. */
	static double circular(double t, double at) {
		double d = Math.abs(t - at) % 24000;
		return Math.min(d, 24000 - d);
	}

	/** 1 at distance 0, a cosine falloff to 0 at {@code half}. */
	private static double window(double d, double half) { return d >= half ? 0 : 0.5 * (1 + Math.cos(Math.PI * d / half)); }

	private static double smooth(double a, double b, double x) {
		double t = Ease.clamp01((x - a) / (b - a));
		return t * t * (3 - 2 * t);
	}
}
