package dev.caspel.nocten.fabric;

import dev.caspel.nocten.core.ListScroll;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * One scrollable list on a Canvas (spec 4, "Lists and feedback"): the wheel scrolls one row per notch (a page with
 * Shift, trackpad fractions as fractions), the thumb drags, the track and the "n more" counts page, Page Up / Down and
 * Home / End move it, and the offset eases over 120 ms. A 12-u fade shows only at an edge with more content; a focused
 * row is kept completely visible ({@link #reveal}). The offset lives in core {@link ListScroll}; a screen keeps one area
 * per list and page ({@link Canvas#scrollArea}), so a page keeps its position.
 *
 * <p>Use: {@code float off = area.begin(canvas, g, x, y, w, h, contentHeight, rowHeight);} draw the content at
 * {@code y - off}, then {@code area.end(g, maskColour);}.
 */
final class Scroll {
	/** Scrollbar: a 0.6-u thread with a proportional thumb and a 10-u hit area. */
	private static final float BAR = 0.6f, HIT = 10, MIN_THUMB = 14, MASK = 12;
	final ListScroll list = new ListScroll();
	private float x, y, w, h, row = 18, offset;
	private boolean drawn, dragging, clipped;
	private float grab;
	private Ui.Rect track, thumb, up, down;
	private double mx, my;
	/** Where the list's local origin sits in the screen's units (a screen may translate its content: Settings centres it). */
	private float ox, oy;

	/**
	 * Measures, clips and returns the offset (units) to subtract from the content's y. {@code contentHeight} is the
	 * whole list; {@code rowHeight} the wheel's step.
	 */
	float begin(Canvas owner, GuiGraphicsExtractor g, float x, float y, float w, float h, float contentHeight, float rowHeight) {
		this.x = x; this.y = y; this.w = w; this.h = h;
		this.row = Math.max(1, rowHeight);
		this.mx = owner.mx; this.my = owner.my;
		// the pose is the Canvas scale (GUI units per unit) plus any translation the screen applied: keep that translation
		var m = g.pose();
		float base = owner.k();
		ox = m.m20() / base;
		oy = m.m21() / base;
		list.measure(contentHeight, h);
		offset = list.shown(Fx.millis(), !Fx.travel());
		drawn = true;
		owner.drawnScroll(this);
		clipped = list.scrollable();
		if (clipped) Fx.clip(g, x - 4, y, x + w + 4, y + h);
		return offset;
	}

	/** Ends the list: removes the clip, then draws the fades, the scrollbar and the "n more" counts. {@code surface} is the ground the fades melt into (RGB). */
	void end(GuiGraphicsExtractor g, int surface) {
		if (clipped) Fx.unclip(g);
		track = thumb = up = down = null;
		if (!list.scrollable()) return;
		int a = Ui.highContrast() ? 0xFF : 0xE6;
		if (offset > 0.5f) Ui.fadeDown(g, x - 4, y, w + 8, MASK, Ui.alpha(a, surface));
		if (offset < list.max() - 0.5f) {
			g.pose().pushMatrix();
			g.pose().translate(0, y + h);
			g.pose().scale(1, -1);
			Ui.fadeDown(g, x - 4, 0, w + 8, MASK, Ui.alpha(a, surface));
			g.pose().popMatrix();
		}
		// the scroll thread on the right edge, the thumb as a thicker stretch with a diamond grip
		float tx = x + w + 2;
		track = new Ui.Rect(tx - HIT / 2, y, HIT, h);
		float len = list.thumb(h, MIN_THUMB), at = list.thumbAt(h, MIN_THUMB, offset);
		thumb = new Ui.Rect(tx - HIT / 2, y + at, HIT, len);
		boolean hot = dragging || thumb.hit(mx, my);
		Ui.rect(g, tx - BAR / 2, y, Ui.hair(g, BAR), h, Ui.alpha(Ui.highContrast() ? 0x90 : 0x40, Ui.thread()));
		Ui.rect(g, tx - 0.8f, y + at, 1.6f, len, Ui.alpha(hot ? 1f : 0.75f, Ui.accent()));
		Ui.diamond(g, tx, y + at + len / 2, hot ? 5 : 4, Ui.solid(Ui.accent()));
		// the counts: clickable, they page
		int above = list.above(row), below = list.below(row);
		if (above > 0 && offset > 0.5f) up = count(g, "↑ " + above + " more", y + 1);
		if (below > 0 && offset < list.max() - 0.5f) down = count(g, "↓ " + below + " more", y + h - 11);
	}

	private Ui.Rect count(GuiGraphicsExtractor g, String s, float top) {
		float k = Ui.SMALL, tw = Ui.width(s, Ui.STRONG, k) + 10;
		Ui.Rect r = new Ui.Rect(x + w / 2 - tw / 2, top, tw, 10);
		Ui.popover(g, r.x(), r.y(), r.w(), r.h());
		Ui.hoverFill(g, r.x(), r.y(), r.w(), r.h(), r.hit(mx, my) ? 1 : 0);
		Ui.textCenter(g, s, r.x() + r.w() / 2, Ui.capTop(r.y() + r.h() / 2, k), k, Ui.link(), Ui.STRONG);
		return r;
	}

	/** The wheel over the list's area. Returns true when it was used. */
	boolean wheel(double px, double py, double amount, boolean page, double now) {
		px -= ox; py -= oy;
		if (!drawn || !inside(px, py)) return false;
		return list.wheel(amount, row, page, now);
	}

	private boolean inside(double px, double py) { return px >= x - 4 && px < x + w + HIT && py >= y && py < y + h; }

	/** A left click on the thumb (starts a drag), the track (a page) or a count (a page). */
	boolean click(double px, double py, double now) {
		px -= ox; py -= oy;
		if (!drawn || track == null) return false;
		if (up != null && up.hit(px, py)) { list.page(-1, row, now); return true; }
		if (down != null && down.hit(px, py)) { list.page(1, row, now); return true; }
		if (thumb != null && thumb.hit(px, py)) { dragging = true; grab = (float) (py - thumb.y()); return true; }
		if (track.hit(px, py)) { list.page(py < thumb.y() ? -1 : 1, row, now); return true; }
		return false;
	}

	boolean dragging() { return dragging; }

	void drag(double py) {
		py -= oy;
		if (!dragging) return;
		list.jump(list.offsetAt(h, MIN_THUMB, (float) (py - grab - y)));
	}

	void release() { dragging = false; }

	/** Page Up / Page Down / Home / End (266, 267, 268, 269). Returns true when used. */
	boolean key(int key, double now) {
		switch (key) {
			case 266 -> list.page(-1, row, now);
			case 267 -> list.page(1, row, now);
			case 268 -> list.home(now);
			case 269 -> list.end(now);
			default -> { return false; }
		}
		return true;
	}

	/** Keeps {@code top..bottom} (content units, from the list's top) completely visible, scrolling as little as needed. */
	void reveal(float top, float bottom) {
		if (!Fx.travel()) list.revealNow(top, bottom);
		else list.reveal(top, bottom, Fx.millis());
	}

	/** The offset drawn this frame. */
	float offset() { return offset; }

	/** The list's viewport this frame (units). */
	Ui.Rect view() { return new Ui.Rect(x, y, w, h); }

	/** Whether a point lies in the visible part of the list (hit tests of rows clipped away must fail). */
	boolean visible(double px, double py) { return px >= x && px < x + w && py >= y && py < y + h; }

	/** Forgets the frame (a new page): the area is not drawn until {@link #begin} runs again. */
	void hide() { drawn = false; track = thumb = up = down = null; }
}
