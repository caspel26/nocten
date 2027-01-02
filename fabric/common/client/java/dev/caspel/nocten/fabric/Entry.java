package dev.caspel.nocten.fabric;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** The title-screen entry into Nocten: mark and name on a soft glass chip, lit on hover or focus. */
final class Entry {
	private Entry() {}

	static void draw(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean on) {
		Ui.glass(g, x, y, w, h, on ? 0xE8 : 0xB8);
		if (on) Ui.band(g, x + 1, y + 1, w - 2, h - 2);
		Ui.mark(g, x + 4, y + (h - 13) / 2f, 13);
		// the name from the outlined wordmark (mipmapped: no nearest glyph raster at GUI scale 1); caps as the title face's
		if (!BrandArt.wordmarkAt(g, x + 21, y + h / 2f - 4.6f + 1.75f, Ui.CAP_GU, Ui.WHITE)) Ui.text(g, "Nocten", x + 21, y + h / 2f - 4.6f, 1f, Ui.WHITE, Ui.TITLE);
	}
}
