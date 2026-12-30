package dev.caspel.nocten.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

import static dev.caspel.nocten.core.LoreModel.Mode.*;
import static org.junit.jupiter.api.Assertions.*;

class LoreModelTest {
    static LoreModel.Segment segment(String text) {
        return new LoreModel.Segment(text, 0x8855FF, true, true);
    }

    @Test void parsingPreservesSegmentsAndOnlyStructuresActualPairs() {
        var key = segment("✦ Power: ");
        var value = segment("𐐷 +318");
        var pair = new ArrayList<>(List.of(key, value));
        var lines = List.of(pair, List.of(segment("X: "), value, segment(" extra")),
                List.of(segment("A"), segment(": B")), List.of(segment("X: y"), value));
        var lore = LoreModel.parse(segment("Item"), lines);
        pair.clear();
        var rows = lore.view(4, STRUCTURED, false, false, false, 0).rows();
        assertEquals(List.of(key, value), rows.getFirst().line().segments());
        assertTrue(rows.getFirst().columns());
        assertTrue(rows.stream().skip(1).noneMatch(LoreModel.Row::columns));
        assertThrows(UnsupportedOperationException.class, () -> lore.lines().clear());
        assertNotEquals(lore.contentHash(), LoreModel.parse(lore.name(), lines).contentHash());
    }

    @Test void compactSummaryCountsOnlyVisibleEnchantmentsAndSkipsHeaders() {
        var lines = List.of(List.of(segment("When in Main Hand: ")), List.of(segment("+2 Damage")),
                List.of(segment("Sharpness V")), List.of(segment("Mending")), List.of(segment("Unbreaking III")));
        var plain = LoreModel.parse(segment("Axe"), lines);
        var stats = plain.view(1, COMPACT, false, false, false, 0).rows();
        assertEquals(plain.lines().get(1), stats.getFirst().line());
        assertEquals(0, plain.moreEnchantments(stats));
        var sword = LoreModel.parse(segment("Sword"), lines, List.of("Sharpness V", "Mending", "Unbreaking III", "Hidden"));
        var summary = sword.view(1, COMPACT, false, false, false, 0).rows();
        assertEquals(sword.lines().get(2), summary.getFirst().line());
        assertEquals(2, sword.moreEnchantments(summary));
        assertEquals(0, sword.moreEnchantments(List.of()));
        assertEquals(sword.lines().getFirst(), sword.view(1, EXPANDED, false, false, false, 0).rows().getFirst().line());
    }

    @Test void sixEnchantmentsGiveFiveMoreEvenWithTooltipMetadata() {
        var names = List.of("Sharpness V", "Looting III", "Unbreaking III", "Mending", "Fire Aspect II", "Knockback II");
        var lines = new ArrayList<List<LoreModel.Segment>>();
        for (String name : names) lines.add(List.of(segment(name)));
        lines.add(List.of());
        lines.add(List.of(segment("When in Main Hand:")));
        lines.add(List.of(segment("+7 Attack Damage")));
        var sword = LoreModel.parse(segment("Sword"), lines, names);
        assertEquals(5, sword.moreEnchantments(sword.view(5, COMPACT, false, false, false, 0).rows()));
        assertEquals(0, sword.moreEnchantments(sword.view(5, COMPACT, true, false, false, 0).rows()));
    }

    @Test void modesAndScrollRespectTheHeightBudget() {
        var lore = LoreModel.parse(segment("Item"), Collections.nCopies(19, List.of(segment("Line"))));
        var compact = lore.view(5, COMPACT, false, false, false, 0);
        assertEquals(2, compact.rows().size());
        assertEquals("Alt · 17 more", compact.footer());
        assertEquals(LoreModel.Direction.RIGHT, compact.direction());
        var expanded = lore.view(5, COMPACT, false, true, false, 0);
        assertEquals("Scroll · 13 more", expanded.footer());
        assertTrue(expanded.height() <= 76);
        var tail = lore.view(5, EXPANDED, false, true, false, 99);
        assertEquals(7, tail.rows().size());
        assertEquals(12, tail.scrollOffset());
        assertEquals("", tail.footer());
        var original = lore.view(4, ORIGINAL, false, false, false, 9);
        assertTrue(original.originalFont());
        assertEquals(LoreModel.Direction.LEFT, original.direction());
        assertEquals(19, original.rows().size());
        assertTrue(original.height() <= 236);
        assertTrue(lore.view(1, COMPACT, true, false, false, 0).rows().isEmpty());
        assertTrue(lore.view(9, EXPANDED, false, false, true, 0).rows().isEmpty());
        assertFalse(lore.view(9, DISABLED, false, true, false, 0).visible());
    }

    @Test void compactSkipsBlankRowsAndExpandedPreservesThem() {
        var lore = LoreModel.parse(segment("Item"), List.of(List.of(), List.of(segment("One")),
                List.of(segment(" ")), List.of(segment("Two")), List.of(segment("Three"))));
        assertEquals("Alt · 1 more", lore.view(1, COMPACT, false, false, false, 0).footer());
        assertEquals(39.6, lore.view(1, EXPANDED, false, false, false, 0).height(), 1e-9);
    }

    @Test void liftsTowardWhiteAndKeepsReadableColors() {
        int background = 0x2A1F45;
        int lifted = LoreModel.lift(0x0000AA, background);
        assertTrue(LoreModel.contrast(lifted, background) >= 5.2);
        assertEquals(0xFFFFFF, LoreModel.lift(0xFFFFFF, background));
        assertEquals(0xFFFFFF, LoreModel.lift(0x888888, 0xFFFFFF));
        assertEquals(21, LoreModel.contrast(0, 0xFFFFFF), 1e-10);
    }

    @Test void durationCountsCodePointsAndCapsSafely() {
        var lore = LoreModel.parse(segment("✦𐐷"), List.of(List.of(segment("abc"))));
        assertEquals(5, lore.characters());
        var duration = LoreModel.DurationPolicy.DEFAULT;
        assertEquals(1425, duration.milliseconds(lore.characters()));
        assertEquals(4000, duration.milliseconds(Long.MAX_VALUE));
        assertEquals(110, new LoreModel.DurationPolicy(100, 5, 120).milliseconds(2));
    }

    @Test void seenTrackerPromotesHitsAndEvictsLeastRecentlyUsed() {
        var seen = new SeenItems(2);
        assertFalse(seen.visit(0));
        assertFalse(seen.visit(1));
        assertTrue(seen.visit(0));
        assertFalse(seen.visit(2));
        assertFalse(seen.visit(1));
        assertEquals(2, seen.size());
        seen.clear();
        assertFalse(seen.visit(1));
        assertFalse(new SeenItems(0).visit(0));
    }
}
