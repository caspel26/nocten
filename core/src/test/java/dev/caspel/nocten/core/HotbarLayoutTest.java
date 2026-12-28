package dev.caspel.nocten.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class HotbarLayoutTest {
    @Test void positionsFollowTheApprovedCurve() {
        var hud = new HotbarLayout(900, 1);
        assertEquals(-96, HotbarLayout.slotX(1));
        assertEquals(96, HotbarLayout.slotX(9));
        assertEquals(336.5, hud.slotY(5));
        assertEquals(hud.slotY(1), hud.slotY(9));
        assertEquals(351 - 10 * (Math.sqrt(2) - 1), hud.base(70), 1e-10);
        assertEquals(336.5, new HotbarLayout(720, 0).slotY(1));
        assertEquals(336.4, hud.snap(336.5), 1e-10);
        assertEquals(1.6, new HotbarLayout(720, 2).curvature());
        assertThrows(IndexOutOfBoundsException.class, () -> hud.slotY(0));
    }

    @Test void rowsAndPennantUseIndependentOffsets() {
        var hud = new HotbarLayout(1080, 1);
        assertEquals(-92, HotbarLayout.heartX(0));
        assertEquals(-20, HotbarLayout.heartX(9));
        assertEquals(20, HotbarLayout.foodX(0));
        assertEquals(92, HotbarLayout.foodX(9));
        assertEquals(hud.base(-92) - 35.5, hud.heartY(0));
        assertEquals(hud.heartY(0) - 8, hud.absorptionY(0));
        assertEquals(hud.heartY(0), hud.foodY(9));
        assertEquals(315.5, hud.levelY());
        assertEquals(280, hud.pennantBase(5, true, true, true));
        assertTrue(hud.pennantBase(1, false, false, false) < 305);
    }

    @Test void clampSpanNeverThrowsAndKeepsTheMargins() {
        assertEquals(90, HotbarLayout.clampSpan(100, 20, 640, 4));
        assertEquals(4, HotbarLayout.clampSpan(0, 20, 640, 4));
        assertEquals(616, HotbarLayout.clampSpan(640, 20, 640, 4));
        // wider than the room between the margins (Math.clamp would throw here)
        assertEquals(4, HotbarLayout.clampSpan(320, 700, 640, 4));
        assertEquals(4, HotbarLayout.clampSpan(320, 632, 640, 4));
        assertEquals(4, HotbarLayout.clampSpan(320, 10, 6, 4));
        assertEquals(4, HotbarLayout.clampSpan(Double.NaN, 10, 640, 4));
    }

    @Test void choosesIntegerScaleWithMarginsAtEachTargetHeight() {
        int[] heights = {720, 900, 1080, 1200, 1440};
        int[] expected = {2, 2, 3, 3, 4};
        for (int i = 0; i < heights.length; i++) {
            var hud = new HotbarLayout(heights[i], 1);
            int scale = hud.guiScale(heights[i] * 16 / 9);
            assertEquals(expected[i], scale);
            assertTrue(scale * 360 <= heights[i]);
        }
        assertEquals(1, new HotbarLayout(1440, 1).guiScale(650));
        assertEquals(1, HotbarLayout.guiScale(200, 200, 320, 344, 8));
    }
}
