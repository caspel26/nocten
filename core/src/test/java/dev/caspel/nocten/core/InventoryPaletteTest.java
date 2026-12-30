package dev.caspel.nocten.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class InventoryPaletteTest {
	private static int dist(int a, int b) {
		return Math.max(Math.abs(((a >> 16) & 255) - ((b >> 16) & 255)), Math.max(Math.abs(((a >> 8) & 255) - ((b >> 8) & 255)), Math.abs((a & 255) - (b & 255))));
	}

	@Test void lilacLandsOnTheStudyAnchors() {
		var p = InventoryPalette.of(Themes.LILAC_NIGHTS.colors(), false, false, true);
		assertTrue(dist(p.card(), 0x201C30) <= 6, Integer.toHexString(p.card()));
		assertEquals(0xED, p.cardA()); // 93%
		assertTrue(dist(p.well(), 0x141321) <= 6, Integer.toHexString(p.well()));
		assertTrue(dist(p.rim(), 0x40384F) <= 8, Integer.toHexString(p.rim()));
		assertTrue(dist(p.edge(), 0x665A7C) <= 10, Integer.toHexString(p.edge()));
		assertTrue(dist(p.ink(), 0xF7F5FC) <= 6, Integer.toHexString(p.ink()));
		assertTrue(dist(p.ink2(), 0xD1CCDF) <= 10, Integer.toHexString(p.ink2()));
		assertEquals(0x91, p.veilA()); // 57%
		assertFalse(p.light());
	}

	@Test void paperIsTheLightMapping() {
		var p = InventoryPalette.of(Themes.PAPER.colors(), true, false, true);
		assertTrue(p.light());
		assertTrue(dist(p.card(), 0xF7F4ED) <= 10, Integer.toHexString(p.card()));
		assertTrue(dist(p.well(), 0xE7E2DA) <= 10, Integer.toHexString(p.well()));
		// warm ink from Paper's own shade roles (it was a Lilac-like navy #241F31 before Paper got its own deep tone)
		assertTrue(dist(p.ink(), 0x25211B) <= 10, Integer.toHexString(p.ink()));
		assertTrue(dist(p.ink2(), 0x524E46) <= 10, Integer.toHexString(p.ink2()));
		assertEquals(Themes.PAPER.colors().secondary(), p.link());
		assertEquals(0x5E, p.veilA()); // 37%
		// the portal is light too: a pale sky over a darker ridge, no night tone on a Paper card
		assertTrue(Contrast.luminance(p.portalTop()) > 0.6, Integer.toHexString(p.portalTop()));
		assertTrue(Contrast.luminance(p.ridge()) < Contrast.luminance(p.portalBottom()));
		assertTrue(Contrast.luminance(p.portalBottom()) < Contrast.luminance(p.portalTop()));
		// and Paper's dark roles are warm (red >= blue), not the navy of Lilac Nights
		for (int rgb : new int[] {Themes.PAPER.colors().deep(), Themes.PAPER.colors().background(), p.ink()})
			assertTrue(((rgb >> 16) & 255) >= (rgb & 255), Integer.toHexString(rgb));
	}

	@Test void noBlurMeansA75PercentVeilAndOpaqueCards() {
		var p = InventoryPalette.of(Themes.LILAC_NIGHTS.colors(), false, false, false);
		assertEquals(0xBF, p.veilA());
		assertEquals(0xFF, p.cardA());
	}

	@Test void textAndControlsKeepTheirContrastInEveryTheme() {
		int[] grounds = {0x000000, 0x808080, 0xFFFFFF, 0x4A7A3A, 0xDDE6F0};
		for (Themes t : Themes.values()) {
			for (boolean paper : new boolean[] {false, true}) {
				if (paper && t != Themes.PAPER) continue;
				for (boolean hc : new boolean[] {false, true}) {
					var p = InventoryPalette.of(t.colors(), paper, hc, true);
					for (int ground : grounds) {
						int veiled = Contrast.over(p.veil(), p.veilA() / 255.0, ground);
						int card = p.cardOver(veiled);
						String where = t + (paper ? " paper" : "") + (hc ? " hc" : "") + " over " + Integer.toHexString(ground);
						assertTrue(Contrast.ratio(p.ink(), card) >= 4.5, "ink " + where);
						assertTrue(Contrast.ratio(p.ink2(), card) >= 4.5, "secondary " + where);
						assertTrue(Contrast.ratio(p.link(), card) >= 4.5, "link " + where);
						assertTrue(Contrast.ratio(p.focus(), card) >= 3, "focus " + where);
						assertTrue(Contrast.ratio(p.ink(), Contrast.over(p.well(), 1, card)) >= 4.5, "count on well " + where);
					}
				}
			}
		}
	}

	@Test void paperMenusDrawInkOnAPaleSheet() {
		int[] grounds = {0x000000, 0x202020, 0x808080, 0xFFFFFF, 0x4A7A3A, 0x1A2A4A};
		for (boolean hc : new boolean[] {false, true}) {
			var p = InventoryPalette.of(Themes.PAPER.colors(), true, hc, true);
			assertTrue(Contrast.luminance(p.screenVeil()) > 0.75, Integer.toHexString(p.screenVeil()));
			if (hc) assertEquals(0xFF, p.screenVeilA());
			for (int ground : grounds) {
				int sheet = p.screenVeilOver(ground);
				String where = (hc ? "hc " : "") + "over " + Integer.toHexString(ground);
				assertTrue(Contrast.ratio(p.ink(), sheet) >= 7, "ink " + where);
				assertTrue(Contrast.ratio(p.ink2(), sheet) >= 4.5, "secondary " + where);
				assertTrue(Contrast.ratio(p.link(), sheet) >= 4.5, "link " + where);
				assertTrue(Contrast.ratio(p.ink(), p.cardOver(sheet)) >= 7, "ink on a panel " + where);
			}
		}
		// the night menus keep their dark veil
		var night = InventoryPalette.of(Themes.LILAC_NIGHTS.colors(), false, false, true);
		assertEquals(night.veil(), night.screenVeil());
		assertEquals(0xB0, night.screenVeilA());
	}

	@Test void highContrastIsOpaqueWithWhiteOutlines() {
		var p = InventoryPalette.of(Themes.LILAC_NIGHTS.colors(), false, true, true);
		assertEquals(0xFF, p.cardA());
		assertEquals(0xFFFFFF, p.wellRim());
		assertEquals(0xFFFFFF, p.focus());
		assertTrue(p.veilA() >= 0xE6);
		var paper = InventoryPalette.of(Themes.PAPER.colors(), true, true, true);
		assertEquals(0xFFFFFF, paper.card());
		assertEquals(0x000000, paper.ink());
	}
}
