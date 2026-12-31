package dev.caspel.nocten.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

/** Minimap and waypoints: store, parsing, keys, conversion, shading, scan order, projection, cache and raster cost. */
class MinimapTest {
	@Test void headingCrossesNorthByTheShortRoute() {
		double angle = MapMath.heading(179, -179, 0.02);
		assertTrue(angle < -179 && angle > -181);
		assertEquals(MapMath.heading(179, -179, 0.04), MapMath.heading(angle, -179, 0.02), 1e-8);
		assertEquals(120, MapMath.heading(0, 120, 0.02), 1e-8);
		assertEquals(25, MapMath.heading(Double.NaN, 25, 0.02), 1e-8);
	}

	@Test void caveFloorStandsOutAgainstEvenPaleWalls() {
		int floor = MapShade.tone(MapShade.caveFloor(0x252525, 0));
		assertTrue(MapShade.luma(floor) > MapShade.luma(MapShade.caveWall(0xFFFFFF)) + 45);
		assertTrue(MapShade.luma(floor) > MapShade.luma(MapShade.tone(MapShade.caveFloor(0x252525, -4))));
	}

	@Test void vignetteLeavesCentreClearAndFallsOffAtBothRims() {
		int[] mask = new int[10000];
		for (boolean square : new boolean[]{false, true}) {
			MapRaster.mask(100, square, mask);
			assertEquals(255, mask[5010]);
			assertTrue(mask[5001] < 140 && mask[5001] > 100);
			for (int i = 1; i <= 10; i++) assertTrue(mask[5000 + i] >= mask[4999 + i]);
		}
	}

	@TempDir Path temp;

	// ---- waypoint store ----
	@Test void escapingRoundTripsAwkwardNames() {
		for (String s : new String[] {"Home", "a|b", "back\\slash", "\\|\\", "|", "", "trailing\\", "ünïcødé ✦ 家"}) {
			List<String> f = WaypointStore.split(WaypointStore.escape(s) + "|x");
			assertEquals(2, f.size(), s);
			assertEquals(s, f.get(0), s);
			assertEquals("x", f.get(1));
		}
		Waypoint w = new Waypoint("server:a|b.net", "minecraft:overworld", 1, 2, 3, 4, false, false, "Base | main \\ hall");
		assertEquals(w, WaypointStore.decode(WaypointStore.encode(w)));
	}

	@Test void namesAreCleanedAndBounded() {
		assertEquals("Waypoint", Waypoint.cleanName("  \n\t "));
		assertEquals("Waypoint", Waypoint.cleanName(null));
		assertEquals("ab", Waypoint.cleanName("a\u0000b\u0007"));
		assertEquals(Waypoint.NAME_MAX, Waypoint.cleanName("x".repeat(80)).length());
		assertEquals("家".repeat(Waypoint.NAME_MAX), Waypoint.cleanName("家".repeat(40)));
		Waypoint w = new Waypoint("local:w", "minecraft:overworld", 40_000_000, 9999, -40_000_000, 13, true, false, "x");
		assertEquals(Waypoint.COORD_MAX, w.x());
		assertEquals(-Waypoint.COORD_MAX, w.z());
		assertEquals(4096, w.y());
		assertEquals(1, w.colour());
	}

	@Test void badLinesAreSkippedNotFatal() {
		assertNull(WaypointStore.decode("w|d|1|2|3|0|1"));          // a field missing
		assertNull(WaypointStore.decode("w|d|x|2|3|0|1|n"));        // not a number
		assertNull(WaypointStore.decode("w|d|1|2|3|9|1|n"));        // colour outside the palette
		assertNull(WaypointStore.decode("w|d|1|2|3|0|7|n"));        // unknown flags
		assertNull(WaypointStore.decode("|d|1|2|3|0|1|n"));         // no world
		assertNull(WaypointStore.decode("w|d|99999999999|2|3|0|1|n"));
		assertNull(WaypointStore.decode("w|d|1|2|3|0|1|" + "n".repeat(2000)));
		assertNotNull(WaypointStore.decode("w|d| 1 |2|3|0|1|n"));
	}

