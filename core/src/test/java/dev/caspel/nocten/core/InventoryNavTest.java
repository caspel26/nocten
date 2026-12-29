package dev.caspel.nocten.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class InventoryNavTest {
	/** Two armour slots (group 0), a 2 x 2 crafting grid (group 1), a 3 x 2 storage block (group 2). */
	private static InventoryNav sample() {
		var n = new InventoryNav();
		n.add(0, 224, 80);
		n.add(0, 224, 104);
		n.add(1, 356, 108);
		n.add(1, 380, 108);
		n.add(1, 356, 132);
		n.add(1, 380, 132);
		for (int r = 0; r < 2; r++) for (int c = 0; c < 3; c++) n.add(2, 224 + 24 * c, 190 + 24 * r);
		return n;
	}

	@Test void tabStepsThroughGroupsAndWraps() {
		var n = sample();
		assertEquals(0, n.tab(-1, false));
		assertEquals(2, n.tab(0, false));
		assertEquals(2, n.tab(1, false));
		assertEquals(6, n.tab(3, false));
		assertEquals(0, n.tab(7, false)); // wraps
		assertEquals(2, n.tab(7, true)); // back to the start of the previous group
		assertEquals(6, n.tab(0, true)); // back from the first group wraps to the last
		assertEquals(6, n.tab(-1, true));
	}

	@Test void arrowsMoveSpatiallyInsideAGroup() {
		var n = sample();
		assertEquals(3, n.move(2, 1, 0));
		assertEquals(4, n.move(2, 0, 1));
		assertEquals(5, n.move(3, 0, 1));
		assertEquals(7, n.move(6, 1, 0));
		assertEquals(9, n.move(6, 0, 1));
		assertEquals(1, n.move(0, 0, 1));
	}

	@Test void arrowsFallThroughToAnotherGroupAtTheEdge() {
		var n = sample();
		assertEquals(2, n.move(0, 1, 0)); // right of the armour: crafting
		int below = n.move(1, 0, 1); // below the last armour slot: storage
		assertEquals(2, n.group(below));
		assertEquals(0, n.move(0, 0, -1)); // nothing above: stays
	}

	@Test void emptyAndFull() {
		var n = new InventoryNav();
		assertEquals(-1, n.tab(-1, false));
		assertEquals(-1, n.move(0, 1, 0));
		for (int i = 0; i < InventoryNav.MAX; i++) assertEquals(i, n.add(0, i, 0));
		assertEquals(-1, n.add(0, 0, 0));
	}
}
