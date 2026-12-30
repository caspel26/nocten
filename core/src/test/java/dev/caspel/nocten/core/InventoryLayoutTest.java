package dev.caspel.nocten.core;

import org.junit.jupiter.api.Test;

import static dev.caspel.nocten.core.InventoryLayout.Group.*;
import static org.junit.jupiter.api.Assertions.*;

class InventoryLayoutTest {
	private static final double E = 1e-9;

	@Test void compactAt16x9MatchesTheStudy() {
		var l = new InventoryLayout(640, 24);
		var c = l.card();
		assertEquals(198, c.x(), E);
		assertEquals(32, c.y(), E);
		assertEquals(244, c.w(), E);
		assertEquals(232, c.h(), E);
		assertEquals(214, l.contentLeft(), E);
		assertEquals(426, l.contentRight(), E);
		for (int i = 0; i < 4; i++) assertEquals(282 + 37 * i, l.pill(i).x(), E);
		assertEquals(224, l.slotX(ARMOUR, 0), E);
		assertEquals(155, l.slotY(ARMOUR, 3), E);
		assertEquals(326, l.slotX(OFFHAND, 0), E);
		assertEquals(155, l.slotY(OFFHAND, 0), E);
		assertEquals(380, l.slotX(CRAFT, 3), E);
		assertEquals(132, l.slotY(CRAFT, 3), E);
		assertEquals(416, l.slotX(RESULT, 0), E);
		assertEquals(120, l.slotY(RESULT, 0), E);
		assertEquals(224, l.slotX(STORAGE, 0), E);
		assertEquals(416, l.slotX(STORAGE, 8), E);
		assertEquals(238, l.slotY(STORAGE, 26), E);
		assertEquals(new InventoryLayout.Box(240, 70, 68, 93), l.portal());
		assertEquals(new InventoryLayout.Box(344, 144, 82, 22), l.recipes());
		assertEquals(171, l.dividerY(), E);
		// creative
		assertEquals(new InventoryLayout.Box(344, 44, 83, 16), l.search());
		assertEquals(224, l.slotX(TAB, 0), E);
		assertEquals(81, l.slotY(TAB, 0), E);
		assertEquals(115 + 24 * 4, l.slotY(CATALOGUE, 44), E);
		assertEquals(new InventoryLayout.Box(433, 105, 1, 116), l.scrollTrack());
		assertEquals(new InventoryLayout.Box(372, 233, 54, 22), l.inventoryButton());
	}

	@Test void widerScreensCentreTheCard() {
		var l = new InventoryLayout(860, 24); // 21:9 is about 860 gu wide
		assertEquals(198 + 110, l.card().x(), E);
		assertEquals(224 + 110, l.slotX(STORAGE, 0), E);
		assertEquals(155, l.slotY(ARMOUR, 3), E);
	}

	@Test void spacingWidensTheCardAndGridButKeepsTheUpperGroup() {
		var l = new InventoryLayout(640, 28);
		assertEquals(16, l.spread, E);
		assertEquals(198 - 16, l.card().x(), E);
		assertEquals(244 + 32, l.card().w(), E);
		assertEquals(320 - 4 * 28, l.slotX(STORAGE, 0), E);
		assertEquals(320 + 4 * 28, l.slotX(STORAGE, 8), E);
		assertEquals(224, l.slotX(ARMOUR, 0), E); // the upper group stays put
		assertEquals(416, l.slotX(RESULT, 0), E);
		assertEquals(426 + 16 - 33, l.pill(3).x(), E); // pills follow the right edge
		assertEquals(433 + 16, l.scrollTrack().x(), E);
		assertEquals(190, l.slotY(STORAGE, 0), E); // vertical spacing never changes
		// pitch is clamped to the HUD's range
		assertEquals(30, new InventoryLayout(640, 99).pitch, E);
		assertEquals(24, new InventoryLayout(640, 3).pitch, E);
	}

	@Test void narrowWindowsScaleUniformlyAndInvertExactly() {
		var l = new InventoryLayout(200, 24);
		assertTrue(l.scale < 1);
		double sx = l.slotX(STORAGE, 13), sy = l.slotY(STORAGE, 13);
		assertEquals(l.designX(STORAGE, 13), l.toDesignX(sx), 1e-9);
		assertEquals(l.designY(STORAGE, 13), l.toDesignY(sy), 1e-9);
		var c = l.card();
		assertTrue(c.x() >= 8 - 1e-9 || c.right() <= 200 - 8 + 1e-9, "card inside the margins");
		assertEquals(1, new InventoryLayout(640, 24).scale, E);
	}

