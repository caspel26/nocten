package dev.caspel.nocten.core;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FileSafetyTest {
	@TempDir Path dir;

	private List<String> backups(String name) throws IOException {
		try (Stream<Path> s = Files.list(dir)) {
			return s.map(p -> p.getFileName().toString()).filter(n -> n.startsWith(name + ".bak-")).sorted().toList();
		}
	}

	@Test
	void badEscapeKeepsFileAndBacksItUp() throws Exception {
		Path f = dir.resolve("s.properties");
		Files.writeString(f, "version=2\nprofile.exploration.theme=\\uZZ\n");
		Settings.Loaded l = Settings.loadGuarded(f);
		assertNotNull(l.backup());
		assertEquals("version=2\nprofile.exploration.theme=\\uZZ\n", Files.readString(l.backup()));
		assertTrue(Files.exists(f));
		assertFalse(l.readOnly());
		assertNotNull(l.error());
	}

	@Test
	void newerVersionIsReadOnlyAndUntouched() throws Exception {
		Path f = dir.resolve("s.properties");
		String text = "version=99\nprofile.exploration.theme=X\n";
		Files.writeString(f, text);
		Settings.Loaded l = Settings.loadGuarded(f);
		assertTrue(l.readOnly());
		assertNull(l.backup());
		assertEquals(text, Files.readString(f));
		assertTrue(backups("s.properties").isEmpty());
	}

	@Test
	void emptyFileIsDefaultsNotV1() throws Exception {
		Path f = dir.resolve("s.properties");
		Files.writeString(f, "");
		assertEquals(Settings.defaults(), Settings.load(f));
	}

	@Test
	void profileKeysWithoutVersionAreV2() throws Exception {
		Path f = dir.resolve("s.properties");
		Files.writeString(f, "profiles=exploration,combat\nactiveProfile=combat\nprofile.combat.size=2\n");
		Settings s = Settings.load(f);
		assertEquals("combat", s.activeProfile());
		assertEquals(2, s.profiles().get("combat").features().size());
	}

	@Test
	void bareKeysWithoutVersionAreMigratedV1() throws Exception {
		Path f = dir.resolve("s.properties");
		Files.writeString(f, "size=3\n");
		assertEquals(3, Settings.load(f).active().features().size());
	}

	@Test
	void repeatedBackupsNeverReplaceEachOther() throws Exception {
		Path f = dir.resolve("x.properties");
		Files.writeString(f, "a");
		Path one = AtomicFiles.backupCopy(f);
		Files.writeString(f, "b");
		Path two = AtomicFiles.backupCopy(f);
		assertNotEquals(one, two);
		assertEquals("a", Files.readString(one));
		assertEquals("b", Files.readString(two));
	}

	@Test
	void unreadableWaypointFileIsMovedAsideAndNotReplaced() throws Exception {
		Path f = dir.resolve("w.properties");
		Files.writeString(f, "version=1\nwp.0=bad\\uZZ\n");
		WaypointStore.Loaded l = WaypointStore.load(f);
		assertNotNull(l.backup());
		assertFalse(l.store().readOnly());
		assertEquals("version=1\nwp.0=bad\\uZZ\n", Files.readString(l.backup()));
		// an older backup is never replaced
		Files.writeString(f, "version=7\u0000garbage\\uZZ");
		WaypointStore.Loaded l2 = WaypointStore.load(f);
		assertNotEquals(l.backup(), l2.backup());
		assertTrue(Files.exists(l.backup()));
		assertEquals(2, backups("w.properties").size());
	}

	@Test
	void newerWaypointFileIsReadOnlyAndSaveRefuses() throws Exception {
		Path f = dir.resolve("w.properties");
		String text = "version=2\nwp.0=future\n";
		Files.writeString(f, text);
		WaypointStore.Loaded l = WaypointStore.load(f);
		assertTrue(l.store().readOnly());
		assertNull(l.backup());
		l.store().add(new Waypoint("w", "minecraft:overworld", 1, 2, 3, 0, true, false, "n"));
		assertThrows(IOException.class, () -> l.store().save(f));
		assertEquals(text, Files.readString(f));
		assertTrue(backups("w.properties").isEmpty());
	}

	@Test
	void waypointRoundTripStillWorks() throws Exception {
		Path f = dir.resolve("w.properties");
		WaypointStore s = new WaypointStore();
		s.add(new Waypoint("w", "minecraft:overworld", 1, 2, 3, 0, true, false, "n"));
		s.save(f);
		assertEquals(1, WaypointStore.load(f).store().size());
	}

	@Test
	void atomicWriteLeavesNoTempFileAndReplaces() throws Exception {
		Path f = dir.resolve("a.txt");
		AtomicFiles.write(f, ".t-", o -> o.write("one".getBytes()));
		AtomicFiles.write(f, ".t-", o -> o.write("two".getBytes()));
		assertEquals("two", Files.readString(f));
		try (Stream<Path> s = Files.list(dir)) { assertEquals(1, s.count()); }
		assertThrows(IOException.class, () -> AtomicFiles.write(f, ".t-", o -> { throw new IOException("boom"); }));
		assertEquals("two", Files.readString(f));
		try (Stream<Path> s = Files.list(dir)) { assertEquals(1, s.count()); }
	}
}
