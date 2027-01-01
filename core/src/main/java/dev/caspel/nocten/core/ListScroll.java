package dev.caspel.nocten.core;

/**
 * The scroll position of one list (spec 4, "Lists and feedback"): a target offset in units and the offset on screen,
 * which follows the target over {@link MenuMotion#SCROLL} ms (outCubic) and continues from where it is when the target
 * moves again, so repeated wheel notches never queue. Wheel, page keys, Home / End, thumb drags and "n more" clicks all
 * move the target. Reduced motion jumps. Pure and allocation-free: one instance per list, kept by its screen, so a page
 * keeps its position while the player visits another.
 */
public final class ListScroll {
	private float content, viewport;
	private float target, from, shown;
	private double startMs = Double.NaN;

	/** Sets the size of the content and of the visible window (units); the target stays inside the new range. */
	public ListScroll measure(float contentUnits, float viewportUnits) {
		content = Math.max(0, contentUnits);
		viewport = Math.max(0, viewportUnits);
		float m = max();
		if (target > m) target = m;
		if (shown > m) { shown = m; from = m; }
		return this;
	}

	public float content() { return content; }
	public float viewport() { return viewport; }

	/** The largest offset: the content's end at the viewport's bottom. */
	public float max() { return Math.max(0, content - viewport); }

	public boolean scrollable() { return content > viewport + 0.01f; }

	public float target() { return target; }

	/** Moves toward {@code offset} (clamped) from the offset on screen at {@code nowMs}. */
	public void to(float offset, double nowMs) {
		float t = Math.clamp(offset, 0, max());
		if (t == target && !Double.isNaN(startMs)) return;
		from = shown(nowMs, false);
		shown = from;
		target = t;
		startMs = nowMs;
	}

	/** Moves at once (restoring a kept position, Reduced motion, a thumb drag). */
	public void jump(float offset) {
		target = Math.clamp(offset, 0, max());
		shown = from = target;
		startMs = Double.NaN;
	}

	/**
	 * The wheel: one row per notch, a page with {@code page} (Shift). {@code notches} is Minecraft's vertical amount
	 * (positive scrolls up); trackpads send fractions, which move by the same fraction of a row. Returns true when the
	 * list can scroll (so the wheel is consumed even at an end).
	 */
	public boolean wheel(double notches, float rowUnits, boolean page, double nowMs) {
		if (!scrollable() || notches == 0) return scrollable();
		float step = page ? pageStep(rowUnits) : rowUnits;
		to(target - (float) (notches * step), nowMs);
		return true;
	}

	/** Page Up (-1) or Page Down (+1): the viewport less one row, so a row of context stays. */
	public void page(int dir, float rowUnits, double nowMs) { to(target + Math.signum(dir) * pageStep(rowUnits), nowMs); }

	private float pageStep(float rowUnits) { return Math.max(rowUnits, viewport - rowUnits); }

	public void home(double nowMs) { to(0, nowMs); }

	public void end(double nowMs) { to(max(), nowMs); }

	/** Scrolls the least needed so that {@code top..bottom} (content units) is completely visible. */
	public void reveal(float top, float bottom, double nowMs) {
		if (top < target) to(top, nowMs);
		else if (bottom > target + viewport) to(bottom - viewport, nowMs);
	}

	/** Like {@link #reveal}, without animation. */
	public void revealNow(float top, float bottom) {
		if (top < target) jump(top);
		else if (bottom > target + viewport) jump(bottom - viewport);
	}

	/** The offset on screen at {@code nowMs} (outCubic over {@link MenuMotion#SCROLL} ms; the target at once when {@code reduced}). */
	public float shown(double nowMs, boolean reduced) {
		if (reduced || Double.isNaN(startMs)) { shown = target; return shown; }
		double p = Ease.progress(nowMs - startMs, 0, MenuMotion.SCROLL);
		shown = (float) (from + (target - from) * Ease.outCubic(p));
		if (p >= 1) startMs = Double.NaN;
		return shown;
	}

	/** The last offset returned by {@link #shown}. */
	public float last() { return shown; }

	/** Whole rows above and below the viewport at the target, for the "n more" counts. */
	public int above(float rowUnits) { return rowUnits <= 0 ? 0 : (int) Math.ceil(target / rowUnits - 0.01); }

	public int below(float rowUnits) { return rowUnits <= 0 ? 0 : (int) Math.ceil((max() - target) / rowUnits - 0.01); }

	/** Length of the thumb on a track {@code track} units long: proportional, never shorter than {@code minUnits}. */
	public float thumb(float track, float minUnits) {
		if (!scrollable()) return track;
		return Math.clamp(track * viewport / content, Math.min(minUnits, track), track);
	}

	/** Where the thumb starts on the track for offset {@code offset}. */
	public float thumbAt(float track, float minUnits, float offset) {
		float len = thumb(track, minUnits), room = track - len, m = max();
		return m <= 0 ? 0 : room * Math.clamp(offset / m, 0, 1);
	}

	/** The offset that puts the thumb's start at {@code thumbStart} on the track. */
	public float offsetAt(float track, float minUnits, float thumbStart) {
		float room = track - thumb(track, minUnits);
		return room <= 0 ? 0 : Math.clamp(thumbStart / room, 0, 1) * max();
	}
}