	@Test void storeSavesAtomicallyAndLoadsWhatItSaved() throws IOException {
		Path file = temp.resolve("nocten-waypoints.properties");
		WaypointStore s = new WaypointStore();
		assertTrue(s.add(new Waypoint("local:New World", "minecraft:overworld", 10, 64, -20, 2, true, false, "Home")));
		assertTrue(s.add(new Waypoint("server:play.example.net", "minecraft:the_nether", -5, 70, 8, 3, false, false, "Portal|2")));
		s.death("local:New World", "minecraft:overworld", 1, 2, 3);
		s.save(file);
		try (var files = Files.list(temp)) { assertEquals(1, files.count(), "no temp file left behind"); }
		WaypointStore.Loaded l = WaypointStore.load(file);
		assertEquals(0, l.skipped());
		assertNull(l.backup());
		assertEquals(s.all(), l.store().all());
	}

	@Test void damagedEntriesAreSkippedAndCounted() throws IOException {
		Path file = temp.resolve("w.properties");
		Files.writeString(file, """
				version=1
				wp.0=local\\:a|minecraft\\:overworld|1|2|3|0|1|Good
				wp.1=garbage
				wp.x=local\\:a|minecraft\\:overworld|1|2|3|0|1|Bad index
				wp.2=local\\:a|minecraft\\:overworld|4|5|6|1|3|Death
				wp.3=local\\:a|minecraft\\:overworld|7|8|9|1|3|Second death of the same world
				""", StandardCharsets.ISO_8859_1);
		WaypointStore.Loaded l = WaypointStore.load(file);
		assertEquals(2, l.store().size());
		assertEquals(3, l.skipped());
		assertEquals("Good", l.store().get(0).name());
		assertTrue(l.store().get(1).death());
	}

	@Test void unreadableFileIsBackedUpAndTheStoreStartsEmpty() throws IOException {
		Path file = temp.resolve("w.properties");
		Files.writeString(file, "version=1\nwp.0=\\uZZZZ broken unicode escape\n");
		WaypointStore.Loaded l = WaypointStore.load(file);
		assertEquals(0, l.store().size());
		assertNotNull(l.backup());
		assertTrue(Files.exists(l.backup()));
		assertFalse(Files.exists(file));
		Files.writeString(file, "version=7\n");
		WaypointStore.Loaded newer = WaypointStore.load(file);
		assertTrue(newer.store().readOnly(), "a newer version is left in place and never overwritten");
		assertTrue(Files.exists(file));
		assertEquals(0, WaypointStore.load(temp.resolve("missing")).store().size());
	}

	@Test void capacityIsBoundedAndDeathMoves() throws IOException {
		WaypointStore s = new WaypointStore();
		for (int i = 0; i < WaypointStore.CAPACITY; i++) assertTrue(s.add(new Waypoint("local:a", "minecraft:overworld", i, 0, 0, 0, true, false, "W" + i)));
		assertTrue(s.full());
		assertFalse(s.add(new Waypoint("local:a", "minecraft:overworld", 0, 0, 0, 0, true, false, "one too many")));
		assertEquals(-1, s.death("local:a", "minecraft:overworld", 0, 0, 0), "full and no Death yet: nothing added");
		s.remove(0);
		int d = s.death("local:a", "minecraft:the_nether", 5, 6, 7);
		assertEquals(5, s.get(d).x());
		assertEquals(d, s.death("local:a", "minecraft:overworld", 8, 9, 10), "a new death moves the same waypoint");
		assertEquals("minecraft:overworld", s.get(d).dimension());
		Path file = temp.resolve("big.properties");
		s.save(file);
		assertEquals(WaypointStore.CAPACITY, WaypointStore.load(file).store().size());
	}

