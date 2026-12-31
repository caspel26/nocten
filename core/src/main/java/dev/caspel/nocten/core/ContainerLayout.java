package dev.caspel.nocten.core;

/**
 * The Nocten skin of vanilla container screens (docs/design/inventory.md, "Containers"). Unlike the player inventory,
 * a container keeps vanilla's geometry exactly: the image rectangle, every slot position, the recipe-book shift and
 * vanilla's own hit tests. Only the background and chrome change, so nothing is remapped and mod or server menus that
 * rely on slot coordinates behave as in vanilla.
 *
 * <p>All values here are vanilla GUI units relative to the screen's image (leftPos, topPos), as the vanilla textures
 * are laid out. The skin converts to gu at draw time.
 */
public final class ContainerLayout {
	private ContainerLayout() {}

	/** The vanilla container screens Nocten skins (exact classes only; subclasses keep their own screens). */
	public enum Kind {
		CRAFTING(0), CHEST(-1), SHULKER(-1), FURNACE(2), DISPENSER(-1), HOPPER(-1), GRINDSTONE(2), BREWING(-1);

		private final int result;

		Kind(int result) { this.result = result; }

		/** Menu index of the output slot that gets the larger well, or -1. */
		public int result() { return result; }
	}

	/** A slot's item square, a normal well around it and an output well (vanilla's output frame is 26). */
	public static final float ITEM = 16, WELL = 17, RESULT_WELL = 24;

	/** The well size of menu slot {@code index}. */
	public static float well(Kind k, int index) { return k != null && index == k.result() ? RESULT_WELL : WELL; }

	/** Vanilla's slot hit box (relative pointer, slot's own top-left): one unit around the 16-unit square. */
	public static boolean hit(int slotX, int slotY, double mx, double my) {
		return mx >= slotX - 1 && mx < slotX + ITEM + 1 && my >= slotY - 1 && my < slotY + ITEM + 1;
	}

	/** True when vanilla centres the title (furnaces, dispensers, brewing): the Nocten title is centred as well. */
	public static boolean centredTitle(int titleLabelX, int imageWidth, int vanillaTitleWidth) {
		return titleLabelX > 8 && Math.abs(titleLabelX - (imageWidth - vanillaTitleWidth) / 2) <= 1;
	}

	/** {@code t} clamped to 0..1; NaN reads as 0 (a menu that sent no data yet). */
	public static float unit(float t) { return Float.isNaN(t) ? 0 : Math.clamp(t, 0f, 1f); }

	/** The point a thread gauge from {@code from} to {@code to} has filled at {@code t}. */
	public static float head(float from, float to, float t) { return from + (to - from) * unit(t); }

	/** Brewing fuel, as vanilla fills its 18-unit bar: ceil(18 * fuel / total) of 18. */
	public static float brewFuel(int fuel, int total) {
		if (total <= 0 || fuel <= 0) return 0;
		int len = Math.clamp((18 * fuel + total - 1) / total, 0, 18);
		return len / 18f;
	}

	/** Brewing progress 0..1 (vanilla's arrow grows as the remaining ticks fall); 0 when nothing brews. */
	public static float brewProgress(int ticks, int total) {
		if (ticks <= 0 || total <= 0) return 0;
		return unit(1 - ticks / (float) total);
	}

	private static final int[] BUBBLES = {29, 24, 20, 16, 11, 6, 0};

	/** Vanilla's rising bubbles column, as a fraction of its 29-unit height, for the remaining brewing ticks. */
	public static float bubbles(int ticks) {
		if (ticks <= 0) return 0;
		return BUBBLES[ticks / 2 % 7] / 29f;
	}

	/** The grindstone's error mark: something to grind but no output (vanilla's rule). */
	public static boolean grindError(boolean first, boolean second, boolean output) { return (first || second) && !output; }

	/** Opening fade, 150 ms cubic ease-out like the inventory; immediate with Reduced motion. */
	public static float entrance(long msSinceOpen, boolean reducedMotion) {
		if (reducedMotion || msSinceOpen >= 150) return 1;
		if (msSinceOpen <= 0) return 0;
		return (float) Ease.outCubic(msSinceOpen / 150.0);
	}

	/** Vanilla chest rows from the screen's image height (114 + 18 per row), 1..6 for vanilla menus. */
	public static int chestRows(int imageHeight) { return Math.max(1, (imageHeight - 114) / 18); }
}
