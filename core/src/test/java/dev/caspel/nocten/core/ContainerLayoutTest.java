package dev.caspel.nocten.core;

import dev.caspel.nocten.core.ContainerLayout.Kind;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ContainerLayoutTest {
	@Test void onlyTheOutputGetsTheLargeWell() {
		assertEquals(ContainerLayout.RESULT_WELL, ContainerLayout.well(Kind.CRAFTING, 0));
		assertEquals(ContainerLayout.WELL, ContainerLayout.well(Kind.CRAFTING, 1));
		assertEquals(ContainerLayout.RESULT_WELL, ContainerLayout.well(Kind.FURNACE, 2));
		assertEquals(ContainerLayout.WELL, ContainerLayout.well(Kind.FURNACE, 0));
		assertEquals(ContainerLayout.WELL, ContainerLayout.well(Kind.CHEST, 0));
		assertEquals(ContainerLayout.WELL, ContainerLayout.well(null, 0));
		// a well holds the 16-unit item and stays inside vanilla's 18-unit slot pitch
		assertTrue(ContainerLayout.WELL > ContainerLayout.ITEM && ContainerLayout.WELL < 18);
	}

	@Test void hitBoxIsVanillas() {
		// vanilla: [x - 1, x + 17) on both axes
		assertTrue(ContainerLayout.hit(8, 18, 7, 17));
		assertTrue(ContainerLayout.hit(8, 18, 24.9, 34.9));
		assertFalse(ContainerLayout.hit(8, 18, 25, 20));
		assertFalse(ContainerLayout.hit(8, 18, 6.9, 20));
	}

	@Test void centredTitlesFollowVanilla() {
		assertTrue(ContainerLayout.centredTitle((176 - 40) / 2, 176, 40));
		assertFalse(ContainerLayout.centredTitle(8, 176, 40)); // chests: left
		assertFalse(ContainerLayout.centredTitle(29, 176, 60)); // the crafting table, right of the book button
	}

	@Test void gaugesClampAndFill() {
		assertEquals(0, ContainerLayout.unit(Float.NaN));
		assertEquals(1, ContainerLayout.unit(3));
		assertEquals(0, ContainerLayout.unit(-1));
		assertEquals(80, ContainerLayout.head(80, 103, 0), 1e-6);
		assertEquals(91.5, ContainerLayout.head(80, 103, 0.5f), 1e-6);
		assertEquals(103, ContainerLayout.head(80, 103, 2), 1e-6);
		assertEquals(50, ContainerLayout.head(50, 37, 0), 1e-6); // upward (the flame)
	}

	@Test void brewingMatchesVanilla() {
		assertEquals(0, ContainerLayout.brewFuel(0, 20));
		assertEquals(0, ContainerLayout.brewFuel(5, 0));
		assertEquals(1, ContainerLayout.brewFuel(20, 20), 1e-6);
		assertEquals(1 / 18f, ContainerLayout.brewFuel(1, 20), 1e-6); // vanilla rounds up: one fuel still shows
		assertEquals(0, ContainerLayout.brewProgress(0, 400));
		assertEquals(0.5f, ContainerLayout.brewProgress(200, 400), 1e-6);
		assertEquals(1, ContainerLayout.bubbles(1), 1e-6);
		assertEquals(0, ContainerLayout.bubbles(13), 1e-6);
		assertEquals(0, ContainerLayout.bubbles(0));
	}

	@Test void grindstoneErrorRule() {
		assertTrue(ContainerLayout.grindError(true, false, false));
		assertFalse(ContainerLayout.grindError(true, false, true));
		assertFalse(ContainerLayout.grindError(false, false, false));
	}

	@Test void entranceAndRows() {
		assertEquals(1, ContainerLayout.entrance(0, true));
		assertEquals(0, ContainerLayout.entrance(0, false));
		assertEquals(1, ContainerLayout.entrance(150, false));
		assertTrue(ContainerLayout.entrance(75, false) > 0.5f);
		assertEquals(3, ContainerLayout.chestRows(168));
		assertEquals(6, ContainerLayout.chestRows(222));
		assertEquals(1, ContainerLayout.chestRows(132));
	}

	@Test void stationsKeepVanillasOutputsAndLabels() {
		assertEquals(ContainerLayout.RESULT_WELL, ContainerLayout.well(Kind.ANVIL, 2));
		assertEquals(ContainerLayout.RESULT_WELL, ContainerLayout.well(Kind.SMITHING, 3));
		assertEquals(ContainerLayout.RESULT_WELL, ContainerLayout.well(Kind.CRAFTER, 45)); // after the 9 grid and 36 player slots
		assertEquals(ContainerLayout.WELL, ContainerLayout.well(Kind.ENCHANTING, 0));
		assertFalse(Kind.BREWING.station());
		assertTrue(Kind.ANVIL.station() && Kind.CRAFTER.station());
		assertFalse(Kind.BEACON.title() || Kind.BEACON.inventoryLabel());
		assertEquals(107, Kind.MERCHANT.titleX()); // over the trade panel, as vanilla's inventory label
		assertEquals(8, Kind.ANVIL.titleX());
		assertEquals(6, Kind.SMITHING.titleY(15));
		assertEquals(4, Kind.LOOM.titleY(4));
		assertEquals(0, Kind.ANVIL.sectionEnd());
		assertTrue(Kind.SMITHING.sectionEnd() < 121); // stops before the armour stand (x 121)
	}

	@Test void anvilCostFollowsVanilla() {
		assertEquals(ContainerLayout.AnvilCost.NONE, ContainerLayout.anvilCost(0, false, true, true));
		assertEquals(ContainerLayout.AnvilCost.COST, ContainerLayout.anvilCost(5, false, true, true));
		assertEquals(ContainerLayout.AnvilCost.BLOCKED, ContainerLayout.anvilCost(5, false, true, false));
		assertEquals(ContainerLayout.AnvilCost.NONE, ContainerLayout.anvilCost(5, false, false, false));
		assertEquals(ContainerLayout.AnvilCost.TOO_EXPENSIVE, ContainerLayout.anvilCost(40, false, false, false));
		assertEquals(ContainerLayout.AnvilCost.COST, ContainerLayout.anvilCost(40, true, true, true));
	}

	@Test void beaconTiersLightWithThePyramid() {
		assertFalse(ContainerLayout.beaconTier(0, 0));
		assertTrue(ContainerLayout.beaconTier(1, 0));
		assertFalse(ContainerLayout.beaconTier(3, 3));
		assertTrue(ContainerLayout.beaconTier(4, 3));
	}
}
