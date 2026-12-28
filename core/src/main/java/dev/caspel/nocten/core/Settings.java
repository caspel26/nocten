package dev.caspel.nocten.core;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;

/** Versioned local preferences. A profile holds a complete set of HUD preferences. */
public record Settings(String activeProfile, Map<String, Settings.Profile> profiles) {
    public static final int VERSION = 2;
    public static final String EXPLORATION = "exploration";
    public static final String COMBAT = "combat";

    public record Profile(Themes theme, LoreModel.Mode loreMode, double curvature, boolean reducedMotion,
                          boolean trackSeen, int seenCapacity, LoreModel.DurationPolicy loreDuration) {
        public Profile {
            Objects.requireNonNull(theme);
            Objects.requireNonNull(loreMode);
            Objects.requireNonNull(loreDuration);
            int base = Math.clamp(loreDuration.baseMs(), 0, 60000);
            loreDuration = new LoreModel.DurationPolicy(base,
                    Math.clamp(loreDuration.perCharacterMs(), 0, 1000),
                    Math.clamp(loreDuration.maxMs(), base, 60000));
            curvature = HotbarLayout.clampCurvature(curvature);
            seenCapacity = Math.clamp(seenCapacity, 0, 4096);
        }
    }

    public static final Profile DEFAULT_PROFILE = new Profile(Themes.DEFAULT, LoreModel.Mode.COMPACT,
            1, false, false, 256, LoreModel.DurationPolicy.DEFAULT);

    public static final Profile COMBAT_PROFILE = new Profile(Themes.DEFAULT, LoreModel.Mode.COMPACT,
            1, false, false, 256, new LoreModel.DurationPolicy(1200, 0, 1200));

    public Settings {
        Map<String, Profile> copy = new HashMap<>(profiles);
        for (String id : copy.keySet())
            if (!validId(id)) throw new IllegalArgumentException("Invalid profile ID: " + id);
        copy.putIfAbsent(EXPLORATION, DEFAULT_PROFILE);
        copy.putIfAbsent(COMBAT, COMBAT_PROFILE);
        profiles = Map.copyOf(copy);
        if (activeProfile == null || !profiles.containsKey(activeProfile)) activeProfile = EXPLORATION;
    }

    public static Settings defaults() { return new Settings(EXPLORATION, Map.of()); }
    public Profile active() { return profiles.get(activeProfile); }

    public static Settings load(Path file) throws IOException {
        Properties data = new Properties();
        try (InputStream input = Files.newInputStream(file)) {
            data.load(input);
        } catch (java.nio.file.NoSuchFileException missing) {
            return defaults();
        } catch (IllegalArgumentException malformed) {
            throw new IOException("Malformed settings properties", malformed);
        }
        int version;
        try {
            version = Integer.parseInt(data.getProperty("version", "1").strip());
        } catch (NumberFormatException malformed) {
            throw new IOException("Malformed settings version", malformed);
        }
        if (version == 1) migrateV1(data);
        else if (version != VERSION) throw new IOException("Unsupported settings version: " + version);

        Map<String, Profile> profiles = new HashMap<>();
        for (String id : data.getProperty("profiles", EXPLORATION + "," + COMBAT).split(",")) {
            if (validId(id)) profiles.put(id, readProfile(data, id));
        }
        return new Settings(data.getProperty("activeProfile"), profiles);
    }

    private static void migrateV1(Properties data) {
        String prefix = "profile." + EXPLORATION + ".";
        for (String key : data.stringPropertyNames()) data.setProperty(prefix + key, data.getProperty(key));
        data.setProperty("profiles", EXPLORATION);
        data.setProperty("activeProfile", EXPLORATION);
        data.setProperty("version", Integer.toString(VERSION));
    }

    private static Profile readProfile(Properties data, String id) {
        String p = "profile." + id + ".";
        Profile defaults = COMBAT.equals(id) ? COMBAT_PROFILE : DEFAULT_PROFILE;
        LoreModel.DurationPolicy d = defaults.loreDuration();
        int base = Math.max(0, integer(data, p + "baseMs", d.baseMs()));
        int perChar = Math.max(0, integer(data, p + "perCharacterMs", d.perCharacterMs()));
        int max = Math.max(base, integer(data, p + "maxMs", d.maxMs()));
        return new Profile(enumValue(data, p + "theme", defaults.theme()),
                enumValue(data, p + "loreMode", defaults.loreMode()),
                decimal(data, p + "curvature", defaults.curvature()),
                bool(data, p + "reducedMotion", defaults.reducedMotion()),
                bool(data, p + "trackSeen", defaults.trackSeen()),
                integer(data, p + "seenCapacity", defaults.seenCapacity()),
                new LoreModel.DurationPolicy(base, perChar, max));
    }

    public void save(Path file) throws IOException {
        Properties data = new Properties();
        data.setProperty("version", Integer.toString(VERSION));
        data.setProperty("activeProfile", activeProfile);
        data.setProperty("profiles", String.join(",", profiles.keySet().stream().sorted().toList()));
        profiles.forEach((id, profile) -> writeProfile(data, id, profile));

        Path target = file.toAbsolutePath();
        Files.createDirectories(target.getParent());
        Path temp = Files.createTempFile(target.getParent(), ".nocten-", ".tmp");
        try {
            try (OutputStream output = Files.newOutputStream(temp)) {
                data.store(output, "Nocten local settings");
            }
            Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private static void writeProfile(Properties data, String id, Profile profile) {
        String p = "profile." + id + ".";
        data.setProperty(p + "theme", profile.theme().name());
        data.setProperty(p + "loreMode", profile.loreMode().name());
        data.setProperty(p + "curvature", Double.toString(profile.curvature()));
        data.setProperty(p + "reducedMotion", Boolean.toString(profile.reducedMotion()));
        data.setProperty(p + "trackSeen", Boolean.toString(profile.trackSeen()));
        data.setProperty(p + "seenCapacity", Integer.toString(profile.seenCapacity()));
        data.setProperty(p + "baseMs", Integer.toString(profile.loreDuration().baseMs()));
        data.setProperty(p + "perCharacterMs", Integer.toString(profile.loreDuration().perCharacterMs()));
        data.setProperty(p + "maxMs", Integer.toString(profile.loreDuration().maxMs()));
    }

    private static boolean validId(String id) { return id.matches("[a-zA-Z0-9_-]{1,48}"); }

    private static int integer(Properties p, String key, int fallback) {
        try { return Integer.parseInt(p.getProperty(key, "").strip()); }
        catch (NumberFormatException ignored) { return fallback; }
    }

    private static double decimal(Properties p, String key, double fallback) {
        try {
            double value = Double.parseDouble(p.getProperty(key, "").strip());
            return Double.isNaN(value) ? fallback : value;
        } catch (NumberFormatException ignored) { return fallback; }
    }

    private static boolean bool(Properties p, String key, boolean fallback) {
        String value = p.getProperty(key, "").strip();
        if ("true".equalsIgnoreCase(value)) return true;
        if ("false".equalsIgnoreCase(value)) return false;
        return fallback;
    }

    private static <E extends Enum<E>> E enumValue(Properties p, String key, E fallback) {
        try { return Enum.valueOf(fallback.getDeclaringClass(), p.getProperty(key, "").strip()); }
        catch (IllegalArgumentException ignored) { return fallback; }
    }
}