	@Test void namesAndColoursContinuePerWorld() {
		WaypointStore s = new WaypointStore();
		assertEquals("Waypoint 1", s.nextName("local:a"));
		s.add(new Waypoint("local:a", "minecraft:overworld", 0, 0, 0, 4, true, false, "Waypoint 7"));
		s.add(new Waypoint("local:b", "minecraft:overworld", 0, 0, 0, 0, true, false, "Waypoint 30"));
		assertEquals("Waypoint 8", s.nextName("local:a"));
		assertEquals(5, s.nextColour("local:a"));
		assertEquals(0, s.nextColour("local:c"));
		assertEquals(List.of(0), s.inWorld("local:a"));
		Waypoint w = s.remove(0);
		assertTrue(s.insert(0, w));
		assertEquals(w, s.get(0));
	}

	// ---- world keys ----
	@Test void serversAndWorldsAreKeyedStably() {
		assertEquals("server:play.example.net", WorldKey.server("Play.Example.NET:25565"));
		assertEquals("server:play.example.net", WorldKey.server(" play.example.net. "));
		assertEquals("server:play.example.net:25570", WorldKey.server("play.example.net:25570"));
		assertEquals("server:[::1]", WorldKey.server("[::1]:25565"));
		assertEquals("server:unknown", WorldKey.server(null));
		assertEquals("local:New World (2)", WorldKey.local("New World (2)"));
		assertEquals("local:world", WorldKey.local(" "));
		assertEquals("play.example.net", WorldKey.label("server:play.example.net"));
	}

	// ---- options ----
	@Test void mapOptionsPersistPerProfileAndZoomCycles() throws IOException {
		assertEquals(2, new MapOptions(true, false, false, 3, true, false).zoom());
		assertEquals(4, MapOptions.DEFAULT.nextZoom().zoom());
		assertEquals(1, MapOptions.DEFAULT.nextZoom().nextZoom().zoom());
		assertFalse(MapOptions.DEFAULT.radar(), "radar is off by default");
		assertTrue(MapOptions.DEFAULT.shown());
		Path file = temp.resolve("settings.properties");
		MapOptions m = new MapOptions(false, true, true, 4, false, true);
		Settings s = new Settings(Settings.EXPLORATION, Map.of(Settings.EXPLORATION,
				Settings.DEFAULT_PROFILE.withFeatures(Settings.Features.DEFAULT.withMap(m))));
		s.save(file);
		assertEquals(m, Settings.load(file).active().features().map());
		assertEquals(Settings.Features.DEFAULT.withCompass(false).map(), MapOptions.DEFAULT, "other switches keep the map options");
	}

	// ---- geometry ----
	@Test void mapFollowsTheView() {
		double[] o = new double[2];
		MapMath.toMap(0, 10, 0, false, 1, o);         // facing south, a point to the south: straight up
		assertArrayEquals(new double[] {0, -10}, o, 1e-9);
		MapMath.toMap(-10, 0, 0, false, 1, o);        // facing south, west is on the right
		assertArrayEquals(new double[] {10, 0}, o, 1e-9);
		MapMath.toMap(0, -10, 0, true, 1, o);         // north up: north is up
		assertArrayEquals(new double[] {0, -10}, o, 1e-9);
		MapMath.toMap(10, 0, 123, true, 2, o);        // north up ignores the yaw; zoom divides
		assertArrayEquals(new double[] {5, 0}, o, 1e-9);
		MapMath.toMap(-10, 0, 90, false, 1, o);       // facing west, west is up
		assertArrayEquals(new double[] {0, -10}, o, 1e-9);
		assertEquals(Math.PI, MapMath.rotation(0, false), 1e-9);
		assertEquals(0, MapMath.rotation(77, true));
	}

