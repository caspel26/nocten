package dev.caspel.nocten.core;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

/** The impact pass's motion maths: easing, staggering, trail, bursts, the knot geometry and the theme crossfade. */
class MotionMathTest {
	@Test void easingsStartAtZeroEndAtOneAndClamp() {
		for (var f : new java.util.function.DoubleUnaryOperator[] {Ease::outCubic, Ease::outQuint, Ease::inCubic, Ease::inOutSine}) {
			assertEquals(0, f.applyAsDouble(0), 1e-12);
			assertEquals(1, f.applyAsDouble(1), 1e-12);
			assertEquals(0, f.applyAsDouble(-3), 1e-12);
			assertEquals(1, f.applyAsDouble(7), 1e-12);
			double prev = 0;
			for (int i = 0; i <= 100; i++) { double v = f.applyAsDouble(i / 100.0); assertTrue(v >= prev - 1e-12, "monotonic"); prev = v; }
		}
		assertEquals(0, Ease.clamp01(Double.NaN));
	}

	@Test void outBackOvershootsSlightlyAndLands() {
		assertEquals(0, Ease.outBack(0, 1.2), 1e-12);
		assertEquals(1, Ease.outBack(1, 1.2), 1e-12);
		double peak = Ease.outBackPeak(1.2);
		assertTrue(peak > 1.03 && peak < 1.08, "a small overshoot, not a wobble: " + peak);
	}

	@Test void staggerDelaysEachItem() {
		assertEquals(0, Ease.stagger(39, 0, 40, 30, 200), 1e-12);
		assertEquals(0.5, Ease.stagger(140, 0, 40, 30, 200), 1e-12);
		assertEquals(0, Ease.stagger(69, 1, 40, 30, 200), 1e-12);
		assertEquals(1, Ease.stagger(1000, 5, 40, 30, 200), 1e-12);
		assertEquals(1, Ease.progress(5, 5, 0), 1e-12);
	}

	@Test void swellAndBumpAreWindows() {
		assertEquals(0, Ease.swell(0), 1e-12);
		assertEquals(1, Ease.swell(0.5), 1e-12);
		assertEquals(0, Ease.swell(1), 1e-12);
		assertEquals(1, Ease.bump(0), 1e-12);
		assertEquals(0, Ease.bump(1), 1e-12);
		assertEquals(0, Ease.bump(-2), 1e-12);
		assertEquals(Ease.bump(0.3), Ease.bump(-0.3), 1e-12);
	}

	@Test void heartbeatHasTwoBeatsAndRest() {
		double first = Ease.heartbeat(0.08, 1), second = Ease.heartbeat(0.30, 1), rest = Ease.heartbeat(0.7, 1);
		assertEquals(1, first, 1e-9);
		assertEquals(0.6, second, 1e-9);
		assertEquals(0, rest, 1e-9);
		assertEquals(Ease.heartbeat(0.08, 1), Ease.heartbeat(1.08, 1), 1e-9);
	}

	@Test void approachIsFrameRateIndependent() {
		double a = 0, b = 0;
		for (int i = 0; i < 10; i++) a = Ease.approach(a, 100, 12, 0.01, 1e-6);
		b = Ease.approach(b, 100, 12, 0.1, 1e-6);
		assertEquals(a, b, 1e-9);
		assertEquals(100, Ease.approach(99.9999, 100, 12, 0.016, 0.01), 0);
		assertEquals(5, Ease.approach(5, 100, 12, 0, 0.01), 0, "no time, no change");
	}

	@Test void trailLagsThenCatchesUpWithoutPassingTheNode() {
		Spring node = new Spring(0, 30);
		Trail t = new Trail(0);
		node.to = 96;
		double maxGap = 0;
		for (int i = 0; i < 240; i++) {
			node.step(1 / 120.0);
			t.follow(node.x, 1 / 120.0);
			assertTrue(t.tail() <= node.x + 1e-9, "the tail never runs ahead of the node");
			maxGap = Math.max(maxGap, node.x - t.tail());
		}
		assertTrue(maxGap > 20, "visible lag while gliding: " + maxGap);
		assertEquals(96, t.tail(), 0.05);
		assertEquals(0, t.intensity(96, 24), 1e-3);
		t.jump(10);
		assertEquals(10, t.tail(), 0);
	}

	@Test void burstRunsOnceAndRestarts() {
		Burst b = new Burst(300);
		assertFalse(b.active(0));
		assertEquals(1, b.progress(0), 0);
		b.fire(1000);
		assertTrue(b.active(1000));
		assertEquals(0.5, b.progress(1150), 1e-9);
		assertFalse(b.active(1300));
		assertEquals(1, b.progress(1300), 0);
		b.fire(2000);
		assertEquals(0, b.progress(2000), 0);
		assertThrows(IllegalArgumentException.class, () -> new Burst(0));
	}

	@Test void knotJoinsTheThreadAndIsSymmetric() {
		float[] xs = new float[Knot.MAX_POINTS], ys = new float[Knot.MAX_POINTS];
		double nx = 24, ny = 336.5, half = 15, base = 351;
		int n = Knot.build(nx, ny, half, base, base, 1.5, xs, ys);
		assertTrue(n > 20 && n <= Knot.MAX_POINTS);
		double br = Knot.breakDistance(half);
		assertEquals(nx - br, xs[0], 1e-4);
		assertEquals(base, ys[0], 1e-4);
		assertEquals(nx + br, xs[n - 1], 1e-4);
		assertEquals(base, ys[n - 1], 1e-4);
		float top = Float.MAX_VALUE, left = Float.MAX_VALUE, right = -Float.MAX_VALUE;
		for (int i = 0; i < n; i++) {
			top = Math.min(top, ys[i]); left = Math.min(left, xs[i]); right = Math.max(right, xs[i]);
			assertEquals(nx - xs[i], xs[n - 1 - i] - nx, 1e-3, "mirror image");
			assertEquals(ys[i], ys[n - 1 - i], 1e-3, "mirror image");
			if (i > 0) assertTrue(Math.hypot(xs[i] - xs[i - 1], ys[i] - ys[i - 1]) < 2 * half, "a continuous stroke");
		}
		assertTrue(top >= ny - half - 1e-3 && top < ny - half + 1.5, "rounded top inside the diamond");
		assertTrue(left >= nx - half - 1e-3 && right <= nx + half + 1e-3, "inside the diamond's width");
		assertThrows(IllegalArgumentException.class, () -> Knot.build(0, 0, 15, 0, 0, 1, new float[3], new float[3]));
	}

	@Test void themeCrossfadeMixesEveryRole() {
		Themes.Colors a = Themes.LILAC_NIGHTS.colors(), b = Themes.EMBER.colors();
		assertSame(a, Ease.mix(a, b, 0));
		assertSame(b, Ease.mix(a, b, 1));
		Themes.Colors m = Ease.mix(a, b, 0.5);
		assertEquals(Ease.mixRgb(a.structure(), b.structure(), 0.5), m.structure());
		assertEquals(Ease.mixRgb(a.selection(), b.selection(), 0.5), m.selection());
		assertEquals(0x808080, Ease.mixRgb(0x000000, 0xFFFFFF, 0.5), "mid grey");
	}
}
