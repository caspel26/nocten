package dev.caspel.nocten.core;

/**
 * A one-shot effect (pulse ring, level-up sweep, a slot breathing): fired at a time, it runs for a fixed duration and
 * then reads as finished. Firing again restarts it from the beginning. Times in milliseconds, no allocation.
 */
public final class Burst {
	private final int durationMs;
	private long start;
	private boolean fired;

	public Burst(int durationMs) {
		if (durationMs <= 0) throw new IllegalArgumentException("Positive duration required");
		this.durationMs = durationMs;
	}

	public void fire(long nowMs) { start = nowMs; fired = true; }

	public void cancel() { fired = false; }

	public boolean active(long nowMs) { return fired && nowMs >= start && nowMs - start < durationMs; }

	/** Linear progress 0..1 while active; 1 when finished or never fired. */
	public double progress(long nowMs) {
		if (!fired || nowMs < start) return 1;
		return Ease.clamp01((nowMs - start) / (double) durationMs);
	}

	public int durationMs() { return durationMs; }
}
