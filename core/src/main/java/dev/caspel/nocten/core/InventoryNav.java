package dev.caspel.nocten.core;

/**
 * Keyboard focus of the Nocten inventory: Tab and Shift+Tab step through the groups in reading order (equipment,
 * crafting, Recipes, storage, hotbar on the player screen), arrows move spatially inside the current group and fall
 * through to the nearest node of another group only when the group has nothing further that way.
 *
 * <p>Nodes are registered once per frame into fixed arrays (no allocation): a group number and a centre in gu.
 */
public final class InventoryNav {
	public static final int MAX = 128;
	private final int[] group = new int[MAX];
	private final float[] xs = new float[MAX], ys = new float[MAX];
	private int n;

	public void clear() { n = 0; }

	/** Adds a node; returns its index, or -1 when full. */
	public int add(int g, double x, double y) {
		if (n >= MAX) return -1;
		group[n] = g;
		xs[n] = (float) x;
		ys[n] = (float) y;
		return n++;
	}

	public int size() { return n; }

	/** Swaps two nodes (callers sort a block they just added). */
	public void swap(int a, int b) {
		int g = group[a]; group[a] = group[b]; group[b] = g;
		float x = xs[a]; xs[a] = xs[b]; xs[b] = x;
		float y = ys[a]; ys[a] = ys[b]; ys[b] = y;
	}
	public int group(int i) { return group[i]; }
	public float x(int i) { return xs[i]; }
	public float y(int i) { return ys[i]; }

	/** The first node of the next (or previous) group after node {@code cur}; from nothing (-1), the first node. */
	public int tab(int cur, boolean back) {
		if (n == 0) return -1;
		if (cur < 0 || cur >= n) return back ? firstOf(group[n - 1]) : 0;
		int g = group[cur];
		if (!back) {
			for (int i = cur + 1; i < n; i++) if (group[i] != g) return i;
			return 0;
		}
		int start = firstOf(g);
		if (start == 0) return firstOf(group[n - 1]);
		return firstOf(group[start - 1]);
	}

	private int firstOf(int g) {
		for (int i = 0; i < n; i++) if (group[i] == g) return i;
		return 0;
	}

	/**
	 * The node an arrow reaches from {@code cur}: {@code dx}, {@code dy} is the direction (-1, 0, 1). Prefers nodes of the
	 * same group, scoring distance along the arrow plus three times the sideways offset. Returns {@code cur} when there is
	 * nothing that way.
	 */
	public int move(int cur, int dx, int dy) {
		if (n == 0) return -1;
		if (cur < 0 || cur >= n) return 0;
		int best = pick(cur, dx, dy, true);
		if (best < 0) best = pick(cur, dx, dy, false);
		return best < 0 ? cur : best;
	}

	private int pick(int cur, int dx, int dy, boolean sameGroup) {
		int best = -1;
		double bestScore = Double.MAX_VALUE;
		for (int i = 0; i < n; i++) {
			if (i == cur || (sameGroup && group[i] != group[cur])) continue;
			double ox = xs[i] - xs[cur], oy = ys[i] - ys[cur];
			double along = ox * dx + oy * dy, side = Math.abs(ox * dy) + Math.abs(oy * dx);
			if (along <= 0.5) continue;
			double score = along + 3 * side;
			if (score < bestScore) { bestScore = score; best = i; }
		}
		return best;
	}
}
