package dev.caspel.nocten.fabric;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * The standard surface of a Nocten screen, the one Settings set in phase B (docs/design/menus.md): a content-sized
 * panel, the frame thread from the title's node down to the footer, a hairline under the header and one over the footer,
 * {@code ← Back [Esc]} at the bottom left and at most one primary action at the bottom right (spec 4). Screens lay their
 * body out between {@link #bodyTop} and {@link #bodyBottom}, from {@link #left} to {@link #right}.
 *
 * <p>One instance per screen, laid out every frame (no allocation beyond the hit boxes it returns).
 */
final class Sheet {
	/** Panel padding, header and footer heights (the Settings values). */
	static final float P = 12, HEADER = 38, FOOTER = 30;

	/** The surface. */
	float x, y, w, h;
	/** The frame thread's x; the content's edges; the title's centre line; the body; the footer's centre line. */
	float rail, left, right, titleCy, bodyTop, bodyBottom, footY;

	/**
	 * A centred, content-sized surface at most {@code maxW} wide with a body {@code bodyH} tall. With {@code aboveHud} it
	 * ends above the HUD's hotbar band (the hotbar stays in view) unless the window is too short for that.
	 */
	Sheet layout(float screenW, float screenH, float margin, float maxW, float bodyH, boolean aboveHud) {
		float ww = Math.min(maxW, screenW - 2 * margin);
		float bottomLimit = aboveHud ? screenH - MenuSpace.fromHud(92) - 4 : screenH - margin;
		if (bottomLimit - margin < 200) bottomLimit = screenH - margin;
		float avail = bottomLimit - margin;
		float hh = Math.min(HEADER + bodyH + FOOTER, avail);
		return at(Math.round((screenW - ww) / 2), Math.round(margin + Math.max(0, (avail - hh) / 2)), ww, hh);
	}

	/** The surface at an explicit place (editors that sit beside the world they edit). */
	Sheet at(float sx, float sy, float sw, float sh) {
		x = sx; y = sy; w = sw; h = sh;
		rail = x + P;
		left = rail + 8;
		right = x + w - P;
		titleCy = y + P + 6;
		bodyTop = y + HEADER;
		footY = y + h - 14;
		bodyBottom = y + h - FOOTER;
		return this;
	}

	/** Height a body may use. */
	float bodyHeight() { return bodyBottom - bodyTop; }

	/** The panel, the frame thread with the title's node, the title; returns the x where the title ends. */
	float draw(GuiGraphicsExtractor g, String title) {
		Ui.panel(g, x, y, w, h);
		Ui.rect(g, rail - Ui.THREAD / 2, titleCy, Ui.hair(g, Ui.THREAD), footY - titleCy, Ui.alpha(0xB0, Ui.thread()));
		Ui.diamond(g, rail, titleCy, 7, Ui.solid(Ui.surface()));
		Ui.diamondRing(g, rail, titleCy, 7, Ui.solid(Ui.accent()));
		Ui.diamond(g, rail, titleCy, 3, Ui.solid(Ui.accent()));
		return rail + 10 + Ui.text(g, title, rail + 10, Ui.capTop(titleCy, Ui.TITLE_K), Ui.TITLE_K, Ui.ink(), Ui.TITLE);
	}

	/** A caption after the title, on its centre line (a count, a state such as "Edited"). */
	void meta(GuiGraphicsExtractor g, String s, float afterTitle, int colour) {
		Ui.text(g, s, afterTitle + 8, Ui.capTop(titleCy, Ui.CAPTION), Ui.CAPTION, colour, Ui.STRONG);
	}

	/** Text right-aligned in the header, on the title's centre line. */
	void headerRight(GuiGraphicsExtractor g, String s) {
		Ui.textRight(g, s, right, Ui.capTop(titleCy, Ui.CAPTION), Ui.CAPTION, Ui.dim(), Ui.STRONG);
	}

	/** The hairline under the header. */
	void headerRule(GuiGraphicsExtractor g) { Ui.hairline(g, left, bodyTop - 8, right - left); }

	/** The hairline over the footer. */
	void footerRule(GuiGraphicsExtractor g) { Ui.hairline(g, left, footY - 10, right - left); }

	/** {@code ← Back [Esc]} at the bottom left. */
	Ui.Rect back(GuiGraphicsExtractor g, double mx, double my) { return Ui.backLink(g, left, Ui.capTop(footY, Ui.BODY), mx, my); }

	/** A footer button, right-aligned at {@code end}: the one primary action, or a quiet (or danger) one. */
	Ui.Rect button(GuiGraphicsExtractor g, String label, float end, boolean primary, boolean danger, double mx, double my, boolean pressed) {
		float bw = Ui.width(label, Ui.STRONG, Ui.TEXT_BODY) + 16;
		Ui.Rect r = new Ui.Rect(end - bw, footY - 7.5f, bw, 15);
		Ui.button(g, r, label, primary, danger, r.hit(mx, my), pressed, Ui.TEXT_BODY);
		return r;
	}

	/** A caption right-aligned in the footer at {@code end}; returns its left edge. */
	float footerNote(GuiGraphicsExtractor g, String s, float end) {
		Ui.textRight(g, s, end, Ui.capTop(footY, Ui.CAPTION), Ui.CAPTION, Ui.dim(), Ui.STRONG);
		return end - Ui.width(s, Ui.STRONG, Ui.CAPTION);
	}

	/** A section heading in the body (New, Today...), its cap centred on {@code cy}. */
	static void heading(GuiGraphicsExtractor g, String s, float x, float cy) {
		Ui.text(g, s, x, Ui.capTop(cy, Ui.HEADING), Ui.HEADING, Ui.ink(), Ui.TITLE);
	}
}
