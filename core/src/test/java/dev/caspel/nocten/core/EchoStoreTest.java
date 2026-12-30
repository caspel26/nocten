package dev.caspel.nocten.core;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class EchoStoreTest {
	@Test void roundTripKeepsPipesAndAnyCharacterInNames(@TempDir Path dir) throws Exception {
		Path f = dir.resolve("echo.properties");
		var sessions = List.of(
			new EchoSessions.Session("play.example.net", 1_000, 61_000),
			new EchoSessions.Session("a=b:c\\d\n#e", 0, 5),
			new EchoSessions.Session("Singleplayer", 100, 100));
		EchoStore.save(f, sessions);
		assertEquals(sessions, EchoStore.load(f));
	}

	@Test void sameNameServersKeepTheirAddressesAndProfilesAlongsideLegacyRows() {
		var sessions = List.of(
			new EchoSessions.Session("SMP", 30, 40, "a.example:25565", "combat"),
			new EchoSessions.Session("SMP", 10, 20, "b.example", "exploration"),
			new EchoSessions.Session("SMP", 0, 5));
		var saved = EchoStore.format(sessions);
		assertNull(saved.getProperty("s.2.address"));
		assertNull(saved.getProperty("s.2.profile"));
		assertEquals(sessions, EchoStore.parse(saved));
	}

	@Test void oldFormatStillLoadsAndTakesTimesFromTheRight(@TempDir Path dir) throws Exception {
		Path f = dir.resolve("echo.properties");
		Files.writeString(f, "s.0=Example SMP|1000|2000\ns.1=Bed | Wars|3000|9000\n");
		var got = EchoStore.load(f);
		assertEquals(List.of(new EchoSessions.Session("Example SMP", 1000, 2000), new EchoSessions.Session("Bed | Wars", 3000, 9000)), got);
	}

	@Test void corruptedEntriesAreDroppedAndTheRestLoads(@TempDir Path dir) throws Exception {
		Path f = dir.resolve("echo.properties");
		Files.writeString(f, String.join("\n",
			"s.0=Good|1000|2000",
			"s.1=Bad|soon|2000",          // start does not parse (EchoScreen used to crash on this)
			"s.2=Bad|1000|",              // end missing
			"s.3=NoTimes",
			"s.4=Backwards|5000|1000",    // ends before it starts
			"s.5=Negative|-5|10",
			"s.6.label=Half", "s.6.start=10",       // new format, end missing
			"s.7.label=Text", "s.7.start=x", "s.7.end=20",
			"s.8.label=Fine", "s.8.start=10", "s.8.end=20",
			"s.9=|1|2",                   // empty name is still a session
			"s.12=After a gap|1|2"));     // gaps no longer stop the list
		var got = EchoStore.load(f);
		assertEquals(List.of(new EchoSessions.Session("Good", 1000, 2000), new EchoSessions.Session("Fine", 10, 20),
			new EchoSessions.Session("", 1, 2), new EchoSessions.Session("After a gap", 1, 2)), got);
	}

	@Test void missingFileIsEmptyAndTheListIsBounded(@TempDir Path dir) throws Exception {
		assertTrue(EchoStore.load(dir.resolve("none")).isEmpty());
		List<EchoSessions.Session> many = new ArrayList<>();
		for (int i = 0; i < 80; i++) many.add(new EchoSessions.Session("s" + i, i, i + 1));
		Path f = dir.resolve("echo.properties");
		EchoStore.save(f, many);
		assertEquals(EchoStore.CAPACITY, EchoStore.load(f).size());
	}

	@Test void malformedEscapesAreAnIoErrorNotACrash(@TempDir Path dir) throws Exception {
		Path f = dir.resolve("echo.properties");
		Files.writeString(f, "s.0=bad \\uZZZZ escape\n");
		assertThrows(java.io.IOException.class, () -> EchoStore.load(f));
	}
}
