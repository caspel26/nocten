package dev.caspel.nocten.core;

import java.util.Arrays;

/**
 * The order the minimap scans chunks in: every chunk within {@code radius} chunks of the player's (a square of
 * (2r+1)² chunks), nearest first, so the ground under the player appears first and the map fills outward like a
 * spiral. The order is computed once; walking it allocates nothing. The scanner keeps a cursor, resets it when the
 * player enters another chunk, and starts over once it reaches the end, so old chunks are looked at again every few
 * seconds.
 */
public final class SpiralScan {
	private final int radius;
	private final int[] dx, dz;
	private int cursor;

	public SpiralScan(int radius) {
		this.radius = Math.clamp(radius, 0, 31);
		int side = 2 * this.radius + 1, n = side * side;
		long[] keyed = new long[n];
		int k = 0;
		for (int x = -this.radius; x <= this.radius; x++) {
			for (int z = -this.radius; z <= this.radius; z++) {
				// sort by distance, then by angle (clockwise from north), so each ring is walked round, not row by row
				long dist = (long) (x * x + z * z) << 24;
				long ang = Math.round((Math.atan2(x, -z) + Math.PI) / (2 * Math.PI) * 4095);
				keyed[k++] = dist | (ang << 12) | ((x + this.radius) << 6) | (z + this.radius);
			}
		}
		Arrays.sort(keyed);
		dx = new int[n];
		dz = new int[n];
		for (int i = 0; i < n; i++) {
			dx[i] = (int) ((keyed[i] >> 6) & 63) - this.radius;
			dz[i] = (int) (keyed[i] & 63) - this.radius;
		}
	}

	public int radius() { return radius; }
	public int size() { return dx.length; }
	public int dx(int i) { return dx[i]; }
	public int dz(int i) { return dz[i]; }

	/** Back to the centre. */
	public void reset() { cursor = 0; }

	/** The cursor's position; {@link #size()} when the pass is complete. */
	public int cursor() { return cursor; }

	public boolean done() { return cursor >= dx.length; }

	/** The index of the next chunk offset, then advances; wraps to the start after the last one. */
	public int next() {
		if (cursor >= dx.length) cursor = 0;
		return cursor++;
	}
}
