package dev.caspel.nocten.core;

/** Critically damped spring, exact step from MOTION.md. No allocation per step. */
public final class Spring {
	public double x, v;
	public double to;
	public final double omega;

	public Spring(double start, double omega) { this.x = start; this.to = start; this.omega = omega; }

	public void step(double dt) {
		double a = x - to;
		double b = v + omega * a;
		double e = Math.exp(-omega * dt);
		x = to + (a + b * dt) * e;
		v = (v - omega * b * dt) * e;
	}
}
