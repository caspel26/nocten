package dev.caspel.nocten.core;

import java.util.Arrays;

/**
 * The minimap's memory of the ground: one colour and one height per block column, for a 256 x 256 block window that
 * wraps around (a ring buffer indexed by world x and z modulo 256), plus, per chunk slot, which chunk it holds and
 * when it was last scanned. When the player walks on, chunks that fall out of the window are simply overwritten by
 * new ones. Fixed size (about 400 KB), no allocation after construction. A colour of 0 means "not scanned yet".
 */
public final class MapCache {
	public static final int SIZE = 256, MASK = SIZE - 1, CHUNKS = SIZE / 16;
	private static final long EMPTY = Long.MIN_VALUE;

	final int[] rgb = new int[SIZE * SIZE];
	private final short[] height = new short[SIZE * SIZE];
	private final long[] owner = new long[CHUNKS * CHUNKS];
	private final long[] scanned = new long[CHUNKS * CHUNKS];
	private int version;

	public MapCache() { clear(); }

	/** Forgets everything (another world or dimension). */
	public void clear() {
		Arrays.fill(rgb, 0);
		Arrays.fill(owner, EMPTY);
		Arrays.fill(scanned, 0);
		version++;
	}

	public static long key(int cx, int cz) { return ((long) cx << 32) | (cz & 0xFFFFFFFFL); }

	private static int slot(int cx, int cz) { return ((cz & (CHUNKS - 1)) * CHUNKS) + (cx & (CHUNKS - 1)); }

	/** True when the window holds chunk (cx, cz). */
	public boolean holds(int cx, int cz) { return owner[slot(cx, cz)] == key(cx, cz); }

	/** Makes the chunk's slot hold chunk (cx, cz), clearing what another chunk left there. */
	public void claim(int cx, int cz) {
		int s = slot(cx, cz);
		long k = key(cx, cz);
		if (owner[s] == k) return;
		owner[s] = k;
		scanned[s] = 0;
		int x0 = (cx & (CHUNKS - 1)) * 16, z0 = (cz & (CHUNKS - 1)) * 16;
		for (int z = 0; z < 16; z++) Arrays.fill(rgb, (z0 + z) * SIZE + x0, (z0 + z) * SIZE + x0 + 16, 0);
		version++;
	}

	/** When chunk (cx, cz) was last fully scanned (ms), or 0 when never or marked dirty. */
	public long scannedAt(int cx, int cz) { return holds(cx, cz) ? scanned[slot(cx, cz)] : 0; }

	public void markScanned(int cx, int cz, long nowMs) { if (holds(cx, cz)) scanned[slot(cx, cz)] = Math.max(1, nowMs); }

	/** A block changed in chunk (cx, cz): scan it again soon. */
	public void markDirty(int cx, int cz) { if (holds(cx, cz)) scanned[slot(cx, cz)] = 0; }

	/** The colour (0xFFRRGGBB) of column (x, z), or 0 when unknown. */
	public int colour(int x, int z) {
		if (owner[slot(x >> 4, z >> 4)] != key(x >> 4, z >> 4)) return 0;
		return rgb[((z & MASK) << 8) | (x & MASK)];
	}

	/** The height of column (x, z), or {@code fallback} when unknown. */
	public int height(int x, int z, int fallback) {
		if (owner[slot(x >> 4, z >> 4)] != key(x >> 4, z >> 4)) return fallback;
		int i = ((z & MASK) << 8) | (x & MASK);
		return rgb[i] == 0 ? fallback : height[i];
	}

	/** Stores a column; {@code argb} 0 marks it as empty (void). The chunk must be claimed. Counts real changes only. */
	public void put(int x, int z, int argb, int h) {
		int i = ((z & MASK) << 8) | (x & MASK);
		if (rgb[i] == argb && height[i] == (short) h) return;
		rgb[i] = argb;
		height[i] = (short) Math.clamp(h, Short.MIN_VALUE, Short.MAX_VALUE);
		version++;
	}

	/** Grows whenever a stored colour changes, so the picture is redrawn only when needed. */
	public int version() { return version; }
}
