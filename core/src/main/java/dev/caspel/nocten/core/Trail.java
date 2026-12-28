package dev.caspel.nocten.core;

/**
 * The comet trail behind the selection node: a tail that follows the node on a softer critically damped spring, so it
 * lags while the node glides and catches up when it lands. The trail is drawn along the thread between {@link #tail()}
 * and the node. No allocation per step.
 */
public final class Trail {
	/** Softer than the node's ω 30, so the tail visibly lags for about 150 ms. */
	public static final double OMEGA = 13;
	private final Spring tail;

	public Trail(double x) { tail = new Spring(x, OMEGA); }

	/** Follows the node at {@code head}; {@code dt} in seconds. */
	public void follow(double head, double dt) {
		tail.to = head;
		if (dt > 0 && Double.isFinite(dt)) tail.step(Math.min(dt, 0.1));
		if (Math.abs(tail.x - head) < 0.05 && Math.abs(tail.v) < 0.5) { tail.x = head; tail.v = 0; }
	}

	/** Puts the tail on the node at once (Reduced motion, a new controller). */
	public void jump(double x) { tail.x = x; tail.to = x; tail.v = 0; }

	public double tail() { return tail.x; }

	/** 0..1: how strong the trail is, from the gap between tail and node, full at {@code reach} gu. */
	public double intensity(double head, double reach) {
		return reach <= 0 ? 0 : Ease.clamp01(Math.abs(head - tail.x) / reach);
	}
}
