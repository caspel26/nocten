package dev.caspel.nocten.core;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

/**
 * The quality-of-life signals: world tint bounds, durability, the low-health vignette, hearts' ghost, the damage
 * direction, the death marker's projection and lifetime, and the effect pills.
 */
class HudSignalsTest {
	// ---- world tint ----
	@Test void worldTintIsBoundedAndKeepsContrastForEveryTheme() {
		WorldTint w = new WorldTint();
		WorldTint.Dimension[] dims = WorldTint.Dimension.values();
		for (Themes t : Themes.values()) {
			Themes.Colors c = t.colors();
			for (WorldTint.Dimension d : dims)
				for (long time = 0; time < 24000; time += 500)
					for (double rain = 0; rain <= 1; rain += 0.5)
						for (double thunder = 0; thunder <= rain; thunder += 0.5) {
							w.update(time, rain, thunder, d);
							assertTrue(w.amount() >= 0 && w.amount() <= WorldTint.MAX_BLEND + 1e-12, "bounded: " + w.amount());
							assertTrue(w.shimmer() >= 0.6 && w.shimmer() <= 1);
							for (int rgb : new int[] {c.selection(), c.structure(), c.highlight()}) {
								int out = w.apply(rgb, c.deep());
								assertTrue(Contrast.ratio(out, c.deep()) >= Contrast.ratio(rgb, c.deep()) * WorldTint.MIN_KEEP - 1e-9,
									t + " " + d + " " + time + ": contrast kept");
								assertTrue(channelShift(rgb, out) <= 255 * WorldTint.MAX_BLEND + 1, "never more than 12% of the way");
							}
						}
		}
	}

	private static int channelShift(int a, int b) {
		int m = 0;
		for (int s = 0; s <= 16; s += 8) m = Math.max(m, Math.abs(((a >> s) & 255) - ((b >> s) & 255)));
		return m;
	}

	@Test void worldTintWarmAtDawnAndDuskCoolAtNightNoneAtClearNoon() {
		WorldTint w = new WorldTint();
		assertEquals(0, w.update(6000, 0, 0, WorldTint.Dimension.OVERWORLD).amount(), 1e-9, "clear noon: the theme as it is");
		w.update(0, 0, 0, WorldTint.Dimension.OVERWORLD);
		assertEquals(WorldTint.MAX_BLEND, w.amount(), 1e-9);
		assertTrue(red(w.rgb()) > blue(w.rgb()), "dawn is warm");
		w.update(12000, 0, 0, WorldTint.Dimension.OVERWORLD);
		assertTrue(red(w.rgb()) > blue(w.rgb()), "dusk is warm");
		w.update(18000, 0, 0, WorldTint.Dimension.OVERWORLD);
		assertTrue(blue(w.rgb()) > red(w.rgb()), "midnight is cool");
		assertTrue(w.amount() > 0.09);
		w.update(6000, 1, 1, WorldTint.Dimension.OVERWORLD);
		assertTrue(w.amount() > 0 && w.shimmer() < 0.7, "a storm greys the accent and slows the shimmer");
		assertEquals(WorldTint.END_TINT, w.update(6000, 0, 0, WorldTint.Dimension.END).rgb());
		assertEquals(WorldTint.NETHER_TINT, w.update(6000, 0, 0, WorldTint.Dimension.NETHER).rgb());
		assertEquals(0, w.off().amount());
		// time wraps: any absolute world time works
		assertEquals(new WorldTint().update(18000, 0, 0, WorldTint.Dimension.OVERWORLD).rgb(),
			new WorldTint().update(18000 + 24000L * 1000, 0, 0, WorldTint.Dimension.OVERWORLD).rgb());
		assertEquals(0.12, WorldTint.MAX_BLEND);
	}

	@Test void tintBacksOffWhenContrastWouldDrop() {
		// white text on black leaning toward black would lose contrast: the blend is halved until it holds, or dropped
		int out = WorldTint.apply(0xFFFFFF, 0x000000, 0x000000, 0.12);
		assertTrue(Contrast.ratio(out, 0) >= Contrast.ratio(0xFFFFFF, 0) * WorldTint.MIN_KEEP);
		assertEquals(0xB9A0E7, WorldTint.apply(0xB9A0E7, 0x2A1F45, 0xFFFFFF, 0), "no amount, no change");
	}

