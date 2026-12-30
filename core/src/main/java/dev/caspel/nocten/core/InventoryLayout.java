package dev.caspel.nocten.core;

/**
 * Geometry of the Nocten inventory (docs/design/inventory.md), in gu: the screen is 360 gu tall and {@code width} gu
 * wide, origin at the upper left. The design was drawn on a 640-gu canvas at the Compact pitch (24); this class moves it
 * to the real width, widens the card for the HUD's hotbar spacing and docks it beside an open recipe book.
 *
 * <p>The rules, from the spec: storage, catalogue, tabs and the hotbar sit at {@code x = 320 + (c - 4)p}; each card edge
 * moves out by {@code 4(p - 24)} and the divider, scroll rail, search field, pills and tooltip follow the new edge; the
 * upper equipment group (armour, portal, offhand, crafting, Recipes) stays centred; vertical spacing never changes. On a
 * window too narrow for the composition everything scales uniformly about the screen centre, with 8-gu margins, and
 * {@link #toDesignX} / {@link #toDesignY} are the identical inverse for input.
 *
 * <p>Allocation free after construction: every query returns primitives or writes into caller arrays.
 */
public final class InventoryLayout {
	/** Reference canvas of the drawings. */
	public static final double REF_W = 640, H = 360;
	/** A slot well (21 gu), its hit box (22 gu) and the item inside (16 gu). */
	public static final double WELL = 21, HIT = 22, ITEM = 16;
	/** Width the composition needs at Compact: the hotbar thread (300 gu) and two 8-gu margins. */
	static final double NEEDED = 316;

	/** The slot groups of the player and creative layouts. */
	public enum Group {
		ARMOUR(4), OFFHAND(1), CRAFT(4), RESULT(1), STORAGE(27), CATALOGUE(45), TAB(9), DESTROY(1);
		public final int size;
		Group(int size) { this.size = size; }
	}

	/** A rectangle in gu. */
	public record Box(double x, double y, double w, double h) {
		public boolean hit(double px, double py) { return px >= x && px < x + w && py >= y && py < y + h; }
		public double right() { return x + w; }
		public double bottom() { return y + h; }
		public double cx() { return x + w / 2; }
		public double cy() { return y + h / 2; }
	}

	public final double width, pitch;
	/** Card edge growth for the pitch: {@code 4(p - 24)}. */
	public final double spread;
	/** Uniform scale (1 unless the window is narrower than the composition). */
	public final double scale;
	/** Horizontal shift of the card in design units (docking beside the recipe book), 0 when centred. */
	public final double shift;
	private final double cx;

	/**
	 * @param widthGu screen width in gu
	 * @param pitch   the HUD hotbar pitch already fitted to the window (24, 28 or 30, or narrower)
	 * @param shiftGu horizontal offset of the card in screen gu (see {@link #dockShift}), 0 normally
	 */
	public InventoryLayout(double widthGu, double pitch, double shiftGu) {
		if (!(widthGu > 0)) throw new IllegalArgumentException("Positive width required");
		this.width = widthGu;
		this.pitch = Double.isNaN(pitch) ? HotbarLayout.PITCH : Math.clamp(pitch, HotbarLayout.PITCH, HotbarLayout.MAX_PITCH);
		this.spread = 4 * (this.pitch - HotbarLayout.PITCH);
		this.scale = Math.min(1, Math.max(0.25, (widthGu - 16) / NEEDED));
		this.cx = widthGu / 2;
		this.shift = Double.isNaN(shiftGu) ? 0 : shiftGu / scale;
	}

	public InventoryLayout(double widthGu, double pitch) { this(widthGu, pitch, 0); }

