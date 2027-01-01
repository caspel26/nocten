package dev.caspel.nocten.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class SettingsTest {
    @TempDir Path temp;

    @Test void seenListIsKeptWhenAnyProfileTracksIt() {
        var tracking = Settings.DEFAULT_PROFILE.withTrackSeen(true);
        var off = Settings.COMBAT_PROFILE.withTrackSeen(false);
        var s = new Settings(Settings.COMBAT, Map.of(Settings.EXPLORATION, tracking, Settings.COMBAT, off));
        assertFalse(s.active().trackSeen());
        assertTrue(s.anyTracksSeen());
        assertFalse(new Settings(Settings.EXPLORATION, Map.of(Settings.EXPLORATION, off, Settings.COMBAT, off)).anyTracksSeen());
    }

    @Test void migratedFlatPreferencesAreValidatedAndDefaulted() throws IOException {
        var file = temp.resolve("settings.properties");
        assertEquals(Settings.defaults(), Settings.load(file));
        Files.writeString(file, """
                version=1
                theme=EMBER
                loreMode=invalid
                curvature=17
                reducedMotion=true
                trackSeen=yes
                seenCapacity=-2
                baseMs=1700
                maxMs=100
                """);
        var migrated = Settings.load(file);
        var profile = migrated.active();
        assertEquals(Themes.EMBER, profile.theme());
        assertEquals(LoreModel.Mode.COMPACT, profile.loreMode());
        assertEquals(1.6, profile.curvature());
        assertTrue(profile.reducedMotion());
        assertFalse(profile.trackSeen());
        assertEquals(0, profile.seenCapacity());
        assertEquals(1700, profile.loreDuration().maxMs());
        // Reduced motion is the player's (Settings.GLOBAL): the migrated choice reaches Combat too
        assertEquals(Settings.COMBAT_PROFILE.withReducedMotion(true), migrated.profiles().get(Settings.COMBAT));
        migrated.save(file);
        assertTrue(Files.readString(file).contains("version=2"));
        assertEquals(migrated, Settings.load(file));
    }

    @Test void atomicReplacementRoundTripsProfilesAndRejectsFutureVersion() throws IOException {
        var file = temp.resolve("n").resolve("settings.properties");
        Settings.defaults().save(file);
        var custom = new Settings.Profile(Themes.PAPER, LoreModel.Mode.STRUCTURED, .25, true, true, 77,
                new LoreModel.DurationPolicy(500, 35, 2500));
        var settings = new Settings("custom", Map.of("custom", custom));
        settings.save(file);
        assertEquals(Settings.unifyGlobals(settings), Settings.load(file)); // the added default profiles share custom's Reduced motion
        try (var files = Files.list(file.getParent())) {
            assertEquals(1, files.count());
        }
        Files.writeString(file, "version=99");
        assertThrows(IOException.class, () -> Settings.load(file));
    }

	@org.junit.jupiter.api.Test
	void featuresRoundTripAndDefaultOn(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
		Settings d = Settings.defaults();
		org.junit.jupiter.api.Assertions.assertTrue(d.active().features().criticalBorders());
		Settings.Profile off = d.active().withFeatures(d.active().features().withCriticalBorders(false).withCompass(false));
		java.util.Map<String, Settings.Profile> m = new java.util.HashMap<>(d.profiles());
		m.put(d.activeProfile(), off);
		java.nio.file.Path f = dir.resolve("s.properties");
		new Settings(d.activeProfile(), m).save(f);
		Settings back = Settings.load(f);
		org.junit.jupiter.api.Assertions.assertFalse(back.active().features().criticalBorders());
		org.junit.jupiter.api.Assertions.assertFalse(back.active().features().compass());
		org.junit.jupiter.api.Assertions.assertTrue(back.active().features().effects());
	}

	@org.junit.jupiter.api.Test
	void hotbarSpacingIsPerProfileAndPersisted(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
		Settings d = Settings.defaults();
		org.junit.jupiter.api.Assertions.assertEquals(HotbarLayout.Spacing.COMFORTABLE, d.active().features().spacing());
		java.util.Map<String, Settings.Profile> m = new java.util.HashMap<>(d.profiles());
		m.put(Settings.EXPLORATION, d.profiles().get(Settings.EXPLORATION).withFeatures(Settings.Features.DEFAULT.withSpacing(HotbarLayout.Spacing.AIRY).withCompass(false)));
		m.put(Settings.COMBAT, d.profiles().get(Settings.COMBAT).withFeatures(Settings.Features.DEFAULT.withSpacing(HotbarLayout.Spacing.COMPACT)));
		java.nio.file.Path f = dir.resolve("s.properties");
		new Settings(Settings.EXPLORATION, m).save(f);
		Settings back = Settings.load(f);
		org.junit.jupiter.api.Assertions.assertEquals(HotbarLayout.Spacing.AIRY, back.profiles().get(Settings.EXPLORATION).features().spacing());
		org.junit.jupiter.api.Assertions.assertEquals(HotbarLayout.Spacing.COMPACT, back.profiles().get(Settings.COMBAT).features().spacing());
		// other withers keep the spacing
		org.junit.jupiter.api.Assertions.assertEquals(HotbarLayout.Spacing.AIRY, back.active().features().withCompass(true).withMap(MapOptions.DEFAULT).spacing());
		// an unknown or missing value falls back to the default
		String text = java.nio.file.Files.readString(f).replace("hotbarSpacing=AIRY", "hotbarSpacing=HUGE");
		java.nio.file.Files.writeString(f, text);
		org.junit.jupiter.api.Assertions.assertEquals(HotbarLayout.Spacing.COMFORTABLE, Settings.load(f).profiles().get(Settings.EXPLORATION).features().spacing());
	}

	@Test void worldEntryDefaultsAndValidation(@TempDir Path dir) throws IOException {
		var defaults = Settings.defaults();
		var f = defaults.active().features();
		assertEquals(Settings.WorldEntry.FULL, f.worldEntry());
		assertEquals(Settings.WorldEntry.FULL, f.withWorldEntry(null).worldEntry());
		var file = dir.resolve("entry.properties");
		var profiles = new java.util.HashMap<>(defaults.profiles());
		for (var mode : Settings.WorldEntry.values()) {
			var features = f.withWorldEntry(mode).withSize(3).withCompass(false);
			profiles.put(Settings.EXPLORATION, defaults.active().withFeatures(features));
			new Settings(Settings.EXPLORATION, profiles).save(file);
			var loaded = Settings.load(file);
			assertEquals(mode, loaded.active().features().worldEntry());
			assertEquals(Settings.WorldEntry.FULL, loaded.profiles().get(Settings.COMBAT).features().worldEntry());
		}
		for (String value : new String[] {"worldEntry=UNKNOWN", "oldKey=SIMPLE"}) {
			Files.writeString(file, "profile.exploration." + value);
			assertEquals(Settings.WorldEntry.FULL, Settings.load(file).active().features().worldEntry());
		}
	}

	@Test void equipmentLayoutIsPerProfileAndMigrationSafe(@TempDir Path dir) throws IOException {
		var defaults = Settings.defaults();
		var ward = HotbarLayout.EquipmentLayout.WARD;
		assertEquals(ward, defaults.active().features().equipmentLayout());
		assertEquals(ward, defaults.active().features().withEquipmentLayout(null).equipmentLayout());
		var profiles = new java.util.HashMap<>(defaults.profiles());
		var file = dir.resolve("equipment.properties");
		for (var layout : HotbarLayout.EquipmentLayout.values()) {
			var features = defaults.active().features().withEquipmentLayout(layout)
					.withSpacing(HotbarLayout.Spacing.AIRY).withFullEquipmentSet(true).withMap(MapOptions.DEFAULT);
			profiles.put(Settings.EXPLORATION, defaults.active().withFeatures(features));
			new Settings(Settings.EXPLORATION, profiles).save(file);
			var loaded = Settings.load(file);
			assertEquals(features, loaded.active().features());
			assertEquals(ward, loaded.profiles().get(Settings.COMBAT).features().equipmentLayout());
		}
		String saved = Files.readString(file);
		for (String key : new String[] {"equipmentLayout=UNKNOWN", "oldKey=HALO"}) {
			Files.writeString(file, saved.replace("equipmentLayout=HALO", key));
			var features = Settings.load(file).active().features();
			assertEquals(ward, features.equipmentLayout());
			assertEquals(HotbarLayout.Spacing.AIRY, features.spacing());
		}
		// Branch was retired: a file that names it, from before the Ward or saved since, loads as the Ward; the other
		// profiles and the rest of the file are untouched.
		assertTrue(java.util.Arrays.stream(HotbarLayout.EquipmentLayout.values()).noneMatch(l -> l.name().equals("BRANCH")));
		Files.writeString(file, saved.replace("equipmentLayout=HALO", "equipmentLayout=BRANCH").replaceAll("(?m)^" + Settings.LAYOUT_REVISION + "=.*$", ""));
		assertEquals(ward, Settings.load(file).active().features().equipmentLayout());
		Files.writeString(file, saved.replace("equipmentLayout=HALO", "equipmentLayout=BRANCH"));
		var migrated = Settings.load(file).active().features();
		assertEquals(ward, migrated.equipmentLayout());
		assertEquals(HotbarLayout.Spacing.AIRY, migrated.spacing());
	}

	@Test void heldDurabilityAndClockRoundTripAndDefault(@TempDir Path dir) throws IOException {
		var defaults = Settings.defaults();
		var f = defaults.active().features();
		assertEquals(Settings.HeldDurability.DAMAGED, f.heldDurability(), "the held item's gauge shows when damaged by default");
		assertEquals(Settings.Clock.OFF, f.clock(), "the clock is off by default");
		assertFalse(f.clock12h(), "24-hour by default");
		assertEquals(Settings.HeldDurability.DAMAGED, f.withHeldDurability(null).heldDurability());
		assertEquals(Settings.Clock.OFF, f.withClock(null).clock());
		var file = dir.resolve("hud.properties");
		var profiles = new java.util.HashMap<>(defaults.profiles());
		for (var held : Settings.HeldDurability.values()) for (var clock : Settings.Clock.values()) {
			var features = f.withHeldDurability(held).withClock(clock).withClock12h(clock == Settings.Clock.REAL).withCompass(false);
			profiles.put(Settings.EXPLORATION, defaults.active().withFeatures(features));
			new Settings(Settings.EXPLORATION, profiles).save(file);
			var loaded = Settings.load(file);
			assertEquals(features, loaded.active().features());
			assertEquals(Settings.Clock.OFF, loaded.profiles().get(Settings.COMBAT).features().clock(), "other profiles keep theirs");
		}
		// a file from before these settings (no keys) and a damaged value read the defaults; the rest of the file stays
		String saved = Files.readString(file).replaceAll("(?m)^profile\\.exploration\\.(heldDurability|clock|clock12h)=.*$", "");
		Files.writeString(file, saved);
		var old = Settings.load(file).active().features();
		assertEquals(Settings.HeldDurability.DAMAGED, old.heldDurability());
		assertEquals(Settings.Clock.OFF, old.clock());
		assertFalse(old.clock12h());
		assertFalse(old.compass());
		Files.writeString(file, saved + "\nprofile.exploration.heldDurability=SOMETIMES\nprofile.exploration.clock=SUNDIAL\nprofile.exploration.clock12h=maybe\n");
		var broken = Settings.load(file).active().features();
		assertEquals(Settings.HeldDurability.DAMAGED, broken.heldDurability());
		assertEquals(Settings.Clock.OFF, broken.clock());
		assertFalse(broken.clock12h());
		// the older constructors keep working and give the defaults
		var legacy = new Settings.Features(true, true, true, true, true, true, false, false, false, 0, true, true, MapOptions.DEFAULT,
				HotbarLayout.Spacing.DEFAULT, HotbarLayout.EquipmentLayout.DEFAULT, Settings.WorldEntry.SIMPLE);
		assertEquals(Settings.HeldDurability.DAMAGED, legacy.heldDurability());
		assertEquals(Settings.Clock.OFF, legacy.clock());
	}

	@Test void deathScreenAndChatStyleRoundTripAndDefaultWhenAbsent(@TempDir Path dir) throws IOException {
		var defaults = Settings.defaults();
		var f = defaults.active().features();
		assertEquals(Settings.Skin.NOCTEN, f.deathScreen(), "the Nocten death screen is on by default");
		assertEquals(Settings.Skin.NOCTEN, f.chatStyle(), "the Nocten chat style is on by default");
		assertEquals(Settings.Skin.NOCTEN, f.withDeathScreen(null).deathScreen());
		assertEquals(Settings.Skin.NOCTEN, f.withChatStyle(null).chatStyle());
		// every other with* keeps them
		var vanilla = f.withDeathScreen(Settings.Skin.VANILLA).withChatStyle(Settings.Skin.VANILLA);
		assertEquals(Settings.Skin.VANILLA, vanilla.withCompass(false).withClock12h(true).withSize(3).deathScreen());
		assertEquals(Settings.Skin.VANILLA, vanilla.withHeldDurability(Settings.HeldDurability.LOW).withMap(MapOptions.DEFAULT).chatStyle());
		var file = dir.resolve("hud.properties");
		var profiles = new java.util.HashMap<>(defaults.profiles());
		for (var death : Settings.Skin.values()) for (var chat : Settings.Skin.values()) {
			var features = f.withDeathScreen(death).withChatStyle(chat).withCompass(false);
			profiles.put(Settings.EXPLORATION, defaults.active().withFeatures(features));
			new Settings(Settings.EXPLORATION, profiles).save(file);
			var loaded = Settings.load(file);
			assertEquals(features, loaded.active().features());
			assertEquals(death, loaded.profiles().get(Settings.COMBAT).features().deathScreen(), "player-wide: Combat shows the same death screen");
			assertEquals(chat, loaded.profiles().get(Settings.COMBAT).features().chatStyle(), "player-wide: Combat keeps the same chat");
		}
		// a file from before these settings (no keys) reads Nocten for both; a damaged value too; the rest stays
		String saved = Files.readString(file).replaceAll("(?m)^profile\\.[a-z]+\\.(deathScreen|chatStyle)=.*$", "");
		assertFalse(saved.contains("deathScreen") || saved.contains("chatStyle"));
		Files.writeString(file, saved);
		var old = Settings.load(file).active().features();
		assertEquals(Settings.Skin.NOCTEN, old.deathScreen());
		assertEquals(Settings.Skin.NOCTEN, old.chatStyle());
		assertFalse(old.compass());
		Files.writeString(file, saved + "\nprofile.exploration.deathScreen=FANCY\nprofile.exploration.chatStyle=\n");
		var broken = Settings.load(file).active().features();
		assertEquals(Settings.Skin.NOCTEN, broken.deathScreen());
		assertEquals(Settings.Skin.NOCTEN, broken.chatStyle());
		// the 19-component constructor (before these settings) gives the defaults
		var legacy = new Settings.Features(true, true, true, true, true, true, false, false, false, 0, true, true, MapOptions.DEFAULT,
				HotbarLayout.Spacing.DEFAULT, HotbarLayout.EquipmentLayout.DEFAULT, Settings.WorldEntry.FULL,
				Settings.HeldDurability.DEFAULT, Settings.Clock.DEFAULT, false);
		assertEquals(Settings.Skin.NOCTEN, legacy.deathScreen());
		assertEquals(Settings.Skin.NOCTEN, legacy.chatStyle());
	}

    @Test void playerWidePreferencesReachEveryProfile() {
        var s = Settings.defaults();
        var profiles = new java.util.HashMap<>(s.profiles());
        profiles.put(Settings.EXPLORATION, s.active().withReducedMotion(true));
        var edited = new Settings(Settings.EXPLORATION, profiles);
        var shared = Settings.shareGlobals(s, edited);
        assertTrue(shared.profiles().get(Settings.COMBAT).reducedMotion(), "a change made in Exploration reaches Combat");
        assertEquals(Settings.COMBAT_PROFILE.loreDuration(), shared.profiles().get(Settings.COMBAT).loreDuration(), "per-profile values stay");
        // switching profile (Shift) never brings the old value back
        assertTrue(new Settings(Settings.COMBAT, shared.profiles()).active().reducedMotion());
        // a change in the other profile (Applies to: Combat) goes everywhere as well, the skins and red edges included
        var p2 = new java.util.HashMap<>(shared.profiles());
        var c = p2.get(Settings.COMBAT);
        p2.put(Settings.COMBAT, c.withFeatures(c.features().withDeathScreen(Settings.Skin.VANILLA).withCriticalBorders(false)));
        var shared2 = Settings.shareGlobals(shared, new Settings(Settings.EXPLORATION, p2));
        assertEquals(Settings.Skin.VANILLA, shared2.active().features().deathScreen());
        assertFalse(shared2.active().features().criticalBorders());
        assertTrue(shared2.active().features().compass(), "other features untouched");
        // nothing changed: the same instance
        assertSame(shared2, Settings.shareGlobals(shared2, shared2));
    }

    @Test void migrationKeepsThePlayersChoiceWhenProfilesDisagree() {
        var s = Settings.defaults();
        var profiles = new java.util.HashMap<>(s.profiles());
        var c = profiles.get(Settings.COMBAT);
        profiles.put(Settings.COMBAT, c.withReducedMotion(true).withFeatures(c.features().withChatStyle(Settings.Skin.VANILLA)));
        var unified = Settings.unifyGlobals(new Settings(Settings.EXPLORATION, profiles));
        assertTrue(unified.active().reducedMotion(), "Reduced motion set in one profile is kept for all");
        assertEquals(Settings.Skin.VANILLA, unified.active().features().chatStyle(), "a Vanilla choice is kept for all");
        assertEquals(Settings.Skin.NOCTEN, unified.active().features().deathScreen(), "agreeing values are left alone");
        assertSame(s, Settings.unifyGlobals(s), "an agreeing file is unchanged");
    }

    @Test void caveViewRoundTripsAndDefaultsOn(@TempDir Path dir) throws IOException {
        assertTrue(MapOptions.DEFAULT.caves());
        assertTrue(new MapOptions(true, false, false, 2, true, false).caves(), "older callers: caves on");
        var s = Settings.defaults();
        var profiles = new java.util.HashMap<>(s.profiles());
        var f = s.active().features();
        profiles.put(Settings.EXPLORATION, s.active().withFeatures(f.withMap(f.map().withCaves(false).withRadar(true))));
        var file = dir.resolve("caves.properties");
        new Settings(Settings.EXPLORATION, profiles).save(file);
        var back = Settings.load(file).active().features().map();
        assertFalse(back.caves());
        assertTrue(back.radar());
        assertFalse(back.withZoom(4).caves(), "with* keeps the switch");
    }
}
