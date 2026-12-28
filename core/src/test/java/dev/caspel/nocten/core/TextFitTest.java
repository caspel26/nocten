package dev.caspel.nocten.core;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class TextFitTest {
	/** Monospace: 5 gu per char (the ellipsis too). */
	private static double mono(String s) { return 5.0 * s.codePointCount(0, s.length()); }

	@Test void clipsWithAnEllipsisOnlyWhenNeeded() {
		assertEquals("Haunted", TextFit.clip("Haunted", 35, TextFitTest::mono));
		assertEquals("Haun…", TextFit.clip("Haunted Scythe", 25, TextFitTest::mono));
		assertEquals("…", TextFit.clip("Haunted", 5, TextFitTest::mono));
		assertEquals("", TextFit.clip("Haunted", 4, TextFitTest::mono));
		assertEquals("A…", TextFit.clip("A Scythe", 15, TextFitTest::mono), "no space before the ellipsis");
		assertTrue(mono(TextFit.clip("x".repeat(500), 632, TextFitTest::mono)) <= 632);
	}

	@Test void neverSplitsASurrogatePair() {
		String s = "ab\uD83D\uDE00cd";
		String cut = TextFit.clip(s, 20, t -> 5.0 * t.length());
		assertFalse(Character.isHighSurrogate(cut.charAt(cut.length() - 2)), cut);
	}

	@Test void clipsALoreLineSegmentBySegment() {
		var key = new LoreModel.Segment("Cooldown: ", 0xFFFFFF, false, false);
		var val = new LoreModel.Segment("None at all", 0x55FFFF, false, false);
		var line = new LoreModel.Line(List.of(key, val));
		assertSame(line, TextFit.clip(line, 200, (seg, t) -> mono(t)));
		LoreModel.Line cut = TextFit.clip(line, 80, (seg, t) -> mono(t));
		assertEquals(2, cut.segments().size());
		assertEquals("Cooldown: ", cut.segments().get(0).text());
		assertEquals("None…", cut.segments().get(1).text());
		assertEquals(0x55FFFF, cut.segments().get(1).color(), "the clipped part keeps its colour");
		assertTrue(TextFit.width(cut, (seg, t) -> mono(t)) <= 80);
		assertNull(TextFit.clip(line, 3, (seg, t) -> mono(t)));
		// 100 characters of lore at 854x480 (640 gu wide, 8 gu of margins): always fits after clipping
		var longLine = new LoreModel.Line(List.of(new LoreModel.Segment("y".repeat(100), 0xFF9AA8, false, false)));
		assertTrue(TextFit.width(TextFit.clip(longLine, 300, (seg, t) -> mono(t)), (seg, t) -> mono(t)) <= 300);
	}
}
