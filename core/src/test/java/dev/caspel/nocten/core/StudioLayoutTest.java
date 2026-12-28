package dev.caspel.nocten.core;

import java.util.List;

import org.junit.jupiter.api.Test;

import static dev.caspel.nocten.core.StudioLayout.Anchor.*;
import static org.junit.jupiter.api.Assertions.*;

class StudioLayoutTest {
    @Test void snapsAnchoredWidgetsClampsBoundsAndRejectsReservedSpace() {
        var safe = new StudioLayout.Rect(10, 10, 180, 80);
        var studio = new StudioLayout(safe, List.of(new StudioLayout.Rect(90, 40, 20, 20)), 3);
        assertEquals(List.of(10.0, 100.0, 190.0), studio.guides().vertical());
        assertTrue(studio.put(new StudioLayout.Widget("nav", TOP, 2, 1, 20, 10), 3));
        assertEquals(new StudioLayout.Rect(90, 10, 20, 10), studio.widgets().get("nav").bounds(safe));
        assertFalse(studio.put(new StudioLayout.Widget("nav", CENTER, 0, 0, 20, 10), 0));
        assertEquals(TOP, studio.widgets().get("nav").anchor());
        assertTrue(studio.put(new StudioLayout.Widget("chat", BOTTOM_RIGHT, 40, 20, 20, 10), 0));
        assertEquals(new StudioLayout.Rect(170, 80, 20, 10), studio.widgets().get("chat").bounds(safe));
    }

    @Test void presetsAreAtomicAndUndoRedoAreBounded() {
        var studio = new StudioLayout(new StudioLayout.Rect(0, 0, 100, 100), List.of(), 2);
        var widget = new StudioLayout.Widget("nav", TOP_LEFT, 0, 0, 10, 10);
        assertTrue(studio.put(widget, 0));
        var preset = studio.preset("exploration");
        assertTrue(studio.remove("nav"));
        assertTrue(studio.applyPreset(preset));
        assertFalse(studio.applyPreset(new StudioLayout.Preset("duplicate", List.of(widget, widget))));
        assertTrue(studio.undo());
        assertTrue(studio.widgets().isEmpty());
        assertTrue(studio.undo());
        assertEquals(widget, studio.widgets().get("nav"));
        assertFalse(studio.undo());
        assertTrue(studio.redo());
        assertTrue(studio.put(new StudioLayout.Widget("hud", BOTTOM, 0, 0, 20, 10), 0));
        assertFalse(studio.redo());
    }
}
