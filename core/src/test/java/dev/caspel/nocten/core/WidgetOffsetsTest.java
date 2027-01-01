package dev.caspel.nocten.core;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class WidgetOffsetsTest {
	@Test void setSnapsClampsAndUndoes() {
		WidgetOffsets w = new WidgetOffsets();
		assertTrue(w.set("compass", 13, -7, 4));
		assertEquals(new WidgetOffsets.Offset(12, -8), w.get("compass"));
		w.set("compass", 9999, 0, 0);
		assertEquals(WidgetOffsets.LIMIT, w.get("compass").dx());
		assertTrue(w.undo());
		assertEquals(12, w.get("compass").dx());
		assertTrue(w.redo());
		assertEquals(WidgetOffsets.LIMIT, w.get("compass").dx());
	}

	@Test void snapshotRestoresTheEntryStateAndDropsHistory() {
		WidgetOffsets w = new WidgetOffsets();
		w.set("compass", 4, 4, 0);
		var entry = w.snapshot();
		assertFalse(w.differs(entry));
		w.set("compass", 10, 0, 0);
		w.set("clock", -3, 2, 0);
		assertTrue(w.differs(entry));
		w.beginGroup();
		w.set("clock", 0, 9, 0);
		w.restore(entry);
		assertFalse(w.differs(entry));
		assertEquals(new WidgetOffsets.Offset(4, 4), w.get("compass"));
		assertEquals(WidgetOffsets.Offset.ZERO, w.get("clock"));
		assertFalse(w.inGroup());
		assertFalse(w.undo(), "Discard leaves nothing to undo");
		// moving back to the entry value by hand counts as clean again
		w.set("clock", 1, 1, 0);
		w.reset("clock");
		assertFalse(w.differs(entry));
	}

	@Test void aDragIsOneUndoStep() {
		WidgetOffsets w = new WidgetOffsets();
		w.set("compass", 5, 5, 0);
		w.beginGroup();
		for (int i = 1; i <= 200; i++) w.set("compass", 5 + i, 5 - i / 2.0, 0); // 200 drag events
		assertTrue(w.commitGroup());
		assertEquals(new WidgetOffsets.Offset(205, -95), w.get("compass"));
		assertTrue(w.undo());
		assertEquals(new WidgetOffsets.Offset(5, 5), w.get("compass"), "undo goes back to where the drag started");
		assertTrue(w.undo());
		assertEquals(WidgetOffsets.Offset.ZERO, w.get("compass"), "and the step before the drag is still there");
		assertFalse(w.undo());
		assertTrue(w.redo());
		assertTrue(w.redo());
		assertEquals(new WidgetOffsets.Offset(205, -95), w.get("compass"));
	}

	@Test void groupsThatChangeNothingLeaveNoEntryAndUndoClosesAnOpenGroup() {
		WidgetOffsets w = new WidgetOffsets();
		w.beginGroup();
		w.set("a", 3, 0, 0);
		w.set("a", 0, 0, 0);
		assertFalse(w.commitGroup());
		assertFalse(w.undo());
		w.beginGroup();
		w.beginGroup(); // nested: still one group
		w.set("a", 1, 0, 0);
		w.set("a", 2, 0, 0);
		assertTrue(w.inGroup());
		assertTrue(w.undo(), "undo while nudging commits the burst first, then undoes it");
		assertFalse(w.inGroup());
		assertEquals(WidgetOffsets.Offset.ZERO, w.get("a"));
		assertTrue(w.redo());
		assertEquals(new WidgetOffsets.Offset(2, 0), w.get("a"));
	}

	@Test void historyIsNotExhaustedByOneDrag() {
		WidgetOffsets w = new WidgetOffsets();
		for (int k = 0; k < 3; k++) {
			w.beginGroup();
			for (int i = 0; i < 500; i++) w.set("x", k * 10 + i * 0.01, 0, 0);
			w.commitGroup();
		}
		int steps = 0;
		while (w.undo()) steps++;
		assertEquals(3, steps);
		assertEquals(WidgetOffsets.Offset.ZERO, w.get("x"));
	}

	@Test void noOpDoesNotPolluteHistory() {
		WidgetOffsets w = new WidgetOffsets();
		assertFalse(w.set("a", 0, 0, 0));
		assertFalse(w.undo());
	}

	@Test void roundTripAndMalformedEntries(@TempDir Path dir) throws Exception {
		WidgetOffsets w = new WidgetOffsets();
		w.set("effects", -20, 10, 0);
		Path f = dir.resolve("layout.properties");
		w.save(f);
		assertEquals(new WidgetOffsets.Offset(-20, 10), WidgetOffsets.load(f).get("effects"));
		Files.writeString(f, "widget.a=nope\nwidget.b=1,2\nwidget.c=NaN,1\n");
		WidgetOffsets r = WidgetOffsets.load(f);
		assertEquals(WidgetOffsets.Offset.ZERO, r.get("a"));
		assertEquals(new WidgetOffsets.Offset(1, 2), r.get("b"));
		assertEquals(WidgetOffsets.Offset.ZERO, r.get("c"));
	}

	@Test void missingFileMeansDefaults(@TempDir Path dir) throws Exception {
		assertEquals(WidgetOffsets.Offset.ZERO, WidgetOffsets.load(dir.resolve("none")).get("x"));
	}
}
