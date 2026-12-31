package dev.caspel.nocten.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** The held item's durability tag, the effect stack's order and times, and the clock widget. */
class HudFeaturesTest {
	@Test void heldDurabilityModes() {
		var off = Settings.HeldDurability.OFF;
		var low = Settings.HeldDurability.LOW;
		var damaged = Settings.HeldDurability.DAMAGED;
		// a diamond pickaxe (1561) at 40% and at 8%
		int max = 1561, at40 = max - Math.round(max * 0.40f), at8 = max - Math.round(max * 0.08f);
		assertEquals(40, Durability.percent(Durability.left(at40, max)));
		assertEquals(8, Durability.percent(Durability.left(at8, max)));
		assertEquals(Durability.OK, Durability.level(Durability.left(at40, max)));
		assertEquals(Durability.LOW, Durability.level(Durability.left(at8, max)));
		assertEquals(1, Durability.percent(0.001), "a worn tool never reads 0% before it breaks");
		assertEquals(0, Durability.percent(0));
		assertEquals(100, Durability.percent(1));

		assertFalse(Durability.ringShown(off, true, at8, max), "Off: nothing");
		assertFalse(Durability.ringShown(damaged, true, 0, max), "fresh: nothing");
		assertFalse(Durability.ringShown(damaged, false, 10, 0), "not damageable: nothing");
		assertTrue(Durability.ringShown(damaged, true, at40, max));
		assertFalse(Durability.ringShown(low, true, at40, max), "When low: 40% is not low");
		assertTrue(Durability.ringShown(low, true, at8, max));

		// the tag: briefly after selecting a damaged item, always when low
		assertTrue(Durability.tagShown(damaged, true, at40, max, 0));
		assertTrue(Durability.tagShown(damaged, true, at40, max, Durability.TAG_MS - 1));
		assertFalse(Durability.tagShown(damaged, true, at40, max, Durability.TAG_MS), "it fades after the selection");
		assertFalse(Durability.tagShown(damaged, true, at40, max, -1));
		assertTrue(Durability.tagShown(damaged, true, at8, max, 100_000), "low: it stays");
		assertTrue(Durability.tagShown(low, true, at8, max, 100_000));
		assertFalse(Durability.tagShown(low, true, at40, max, 0));
		assertFalse(Durability.tagShown(off, true, at8, max, 0));
		// the thresholds are the shared ones
		assertEquals(Durability.LOW, Durability.level(Durability.WARN));
		assertEquals(Durability.CRIT, Durability.level(Durability.CRITICAL));
	}

	@Test void effectTimes() {
		assertEquals("0:01", EffectPills.time(1, false), "rounds up: 0:01 until the last tick");
		assertEquals("0:00", EffectPills.time(0, false));
		assertEquals("0:10", EffectPills.time(200, false));
		assertEquals("9:49", EffectPills.time(589 * 20, false));
		assertEquals("59:59", EffectPills.time(3599 * 20, false));
		assertEquals("1h 00m", EffectPills.time(3600 * 20, false));
		assertEquals("2h 05m", EffectPills.time((2 * 3600 + 5 * 60 + 30) * 20, false));
		assertEquals("99h+", EffectPills.time(1_000_000 * 20, false));
		assertEquals(EffectPills.INFINITE, EffectPills.time(-1, true));
		assertSame(EffectPills.time(589 * 20, false), EffectPills.time(589 * 20 - 5, false), "the same second is the same string");
		assertSame(EffectPills.more(3), EffectPills.more(3));
		assertEquals("+3 more", EffectPills.more(3));
	}

	@Test void effectStackOrderAndOverflow() {
		int[] remaining = {600, 40, 9000, 0, 40};
		boolean[] infinite = {false, false, false, true, false};
		int[] tie = {5, 9, 1, 2, 3};
		int[] order = new int[5];
		EffectPills.order(remaining, infinite, tie, 5, order);
		assertArrayEquals(new int[] {4, 1, 0, 2, 3}, order, "least time first, equal times by id, endless last");
		assertEquals(0, EffectPills.shown(0));
		assertEquals(EffectPills.MAX_ROWS, EffectPills.shown(EffectPills.MAX_ROWS), "a full stack needs no +N");
		assertEquals(EffectPills.MAX_ROWS - 1, EffectPills.shown(EffectPills.MAX_ROWS + 1), "one row makes room for +N");
		assertEquals(EffectPills.MAX_ROWS - 1, EffectPills.shown(30));
		assertTrue(EffectPills.width(100, 0, 20) == EffectPills.width(EffectPills.NAME_MAX, 0, 20), "a long name is capped");
		assertTrue(EffectPills.width(30, 8, 20) > EffectPills.width(30, 0, 20));
	}

	@Test void clock() {
		assertEquals(6 * 60, GameClock.minuteOfDay(0), "tick 0 is 06:00");
		assertEquals(1, GameClock.day(0));
		assertEquals(12 * 60, GameClock.minuteOfDay(6000));
		assertEquals(0, GameClock.minuteOfDay(18000), "midnight");
		assertEquals(5 * 60 + 59, GameClock.minuteOfDay(23999));
		assertEquals(2, GameClock.day(24000));
		assertEquals(13, GameClock.day(12 * 24000 + 5));
		assertEquals(GameClock.minuteOfDay(1000), GameClock.minuteOfDay(1000 + 7 * 24000L));
		assertEquals("07:00", GameClock.format(7 * 60, false));
		assertEquals("7:00 AM", GameClock.format(7 * 60, true));
		assertEquals("00:05", GameClock.format(5, false));
		assertEquals("12:05 AM", GameClock.format(5, true));
		assertEquals("12:30 PM", GameClock.format(12 * 60 + 30, true));
		assertEquals("11:59 PM", GameClock.format(23 * 60 + 59, true));
		assertEquals("23:59", GameClock.format(-1, false), "wrapped");
		assertSame(GameClock.format(600, false), GameClock.format(600, false));
		assertTrue(GameClock.daytime(GameClock.minuteOfDay(1000)));
		assertFalse(GameClock.daytime(GameClock.minuteOfDay(18000)));
	}
}