	private static int red(int rgb) { return (rgb >> 16) & 255; }
	private static int blue(int rgb) { return rgb & 255; }

	// ---- durability ----
	@Test void durabilityFractionAndLevels() {
		assertEquals(1, Durability.left(0, 0), "undamageable reads as full");
		assertEquals(0.5, Durability.left(125, 250), 1e-12);
		assertEquals(0, Durability.left(300, 250), 1e-12, "clamped");
		assertEquals(1, Durability.left(-5, 250), 1e-12);
		assertFalse(Durability.shown(false, 10, 100), "not damageable: no ring");
		assertFalse(Durability.shown(true, 0, 100), "fresh: no ring");
		assertTrue(Durability.shown(true, 1, 100));
		assertEquals(Durability.OK, Durability.level(0.16));
		assertEquals(Durability.LOW, Durability.level(0.15));
		assertEquals(Durability.LOW, Durability.level(0.06));
		assertEquals(Durability.CRIT, Durability.level(0.05));
		assertEquals(0, Durability.pulse(Durability.OK, 0.3, false));
		assertEquals(0.5, Durability.pulse(Durability.LOW, 0.3, true), "steady with Reduced motion");
		assertEquals(1, Durability.pulse(Durability.CRIT, 0.3, true));
		for (double s = 0; s < 3; s += 0.01) {
			double low = Durability.pulse(Durability.LOW, s, false), crit = Durability.pulse(Durability.CRIT, s, false);
			assertTrue(low >= 0 && low <= 0.5 + 1e-12 && crit >= 0.45 - 1e-12 && crit <= 1 + 1e-12, "the critical pulse is the stronger one");
		}
	}

	@Test void ringRunsOverTheTopOfTheDiamond() {
		double[] p = new double[2];
		Durability.ringPoint(0, 10, p);
		assertArrayEquals(new double[] {-10, 0}, p, 1e-12);
		Durability.ringPoint(0.5, 10, p);
		assertArrayEquals(new double[] {0, -10}, p, 1e-12);
		Durability.ringPoint(1, 10, p);
		assertArrayEquals(new double[] {10, 0}, p, 1e-12);
		Durability.ringPoint(0.25, 10, p);
		assertArrayEquals(new double[] {-5, -5}, p, 1e-12);
		for (double f = 0; f <= 1; f += 0.05) { Durability.ringPoint(f, 10, p); assertTrue(p[1] <= 1e-12, "never below the vertices (the thread)"); }
	}

	// ---- vignette and hearts ----
	@Test void vignetteCurveStaysInItsBands() {
		for (double s = 0; s < 5; s += 0.01) {
			double e = HitFeedback.vignetteEdge(s, false), c = HitFeedback.vignetteCorner(s, false);
			assertTrue(e >= 0.12 - 1e-12 && e <= 0.18 + 1e-12, "edge centres 12..18%");
			assertTrue(c >= 0.18 - 1e-12 && c <= 0.32 + 1e-12, "corners 18..32%");
			assertTrue(c > e, "strongest at the corners");
			double extra = HitFeedback.cornerExtra(e, c), crossed = 1 - (1 - e) * (1 - e);
			double shown = crossed + (1 - crossed) * extra;
			assertEquals(Math.max(c, crossed), shown, 1e-9, "two bands and the corner light make the corner opacity");
			assertTrue(shown >= 0.18 && shown <= 0.33, "corner " + shown);
		}
		assertEquals(HitFeedback.vignetteEdge(0, true), HitFeedback.vignetteEdge(0.9, true), "static with Reduced motion");
		assertEquals(0, HitFeedback.cornerExtra(0.5, 0.2));
		assertTrue(HitFeedback.VIGNETTE_DEPTH >= 24 && HitFeedback.VIGNETTE_DEPTH <= 32);
	}

