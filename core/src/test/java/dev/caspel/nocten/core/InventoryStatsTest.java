package dev.caspel.nocten.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class InventoryStatsTest {
	@Test void pointsRoundUpSoSliversShow() {
		assertEquals(20, InventoryStats.healthPoints(20f));
		assertEquals(1, InventoryStats.healthPoints(0.2f));
		assertEquals(0, InventoryStats.healthPoints(0f));
		assertEquals(0, InventoryStats.absorptionPoints(0f));
		assertEquals(4, InventoryStats.absorptionPoints(4f));
	}

	@Test void pillsGrowAndFallBackToTheirOwnRow() {
		assertEquals(33, InventoryStats.pillWidth(2), 1e-9);
		assertEquals(43, InventoryStats.pillWidth(4), 1e-9);
		double[] lefts = new double[4];
		assertTrue(InventoryStats.layout(426, new double[] {33, 33, 33, 33}, 270, lefts));
		assertArrayEquals(new double[] {282, 319, 356, 393}, lefts, 1e-9);
		assertFalse(InventoryStats.layout(426, new double[] {53, 33, 33, 43}, 270, lefts));
	}

	@Test void narrationNamesTheStatValueAndMaximum() {
		assertEquals("Health 20 plus 4 absorption of 20", InventoryStats.narration(InventoryStats.HEALTH, 20, 20, 4, 0));
		assertEquals("Food 18 of 20", InventoryStats.narration(InventoryStats.FOOD, 18, 20, 0, 0));
		assertEquals("Experience level 27, 50 percent to the next", InventoryStats.narration(InventoryStats.LEVEL, 27, 0, 0, 0.5f));
	}
}
