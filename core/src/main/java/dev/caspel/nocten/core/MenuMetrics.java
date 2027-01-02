package dev.caspel.nocten.core;

/**
 * The menus' coordinate space (docs/design/menus.md, spec 2.1). Menus are laid out in menu units (u); a unit is a fixed
 * number of physical pixels that follows the player's effective GUI scale and the Menu size preference, never the window
 * height. A taller window at the same GUI scale therefore shows more content instead of bigger letters, and the same GUI
 * scale gives the same physical size at 1080p and at 1440p. The HUD keeps its own scale (HotbarLayout, Size).
 */
public final class MenuMetrics {
	private MenuMetrics() {}

	/** Settings > Accessibility > Menu size. */
	public enum Size {
		SMALL("Small", 0.85), MEDIUM("Medium", 1.0), LARGE("Large", 1.25), EXTRA_LARGE("Extra large", 1.5);

		public final String label;
		public final double factor;

		Size(String label, double factor) { this.label = label; this.factor = factor; }

		/** A stored index (0 Small, 1 Medium, 2 Large, 3 Extra large); anything else is Medium. */
		public static Size of(int i) { return i >= 0 && i < values().length ? values()[i] : MEDIUM; }
	}

	/** The menu's width bands: navigation, list and preview; navigation and list; a category dropdown in place of navigation. */
	public enum Tier { WIDE, MEDIUM, NARROW }

	/** Lower and upper bound of the base density, in physical pixels per unit. */
	public static final double MIN_BASE = 4.0 / 3.0, MAX_BASE = 3.0;
	/** Width and height thresholds of the responsive rules, in units. */
	public static final float WIDE_W = 660, MEDIUM_W = 480, SHORT_H = 310;
	/** Outer margin: 24 u, 8 u on short windows. */
	public static final float MARGIN = 24, SHORT_MARGIN = 8;

	/** Physical pixels per unit: {@code clamp(guiScale x 0.75, 4/3, 3) x size}. {@code guiScale} is the effective one (Auto resolved). */
	public static double ppu(int guiScale, Size size) {
		double base = Math.clamp(Math.max(1, guiScale) * 0.75, MIN_BASE, MAX_BASE);
		return base * (size == null ? 1 : size.factor);
	}

	/** The menu's width in units for a framebuffer this wide. */
	public static float units(int physicalPixels, double ppu) { return (float) (physicalPixels / Math.max(0.25, ppu)); }

	public static Tier tier(float widthUnits) {
		return widthUnits >= WIDE_W ? Tier.WIDE : widthUnits >= MEDIUM_W ? Tier.MEDIUM : Tier.NARROW;
	}

	/** Below 310 u the header and footer are pinned, the outer margin shrinks and the body scrolls. */
	public static boolean isShort(float heightUnits) { return heightUnits < SHORT_H; }

	public static float margin(float heightUnits) { return isShort(heightUnits) ? SHORT_MARGIN : MARGIN; }

	/**
	 * Rounds a length in units to whole physical pixels ({@code ppu} pixels per unit), so strokes and edges land on the
	 * pixel grid.
	 */
	public static float snap(float units, double ppu) {
		if (!(ppu > 0)) return units;
		return (float) (Math.round(units * ppu) / ppu);
	}
}
