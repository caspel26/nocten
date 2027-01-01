package dev.caspel.nocten.core;

/**
 * The menus' motion tokens (spec section 3), in one place. Movement communicates a change of place, ownership or value;
 * idle menus stay still. One easing family: {@link Ease#outCubic} for arrivals and state changes, {@link Ease#inCubic}
 * for exits, linear for colour and opacity. Every transition is interruptible (it continues from the value on screen)
 * and Reduced motion collapses travel into a short fade.
 *
 * <p>Durations are milliseconds; travel is in menu units.
 */
public final class MenuMotion {
	private MenuMotion() {}

	/** Veil and blur. */
	public static final int VEIL = 160, VEIL_REDUCED = 120;
	/** Screen entrance: each group takes {@link #ENTER}, travelling {@link #ENTER_TRAVEL} from the thread. */
	public static final int ENTER = 200, ENTER_REDUCED = 120;
	public static final float ENTER_TRAVEL = 6;
	/** The three entrance groups (header, navigation, content) start this far apart. */
	public static final int GROUP_STEP = 30, GROUPS = 3;
	/** The last group is settled by this time (ordinary) and {@link #ENTER_REDUCED} with Reduced motion. */
	public static final int SETTLED = ENTER + (GROUPS - 1) * GROUP_STEP;
	/** Screen exit, a fade. */
	public static final int EXIT = 120, EXIT_REDUCED = 80;
	/** Push (opening a child) and back. */
	public static final int PUSH_IN = 200, PUSH_OUT = 120, PUSH_REDUCED = 120;
	public static final float PUSH_TRAVEL = 8;
	/** Hover in and out (linear). */
	public static final int HOVER_IN = 80, HOVER_OUT = 120;
	/** Keyboard focus: the ring is immediate, the fill moves in this time. */
	public static final int FOCUS = 100;
	/** Press and release (linear). */
	public static final int PRESS = 60, RELEASE = 100;
	/** Toggle knob (outCubic) and, with Reduced motion, its colour fade. */
	public static final int TOGGLE = 120, TOGGLE_REDUCED = 80;
	/** Slider keyboard step. */
	public static final int SLIDER_STEP = 80;
	/** Segmented choice underline translation. */
	public static final int UNDERLINE = 120;
	/** Wheel and key scrolling. */
	public static final int SCROLL = 120;
	/** Tab switch: content swaps with a short horizontal travel. */
	public static final int TAB = 140, TAB_REDUCED = 80;
	public static final float TAB_TRAVEL = 4;
	/** Inline help reveal. */
	public static final int HELP = 120;
	/** Popover (dropdown, drawer) open and close. */
	public static final int POPOVER_OPEN = 140, POPOVER_CLOSE = 90, POPOVER_OPEN_REDUCED = 80, POPOVER_CLOSE_REDUCED = 60;
	public static final float POPOVER_TRAVEL = 4;
	/** Modal surface and its scrim. */
	public static final int MODAL = 180, MODAL_SCRIM = 140, MODAL_REDUCED = 100;
	public static final float MODAL_TRAVEL = 6;
	/** Toast in and out, and how long it stays. */
	public static final int TOAST_IN = 180, TOAST_OUT = 160, TOAST_IN_REDUCED = 100, TOAST_OUT_REDUCED = 80;
	public static final float TOAST_TRAVEL = 4;
	public static final int TOAST_LIFE = 2500, TOAST_UNDO_LIFE = 6000;
	/** Tooltip delay and fade (linear). */
	public static final int TOOLTIP_DELAY = 350, TOOLTIP_FADE = 100;
	/** Onboarding step change. */
	public static final int STEP = 220, STEP_REDUCED = 120;
	public static final float STEP_TRAVEL = 10;

	/**
	 * Entrance progress (eased, 0..1) of {@code group} (0 header, 1 navigation, 2 content) {@code elapsedMs} after the
	 * screen opened. Reduced motion: every group fades together over {@link #ENTER_REDUCED}, linearly.
	 */
	public static double entrance(double elapsedMs, int group, boolean reduced) {
		if (reduced) return Ease.progress(elapsedMs, 0, ENTER_REDUCED);
		int gi = Math.clamp(group, 0, GROUPS - 1);
		return Ease.outCubic(Ease.progress(elapsedMs, gi * GROUP_STEP, ENTER));
	}

	/** The travel still to go for an entrance at progress {@code p}: {@link #ENTER_TRAVEL} at 0, none once settled. */
	public static float entranceOffset(double p, boolean reduced) { return reduced ? 0 : (float) ((1 - Ease.clamp01(p)) * ENTER_TRAVEL); }

	/** Exit opacity at {@code elapsedMs} after closing: 1 down to 0 (inCubic; linear with Reduced motion). */
	public static double exitOpacity(double elapsedMs, boolean reduced) {
		return reduced ? 1 - Ease.progress(elapsedMs, 0, EXIT_REDUCED) : 1 - Ease.inCubic(Ease.progress(elapsedMs, 0, EXIT));
	}

	/** How long the exit runs. */
	public static int exit(boolean reduced) { return reduced ? EXIT_REDUCED : EXIT; }

	/**
	 * Toast opacity and lift at {@code elapsedMs} of a toast that lives {@code lifeMs}: fades in over {@link #TOAST_IN}
	 * and out over the last {@link #TOAST_OUT}. Returns opacity 0..1.
	 */
	public static double toastOpacity(double elapsedMs, double lifeMs, boolean reduced) {
		int in = reduced ? TOAST_IN_REDUCED : TOAST_IN, out = reduced ? TOAST_OUT_REDUCED : TOAST_OUT;
		if (elapsedMs >= lifeMs) return 0;
		double a = reduced ? Ease.progress(elapsedMs, 0, in) : Ease.outCubic(Ease.progress(elapsedMs, 0, in));
		double b = Ease.clamp01((lifeMs - elapsedMs) / out);
		return Math.min(a, b);
	}

	/**
	 * A value moving toward {@code target} so that a full 0..1 change takes {@code ms}; linear, frame-rate independent,
	 * and interruptible (it continues from {@code current}).
	 */
	public static float approach(float current, float target, double dtSeconds, int ms) {
		if (ms <= 0 || !(dtSeconds > 0)) return ms <= 0 ? target : current;
		float step = (float) (dtSeconds * 1000 / ms);
		return current < target ? Math.min(target, current + step) : Math.max(target, current - step);
	}

	/** Hover fades in over {@link #HOVER_IN} and out over {@link #HOVER_OUT}. */
	public static float hover(float current, boolean on, double dtSeconds) {
		return approach(current, on ? 1 : 0, dtSeconds, on ? HOVER_IN : HOVER_OUT);
	}
}
