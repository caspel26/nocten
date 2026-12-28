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
