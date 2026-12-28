package dev.caspel.nocten.core;

/**
 * The selection knot (design audit #12, ui/01): the thread does not run under an independent diamond, it rises into
 * it. The thread breaks {@code 0.6 × half} gu on each side of the node, turns up in a hairpin (a cubic Bézier) and
 * joins the diamond's lower edges, runs round the rounded left, top and right corners and comes back down the same way
 * into the thread on the right. The open bottom of the diamond is the gap between the two hairpins.
 *
 * <p>Points are written into caller-owned arrays (no allocation per frame), in gu, left thread end first.
 */
public final class Knot {
	/** Upper bound on the number of points {@link #build} writes. */
	public static final int MAX_POINTS = 48;
	private static final int CURVE = 10, CORNER = 4;
	private static final double S = Math.sqrt(0.5);

	private Knot() {}

	/** Where the thread breaks on each side of the node centre, in gu, for a diamond of half-diagonal {@code half}. */
	public static double breakDistance(double half) { return half * 0.6; }

	/**
	 * Builds the knot for a diamond centred on ({@code nx}, {@code ny}) with half-diagonal {@code half}; the thread is at
	 * {@code yLeft} where it breaks on the left and {@code yRight} on the right. {@code corner} is the corner radius.
	 * Returns the number of points written.
	 */
	public static int build(double nx, double ny, double half, double yLeft, double yRight, double corner, float[] xs, float[] ys) {
		if (xs.length < MAX_POINTS || ys.length < MAX_POINTS) throw new IllegalArgumentException("Arrays too short");
		double br = breakDistance(half), j = half * 0.3, a = br * 0.55, d = half * 0.25;
		double plx = nx - j, ply = ny + half - j, prx = nx + j, pry = ply;
		double lx = nx - half, ly = ny, tx = nx, ty = ny - half, rx = nx + half, ry = ny;
		int n = 0;
		n = cubic(xs, ys, n, nx - br, yLeft, nx - br + a, yLeft, plx + d * S, ply + d * S, plx, ply, true);
		n = corner(xs, ys, n, plx, ply, lx, ly, tx, ty, corner);
		n = corner(xs, ys, n, lx, ly, tx, ty, rx, ry, corner);
		n = corner(xs, ys, n, tx, ty, rx, ry, prx, pry, corner);
		n = cubic(xs, ys, n, prx, pry, prx - d * S, pry + d * S, nx + br - a, yRight, nx + br, yRight, true);
		return n;
	}

	private static int cubic(float[] xs, float[] ys, int n, double x0, double y0, double x1, double y1, double x2, double y2,
			double x3, double y3, boolean first) {
		for (int i = first ? 0 : 1; i <= CURVE; i++) {
			double t = i / (double) CURVE, u = 1 - t;
			double b0 = u * u * u, b1 = 3 * u * u * t, b2 = 3 * u * t * t, b3 = t * t * t;
			n = put(xs, ys, n, b0 * x0 + b1 * x1 + b2 * x2 + b3 * x3, b0 * y0 + b1 * y1 + b2 * y2 + b3 * y3);
		}
		return n;
	}

	/** A corner at (vx, vy) between the edges from (px, py) and to (qx, qy), rounded with radius r. */
	private static int corner(float[] xs, float[] ys, int n, double px, double py, double vx, double vy, double qx, double qy, double r) {
		double l1 = Math.hypot(vx - px, vy - py), l2 = Math.hypot(qx - vx, qy - vy);
		if (l1 < 1e-9 || l2 < 1e-9) return n;
		r = Math.min(r, Math.min(l1, l2) / 2);
		double ax = vx - (vx - px) / l1 * r, ay = vy - (vy - py) / l1 * r;
		double bx = vx + (qx - vx) / l2 * r, by = vy + (qy - vy) / l2 * r;
		for (int i = 0; i <= CORNER; i++) {
			double t = i / (double) CORNER, u = 1 - t;
			n = put(xs, ys, n, u * u * ax + 2 * u * t * vx + t * t * bx, u * u * ay + 2 * u * t * vy + t * t * by);
		}
		return n;
	}

	private static int put(float[] xs, float[] ys, int n, double x, double y) {
		if (n > 0 && Math.abs(xs[n - 1] - x) < 1e-4 && Math.abs(ys[n - 1] - y) < 1e-4) return n;
		xs[n] = (float) x;
		ys[n] = (float) y;
		return n + 1;
	}
}