	@Test void hitBoxesAre22GuAndNeverOverlap() {
		var l = new InventoryLayout(640, 24);
		double x = l.slotX(STORAGE, 4), y = l.slotY(STORAGE, 4);
		assertEquals(4, l.slotAt(STORAGE, x + 10.9, y - 10.9));
		assertEquals(-1, l.slotAt(STORAGE, x + 11.2, y));
		assertEquals(3, l.slotAt(STORAGE, x - 13, y));
		for (int i = 0; i < 4; i++) {
			double yArmour = l.slotY(ARMOUR, i);
			assertEquals(i, l.slotAt(ARMOUR, l.slotX(ARMOUR, i), yArmour));
			assertEquals(-1, l.slotAt(ARMOUR, l.slotX(ARMOUR, i), yArmour + l.len(13)));
		}
		assertEquals(0, l.slotAt(OFFHAND, l.slotX(OFFHAND, 0), l.slotY(OFFHAND, 0)));
		for (int i = 0; i < 27; i++) assertEquals(i, l.slotAt(STORAGE, l.slotX(STORAGE, i), l.slotY(STORAGE, i)));
		for (int i = 0; i < 45; i++) assertEquals(i, l.slotAt(CATALOGUE, l.slotX(CATALOGUE, i), l.slotY(CATALOGUE, i)));
		assertEquals(-1, l.slotAt(CRAFT, l.slotX(RESULT, 0), l.slotY(RESULT, 0)));
	}

	@Test void insideCoversTheCardAndTheBandDownToTheHotbar() {
		var l = new InventoryLayout(640, 24);
		assertTrue(l.inside(320, 100, 170, 470, 310));
		assertTrue(l.inside(320, 280, 170, 470, 310)); // between card and hotbar
		assertTrue(l.inside(180, 300, 170, 470, 310)); // the hotbar's ends
		assertFalse(l.inside(100, 100, 170, 470, 310));
		assertFalse(l.inside(320, 340, 170, 470, 310));
	}

	@Test void dockShiftPutsTheCard8GuRightOfTheBook() {
		assertEquals(0, InventoryLayout.dockShift(640, 24, Double.NaN), E);
		assertEquals(0, InventoryLayout.dockShift(640, 24, 100), E); // already clear
		double s = InventoryLayout.dockShift(640, 24, 300);
		assertEquals(110, s, E);
		assertEquals(308, new InventoryLayout(640, 24, s).card().x(), E);
		// never past the right margin
		double t = InventoryLayout.dockShift(640, 24, 600);
		assertEquals(640 - 8 - 442, t, E);
	}

	@Test void tooltipSitsBesideTheCardAndFlips() {
		var l = new InventoryLayout(640, 24);
		assertEquals(454, l.tooltipX(133, false, false), E);
		assertEquals(198 - 12 - 133, l.tooltipX(133, true, false), E);
		double clamped = l.tooltipX(133, true, true);
		assertTrue(clamped >= 6 && clamped + 133 <= 634);
		assertEquals(198, InventoryLayout.tooltipY(238, 64), E);
		assertEquals(6, InventoryLayout.tooltipY(20, 64), E);
		assertEquals(360 - 6 - 64, InventoryLayout.tooltipY(400, 64), E);
	}

	@Test void extraSlotsGetATrayBesideTheCard() {
		var l = new InventoryLayout(640, 24);
		var left = l.extrasTray(8, true, 0);
		assertTrue(left.right() <= l.card().x() - 8 + E && left.x() >= 4);
		var right = l.extrasTray(8, false, 0);
		assertTrue(right.x() >= l.card().right() + 8 - E);
		// two columns for eight slots; every well lies inside the tray
		for (int i = 0; i < 8; i++) {
			double x = InventoryLayout.extraX(left, i), y = InventoryLayout.extraY(left, i);
			assertTrue(x - 10.5 >= left.x() && x + 10.5 <= left.right() && y - 10.5 >= left.y() && y + 10.5 <= left.bottom());
		}
		assertTrue(InventoryLayout.extraX(left, 6) > InventoryLayout.extraX(left, 0));
		// a window with no room still keeps the tray on screen
		var narrow = new InventoryLayout(300, 24).extrasTray(3, true, 0);
		assertTrue(narrow.x() >= 4 && narrow.right() <= 296);
	}

	@Test void tooltipOverTheSlotStaysClearOfIt() {
		double[] p = InventoryLayout.tooltipOver(640, 320, 238, 130, 80);
		assertEquals(255, p[0], E);
		assertTrue(p[1] + 80 <= 238 - 10); // above the slot
		double[] q = InventoryLayout.tooltipOver(640, 10, 40, 130, 80);
		assertEquals(6, q[0], E);
		assertTrue(q[1] >= 40 + 10); // no room above: below
	}

