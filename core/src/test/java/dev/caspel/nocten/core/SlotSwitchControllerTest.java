package dev.caspel.nocten.core;

import java.util.List;

import org.junit.jupiter.api.Test;

import static dev.caspel.nocten.core.LoreModelTest.segment;
import static org.junit.jupiter.api.Assertions.*;

class SlotSwitchControllerTest {
    private static LoreModel item(String value) {
        return LoreModel.parse(segment("Item"), List.of(List.of(segment("Charge: "), segment(value))));
    }

    @Test void twentySwitchesPerSecondReplaceTheSinglePreviewAndDwell() {
        var controller = new SlotSwitchController();
        var items = new LoreModel[9];
        for (int i = 0; i < items.length; i++) {
            items[i] = item(Integer.toString(i));
            controller.setItem(i + 1, items[i], 0);
        }
        for (int i = 0; i < 20; i++) {
            int index = i % 9;
            long time = i * 50L;
            controller.select(index + 1, time);
            assertSame(items[index], controller.visibleItem(time + 49));
            assertFalse(controller.linesReady(time + 49));
            controller.step(.05);
        }
        assertSame(items[1], controller.visibleItem(1060));
        assertTrue(controller.linesReady(1060));
        assertNull(controller.visibleItem(4950));
    }

    @Test void nodeOvershootsOnceAndReducedMotionSettlesImmediately() {
        var controller = new SlotSwitchController();
        controller.select(9, 0);
        assertEquals(0, controller.nodeX());
        assertEquals(.6, controller.arrivalSeatOpacity());
        controller.step(.115);
        assertEquals(97.6, controller.nodeX(), 1e-10);
        assertTrue(controller.arrival() > 0);
        controller.setReducedMotion(true);
        assertEquals(0, controller.arrival());
        assertEquals(1, controller.lift());
        assertEquals(96, controller.nodeX());
        controller.setItem(1, item("a"), 200);
        controller.select(1, 200);
        assertEquals(-96, controller.nodeX());
        assertTrue(controller.linesReady(200));
        controller.select(2, 201);
        assertNull(controller.visibleItem(201));
    }

    @Test void reversalStartsHereAndCancelsThePreviousLanding() {
        var controller = new SlotSwitchController();
        controller.select(6, 0);
        controller.step(.02);
        assertTrue(controller.lift() < 0);
        assertTrue(controller.nodeX() > 0);
        controller.step(.095);
        double crest = controller.nodeX();
        assertEquals(25.32, crest, 1e-9);
        controller.select(1, 115);
        assertEquals(crest, controller.nodeX());
        assertEquals(0, controller.arrival());
        controller.step(.016);
        assertTrue(controller.nodeX() < crest);
        controller.step(.3);
        assertEquals(-96, controller.nodeX());
        assertEquals(0, controller.arrival());
    }

    @Test void updatedItemShowsOneChangedLineFor1500MsAndSelectionCancelsIt() {
        var controller = new SlotSwitchController();
        controller.setItem(5, item("1"), 0);
        var changed = item("2");
        controller.updateItem(5, changed, 100);
        assertSame(changed.lines().getFirst(), controller.changedLine(100));
        assertTrue(controller.linesReady(100));
        assertSame(changed, controller.visibleItem(1599));
        assertNull(controller.visibleItem(1600));
        controller.updateItem(5, item("3"), 1700);
        controller.select(6, 1750);
        assertNull(controller.changedLine(1750));
    }

    @Test void matchingContentUsesNameOnlyWhenTrackingIsEnabled() {
        var controller = new SlotSwitchController(5, LoreModel.DurationPolicy.DEFAULT, new SeenItems(5), false);
        controller.setItem(5, item("1"), 0);
        controller.setItem(6, item("1"), 0);
        assertTrue(controller.linesReady(110));
        controller.select(6, 200);
        assertTrue(controller.nameOnly());
        assertFalse(controller.linesReady(310));
    }
}
