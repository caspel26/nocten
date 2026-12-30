package dev.caspel.nocten.core;

/**
 * De-overlaps text labels drawn over the world. Labels are given in priority order (nearest first): each one keeps its
 * place unless it would overlap one placed before it, in which case it moves down in steps of its own height (plus a
 * small gap) until it is free; if that would take more than {@link #MAX_STEPS} steps, the label is dropped. Pure, no
 * allocation.
 */
public final class LabelLayout {
	private LabelLayout() {}

	public static final int MAX_STEPS = 3;

	/**
	 * Places {@code n} labels whose left edge, top edge and width are in {@code x}, {@code y}, {@code w} (all labels
	 * {@code h} tall). Moved labels get their new {@code y}; dropped labels get {@code show[i] = false}. {@code show}
	 * starts true for labels to place and false for labels that are not drawn at all (they are ignored).
	 */
	public static void place(float[] x, float[] y, float[] w, float h, int n, boolean[] show) {
		float step = h + 1;
		for (int i = 0; i < n; i++) {
			if (!show[i]) continue;
			float y0 = y[i];
			int tries = 0;
			while (tries <= MAX_STEPS && hits(x, y, w, h, i, show, x[i], y0)) { y0 += step; tries++; }
			if (tries > MAX_STEPS) show[i] = false;
			else y[i] = y0;
		}
	}

	private static boolean hits(float[] x, float[] y, float[] w, float h, int upTo, boolean[] show, float lx, float ly) {
		for (int j = 0; j < upTo; j++) {
			if (!show[j]) continue;
			if (lx < x[j] + w[j] + 1 && x[j] < lx + w[upTo] + 1 && ly < y[j] + h && y[j] < ly + h) return true;
		}
		return false;
	}
}