	@Test void outsidePointsAreHeldOnTheEdge() {
		double[] o = new double[2];
		assertFalse(MapMath.clampToEdge(3, 4, 5, false, o));
		assertTrue(MapMath.clampToEdge(30, 40, 5, false, o));
		assertArrayEquals(new double[] {3, 4}, o, 1e-9);
		assertTrue(MapMath.clampToEdge(20, -10, 5, true, o));
		assertArrayEquals(new double[] {5, -2.5}, o, 1e-9);
		assertTrue(MapMath.clampToEdge(5, 5, 5, true, o));
		assertEquals(3 + Math.sqrt(2), o[0], 1e-8);
		assertEquals(o[0], o[1], 1e-8);
	}

	@Test void netherConversionRoundsLikePortals() {
		assertEquals(12, MapMath.toNether(100));
		assertEquals(-13, MapMath.toNether(-100));
		assertEquals(-1, MapMath.toNether(-1));
		assertEquals(800, MapMath.toOverworld(100));
		for (int x = -50; x <= 50; x++) assertEquals(x, MapMath.toNether(MapMath.toOverworld(x)));
	}

	@Test void markerScaleShrinksWithDistance() {
		assertEquals(1.15, MapMath.markerScale(2), 1e-9);
		assertEquals(0.7, MapMath.markerScale(5000), 1e-9);
		double last = 2;
		for (int d = 8; d <= 500; d += 7) { double s = MapMath.markerScale(d); assertTrue(s <= last); last = s; }
		assertEquals("12 m", MapMath.distance(12.4));
		assertEquals("1.2 km", MapMath.distance(1249));
		assertEquals("12 km", MapMath.distance(12_400));
	}

	@Test void depthTellsBehindFromAhead() {
		assertTrue(WorldMarker.depth(0, 0, 10, 0, 0) > 9.99);        // yaw 0 faces +Z
		assertTrue(WorldMarker.depth(0, 0, -10, 0, 0) < -9.99);
		assertTrue(WorldMarker.depth(-10, 0, 0, 90, 0) > 9.99);       // yaw 90 faces -X
		assertTrue(WorldMarker.depth(0, -10, 0, 0, 90) > 9.99);       // pitch 90 looks down
	}

	// ---- colours ----
	@Test void reliefLightsSlopesFacingTheLight() {
		int g = 0x6A8E3C;
		assertEquals(g, MapShade.relief(g, 64, 64, 64));
		assertTrue(MapShade.luma(MapShade.relief(g, 66, 64, 64)) > MapShade.luma(g));
		assertTrue(MapShade.luma(MapShade.relief(g, 60, 64, 64)) < MapShade.luma(g));
		assertEquals(MapShade.relief(g, 100, 0, 0), MapShade.relief(g, 300, 0, 0), "relief is limited");
	}

	@Test void relief4IsSmoothSubtleAndFlatWhenFlat() {
		int g = 0x6A8E3C;
		assertEquals(g, MapShade.relief4(g, 64, 64, 64, 64, 64));
		// ground rising to the south (a slope facing the north-west light) is lighter, falling is darker
		assertTrue(MapShade.luma(MapShade.relief4(g, 65, 64, 66, 64, 66)) > MapShade.luma(g));
		assertTrue(MapShade.luma(MapShade.relief4(g, 63, 66, 64, 66, 64)) < MapShade.luma(g));
		double steep = MapShade.luma(MapShade.relief4(g, 200, 0, 0, 0, 0)) / MapShade.luma(g);
		assertTrue(steep <= 1.27 && steep >= 1.0, "capped: " + steep);
		double cliff = MapShade.luma(MapShade.relief4(g, 0, 200, 200, 200, 200)) / MapShade.luma(g);
		assertTrue(cliff >= 0.69, "never black: " + cliff);
	}

