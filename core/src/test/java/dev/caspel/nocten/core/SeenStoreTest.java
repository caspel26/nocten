package dev.caspel.nocten.core;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SeenStoreTest {
	@TempDir Path dir;

	@Test
	void roundTripKeepsOrderAndBound() throws Exception {
		SeenItems seen = new SeenItems(3);
		seen.visit(1); seen.visit(2); seen.visit(-5); seen.visit(2);
		Path f = dir.resolve("nocten-seen.properties");
		SeenStore.save(f, seen.snapshot(), seen.capacity());
		long[] back = SeenStore.load(f, 3);
		assertArrayEquals(new long[] {2, -5, 1}, back);
		SeenItems again = new SeenItems(2);
		again.restore(SeenStore.load(f, 2));
		assertEquals(2, again.size());
		assertTrue(again.visit(2));
		assertTrue(again.visit(-5));
		assertFalse(again.visit(1));
	}

	@Test
	void missingOrDamagedFileIsHarmless() throws Exception {
		assertEquals(0, SeenStore.load(dir.resolve("none"), 10).length);
		Path f = dir.resolve("bad.properties");
		Files.writeString(f, "recent=zz,10,,ff\n");
		assertArrayEquals(new long[] {0x10, 0xff}, SeenStore.load(f, 10));
	}

	@Test
	void combatWindowHolds() {
		CombatWindow w = new CombatWindow(8000);
		assertFalse(w.active(0));
		w.signal(1000);
		assertTrue(w.active(8999));
		assertFalse(w.active(9000));
		w.hold(0); // Return delay 0: Combat ends with the fight
		w.signal(20000);
		assertFalse(w.active(20000));
		w.hold(30000);
		w.signal(20000);
		assertTrue(w.active(49999));
		assertFalse(w.active(50000));
		assertThrows(IllegalArgumentException.class, () -> w.hold(-1));
	}
}
