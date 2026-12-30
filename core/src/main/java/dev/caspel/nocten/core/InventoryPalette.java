package dev.caspel.nocten.core;

/**
 * Colours of the Nocten inventory, derived from the resolved theme (docs/design/inventory.md, "Material and type").
 * Lilac Nights lands on the study's anchors: surface #201C30 at 93%, well #141321, rim #40384F, outer edge #665A7C,
 * ink #F7F5FC and secondary #D1CCDF. Paper is the light mapping (card #F8F7F5, well #EBE8E1, warm ink #25211B,
 * secondary #524E46, links in the theme's secondary); its portal is light too (a pale sky over a darker ridge, all
 * from the theme's own structure and secondary), so nothing on a Paper card falls back to a night tone. High contrast makes the card opaque,
 * outlines every well and keys the focus in white (black on Paper).
 *
 * <p>Every colour is opaque RGB unless named {@code ...A} (alpha 0..255).
 */
public record InventoryPalette(boolean light, int veil, int veilA, int card, int cardA, int sheen, int well, int wellRim,
		int rim, int edge, int shadow, int shadowA, int ink, int ink2, int link, int glow, int focus, int danger,
		int portalTop, int portalBottom, int ridge, int count) {

	/**
	 * @param paper    the Paper theme (the light surface mapping)
	 * @param contrast Settings > Accessibility > High contrast
	 * @param blur     whether the world behind is blurred (no blur: a 75% veil and opaque cards)
	 */
	public static InventoryPalette of(Themes.Colors c, boolean paper, boolean contrast, boolean blur) {
		int glass = mix(c.background(), c.deep(), 0.28f);
		int veilRgb = mix(c.background(), c.deep(), 0.25f);
		int veilA = !blur ? 0xBF : paper ? 0x5E : 0x91; // 75%, 37%, 57%
		if (contrast) veilA = Math.max(veilA, 0xE6);
		int portalTop = mix(c.deep(), c.background(), 0.15f), portalBottom = mix(c.secondary(), c.deep(), 0.35f);
		int ridge = mix(c.background(), c.deep(), 0.55f);
		if (paper) {
			int card = mix(c.selection(), c.structure(), 0.18f), well = mix(c.selection(), c.structure(), 0.53f);
			int ink = mix(c.background(), c.deep(), 0.7f), ink2 = mix(ink, c.structure(), 0.25f);
			if (contrast) { card = 0xFFFFFF; well = 0xF1EEE8; ink = 0x000000; ink2 = 0x2A2533; }
			portalTop = mix(well, c.structure(), 0.35f);
			portalBottom = mix(c.structure(), c.secondary(), 0.35f);
			ridge = mix(c.structure(), c.secondary(), 0.7f);
			return new InventoryPalette(true, veilRgb, veilA, card, contrast || !blur ? 0xFF : 0xF5, 0xFFFFFF, well,
				mix(well, ink, contrast ? 0.9f : 0.16f), mix(card, ink, contrast ? 0.9f : 0.14f), mix(card, ink, contrast ? 1f : 0.24f),
				Themes.Colors.SHADOW, contrast ? 0 : 0x48, ink, ink2, contrast ? 0x2B1960 : c.secondary(), c.highlight(),
				contrast ? 0x000000 : c.secondary(), 0xB4233A, portalTop, portalBottom, ridge, ink);
		}
		int surface = mix(glass, c.structure(), 0.075f);
		int well = mix(glass, c.background(), 0.12f);
		int ink = mix(0xFFFFFF, c.structure(), 0.04f);
		int ink2 = mix(mix(0xFFFFFF, c.structure(), 0.22f), 0x8A879F, 0.3f);
		int link = mix(c.structure(), 0xFFFFFF, 0.12f);
		if (contrast) { surface = mix(c.background(), c.deep(), 0.18f); well = c.background(); ink = 0xFFFFFF; ink2 = 0xF0EEF6; link = mix(c.structure(), 0xFFFFFF, 0.45f); }
		return new InventoryPalette(false, veilRgb, veilA, surface, contrast || !blur ? 0xFF : 0xED, c.structure(), well,
			contrast ? 0xFFFFFF : mix(surface, c.structure(), 0.2f), mix(surface, c.structure(), 0.2f),
			contrast ? 0xFFFFFF : mix(surface, c.structure(), 0.45f), Themes.Colors.SHADOW, contrast ? 0 : 0x6E, ink, ink2, link,
			c.highlight(), contrast ? 0xFFFFFF : c.selection(), c.danger(), portalTop, portalBottom, ridge, 0xFFFFFF);
	}

	/** Linear mix of two RGB colours. */
	public static int mix(int a, int b, float t) {
		int r = Math.round(((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
		int g = Math.round(((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
		int bb = Math.round((a & 255) * (1 - t) + (b & 255) * t);
		return (r << 16) | (g << 8) | bb;
	}

	/**
	 * The sheet a full Nocten menu lays over the blurred world (Settings, Theme, Prism, ...): the night veil, or on Paper
	 * a pale wash of the card and the well, so the rail, headers and hints drawn straight on it take the ink.
	 */
	public int screenVeil() { return light ? mix(card, well, 0.3f) : veil; }

	/**
	 * The opacity of {@link #screenVeil()} at the designed strength (Settings' 69 %). On Paper it is thick enough for the
	 * ink, the secondary ink and links to keep 4.5:1 over the darkest world; opaque with High contrast.
	 */
	public int screenVeilA() { return light ? (ink == 0x000000 ? 0xFF : 0xEC) : 0xB0; }

	/** {@link #screenVeil()} at its opacity over a ground colour (for contrast checks). */
	public int screenVeilOver(int ground) { return Contrast.over(screenVeil(), screenVeilA() / 255.0, ground); }

	/** The card as it looks over a ground colour (for contrast checks): the card alpha composited. */
	public int cardOver(int ground) { return Contrast.over(card, cardA / 255.0, ground); }
}