	@Test void labelsDoNotOverlapAndTheCrowdedOnesDrop() {
		float[] x = {100, 104, 98, 102, 101, 300}, y = {50, 50, 50, 50, 50, 50}, w = {40, 40, 40, 40, 40, 40};
		boolean[] show = {true, true, true, true, true, true};
		LabelLayout.place(x, y, w, 8, 6, show);
		assertEquals(50f, y[0]);
		assertEquals(59f, y[1]);
		assertEquals(68f, y[2]);
		assertEquals(77f, y[3]);
		assertFalse(show[4], "the fifth stacked label is dropped");
		assertTrue(show[5] && y[5] == 50f, "a far label stays");
		for (int i = 0; i < 4; i++) for (int j = i + 1; j < 4; j++) assertTrue(Math.abs(y[i] - y[j]) >= 8);
		boolean[] off = {false, true};
		float[] x2 = {0, 0}, y2 = {0, 0}, w2 = {50, 50};
		LabelLayout.place(x2, y2, w2, 8, 2, off);
		assertEquals(0f, y2[1], "hidden labels do not push others");
	}

	private static boolean feed(CaveMode m, int solid, int sky) {
		boolean r = m.on();
		for (int i = 0; i < CaveMode.HOLD; i++) r = m.update(solid, sky);
		return r;
	}

	@Test void caveModeHasHysteresisAndHold() {
		CaveMode m = new CaveMode();
		assertFalse(feed(m, 2, 0), "under a porch or a house roof");
		assertFalse(feed(m, 0, 13), "under trees: open canopy, plenty of sky light");
		assertFalse(feed(m, 20, 12), "thick ground above but sky light: not a cave");
		assertFalse(m.update(3, 0), "one qualifying update is not enough");
		assertFalse(m.update(0, 15), "and a break resets the count");
		for (int i = 0; i < CaveMode.HOLD - 1; i++) assertFalse(m.update(3, 0));
		assertTrue(m.update(3, 0), "a shallow tunnel (3 blocks of roof) turns it on after the hold");
		assertTrue(feed(m, 2, 5), "stays on between the thresholds");
		assertFalse(feed(m, 1, 0), "roof thin: off");
		assertFalse(feed(m, 2, 0), "needs the full roof to come back");
		assertTrue(feed(m, 9, 2));
		assertFalse(feed(m, 30, 10), "light at a cave mouth: off");
		m.reset();
		assertFalse(m.on());
	}

	@Test void levelTintLiftsHighGroundAndDarkensLow() {
		int c = 0x808080;
		assertEquals(c, MapShade.levelTint(c, 0));
		assertTrue(MapShade.luma(MapShade.levelTint(c, 3)) > MapShade.luma(c));
		assertTrue(MapShade.luma(MapShade.levelTint(c, -3)) < MapShade.luma(c));
		assertEquals(MapShade.levelTint(c, 6), MapShade.levelTint(c, 40), "limited to six blocks");
		assertEquals(MapShade.levelTint(c, -6), MapShade.levelTint(c, -40));
	}

	@Test void waterDarkensWithDepthAndToneCalms() {
		int w = 0x3F76E4;
		double last = 999;
		for (int d = 1; d <= 16; d++) { double l = MapShade.luma(MapShade.water(w, d)); assertTrue(l <= last + 1e-9, "depth " + d); last = l; }
		int neon = 0x00FF00, t = MapShade.tone(neon);
		int r = (t >> 16) & 255, gg = (t >> 8) & 255;
		assertTrue(gg - r < 255, "less saturated");
		assertTrue(MapShade.luma(MapShade.tone(0)) > 10, "black is lifted");
		assertEquals(0x80332211, MapShade.abgr(0x112233, 0x80));
		int a = MapShade.grain(0x808080, 12, -40);
		assertEquals(a, MapShade.grain(0x808080, 12, -40), "grain is fixed per block");
		assertTrue(Math.abs(MapShade.luma(a) - 128) <= 128 * 0.031, "grain stays faint");
	}

