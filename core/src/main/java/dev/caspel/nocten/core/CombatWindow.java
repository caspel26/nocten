package dev.caspel.nocten.core;

/** "Fighting" for Shift: true from a combat signal until {@code holdMs} pass without another one (ui/05: Stays 8 s). */
public final class CombatWindow {
    public static final long DEFAULT_HOLD_MS = 8000;
    private final long holdMs;
    private long until = Long.MIN_VALUE;

    public CombatWindow(long holdMs) {
        if (holdMs < 0) throw new IllegalArgumentException("Negative hold");
        this.holdMs = holdMs;
    }

    public void signal(long nowMs) { until = Math.max(until, nowMs + holdMs); }
    public boolean active(long nowMs) { return nowMs < until; }
    public void reset() { until = Long.MIN_VALUE; }
}
