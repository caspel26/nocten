package dev.caspel.nocten.core;

/**
 * Easing curves and timing helpers for Nocten's motion (product/MOTION.md, "Impact pass"). Every function is pure and
 * allocation-free, so the HUD can call them every frame. Progress values are clamped to 0..1.
 */
public final class Ease {
	private Ease() {}

	public static double clamp01(double t) { return t <= 0 || Double.isNaN(t) ? 0 : t >= 1 ? 1 : t; }

	/** Fast start, soft landing: the default for anything that arrives (entrances, unfurls). */
	public static double outCubic(double t) { t = 1 - clamp01(t); return 1 - t * t * t; }

	/** A longer, calmer landing than {@link #outCubic} (the pause rail's entries). */
	public static double outQuint(double t) { t = 1 - clamp01(t); return 1 - t * t * t * t * t; }

	/** Slow start: for things that leave (retracting pennant, closing menus). */
	public static double inCubic(double t) { t = clamp01(t); return t * t * t; }

	public static double inOutSine(double t) { return (1 - Math.cos(Math.PI * clamp01(t))) / 2; }

	/**
	 * Ease-out with a small overshoot, for switches that "snap". {@code s} sets the overshoot: 1.70158 is the classic
	 * 10%; Nocten uses about 1.2 (a 6% overshoot) so a toggle feels physical without wobbling.
	 */
	public static double outBack(double t, double s) {
		t = clamp01(t) - 1;
		return 1 + t * t * ((s + 1) * t + s);
	}

	/** Largest value {@link #outBack} reaches for a given {@code s} (for tests and layout margins). */
	public static double outBackPeak(double s) {
		double best = 0;
		for (int i = 0; i <= 1000; i++) best = Math.max(best, outBack(i / 1000.0, s));
		return best;
	}

	/** Linear progress of an event that starts {@code delayMs} after {@code elapsedMs} = 0 and lasts {@code durMs}. */
	public static double progress(double elapsedMs, double delayMs, double durMs) {
		if (durMs <= 0) return elapsedMs >= delayMs ? 1 : 0;
		return clamp01((elapsedMs - delayMs) / durMs);
	}

	/**
	 * Staggered entrance: item {@code index} starts {@code firstMs + index * stepMs} after the screen opened and takes
	 * {@code durMs}. Returns linear progress; apply a curve on top.
	 */
	public static double stagger(double elapsedMs, int index, double firstMs, double stepMs, double durMs) {
		return progress(elapsedMs, firstMs + Math.max(0, index) * stepMs, durMs);
	}

	/** 0 → 1 → 0 over the event: a smooth single swell (a slot that "breathes", a pulse). */
	public static double swell(double t) {
		t = clamp01(t);
		return Math.sin(Math.PI * t) * (t <= 0 || t >= 1 ? 0 : 1);
	}

	/**
	 * Smooth window: 1 at {@code x} = 0 falling to 0 at |x| = 1 (raised cosine), 0 outside. Used for the shimmer's
	 * light and the comet trail's head.
	 */
	public static double bump(double x) {
		if (!(Math.abs(x) < 1)) return 0;
		return (1 + Math.cos(Math.PI * x)) / 2;
	}

	/**
	 * A heartbeat at {@code hz}: two quick beats ("lub-dub") then rest, 0..1. Phase 0 is the start of a beat.
	 */
	public static double heartbeat(double seconds, double hz) {
		double ph = seconds * hz;
		ph -= Math.floor(ph);
		return Math.max(bump((ph - 0.08) / 0.08), 0.6 * bump((ph - 0.30) / 0.09));
	}

	/**
	 * Exponential approach toward {@code to} at {@code rate} per second (frame-rate independent): the count-up of
	 * numbers and the width of the lore pennant. Snaps when within {@code epsilon}.
	 */
	public static double approach(double from, double to, double rate, double dt, double epsilon) {
		if (!(dt > 0) || rate <= 0) return dt > 0 && rate <= 0 ? to : from;
		double x = to + (from - to) * Math.exp(-rate * dt);
		return Math.abs(x - to) < epsilon ? to : x;
	}

	/** Mixes two opaque RGB colours; {@code t} 0 gives {@code a}. */
	public static int mixRgb(int a, int b, double t) {
		t = clamp01(t);
		int r = (int) Math.round(((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
		int g = (int) Math.round(((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
		int bl = (int) Math.round((a & 255) * (1 - t) + (b & 255) * t);
		return (r << 16) | (g << 8) | bl;
	}

	/** Theme crossfade: every colour role mixed. Allocates one record; call it only while a crossfade runs. */
	public static Themes.Colors mix(Themes.Colors a, Themes.Colors b, double t) {
		if (t <= 0) return a;
		if (t >= 1) return b;
		return new Themes.Colors(mixRgb(a.structure(), b.structure(), t), mixRgb(a.accent(), b.accent(), t),
			mixRgb(a.secondary(), b.secondary(), t), mixRgb(a.deep(), b.deep(), t), mixRgb(a.background(), b.background(), t),
			mixRgb(a.highlight(), b.highlight(), t), mixRgb(a.selection(), b.selection(), t), mixRgb(a.shadow(), b.shadow(), t),
			mixRgb(a.danger(), b.danger(), t), mixRgb(a.dangerText(), b.dangerText(), t));
	}
}
