package dev.caspel.nocten.core;

import org.junit.jupiter.api.Test;
import dev.caspel.nocten.core.HotbarLayout.EquipmentLayout;
import dev.caspel.nocten.core.HotbarLayout.Gear;

import static org.junit.jupiter.api.Assertions.*;

class HotbarLayoutTest {
    @Test void positionsFollowTheApprovedCurve() {
        var hud = new HotbarLayout(900, 1);
        assertEquals(-96, hud.slotX(1));
        assertEquals(96, hud.slotX(9));
        assertEquals(-96, HotbarLayout.nominalX(1));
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
        assertEquals(-92, hud.heartX(0));
        assertEquals(-20, hud.heartX(9));
        assertEquals(20, hud.foodX(0));
        assertEquals(92, hud.foodX(9));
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

    /** Screen width in gu for a window at a GUI scale, with the automatic HUD unit (height / 360). */
    private static double widthGu(int w, int h, int scale) { return (w / scale) / ((h / scale) / 360.0); }

    @Test void spacingWidensThePitchButKeepsTheCurveShape() {
        var compact = new HotbarLayout(1080, 1);
        for (var s : HotbarLayout.Spacing.values()) {
            var hud = new HotbarLayout(1080, 1, s.pitch);
            double k = s.pitch / 24.0;
            assertEquals(4 * s.pitch, hud.slotX(9), 1e-9);
            for (int slot = 1; slot <= 9; slot++) {
                // every slot sits on the curve at exactly the Compact height: node, knot and rows do not move vertically
                assertEquals(compact.slotY(slot), hud.slotY(slot), 1e-9);
                assertEquals(compact.base(compact.slotX(slot)), hud.base(hud.slotX(slot)), 1e-9);
            }
            assertEquals(150 * k, hud.threadExtent(), 1e-9);
            assertEquals(106 * k, hud.xpExtent(), 1e-9);
            // the thread's ends stay at the same height (the arc is stretched, not deepened)
            assertEquals(compact.base(150), hud.base(hud.threadExtent()), 1e-9);
            assertEquals(hud.slotX(5), 0);
        }
        assertEquals(1 + 4 / 24.0, HotbarLayout.Spacing.COMFORTABLE.pitch / 24.0, 1e-9);
        assertEquals(HotbarLayout.Spacing.COMFORTABLE, HotbarLayout.Spacing.DEFAULT);
        assertTrue(HotbarLayout.Spacing.AIRY.pitch <= HotbarLayout.MAX_PITCH);
    }

    @Test void rowsAndSideModulesFollowTheSlots() {
        for (var s : HotbarLayout.Spacing.values()) {
            var hud = new HotbarLayout(720, 1, s.pitch);
            // hearts and food keep their 8-gu step and never reach the level number in the middle
            assertEquals(8, hud.heartX(1) - hud.heartX(0), 1e-9);
            assertTrue(hud.heartX(9) + 9 < -10 && hud.foodX(0) > 10);
            assertEquals(-hud.heartX(9), hud.foodX(0), 1e-9);
            assertEquals(-hud.heartX(0), hud.foodX(9), 1e-9);
            // the rows stay within the slots under them
            assertTrue(hud.heartX(0) >= hud.slotX(1) - 8 && hud.foodX(9) + 9 <= hud.slotX(9) + 8 + 6);
            // offhand, equipment and the short-lived pills stay outside the thread's slots
            var gear = hud.gear(640, EquipmentLayout.THREAD, 15);
            assertEquals(hud.slotX(1) - 20, gear.at(Gear.HAND).x() + 10);
            for (var socket : gear.sockets()) assertEquals(hud.base(socket.x()) - 14.5, socket.y());
            assertEquals(6, gear.at(Gear.HAND).x() - 10 - (gear.at(3).x() + 10));
            assertTrue(hud.heartsLeft() < hud.heartX(0));
            assertTrue(hud.foodRight() > hud.foodX(9) + 9);
            assertEquals(hud.slotY(1), hud.slotY(9), 1e-9);
        }
        var compact = new HotbarLayout(720, 1);
        assertEquals(-126, compact.gear(640, EquipmentLayout.THREAD, 15).at(Gear.HAND).x());
        assertEquals(-152, compact.gear(640, EquipmentLayout.THREAD, 15).at(3).x());
        assertEquals(-230, compact.gear(640, EquipmentLayout.THREAD, 15).at(0).x());
        assertEquals(-100, compact.heartsLeft());
        assertEquals(104, compact.foodRight());
    }

    @Test void railIsAPlainColumnAndBranchIsGone() {
        assertEquals(java.util.List.of(EquipmentLayout.WARD, EquipmentLayout.THREAD, EquipmentLayout.SPLIT, EquipmentLayout.SQUARE,
                EquipmentLayout.RAIL, EquipmentLayout.HALO), java.util.List.of(EquipmentLayout.values()));
        var cycle = EquipmentLayout.DEFAULT;
        for (int i = 0; i < EquipmentLayout.values().length; i++) cycle = cycle.next();
        assertEquals(EquipmentLayout.DEFAULT, cycle);
        for (var spacing : HotbarLayout.Spacing.values()) {
            for (double width : new double[] {854 * 360.0 / 480, 640, 240}) {
                var hud = HotbarLayout.fitted(480, 1, spacing, width);
                var rail = hud.gear(width, EquipmentLayout.RAIL, 15);
                assertEquals(EquipmentLayout.RAIL, rail.layout());
                // one straight column at the left edge: no vine, no offset crown
                for (var socket : rail.sockets()) assertEquals(rail.at(0).x(), socket.x(), 1e-9);
                assertTrue(rail.at(0).x() < 0);
                for (int i = 0; i < 3; i++) assertTrue(rail.at(i + 1).y() > rail.at(i).y());
                assertTrue(rail.at(Gear.SCORE).y() > rail.at(3).y() && rail.at(Gear.HAND).y() > rail.at(Gear.SCORE).y());
            }
        }
    }

    @Test void equipmentFitsAtEverySpacingAndScale() {
        for (int[] screen : new int[][] {{854,480}, {1920,1080}, {2560,1440}, {1024,768}, {96,360}}) {
            for (double unit : new double[] {screen[1] / 360.0, 2, 3, 4}) {
                double width = screen[0] / Math.min(unit, screen[1] / 320.0);
                for (var spacing : HotbarLayout.Spacing.values()) {
                    for (var layout : EquipmentLayout.values()) {
                        var hud = HotbarLayout.fitted(screen[1], 1.6, spacing, width);
                        var gear = hud.gear(width, layout, 15);
                        if (width >= 560) assertEquals(layout, gear.layout());
                        for (var point : gear.sockets()) {
                            assertTrue(Math.abs(point.x()) + 10 * gear.scale() <= width / 2 - 6 + 1e-9);
                            assertTrue(point.y() - 21 * gear.scale() >= 40);
                            assertTrue(point.y() + 17 * gear.scale() <= 360);
                            for (var other : gear.sockets()) {
                                if (other.y() < point.y() || point == other) continue;
                                assertTrue(Math.abs(point.x() - other.x()) >= 20 * gear.scale() ||
                                        other.y() - point.y() >= 38 * gear.scale(), gear::toString);
                            }
                        }
                    }
                }
            }
        }
    }

    @Test void splitMirrorsPairsAndThreadClosesUnusedSockets() {
        var hud = new HotbarLayout(480, 1, 28);
        var split = hud.gear(640, EquipmentLayout.SPLIT, 1);
        for (int i = 0; i < 2; i++) {
            assertEquals(-split.at(i).x(), split.at(3 - i).x());
            assertEquals(split.at(i).y(), split.at(3 - i).y());
        }
        assertTrue(split.at(Gear.HAND).x() < split.at(0).x());
        var thread = hud.gear(640, EquipmentLayout.THREAD, 1);
        assertEquals(26, thread.at(Gear.HAND).x() - thread.at(0).x());
        assertEquals(26, thread.at(0).x() - thread.at(Gear.SCORE).x());
        assertEquals(EquipmentLayout.RAIL, hud.gear(240, EquipmentLayout.THREAD, 15).layout());
    }

    @Test void wardIsTheDefaultAndRestsOnTheThreadOutsideTheEndSlots() {
        assertEquals(EquipmentLayout.WARD, EquipmentLayout.DEFAULT);
        assertEquals(EquipmentLayout.WARD, EquipmentLayout.values()[0]);
        for (var spacing : HotbarLayout.Spacing.values()) {
            for (double curve : new double[] {0, 1, 1.6}) {
                for (double width : new double[] {854 * 360.0 / 480, 1920 * 360.0 / 1080, 1024 * 360.0 / 768}) {
                    var hud = HotbarLayout.fitted(480, curve, spacing, width);
                    var gear = hud.gear(width);
                    assertEquals(EquipmentLayout.WARD, gear.layout());
                    assertTrue(hud.wardOnThread(gear));
                    var ward = gear.at(Gear.SCORE);
                    var hand = gear.at(Gear.HAND);
                    // 1.5 pitches outside slot 1, its bottom vertex on the thread
                    assertEquals(hud.slotX(1) - 1.5 * hud.pitch(), ward.x(), 1e-9);
                    assertEquals(hud.base(ward.x()), ward.y() + Gear.WARD_R, 1e-9);
                    for (int i = 0; i < 4; i++) assertEquals(ward, gear.at(i));
                    // the medallion mirrors it outside slot 9, resting on the thread too
                    assertEquals(-ward.x(), hand.x(), 1e-9);
                    assertEquals(hud.base(hand.x()), hand.y() + Gear.MEDALLION_R, 1e-9);
                    // aligned with the hotbar, apart from it, and on the thread (never past its end)
                    assertTrue(ward.x() + Gear.WARD_R <= hud.slotX(1) - 8 - 10 + 1e-9);
                    assertTrue(hand.x() - Gear.MEDALLION_R >= hud.slotX(9) + 8 + 10 - 1e-9);
                    assertTrue(-ward.x() + Gear.WARD_R <= hud.threadExtent());
                    // detached from the status rows: well outside the first heart, and level with the hotbar's items
                    assertTrue(ward.x() + Gear.WARD_R < hud.heartX(0) - 4 - 20);
                    assertTrue(ward.y() - Gear.WARD_R > hud.rowY(ward.x()) + 4);
                    // Main Hand = Left mirrors both
                    var left = hud.gear(width, EquipmentLayout.WARD, 15, true);
                    assertEquals(-ward.x(), left.at(Gear.SCORE).x(), 1e-9);
                    assertEquals(-hand.x(), left.at(Gear.HAND).x(), 1e-9);
                    assertEquals(ward.y(), left.at(Gear.SCORE).y(), 1e-9);
                }
            }
        }
        // a window too narrow for both flanks: the two stand at its edges above the status rows, still on screen
        double narrow = 600 * 360.0 / 900;
        var hud = HotbarLayout.fitted(450, 1, HotbarLayout.Spacing.AIRY, narrow);
        var gear = hud.gear(narrow);
        assertFalse(hud.wardOnThread(gear));
        assertTrue(gear.at(Gear.SCORE).x() - Gear.WARD_R >= -narrow / 2);
        assertTrue(gear.at(Gear.HAND).x() + Gear.MEDALLION_R <= narrow / 2);
        assertTrue(gear.at(Gear.SCORE).y() + Gear.WARD_R < hud.rowY(hud.slotX(1)) - 8);
    }

    private static boolean overlaps(double l, double t, double r, double b, double l2, double t2, double r2, double b2) {
        return l < r2 && l2 < r && t < b2 && t2 < b;
    }

    @Test void wardDetailOpensBesideTheWardOnTheHotbarRowAndStaysOnScreen() {
        double w = 80, h = 52; // wider and taller than the card Ward draws
        int[][] screens = {{854, 480, 2}, {854, 480, 3}, {1280, 720, 2}, {1920, 1080, 3}, {1920, 1080, 1}, {1024, 768, 2},
                {1280, 1024, 2}, {600, 900, 2}, {800, 600, 3}, {2560, 1080, 2}, {3440, 1440, 3}};
        for (int[] sc : screens) {
            double width = widthGu(sc[0], sc[1], sc[2]);
            for (var spacing : HotbarLayout.Spacing.values()) {
                for (double curve : new double[] {0, 1, 1.6}) {
                    for (boolean left : new boolean[] {false, true}) {
                        var hud = HotbarLayout.fitted(sc[1] / sc[2], curve, spacing, width);
                        var gear = hud.gear(width, EquipmentLayout.WARD, 15, left);
                        var ward = gear.at(Gear.SCORE);
                        var hand = gear.at(Gear.HAND);
                        var card = hud.wardDetail(gear, w, h, width);
                        var place = hud.wardDetailPlace(gear, w, width);
                        String at = sc[0] + "x" + sc[1] + "@" + sc[2] + " " + spacing + " " + curve + (left ? " left" : "") + " " + place;
                        double l = card.x(), t = card.y(), r = l + w, b = t + h;
                        // on screen with its margin
                        assertTrue(l >= -width / 2 + HotbarLayout.DETAIL_MARGIN - 1e-9 && r <= width / 2 - HotbarLayout.DETAIL_MARGIN + 1e-9, at);
                        assertTrue(t >= HotbarLayout.DETAIL_MARGIN - 1e-9, at);
                        // never over the Ward, the medallion, the hotbar, the hearts (with absorption) or the food row
                        double wr = Gear.WARD_R, mr = Gear.MEDALLION_R;
                        assertFalse(overlaps(l, t, r, b, ward.x() - wr, ward.y() - wr, ward.x() + wr, ward.y() + wr), at);
                        assertFalse(overlaps(l, t, r, b, hand.x() - mr, hand.y() - mr, hand.x() + mr, hand.y() + mr), at);
                        assertFalse(overlaps(l, t, r, b, hud.slotX(1) - 12, hud.slotY(1) - 12, hud.slotX(9) + 12, 360), at);
                        double rowTop = hud.absorptionY(0) - 5, rowBottom = hud.heartY(0) + 5;
                        assertFalse(overlaps(l, t, r, b, hud.heartX(0) - 5, rowTop, hud.heartX(9) + 5, rowBottom), at);
                        assertFalse(overlaps(l, t, r, b, hud.foodX(0) - 5, rowTop, hud.foodX(9) + 5, rowBottom), at);
                        switch (place) {
                            case OUTSIDE -> {
                                // flush against the Ward's outer vertex, its bottom on the Ward's bottom (the thread's row)
                                if (ward.x() < 0) assertEquals(ward.x() - wr - hud.detailGap(), r, 1e-9, at);
                                else assertEquals(ward.x() + wr + hud.detailGap(), l, 1e-9, at);
                                assertEquals(ward.y() + wr, b, 1e-9, at);
                            }
                            case INSIDE -> {
                                assertFalse(hud.wardOnThread(gear), at);
                                assertEquals(ward.y() + wr, b, 1e-9, at);
                            }
                            case ABOVE -> {
                                assertTrue(hud.wardOnThread(gear), at);
                                assertTrue(b <= ward.y() - wr + 1e-9 && ward.x() >= l && ward.x() <= r, at);
                            }
                        }
                        // every 16:9 (or wider) window has the room beside the Ward, at every spacing and GUI scale
                        if (sc[0] * 9 >= sc[1] * 16) assertEquals(HotbarLayout.DetailPlace.OUTSIDE, place, at);
                    }
                }
            }
        }
        // the gap is a spacing token: it widens with the pitch
        assertEquals(4, HotbarLayout.fitted(360, 1, HotbarLayout.Spacing.COMPACT, 640).detailGap(), 1e-9);
        assertEquals(5, HotbarLayout.fitted(360, 1, HotbarLayout.Spacing.AIRY, 640).detailGap(), 1e-9);
    }

    @Test void spacingIsKeptOnCommonScreensAndNarrowedOnNarrowOnes() {
        int[][] screens = {{1280, 720, 2}, {1920, 1080, 3}, {2560, 1440, 4}, {3440, 1440, 3}, {854, 480, 2}, {5120, 1440, 4}, {1920, 1080, 1}};
        for (int[] sc : screens) {
            double w = widthGu(sc[0], sc[1], sc[2]);
            for (var s : HotbarLayout.Spacing.values()) {
                var hud = HotbarLayout.fitted(sc[1] / sc[2], 1, s, w);
                assertEquals(s.pitch, hud.pitch(), 1e-9, sc[0] + "x" + sc[1]);
                // the bottom group (the equipment module's left edge) stays on the screen with a margin
                assertTrue(w / 2 - (-hud.gear(w).at(Gear.SCORE).x() + 10) >= 12 - 1e-9, sc[0] + "x" + sc[1] + " " + s);
                assertTrue(hud.threadExtent() < w / 2, sc[0] + "x" + sc[1]);
            }
        }
        // 4:3 and 5:4 windows: the wanted spacing is narrowed, never below Compact
        double fourThree = widthGu(1024, 768, 2), fiveFour = widthGu(1280, 1024, 2), portrait = widthGu(600, 900, 2);
        var narrow = HotbarLayout.fitted(384, 1, HotbarLayout.Spacing.AIRY, fourThree);
        assertEquals(24, narrow.pitch());
        assertTrue(narrow.gear(fourThree, EquipmentLayout.THREAD, 15).scale() < 1);
        assertEquals(24, HotbarLayout.fitted(512, 1, HotbarLayout.Spacing.AIRY, fiveFour).pitch());
        assertEquals(24, HotbarLayout.fitted(450, 1, HotbarLayout.Spacing.COMFORTABLE, portrait).pitch());
        assertEquals(24, HotbarLayout.fitted(450, 1, HotbarLayout.Spacing.COMPACT, 2000).pitch());
        // bad input never throws
        assertEquals(24, HotbarLayout.fitPitch(Double.NaN, 640));
        assertEquals(24, HotbarLayout.fitPitch(30, Double.NaN));
        assertEquals(24, HotbarLayout.fitPitch(30, -5));
        assertEquals(30, HotbarLayout.fitPitch(99, 4000));
        assertEquals(28, HotbarLayout.fitted(360, 1, null, 640).pitch());
        assertEquals(24, new HotbarLayout(360, 1, 3).pitch());
        assertEquals(30, new HotbarLayout(360, 1, 300).pitch());
        assertEquals(24, new HotbarLayout(360, 1, Double.NaN).pitch());
    }
}
