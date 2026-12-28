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

    /** Optional HUD elements. Every flag is a plain on/off preference. */
    public record Features(boolean criticalBorders, boolean compass, boolean effects, boolean equipment,
                           boolean offhand, boolean biomeTitle, boolean fullEquipmentSet) {
        public static final Features DEFAULT = new Features(true, true, true, true, true, true, false);
        public Features withCriticalBorders(boolean v) { return new Features(v, compass, effects, equipment, offhand, biomeTitle, fullEquipmentSet); }
        public Features withCompass(boolean v) { return new Features(criticalBorders, v, effects, equipment, offhand, biomeTitle, fullEquipmentSet); }
        public Features withEffects(boolean v) { return new Features(criticalBorders, compass, v, equipment, offhand, biomeTitle, fullEquipmentSet); }
        public Features withEquipment(boolean v) { return new Features(criticalBorders, compass, effects, v, offhand, biomeTitle, fullEquipmentSet); }
        public Features withOffhand(boolean v) { return new Features(criticalBorders, compass, effects, equipment, v, biomeTitle, fullEquipmentSet); }
        public Features withBiomeTitle(boolean v) { return new Features(criticalBorders, compass, effects, equipment, offhand, v, fullEquipmentSet); }
        public Features withFullEquipmentSet(boolean v) { return new Features(criticalBorders, compass, effects, equipment, offhand, biomeTitle, v); }
    }

    public record Profile(Themes theme, LoreModel.Mode loreMode, double curvature, boolean reducedMotion,
                          boolean trackSeen, int seenCapacity, LoreModel.DurationPolicy loreDuration, Features features) {
        public Profile(Themes theme, LoreModel.Mode loreMode, double curvature, boolean reducedMotion,
                       boolean trackSeen, int seenCapacity, LoreModel.DurationPolicy loreDuration) {
            this(theme, loreMode, curvature, reducedMotion, trackSeen, seenCapacity, loreDuration, Features.DEFAULT);
        }

        public Profile withTheme(Themes v) { return new Profile(v, loreMode, curvature, reducedMotion, trackSeen, seenCapacity, loreDuration, features); }
        public Profile withLoreMode(LoreModel.Mode v) { return new Profile(theme, v, curvature, reducedMotion, trackSeen, seenCapacity, loreDuration, features); }
        public Profile withCurvature(double v) { return new Profile(theme, loreMode, v, reducedMotion, trackSeen, seenCapacity, loreDuration, features); }
        public Profile withReducedMotion(boolean v) { return new Profile(theme, loreMode, curvature, v, trackSeen, seenCapacity, loreDuration, features); }
        public Profile withTrackSeen(boolean v) { return new Profile(theme, loreMode, curvature, reducedMotion, v, seenCapacity, loreDuration, features); }
        public Profile withLoreDuration(LoreModel.DurationPolicy v) { return new Profile(theme, loreMode, curvature, reducedMotion, trackSeen, seenCapacity, v, features); }

        public Profile withFeatures(Features f) {
            return new Profile(theme, loreMode, curvature, reducedMotion, trackSeen, seenCapacity, loreDuration, f);
        }

        public Profile {
            if (features == null) features = Features.DEFAULT;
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
                new LoreModel.DurationPolicy(base, perChar, max),
                new Features(bool(data, p + "criticalBorders", defaults.features().criticalBorders()),
                        bool(data, p + "compass", defaults.features().compass()),
                        bool(data, p + "effects", defaults.features().effects()),
                        bool(data, p + "equipment", defaults.features().equipment()),
                        bool(data, p + "offhand", defaults.features().offhand()),
                        bool(data, p + "biomeTitle", defaults.features().biomeTitle()),
                        bool(data, p + "fullEquipmentSet", defaults.features().fullEquipmentSet())));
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
        Features f = profile.features();
        data.setProperty(p + "criticalBorders", Boolean.toString(f.criticalBorders()));
        data.setProperty(p + "compass", Boolean.toString(f.compass()));
        data.setProperty(p + "effects", Boolean.toString(f.effects()));
        data.setProperty(p + "equipment", Boolean.toString(f.equipment()));
        data.setProperty(p + "offhand", Boolean.toString(f.offhand()));
        data.setProperty(p + "biomeTitle", Boolean.toString(f.biomeTitle()));
        data.setProperty(p + "fullEquipmentSet", Boolean.toString(f.fullEquipmentSet()));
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