	@Test void tooltipOverKeepsClearOfTheCraftingArea() {
		var l = new InventoryLayout(640, 24);
		var craft = l.craftingArea();
		// a slot just under the crafting grid: centred above would sit on the grid, so it goes below
		double sx = 392, sy = craft.bottom() + 14;
		double[] plain = InventoryLayout.tooltipOver(640, sx, sy, 130, 80);
		assertTrue(plain[1] < craft.bottom(), "without the area the tooltip sits above, on the grid");
		double[] p = InventoryLayout.tooltipOver(640, sx, sy, 130, 80, craft);
		assertTrue(p[1] >= craft.bottom() || p[1] + 80 <= craft.y() || p[0] >= craft.right() || p[0] + 130 <= craft.x(), "clear of the crafting area");
		// the same slot against the top of the window: above is impossible, below is clear as well
		double[] q = InventoryLayout.tooltipOver(640, 20, 30, 130, 80, craft);
		assertTrue(q[0] >= 6 && q[1] >= 6 && q[0] + 130 <= 634 && q[1] + 80 <= 354);
		// a slot at the left edge beside the grid: sides are tried when above and below both cover it
		double[] r = InventoryLayout.tooltipOver(640, 330, 110, 200, 200, craft);
		assertTrue(r[0] + 200 <= craft.x() || r[0] >= craft.right() || r[1] >= craft.bottom() || r[1] + 200 <= craft.y(), "tall tooltip still clear");
		// a null area is the plain placement
		assertEquals(plain[1], InventoryLayout.tooltipOver(640, sx, sy, 130, 80, null)[1], E);
	}

	@Test void connectorFollowsTheStudyCurveFromTheBottomRow() {
		var l = new InventoryLayout(640, 24);
		float[] xs = new float[InventoryLayout.CONNECTOR_POINTS], ys = new float[InventoryLayout.CONNECTOR_POINTS];
		int n = l.connector(392, 238, 320, 280, xs, ys);
		assertEquals(392, xs[0], 1e-4);
		assertEquals(249, ys[0], 1e-4);
		assertEquals(320, xs[n - 1], 1e-4);
		assertEquals(280, ys[n - 1], 1e-4);
		for (int i = 1; i < n; i++) assertTrue(ys[i] >= ys[i - 1] - 3, "no upward jumps");
	}

	@Test void connectorFromHigherRowsUsesAGutterNotTheWells() {
		var l = new InventoryLayout(640, 24);
		float[] xs = new float[InventoryLayout.CONNECTOR_POINTS], ys = new float[InventoryLayout.CONNECTOR_POINTS];
		int n = l.connector(l.slotX(STORAGE, 2), l.slotY(STORAGE, 2), 320, 280, xs, ys);
		assertTrue(n > 4);
		// the vertical run sits halfway between two columns
		boolean gutter = false;
		for (int i = 1; i < n; i++) if (Math.abs(xs[i] - xs[i - 1]) < 1e-3 && ys[i] - ys[i - 1] > 20) {
			double off = (xs[i] - 224) % 24;
			gutter |= Math.abs(off - 12) < 1e-3;
		}
		assertTrue(gutter, "runs down a gutter");
		// from an armour slot it goes round the portal by the margin
		n = l.connector(l.slotX(ARMOUR, 0), l.slotY(ARMOUR, 0), 320, 280, xs, ys);
		float minX = Float.MAX_VALUE;
		for (int i = 0; i < n; i++) minX = Math.min(minX, xs[i]);
		assertTrue(minX < 214, "uses the outer margin");
		assertThrows(IllegalArgumentException.class, () -> l.connector(0, 0, 0, 0, new float[3], new float[3]));
	}

	@Test void threadIsTheLiftedHudCurve() {
		var l = new InventoryLayout(640, 24);
		assertEquals(309, l.thread(320), E);
		assertEquals(309 - 10 * (Math.sqrt(2) - 1), l.thread(390), E);
		var hud = new HotbarLayout(360, 1, 28);
		var wide = new InventoryLayout(640, 28);
		assertEquals(hud.base(28 * 3) - InventoryLayout.HUD_LIFT, wide.thread(320 + 28 * 3), 1e-9);
		assertEquals(294.5, hud.slotY(5) - InventoryLayout.HUD_LIFT, E);
	}

	@Test void rejectsBadInput() {
		assertThrows(IllegalArgumentException.class, () -> new InventoryLayout(0, 24));
		assertThrows(IndexOutOfBoundsException.class, () -> new InventoryLayout(640, 24).slotX(ARMOUR, 4));
		assertEquals(24, new InventoryLayout(640, Double.NaN).pitch, E);
	}
}
