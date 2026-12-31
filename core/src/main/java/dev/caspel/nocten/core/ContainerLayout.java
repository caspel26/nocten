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

	/**
	 * The vanilla container screens Nocten skins (exact classes only; subclasses keep their own screens). The work
	 * stations after BREWING draw interactive parts (buttons, lists, a text field) that the skin restyles by redrawing
	 * vanilla's own sprites ({@link #station}).
	 */
	public enum Kind {
		CRAFTING(0), CHEST(-1), SHULKER(-1), FURNACE(2), DISPENSER(-1), HOPPER(-1), GRINDSTONE(2), BREWING(-1),
		ANVIL(2), SMITHING(3), ENCHANTING(-1), STONECUTTER(1), LOOM(3), CARTOGRAPHY(2), MERCHANT(2), BEACON(-1), CRAFTER(45);

		private final int result;

		Kind(int result) { this.result = result; }

		/** Menu index of the output slot that gets the larger well, or -1. */
		public int result() { return result; }

		/** A work station: its interactive sprites are redrawn in the Nocten language and its own hooks must be in place. */
		public boolean station() { return ordinal() >= ANVIL.ordinal(); }

		/** Vanilla draws a title on this screen (the beacon has none: its two power labels stand in for it). */
		public boolean title() { return this != BEACON; }

		/** Vanilla draws the player inventory label on this screen (not on the beacon). */
		public boolean inventoryLabel() { return this != BEACON; }

		/** The title's left edge in image units: the card padding, or the trade panel's edge on the merchant. */
		public int titleX() { return this == MERCHANT ? 107 : 8; }

		/** The title row: vanilla's, except the smithing table's (beside its old hammer art), which joins the others' top row. */
		public int titleY(int vanilla) { return this == SMITHING ? 6 : vanilla; }

		/**
		 * Where the inventory section's hairline must stop (image units) so it does not run through a preview that
		 * reaches into the label row (the armour stand, the banner's output, the map), or 0 for the card's edge.
		 */
		public int sectionEnd() {
			return switch (this) {
				case SMITHING -> 117;
				case LOOM -> 137;
				case CARTOGRAPHY -> 63;
				default -> 0;
			};
		}
	}

	/** What the anvil's cost line says (vanilla's rule in AnvilScreen.extractLabels). */
	public enum AnvilCost { NONE, COST, BLOCKED, TOO_EXPENSIVE }

	/**
	 * The anvil's cost line: nothing without a cost or (affordable) result, "Too Expensive!" from 40 levels unless the
	 * player has infinite materials, else the cost, shown as blocked when the result cannot be taken.
	 */
	public static AnvilCost anvilCost(int cost, boolean infinite, boolean hasResult, boolean mayPickup) {
		if (cost <= 0) return AnvilCost.NONE;
		if (cost >= 40 && !infinite) return AnvilCost.TOO_EXPENSIVE;
		if (!hasResult) return AnvilCost.NONE;
		return mayPickup ? AnvilCost.COST : AnvilCost.BLOCKED;
	}

	/** A beacon tier marker (0..3) is lit once the pyramid has more levels than the tier (vanilla's button rule). */
	public static boolean beaconTier(int levels, int tier) { return tier < levels; }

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