	@Test void heartsHoldThenDrainAsAGhost() {
		assertEquals(14, HitFeedback.ghost(14, 6, 0), 1e-12);
		assertEquals(14, HitFeedback.ghost(14, 6, 140), 1e-12, "solid for 140 ms");
		double mid = HitFeedback.ghost(14, 6, 140 + 190);
		assertTrue(mid < 14 && mid > 6);
		assertEquals(6, HitFeedback.ghost(14, 6, 140 + 380), 1e-12, "drained by 520 ms");
		assertEquals(0.9, HitFeedback.ghostAlpha(100), 1e-12);
		assertTrue(HitFeedback.ghostAlpha(200) < 0.55, "translucent while draining");
		assertEquals(0, HitFeedback.ghostAlpha(600));
		double prev = 15;
		for (int ms = 0; ms < 600; ms += 10) { double g = HitFeedback.ghost(14, 6, ms); assertTrue(g <= prev + 1e-12); prev = g; }
	}

	@Test void shiverIsBriefAndSmall() {
		assertEquals(0, HitFeedback.shiver(-1));
		assertEquals(0, HitFeedback.shiver(200));
		for (int ms = 0; ms < 200; ms++) assertTrue(Math.abs(HitFeedback.shiver(ms)) <= 1.2);
		assertTrue(Math.abs(HitFeedback.shiver(190)) < 0.05, "decays to rest");
	}

	// ---- damage direction ----
	@Test void relativeAngleMatchesMinecraftAxes() {
		// yaw 0 faces +Z (south); -X is on the right hand
		assertEquals(0, HitFeedback.relativeAngle(0, 5, 0), 1e-9, "ahead");
		assertEquals(90, HitFeedback.relativeAngle(-5, 0, 0), 1e-9, "right");
		assertEquals(-90, HitFeedback.relativeAngle(5, 0, 0), 1e-9, "left");
		assertEquals(180, Math.abs(HitFeedback.relativeAngle(0, -5, 0)), 1e-9, "behind");
		// facing west (yaw 90, toward -X): a source at -X is ahead, one at +Z (south) is on the left
		assertEquals(0, HitFeedback.relativeAngle(-5, 0, 90), 1e-9);
		assertEquals(-90, HitFeedback.relativeAngle(0, 5, 90), 1e-9);
		assertEquals(10, HitFeedback.relativeAngle(-Math.sin(Math.toRadians(10)), Math.cos(Math.toRadians(10)), 720), 1e-9, "yaw wraps");
		assertEquals(-170, HitFeedback.wrap(190), 1e-12);
		assertEquals(180, HitFeedback.wrap(-180), 1e-12);
	}

	@Test void arcSitsOnTheEllipseAndClearsTheHotbar() {
		double[] p = new double[2];
		HitFeedback.arcPoint(0, 300, 150, 90, p);
		assertArrayEquals(new double[] {0, -150}, p, 1e-9);
		HitFeedback.arcPoint(90, 300, 150, 90, p);
		assertEquals(300, p[0], 1e-9);
		assertEquals(0, p[1], 1e-9);
		HitFeedback.arcPoint(180, 300, 150, 90, p);
		assertEquals(90, p[1], 1e-9, "behind: low, but above the hotbar");
		assertEquals(0, HitFeedback.arcAlpha(-1));
		assertEquals(0, HitFeedback.arcAlpha(250));
		assertEquals(1, HitFeedback.arcAlpha(30), 1e-12);
		assertTrue(HitFeedback.arcAlpha(200) < 0.2);
	}