	// ---- design space (640 x 360 canvas, Compact drawing) to screen gu ----
	/** Screen x of a design x. */
	public double x(double designX) { return cx + (designX - 320 + shift) * scale; }
	/** Screen y of a design y. */
	public double y(double designY) { return 180 + (designY - 180) * scale; }
	/** A design length on screen. */
	public double len(double d) { return d * scale; }
	/** Inverse of {@link #x}: the design x under a screen x (input uses this). */
	public double toDesignX(double screenX) { return (screenX - cx) / scale + 320 - shift; }
	/** Inverse of {@link #y}. */
	public double toDesignY(double screenY) { return (screenY - 180) / scale + 180; }

	private Box box(double x, double y, double w, double h) { return new Box(x(x), y(y), len(w), len(h)); }

	/** Column centre of the storage grid, catalogue, tabs and hotbar in design units: {@code 320 + (c - 4)p}. */
	public double column(int c) { return 320 + (c - 4) * pitch; }

	// ---- shell ----
	public Box card() { return box(198 - spread, 32, 244 + 2 * spread, 232); }
	public double contentLeft() { return x(214 - spread); }
	public double contentRight() { return x(426 + spread); }
	/** Title, left middle. */
	public double titleX() { return x(214 - spread); }
	public double titleY() { return y(52); }
	/** Stat pill {@code i} (0..3): 33 x 14, right-aligned to the content edge. */
	public Box pill(int i) { return box(426 + spread - 33 - 37 * (3 - java.util.Objects.checkIndex(i, 4)), 45, 33, 14); }
	public Box portal() { return box(240, 70, 68, 93); }
	/** Where the model's feet stand, and the box its fitted height must stay inside. */
	public double feetX() { return x(274); }
	public double feetY() { return y(152); }
	public Box modelBox() { return box(244, 74, 60, 76); }
	/** "Crafting", left middle. */
	public double craftTitleX() { return x(348); }
	public double craftTitleY() { return y(84); }
	/** The thin chevron between the 2 x 2 grid and the output: from x0 to x1 at y. */
	public double chevronX0() { return x(396); }
	public double chevronX1() { return x(402); }
	public double chevronY() { return y(120); }
	public Box recipes() { return box(344, 144, 82, 22); }
	public double recipesIconX() { return x(354); }
	public double recipesLabelX() { return x(364); }
	public double recipesY() { return y(155); }
	/** The divider: from x0 to x1 at y, 0.5 gu thick. */
	public double dividerX0() { return x(214 - spread); }
	public double dividerX1() { return x(426 + spread); }
	public double dividerY() { return y(171); }

	// ---- creative ----
	public Box search() { return box(427 + spread - 83, 44, 83, 16); }
	/** The hairline under the tabs. */
	public double tabLineY() { return y(95); }
	/** Active tab underline: 20 gu wide, under the tab icon at this y. */
	public double underlineY() { return y(95); }
	public Box scrollTrack() { return box(433 + spread, 105, 1, 116); }
	/** The thumb's hit width around the track. */
	public Box scrollHit() { return box(433 + spread - 4.5, 105, 10, 116); }
	public double pagePrevX() { return x(220 - spread); }
	public double pageNextX() { return x(264 - spread); }
	public double pageY() { return y(244); }
	public Box inventoryButton() { return box(372 + spread, 233, 54, 22); }

	// ---- slots ----
	/** Design x of slot {@code i} of a group. */
	double designX(Group g, int i) {
		java.util.Objects.checkIndex(i, g.size);
		return switch (g) {
			case ARMOUR -> 224;
			case OFFHAND -> 324;
			case CRAFT -> i % 2 == 0 ? 356 : 380;
			case RESULT, DESTROY -> 416;
			case STORAGE -> column(i % 9);
			case CATALOGUE -> column(i % 9);
			case TAB -> column(i);
		};
	}

	double designY(Group g, int i) {
		java.util.Objects.checkIndex(i, g.size);
		return switch (g) {
			case ARMOUR -> 80.5 + 24 * i;
			case OFFHAND -> 152.5;
			case CRAFT -> i < 2 ? 108 : 132;
			case RESULT, DESTROY -> 120;
			case STORAGE -> 190 + 24 * (i / 9);
			case CATALOGUE -> 115 + 24 * (i / 9);
			case TAB -> 81;
		};
	}

