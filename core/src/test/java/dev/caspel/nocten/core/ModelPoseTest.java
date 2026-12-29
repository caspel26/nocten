package dev.caspel.nocten.core;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class ModelPoseTest {
	private static void run(ModelPose p, double seconds, boolean reduced) {
		for (double t = 0; t < seconds; t += 1 / 60.0) p.step(1 / 60.0, t, 0, 0, reduced);
	}

	@Test void dragTurnsTheBodyDirectly() {
		ModelPose p = new ModelPose();
		p.press();
		p.dragBy(100, 0.05);
		assertEquals(100 * ModelPose.DEG_PER_PX, p.bodyYaw(), 4); // plus a little breathing
		assertTrue(p.turned());
	}

	@Test void releaseSettlesFrontAfterAFlick() {
		ModelPose p = new ModelPose();
		p.press();
		for (int i = 0; i < 5; i++) p.dragBy(40, 1 / 60.0);
		p.release(false);
		run(p, 3, false);
		assertFalse(p.turned());
		assertTrue(Math.abs(p.bodyYaw()) < 4, "front within the breathing amplitude");
	}

	@Test void aHardFlickLandsOnTheNearestFront() {
		ModelPose p = new ModelPose();
		p.press();
		for (int i = 0; i < 6; i++) p.dragBy(120, 1 / 60.0);
		p.release(false);
		run(p, 4, false);
		assertTrue(Math.abs(p.bodyYaw()) < 4);
	}

	@Test void reducedMotionHoldsStillAndHasNoBreathing() {
		ModelPose p = new ModelPose();
		p.press();
		p.dragBy(60, 0.05);
		p.release(true);
		double at = p.bodyYaw();
		run(p, 2, true);
		assertEquals(at, p.bodyYaw(), 1e-9);
		p.reset(true);
		run(p, 0.1, true);
		assertEquals(0, p.bodyYaw(), 1e-9);
		assertEquals(0, p.pitch(), 1e-9);
	}

	@Test void headFollowsThePointerOnlyWhenFacingFront() {
		ModelPose p = new ModelPose();
		for (double t = 0; t < 1; t += 1 / 60.0) p.step(1 / 60.0, 0, 1, 0, false);
		assertTrue(p.headYaw() > 20);
		p.press();
		p.dragBy(180 / ModelPose.DEG_PER_PX, 0.1); // 180 degrees: facing away
		for (double t = 0; t < 1; t += 1 / 60.0) p.step(1 / 60.0, 0, 1, 0, false);
		assertTrue(Math.abs(p.headYaw()) < 2);
	}

	@Test void breathingIsSmallAndBounded() {
		ModelPose p = new ModelPose();
		double max = 0;
		for (double t = 0; t < 12; t += 1 / 60.0) { p.step(1 / 60.0, t, 0, 0, false); max = Math.max(max, Math.abs(p.bodyYaw())); }
		assertTrue(max > 1 && max <= 3.3, "sway " + max);
	}
}
