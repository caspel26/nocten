package dev.caspel.nocten.core;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class SpringTest {
	@Test void convergesWithoutOvershoot() {
		Spring s = new Spring(0, 30);
		s.to = 1;
		double prev = 0;
		for (int i = 0; i < 120; i++) { s.step(1 / 240.0); assertTrue(s.x <= 1.0000001); assertTrue(s.x >= prev); prev = s.x; }
		assertEquals(1, s.x, 1e-3);
	}
}