	@Test void waypointPaletteHasSixDistinctColours() {
		for (Themes t : Themes.values()) {
			Set<Integer> seen = new HashSet<>();
			for (int i = 0; i < Waypoint.COLOURS; i++) seen.add(MapShade.waypointColour(i, t.colors()));
			assertEquals(Waypoint.COLOURS, seen.size(), t.name());
			assertEquals(MapShade.waypointColour(1, t.colors()), MapShade.waypointColour(7, t.colors()));
			// distinct to the eye, not only to the bit: no two swatches nearly the same colour (Thread and Glow were)
			for (int i = 0; i < Waypoint.COLOURS; i++)
				for (int j = i + 1; j < Waypoint.COLOURS; j++) {
					int a = MapShade.waypointColour(i, t.colors()), b = MapShade.waypointColour(j, t.colors());
					double dr = ((a >> 16) & 255) - ((b >> 16) & 255), dg = ((a >> 8) & 255) - ((b >> 8) & 255), db = (a & 255) - (b & 255);
					assertTrue(Math.sqrt(dr * dr + dg * dg + db * db) > 30, t.name() + ": " + MapShade.COLOUR_NAMES[i] + " vs " + MapShade.COLOUR_NAMES[j]);
				}
		}
	}

	// ---- scan order ----
	@Test void spiralVisitsEveryChunkOnceNearestFirst() {
		SpiralScan s = new SpiralScan(8);
		assertEquals(17 * 17, s.size());
		assertEquals(0, s.dx(0));
		assertEquals(0, s.dz(0));
		Set<Long> seen = new HashSet<>();
		int last = 0;
		for (int i = 0; i < s.size(); i++) {
			int d = s.dx(i) * s.dx(i) + s.dz(i) * s.dz(i);
			assertTrue(d >= last, "nearest first");
			last = d;
			assertTrue(seen.add(MapCache.key(s.dx(i), s.dz(i))));
			assertTrue(Math.abs(s.dx(i)) <= 8 && Math.abs(s.dz(i)) <= 8);
		}
		for (int i = 0; i < s.size(); i++) s.next();
		assertTrue(s.done());
		assertEquals(0, s.next(), "wraps to the centre");
		assertEquals(63 * 63, new SpiralScan(99).size(), "radius is bounded");
	}

	// ---- cache ----
	@Test void cacheWrapsAndForgetsChunksThatLeaveTheWindow() {
		MapCache c = new MapCache();
		assertEquals(0, c.colour(5, 5));
		c.claim(0, 0);
		c.put(5, 5, 0xFF123456, 70);
		assertEquals(0xFF123456, c.colour(5, 5));
		assertEquals(70, c.height(5, 5, -1));
		assertEquals(0, c.colour(5 + MapCache.SIZE, 5), "another chunk in the same slot is unknown");
		int v = c.version();
		c.put(5, 5, 0xFF123456, 70);
		assertEquals(v, c.version(), "an unchanged column does not count");
		c.markScanned(0, 0, 1000);
		assertEquals(1000, c.scannedAt(0, 0));
		c.markDirty(0, 0);
		assertEquals(0, c.scannedAt(0, 0));
		c.claim(MapCache.CHUNKS, 0);    // the chunk 256 blocks east takes the slot over
		assertEquals(0, c.colour(5, 5));
		assertEquals(0, c.colour(5 + MapCache.SIZE, 5), "cleared when claimed");
		c.claim(-1, -1);
		c.put(-3, -3, 0xFF00FF00, 1);
		assertEquals(0xFF00FF00, c.colour(-3, -3), "negative coordinates");
		c.clear();
		assertEquals(0, c.colour(-3, -3));
	}