	/** Screen centre x of slot {@code i} of group {@code g}. */
	public double slotX(Group g, int i) { return x(designX(g, i)); }
	public double slotY(Group g, int i) { return y(designY(g, i)); }

	/** True if (px, py) is inside the 22 x 22 hit box centred on (sx, sy) (screen gu). */
	public boolean hits(double sx, double sy, double px, double py) {
		double h = len(HIT) / 2;
		return Math.abs(px - sx) <= h && Math.abs(py - sy) <= h;
	}

	/** The slot of a group under a screen point, or -1. */
	public int slotAt(Group g, double px, double py) {
		for (int i = 0; i < g.size; i++) if (hits(slotX(g, i), slotY(g, i), px, py)) return i;
		return -1;
	}

	/** True when (px, py) counts as inside for drop tests: the card, or the band from the card down to the hotbar. */
	public boolean inside(double px, double py, double hotbarLeft, double hotbarRight, double hotbarBottom) {
		Box c = card();
		if (c.hit(px, py)) return true;
		return py >= c.bottom() && py <= hotbarBottom && px >= Math.min(c.x(), hotbarLeft) && px <= Math.max(c.right(), hotbarRight);
	}

	// ---- placement around the card ----
	/**
	 * Card shift (screen gu) that docks it {@code 8 gu} right of a recipe book whose right edge is at {@code bookRight},
	 * kept inside the window with 8-gu margins. 0 when the book is closed ({@code bookRight} NaN) or when the card is
	 * already clear of it.
	 */
	public static double dockShift(double widthGu, double pitch, double bookRight) {
		if (Double.isNaN(bookRight)) return 0;
		InventoryLayout centred = new InventoryLayout(widthGu, pitch);
		Box c = centred.card();
		double want = bookRight + 8 - c.x();
		if (want <= 0) return 0;
		double room = widthGu - 8 - c.right();
		return Math.max(0, Math.min(want, room));
	}

	/**
	 * Left edge of the item tooltip ({@code w} gu wide): 12 gu right of the card, or 12 gu left of it when the right
	 * side is taken (effects) or too narrow, else clamped 6 gu inside the window.
	 */
	public double tooltipX(double w, boolean rightTaken, boolean leftTaken) {
		Box c = card();
		double right = c.right() + 12, left = c.x() - 12 - w;
		if (!rightTaken && right + w <= width - 6) return right;
		if (!leftTaken && left >= 6) return left;
		return Math.clamp(right, 6, Math.max(6, width - 6 - w));
	}

	// ---- slots other mods add (beyond vanilla's 46): a small tray beside the card ----
	/** Wells per tray column and the well pitch in gu. */
	public static final int EXTRA_ROWS = 6;
	public static final double EXTRA_PITCH = 24, EXTRA_PAD = 6;

	/**
	 * The tray for {@code n} extra slots, in screen gu: 8 gu left of the card, or right of it when the left is taken
	 * (recipe book). {@code rightClear} reserves room on the right (status effects). Kept inside the window.
	 */
	public Box extrasTray(int n, boolean left, double rightClear) {
		int cols = (Math.max(n, 1) + EXTRA_ROWS - 1) / EXTRA_ROWS, rows = Math.min(Math.max(n, 1), EXTRA_ROWS);
		double w = cols * EXTRA_PITCH + 2 * EXTRA_PAD - (EXTRA_PITCH - 21), h = rows * EXTRA_PITCH + 2 * EXTRA_PAD - (EXTRA_PITCH - 21);
		Box c = card();
		double x = left ? c.x() - 8 - w : c.right() + 8 + rightClear;
		x = Math.clamp(x, 4, Math.max(4, width - 4 - w));
		return new Box(x, c.y() + 40, w, h);
	}

