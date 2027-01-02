package dev.caspel.nocten.core;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

/** The menus' shared foundation: menu units, responsive bands, motion tokens and list scrolling (docs/design/menus.md). */
class MenuKitTest {
	@Test void unitsFollowGuiScaleAndMenuSizeNotTheWindow() {
		assertEquals(2.25, MenuMetrics.ppu(3, MenuMetrics.Size.MEDIUM), 1e-9);
		assertEquals(1.5, MenuMetrics.ppu(2, MenuMetrics.Size.MEDIUM), 1e-9);
		assertEquals(4.0 / 3.0, MenuMetrics.ppu(1, MenuMetrics.Size.MEDIUM), 1e-9, "never below 4/3 px");
		assertEquals(3.0, MenuMetrics.ppu(4, MenuMetrics.Size.MEDIUM), 1e-9);
		assertEquals(3.0, MenuMetrics.ppu(6, MenuMetrics.Size.MEDIUM), 1e-9, "never above 3 px");
		assertEquals(2.25 * 0.85, MenuMetrics.ppu(3, MenuMetrics.Size.SMALL), 1e-9);
		assertEquals(2.25 * 1.25, MenuMetrics.ppu(3, MenuMetrics.Size.LARGE), 1e-9);
		assertEquals(MenuMetrics.Size.MEDIUM, MenuMetrics.Size.of(7));
		assertEquals(MenuMetrics.Size.LARGE, MenuMetrics.Size.of(2));
		assertEquals(MenuMetrics.Size.EXTRA_LARGE, MenuMetrics.Size.of(3));
		assertEquals(2.25 * 1.5, MenuMetrics.ppu(3, MenuMetrics.Size.EXTRA_LARGE), 1e-9);
	}

	@Test void theReferenceIsAbout853By480() {
		double ppu = MenuMetrics.ppu(3, MenuMetrics.Size.MEDIUM);
		assertEquals(853.3, MenuMetrics.units(1920, ppu), 0.1);
		assertEquals(480, MenuMetrics.units(1080, ppu), 0.01);
		// the same GUI scale gives the same physical size at 1440p: a taller window shows more units, not bigger ones
		assertEquals(640, MenuMetrics.units(1440, ppu), 0.01);
		// at 854 x 480, GUI scale 2, the menus still have a usable height
		assertEquals(320, MenuMetrics.units(480, MenuMetrics.ppu(2, MenuMetrics.Size.MEDIUM)), 0.01);
	}

	@Test void responsiveBands() {
		assertEquals(MenuMetrics.Tier.WIDE, MenuMetrics.tier(853));
		assertEquals(MenuMetrics.Tier.WIDE, MenuMetrics.tier(660));
		assertEquals(MenuMetrics.Tier.MEDIUM, MenuMetrics.tier(659.9f));
		assertEquals(MenuMetrics.Tier.MEDIUM, MenuMetrics.tier(480));
		assertEquals(MenuMetrics.Tier.NARROW, MenuMetrics.tier(479));
		assertTrue(MenuMetrics.isShort(309));
		assertFalse(MenuMetrics.isShort(310));
		assertEquals(8, MenuMetrics.margin(300));
		assertEquals(24, MenuMetrics.margin(480));
		assertEquals(1 / 2.25f * 2, MenuMetrics.snap(0.9f, 2.25), 1e-6);
	}

	@Test void entranceSettlesBy260AndReducedMotionBy120() {
		assertEquals(260, MenuMotion.SETTLED);
		for (int gi = 0; gi < MenuMotion.GROUPS; gi++) {
			assertEquals(0, MenuMotion.entrance(gi * MenuMotion.GROUP_STEP, gi, false), 1e-9, "group " + gi + " starts on its step");
			assertEquals(1, MenuMotion.entrance(260, gi, false), 1e-9, "group " + gi + " settled by 260 ms");
			assertEquals(1, MenuMotion.entrance(120, gi, true), 1e-9, "reduced: settled by 120 ms");
			assertEquals(MenuMotion.entrance(60, 0, true), MenuMotion.entrance(60, gi, true), 1e-9, "reduced: one simultaneous fade");
		}
		assertTrue(MenuMotion.entrance(60, 0, false) > MenuMotion.entrance(60, 1, false));
		assertTrue(MenuMotion.entrance(60, 1, false) > MenuMotion.entrance(60, 2, false));
		assertEquals(MenuMotion.ENTER_TRAVEL, MenuMotion.entranceOffset(0, false), 1e-6);
		assertEquals(0, MenuMotion.entranceOffset(0, true), 1e-6, "no travel with Reduced motion");
		assertEquals(0, MenuMotion.entranceOffset(1, false), 1e-6);
	}