	// ---- death marker ----
	@Test void projectionCentreEdgesAndBehind() {
		double[] o = new double[3];
		// straight ahead (yaw 0 faces +Z) lands in the middle
		WorldMarker.project(0, 0, 10, 0, 0, 70, 1920, 1080, 20, 20, 120, o);
		assertEquals(960, o[0], 1e-6);
		assertEquals(540, o[1], 1e-6);
		assertEquals(1, o[2]);
		// a little to the right hand (-X) and above
		WorldMarker.project(-1, 1, 10, 0, 0, 70, 1920, 1080, 20, 20, 120, o);
		assertTrue(o[0] > 960 && o[1] < 540 && o[2] == 1);
		// looking down (pitch 90): a point ahead on the ground reads as up the screen
		WorldMarker.project(0, -10, 1, 0, 90, 70, 1920, 1080, 20, 20, 120, o);
		assertTrue(o[1] < 540 && o[2] == 1, "pitch: " + o[1]);
		// far right: clamped to the right inset
		WorldMarker.project(-100, 0, 1, 0, 0, 70, 1920, 1080, 20, 20, 120, o);
		assertEquals(1900, o[0], 1e-6);
		assertEquals(0, o[2]);
		// behind on the left: on the left edge, never the centre
		WorldMarker.project(10, 0, -10, 0, 0, 70, 1920, 1080, 20, 20, 120, o);
		assertEquals(20, o[0], 1e-6);
		assertEquals(0, o[2]);
		// straight behind: down, above the bottom inset (the hotbar)
		WorldMarker.project(0, 0, -10, 0, 0, 70, 1920, 1080, 20, 20, 120, o);
		assertEquals(960, o[0], 1e-6);
		assertEquals(1080 - 120, o[1], 1e-6);
		// every result stays inside the inset rectangle
		for (int yaw = -180; yaw < 180; yaw += 15)
			for (int pitch = -90; pitch <= 90; pitch += 30) {
				WorldMarker.project(3, -2, 7, yaw, pitch, 70, 1280, 720, 16, 16, 90, o);
				assertTrue(o[0] >= 16 - 1e-6 && o[0] <= 1264 + 1e-6 && o[1] >= 16 - 1e-6 && o[1] <= 630 + 1e-6, yaw + "/" + pitch);
			}
	}

	@Test void markerLifetimeArrivalAndFade() {
		WorldMarker m = new WorldMarker();
		assertFalse(m.active(0, 0, 0, "minecraft:overworld", 0));
		m.died(100, 64, 100, "minecraft:overworld");
		assertTrue(m.waiting());
		assertFalse(m.active(0, 64, 0, "minecraft:overworld", 0), "not before the respawn");
		m.respawned(1000);
		assertTrue(m.active(0, 64, 0, "minecraft:overworld", 2000));
		assertFalse(m.active(0, 64, 0, "minecraft:the_nether", 2000), "other dimension: hidden, kept");
		assertTrue(m.active(0, 64, 0, "minecraft:overworld", 1000 + WorldMarker.LIFETIME_MS - 1));
		assertFalse(m.active(0, 64, 0, "minecraft:overworld", 1000 + WorldMarker.LIFETIME_MS), "expires after 15 minutes");
		assertFalse(m.active(0, 64, 0, "minecraft:overworld", 2000), "and stays gone");
		m.died(10, 64, 10, "minecraft:overworld");
		m.respawned(0);
		assertFalse(m.active(10, 65, 10.5, "minecraft:overworld", 10), "dismissed on arrival");
		assertFalse(m.active(100, 64, 100, "minecraft:overworld", 20));
		assertEquals(1, WorldMarker.fade(40));
		assertEquals(0, WorldMarker.fade(2));
		assertEquals(0.5, WorldMarker.fade(4), 1e-12);
		assertEquals(0, WorldMarker.compassBearing(0, -5), 1e-9, "north");
		assertEquals(90, WorldMarker.compassBearing(5, 0), 1e-9, "east");
		assertEquals(180, WorldMarker.compassBearing(0, 5), 1e-9, "south");
		assertEquals(270, WorldMarker.compassBearing(-5, 0), 1e-9, "west");
	}

	// ---- effect pills ----
	@Test void pillsNumeralsRingAndStack() {
		assertEquals("", EffectPills.roman(0));
		assertEquals("II", EffectPills.roman(1));
		assertEquals("IV", EffectPills.roman(3));
		assertEquals("X", EffectPills.roman(9));
		assertEquals("11", EffectPills.roman(10));
		assertSame(EffectPills.roman(2), EffectPills.roman(2), "no allocation for common levels");
		assertEquals(1, EffectPills.ring(5, 0, false));
		assertEquals(1, EffectPills.ring(5, 100, true));
		assertEquals(0.25, EffectPills.ring(25, 100, false), 1e-12);
		assertEquals(1, EffectPills.ring(200, 100, false), "clamped");
		assertTrue(EffectPills.runningOut(200, false));
		assertFalse(EffectPills.runningOut(201, false));
		assertFalse(EffectPills.runningOut(5, true));
		assertEquals(0, EffectPills.breath(0.5, true));
		assertEquals(8 + 2 * (EffectPills.HEIGHT + 4), EffectPills.stackY(2, 8), 1e-12, "4 gu between pills");
		assertTrue(EffectPills.width(20, 0) < EffectPills.width(20, 6));
	}
}