	// ---- raster ----
	@Test void rasterTurnsAndCutsTheShape() {
		MapCache c = new MapCache();
		c.claim(0, 0);
		c.claim(0, -1);
		for (int x = 0; x < 16; x++) for (int z = -16; z < 16; z++) c.put(x, z, 0xFF000000 | (z < 0 ? 0x0000FF : 0xFF0000), 64);
		int n = 32;
		int[] mask = new int[n * n], out = new int[n * n];
		MapRaster.mask(n, false, mask);
		assertEquals(0, mask[0], "corner outside the circle");
		assertEquals(255, mask[(n / 2) * n + n / 2]);
		// north up at (8, 0): the upper half is north (z < 0, blue), the lower half south (red)
		MapRaster.render(c, n, 8, 0, 0, true, 0.25, mask, out);
		assertEquals(MapShade.abgr(0x0000FF, 255), out[8 * n + 16]);
		assertEquals(MapShade.abgr(0xFF0000, 255), out[24 * n + 16]);
		// turned with the view facing north (yaw 180) gives the same picture; facing south flips it
		int[] turned = new int[n * n];
		MapRaster.render(c, n, 8, 0, 180, false, 0.25, mask, turned);
		assertArrayEquals(out, turned);
		MapRaster.render(c, n, 8, 0, 0, false, 0.25, mask, turned);
		assertEquals(MapShade.abgr(0xFF0000, 255), turned[8 * n + 16]);
		int[] sq = new int[n * n];
		MapRaster.mask(n, true, sq);
		assertTrue(sq[n + 4] > mask[n + 4], "a rounded square covers more than the circle near its corners");
	}

	@Test void repaintOnlyWhenTheViewMovesAQuarterPixel() {
		int n = 204;
		double bpp = 1 / 3.0;
		assertFalse(MapRaster.needsRepaint(0, 0, 0, bpp, n), "standing still");
		assertFalse(MapRaster.needsRepaint(0.03, -0.02, 0, bpp, n), "one frame of walking at 144 fps is under a quarter pixel");
		assertTrue(MapRaster.needsRepaint(0.1, 0, 0, bpp, n), "0.3 px");
		assertTrue(MapRaster.needsRepaint(0, -0.1, 0, bpp, n));
		// a turn moves the rim most: 0.1 degree at 102 px radius is 0.18 px, 0.2 degree is 0.36 px
		assertFalse(MapRaster.needsRepaint(0, 0, 0.1, bpp, n));
		assertTrue(MapRaster.needsRepaint(0, 0, 0.2, bpp, n));
		assertFalse(MapRaster.needsRepaint(0, 0, 359.9, bpp, n), "turns wrap round");
		assertTrue(MapRaster.needsRepaint(Double.NaN, 0, 0, bpp, n), "no picture yet");
	}

	/** The per-frame cost of painting the minimap picture, written down in docs/status.md. */
	@Test void rasterCostIsSmall() {
		MapCache c = new MapCache();
		for (int cx = -8; cx < 8; cx++) for (int cz = -8; cz < 8; cz++) {
			c.claim(cx, cz);
			for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) c.put(cx * 16 + x, cz * 16 + z, 0xFF000000 | ((x * 16) << 8) | (z * 16), 64);
		}
		int n = 204; // 68 gu at 3 pixels per gu (1920x1080)
		int[] mask = new int[n * n], out = new int[n * n];
		MapRaster.mask(n, false, mask);
		for (int i = 0; i < 300; i++) MapRaster.render(c, n, i * 0.3, -i * 0.2, i * 1.7, false, 1 / 3.0, mask, out); // warm up
		int runs = 400;
		long t0 = System.nanoTime();
		for (int i = 0; i < runs; i++) MapRaster.render(c, n, i * 0.3, -i * 0.2, i * 1.7, false, 1 / 3.0, mask, out);
		double ms = (System.nanoTime() - t0) / 1e6 / runs;
		System.out.printf("[nocten-perf] MapRaster.render %dx%d: %.3f ms per picture%n", n, n, ms);
		assertTrue(ms < 5, "painting one picture took " + ms + " ms");
	}
}