	@Test void exitsAreShorterThanEntrances() {
		assertTrue(MenuMotion.EXIT < MenuMotion.ENTER);
		assertEquals(1, MenuMotion.exitOpacity(0, false), 1e-9);
		assertEquals(0, MenuMotion.exitOpacity(MenuMotion.EXIT, false), 1e-9);
		assertEquals(0, MenuMotion.exitOpacity(MenuMotion.EXIT_REDUCED, true), 1e-9);
		assertTrue(MenuMotion.HOVER_IN >= 80 && MenuMotion.HOVER_OUT <= 120);
	}

	@Test void toastsFadeInStayAndFadeOut() {
		int life = MenuMotion.TOAST_LIFE;
		assertEquals(0, MenuMotion.toastOpacity(0, life, false), 1e-9);
		assertEquals(1, MenuMotion.toastOpacity(1000, life, false), 1e-9);
		assertTrue(MenuMotion.toastOpacity(life - 40, life, false) < 0.5);
		assertEquals(0, MenuMotion.toastOpacity(life, life, false), 1e-9);
		assertTrue(MenuMotion.TOAST_UNDO_LIFE > life);
	}

	@Test void approachIsInterruptibleAndFrameRateIndependent() {
		float a = 0;
		for (int i = 0; i < 4; i++) a = MenuMotion.approach(a, 1, 0.01, 80);
		assertEquals(0.5f, a, 1e-4);
		// reversing continues from the displayed value
		float b = MenuMotion.approach(a, 0, 0.01, 80);
		assertEquals(0.375f, b, 1e-4);
		assertEquals(1, MenuMotion.approach(0, 1, 1, 80), 1e-6);
		assertEquals(1, MenuMotion.approach(0, 1, 0, 0), 1e-6);
	}

	@Test void wheelMovesOneRowPerNotchAndAPageWithShift() {
		ListScroll s = new ListScroll().measure(18 * 20, 18 * 8);
		assertTrue(s.scrollable());
		assertEquals(18 * 12, s.max(), 1e-4);
		assertTrue(s.wheel(-1, 18, false, 0));
		assertEquals(18, s.target(), 1e-4);
		s.wheel(-1, 18, true, 0);
		assertEquals(18 + 18 * 7, s.target(), 1e-4, "a page keeps one row of context");
		s.wheel(-100, 18, false, 0);
		assertEquals(s.max(), s.target(), 1e-4, "clamped at the end");
		assertTrue(s.wheel(-1, 18, false, 0), "the wheel is consumed at an end");
		s.home(0);
		assertEquals(0, s.target(), 1e-4);
		s.end(0);
		assertEquals(s.max(), s.target(), 1e-4);
		ListScroll none = new ListScroll().measure(50, 100);
		assertFalse(none.wheel(-1, 18, false, 0), "a list that fits lets the wheel pass");
	}

	@Test void scrollingAnimates120MsAndContinuesFromTheShownOffset() {
		ListScroll s = new ListScroll().measure(1000, 100);
		s.to(100, 0);
		assertEquals(0, s.shown(0, false), 1e-4);
		float mid = s.shown(60, false);
		assertTrue(mid > 50 && mid < 100, "outCubic: past halfway at half time, " + mid);
		s.to(200, 60); // interrupted: starts from the shown value, not from 100
		assertEquals(mid, s.shown(60, false), 1e-3);
		assertEquals(200, s.shown(60 + MenuMotion.SCROLL, false), 1e-3);
		s.to(0, 500);
		assertEquals(0, s.shown(500, true), 1e-4, "Reduced motion jumps");
	}

	@Test void revealKeepsFocusedRowsCompletelyVisible() {
		ListScroll s = new ListScroll().measure(18 * 20, 18 * 8);
		s.revealNow(18 * 9, 18 * 10);
		assertEquals(18 * 2, s.target(), 1e-4);
		s.revealNow(18, 36);
		assertEquals(18, s.target(), 1e-4);
		assertEquals(1, s.above(18));
		assertEquals(11, s.below(18));
	}

	@Test void theThumbIsProportionalAndDraggable() {
		ListScroll s = new ListScroll().measure(400, 100);
		assertEquals(25, s.thumb(100, 10), 1e-4);
		assertEquals(0, s.thumbAt(100, 10, 0), 1e-4);
		assertEquals(75, s.thumbAt(100, 10, 300), 1e-4);
		assertEquals(150, s.offsetAt(100, 10, 37.5f), 1e-3);
		assertEquals(10, new ListScroll().measure(100000, 100).thumb(100, 10), 1e-4, "never shorter than the minimum");
		s.measure(50, 100);
		assertEquals(0, s.target(), 1e-4, "shrinking content clamps the offset");
	}
}
