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
        assertEquals(Settings.COMBAT_PROFILE, migrated.profiles().get(Settings.COMBAT));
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
        assertEquals(settings, Settings.load(file));
        try (var files = Files.list(file.getParent())) {
            assertEquals(1, files.count());
        }
        Files.writeString(file, "version=99");
        assertThrows(IOException.class, () -> Settings.load(file));
    }
}