	/** Centre x of extra well {@code i} in a tray from {@link #extrasTray}. */
	public static double extraX(Box tray, int i) { return tray.x() + EXTRA_PAD + 10.5 + (i / EXTRA_ROWS) * EXTRA_PITCH; }

	/** Centre y of extra well {@code i} in a tray from {@link #extrasTray}. */
	public static double extraY(Box tray, int i) { return tray.y() + EXTRA_PAD + 10.5 + (i % EXTRA_ROWS) * EXTRA_PITCH; }

	/**
	 * Tooltip position when neither side of the card has room: centred over the slot at ({@code sx}, {@code sy}), 16 gu
	 * above it (below it when there is no room above), clamped {@code 6} gu inside. Returns {x, y}.
	 */
	public static double[] tooltipOver(double width, double sx, double sy, double w, double h) {
		return tooltipOver(width, sx, sy, w, h, null);
	}

	/**
	 * As {@link #tooltipOver(double, double, double, double, double)}, but never over {@code avoid} (the crafting grid
	 * and result) when another position is possible: above, below, then right and left of the slot, each clamped inside
	 * the window and kept clear of the slot itself. When every position covers {@code avoid}, the one covering least wins.
	 */
	public static double[] tooltipOver(double width, double sx, double sy, double w, double h, Box avoid) {
		double cx = Math.clamp(sx - w / 2, 6, Math.max(6, width - 6 - w));
		double cy = Math.clamp(sy - h / 2, 6, Math.max(6, H - 6 - h));
		double above = sy - 16 - h, below = sy + 16;
		double[][] tries = {
			{cx, above < 6 ? below : above},
			{cx, above < 6 ? above : below},
			{sx + 16, cy},
			{sx - 16 - w, cy},
		};
		double[] best = null;
		double bestCover = Double.MAX_VALUE;
		for (double[] t : tries) {
			double x = Math.clamp(t[0], 6, Math.max(6, width - 6 - w)), y = Math.clamp(t[1], 6, Math.max(6, H - 6 - h));
			double cover = avoid == null ? 0 : overlap(x, y, w, h, avoid);
			// the slot itself must stay visible: a candidate over it only counts as a last resort
			double onSlot = overlap(x, y, w, h, new Box(sx - HIT / 2, sy - HIT / 2, HIT, HIT));
			if (onSlot > 0) cover += 1e6 + onSlot;
			if (cover < bestCover) { bestCover = cover; best = new double[] {x, y}; }
			if (cover == 0) break;
		}
		return best;
	}

	private static double overlap(double x, double y, double w, double h, Box b) {
		double ox = Math.min(x + w, b.right()) - Math.max(x, b.x()), oy = Math.min(y + h, b.bottom()) - Math.max(y, b.y());
		return ox > 0 && oy > 0 ? ox * oy : 0;
	}

	/** The crafting area, titles and chevron included, which a tooltip placed over a slot keeps clear of. */
	public Box craftingArea() { return box(344, 76, 84, 68); }

	/** Top of the tooltip ({@code h} tall) for a slot centred at {@code slotY}: 40 gu above it, clamped 6 gu inside. */
	public static double tooltipY(double slotY, double h) {
		return Math.clamp(slotY - 40, 6, Math.max(6, H - 6 - h));
	}

	// ---- the connector from an inspected slot to the held knot ----
	/** Points written by {@link #connector} at most. */
	public static final int CONNECTOR_POINTS = 32;
	private static final int CURVE = 16;

	/**
	 * The decorative thread from the lower edge of the slot at (sx, sy) to the knot's top vertex (kx, ky), in screen gu:
	 * straight down for the bottom storage row, else along the nearest gutter between the storage columns (around the
	 * portal by the outer margin for the upper group), then a cubic into the knot like the study's
	 * (392,249) (392,271) (320,258) (320,280). Returns the number of points written.
	 */
	public int connector(double sx, double sy, double kx, double ky, float[] xs, float[] ys) {
		if (xs.length < CONNECTOR_POINTS || ys.length < CONNECTOR_POINTS) throw new IllegalArgumentException("Arrays too short");
		double dsx = toDesignX(sx), dsy = toDesignY(sy), dkx = toDesignX(kx), dky = toDesignY(ky);
		double startY = 249; // just under the wells of the bottom storage row
		int n = 0;
		double gx;
		if (dsy >= 237) { // the bottom storage row: straight into the curve
			gx = dsx;
			n = put(xs, ys, n, dsx, dsy + 11);
		} else if (dsy >= 180) { // upper storage rows: out of the gap under the slot, to the gutter, then down
			gx = gutter(dsx, dkx);
			double gapY = dsy + 12;
			n = put(xs, ys, n, dsx, dsy + 11);
			n = put(xs, ys, n, dsx, gapY);
			n = put(xs, ys, n, gx, gapY);
		} else { // the upper group: around the portal by the outer margin, along the divider, then down a gutter
			double divider = 171, margin = dsx < 316 ? 214 - spread - 4 : 426 + spread + 4;
			gx = gutter(dsx < 316 ? column(0) : column(8), dkx);
			n = put(xs, ys, n, dsx, dsy + 11);
			if (dsx < 316 && dsx > 230) { // the offhand: straight down to the divider
				n = put(xs, ys, n, dsx, divider);
			} else {
				double turn = dsy + 12;
				n = put(xs, ys, n, dsx, turn);
				n = put(xs, ys, n, margin, turn);
				n = put(xs, ys, n, margin, divider);
			}
			n = put(xs, ys, n, gx, divider);
		}
		n = put(xs, ys, n, gx, startY);
		// the closing curve
		double x0 = gx, y0 = startY, x1 = gx, y1 = startY + 22, x2 = dkx, y2 = dky - 22, x3 = dkx, y3 = dky;
		for (int i = 1; i <= CURVE; i++) {
			double t = i / (double) CURVE, u = 1 - t;
			double b0 = u * u * u, b1 = 3 * u * u * t, b2 = 3 * u * t * t, b3 = t * t * t;
			n = put(xs, ys, n, b0 * x0 + b1 * x1 + b2 * x2 + b3 * x3, b0 * y0 + b1 * y1 + b2 * y2 + b3 * y3);
		}
		return n;
	}

	/** The vertical gutter between storage columns nearest to design x, on the side of the knot. */
	double gutter(double dx, double dkx) {
		double half = pitch / 2;
		double best = column(0) - half;
		double bestD = Double.MAX_VALUE;
		for (int c = 0; c <= 9; c++) {
			double g = column(0) - half + c * pitch;
			double d = Math.abs(g - dx) + (Math.signum(g - dx) == Math.signum(dkx - dx) ? 0 : 0.01);
			if (d < bestD) { bestD = d; best = g; }
		}
		return best;
	}

	private int put(float[] xs, float[] ys, int n, double dx, double dy) {
		float sx = (float) x(dx), sy = (float) y(dy);
		if (n > 0 && Math.abs(xs[n - 1] - sx) < 1e-4 && Math.abs(ys[n - 1] - sy) < 1e-4) return n;
		if (n >= xs.length) return n;
		xs[n] = sx;
		ys[n] = sy;
		return n + 1;
	}

	// ---- the hotbar row while the inventory is open (the HUD lifted by 42 gu) ----
	/** How far the HUD moves up while the inventory is open. */
	public static final double HUD_LIFT = 42;

	/**
	 * The study's thread curve with the lift and spacing applied: {@code B(x) = 309 - 10(√(1 + ((x - 320)/70)²) - 1)}
	 * evaluated at {@code 320 + (x - 320)·24/p}, x relative to the 640 canvas.
	 */
	public double thread(double designX) {
		double q = (320 + (designX - 320) * HotbarLayout.PITCH / pitch - 320) / 70;
		return 351 - HUD_LIFT - 10 * (Math.sqrt(1 + q * q) - 1);
	}
}
