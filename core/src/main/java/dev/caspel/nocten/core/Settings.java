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

    public enum WorldEntry { OFF, SIMPLE, FULL }

    /**
     * The held item's durability (Settings > HUD): Off draws neither the knot's gauge nor the tag; When low only at
     * {@link Durability#WARN} or less; When damaged (the default) whenever the selected item has taken damage.
     */
    public enum HeldDurability {
        OFF("Off"), LOW("When low"), DAMAGED("When damaged");
        public final String label;
        HeldDurability(String label) { this.label = label; }
        public static final HeldDurability DEFAULT = DAMAGED;
    }

    /** The optional clock widget (Settings > HUD): the world's time with the day count, or this computer's time. */
    public enum Clock {
        OFF("Off"), GAME("Game time"), REAL("Real time");
        public final String label;
        Clock(String label) { this.label = label; }
        public static final Clock DEFAULT = OFF;
    }

    /** A vanilla screen Nocten can redraw (Settings > HUD > Death screen, Chat style): Nocten (the default) or the game's own. */
    public enum Skin {
        NOCTEN("Nocten"), VANILLA("Vanilla");
        public final String label;
        Skin(String label) { this.label = label; }
        public static final Skin DEFAULT = NOCTEN;
    }

    /**
     * Optional HUD elements. Every flag is a plain on/off preference; {@code size} is the HUD size in physical pixels
     * per design unit (0 = automatic, screen height / 360, otherwise 2, 3 or 4). {@code followWorld}: the accent leans
     * a little toward the time of day, the weather and the dimension. {@code damageDirection}: a short arc on the
     * screen edge toward what hit you. {@code heldDurability}, {@code clock} and {@code clock12h} came later: a file
     * without them reads the defaults (When damaged, Off, 24-hour); so did {@code deathScreen} and {@code chatStyle}
     * (both Nocten when absent).
     */
    public record Features(boolean criticalBorders, boolean compass, boolean effects, boolean equipment,
                           boolean offhand, boolean biomeTitle, boolean fullEquipmentSet,
                           boolean performance, boolean strongSelection, int size,
                           boolean followWorld, boolean damageDirection, MapOptions map, HotbarLayout.Spacing spacing,
                           HotbarLayout.EquipmentLayout equipmentLayout, WorldEntry worldEntry,
                           HeldDurability heldDurability, Clock clock, boolean clock12h, Skin deathScreen, Skin chatStyle) {
        public static final Features DEFAULT = new Features(true, true, true, true, true, true, false, false, false, 0, true, true, MapOptions.DEFAULT, HotbarLayout.Spacing.DEFAULT, HotbarLayout.EquipmentLayout.DEFAULT);

        public Features {
            if (worldEntry == null) worldEntry = WorldEntry.FULL;
            size = size == 2 || size == 3 || size == 4 ? size : 0;
            if (map == null) map = MapOptions.DEFAULT;
            if (equipmentLayout == null) equipmentLayout = HotbarLayout.EquipmentLayout.DEFAULT;
            if (spacing == null) spacing = HotbarLayout.Spacing.DEFAULT;
            if (heldDurability == null) heldDurability = HeldDurability.DEFAULT;
            if (clock == null) clock = Clock.DEFAULT;
            if (deathScreen == null) deathScreen = Skin.DEFAULT;
            if (chatStyle == null) chatStyle = Skin.DEFAULT;
        }

        public Features(boolean criticalBorders, boolean compass, boolean effects, boolean equipment,
                           boolean offhand, boolean biomeTitle, boolean fullEquipmentSet,
                           boolean performance, boolean strongSelection, int size,
                           boolean followWorld, boolean damageDirection, MapOptions map, HotbarLayout.Spacing spacing,
                           HotbarLayout.EquipmentLayout equipmentLayout, WorldEntry worldEntry,
                           HeldDurability heldDurability, Clock clock, boolean clock12h) {
            this(criticalBorders, compass, effects, equipment, offhand, biomeTitle, fullEquipmentSet, performance,
                    strongSelection, size, followWorld, damageDirection, map, spacing, equipmentLayout, worldEntry,
                    heldDurability, clock, clock12h, Skin.DEFAULT, Skin.DEFAULT);
        }

        public Features(boolean criticalBorders, boolean compass, boolean effects, boolean equipment,
                           boolean offhand, boolean biomeTitle, boolean fullEquipmentSet,
                           boolean performance, boolean strongSelection, int size,
                           boolean followWorld, boolean damageDirection, MapOptions map, HotbarLayout.Spacing spacing,
                           HotbarLayout.EquipmentLayout equipmentLayout, WorldEntry worldEntry) {
            this(criticalBorders, compass, effects, equipment, offhand, biomeTitle, fullEquipmentSet, performance,
                    strongSelection, size, followWorld, damageDirection, map, spacing, equipmentLayout, worldEntry,
                    HeldDurability.DEFAULT, Clock.DEFAULT, false);
        }

        public Features(boolean criticalBorders, boolean compass, boolean effects, boolean equipment,
                           boolean offhand, boolean biomeTitle, boolean fullEquipmentSet,
                           boolean performance, boolean strongSelection, int size,
                           boolean followWorld, boolean damageDirection, MapOptions map, HotbarLayout.Spacing spacing,
                           HotbarLayout.EquipmentLayout equipmentLayout) {
            this(criticalBorders, compass, effects, equipment, offhand, biomeTitle, fullEquipmentSet, performance,
                    strongSelection, size, followWorld, damageDirection, map, spacing, equipmentLayout, WorldEntry.FULL);
        }

        public Features(boolean criticalBorders, boolean compass, boolean effects, boolean equipment,
                        boolean offhand, boolean biomeTitle, boolean fullEquipmentSet, boolean performance,
                        boolean strongSelection, int size, boolean followWorld, boolean damageDirection,
                        MapOptions map, HotbarLayout.Spacing spacing) {
            this(criticalBorders, compass, effects, equipment, offhand, biomeTitle, fullEquipmentSet, performance,
                    strongSelection, size, followWorld, damageDirection, map, spacing, HotbarLayout.EquipmentLayout.DEFAULT);
        }

        public Features(boolean criticalBorders, boolean compass, boolean effects, boolean equipment,
                        boolean offhand, boolean biomeTitle, boolean fullEquipmentSet, boolean performance,
                        boolean strongSelection, int size, boolean followWorld, boolean damageDirection, MapOptions map) {
            this(criticalBorders, compass, effects, equipment, offhand, biomeTitle, fullEquipmentSet, performance, strongSelection, size, followWorld, damageDirection, map, HotbarLayout.Spacing.DEFAULT);
        }

        public Features(boolean criticalBorders, boolean compass, boolean effects, boolean equipment,
                        boolean offhand, boolean biomeTitle, boolean fullEquipmentSet, boolean performance,
                        boolean strongSelection, int size, boolean followWorld, boolean damageDirection) {
            this(criticalBorders, compass, effects, equipment, offhand, biomeTitle, fullEquipmentSet, performance, strongSelection, size, followWorld, damageDirection, MapOptions.DEFAULT);
        }

        public Features(boolean criticalBorders, boolean compass, boolean effects, boolean equipment,
                        boolean offhand, boolean biomeTitle, boolean fullEquipmentSet, boolean performance,
                        boolean strongSelection, int size) {
            this(criticalBorders, compass, effects, equipment, offhand, biomeTitle, fullEquipmentSet, performance, strongSelection, size, true, true);
        }

        public Features(boolean criticalBorders, boolean compass, boolean effects, boolean equipment,
                        boolean offhand, boolean biomeTitle, boolean fullEquipmentSet) {
            this(criticalBorders, compass, effects, equipment, offhand, biomeTitle, fullEquipmentSet, false, false, 0);
        }

        public Features withCriticalBorders(boolean v) { return new Features(v, compass, effects, equipment, offhand, biomeTitle, fullEquipmentSet, performance, strongSelection, size, followWorld, damageDirection, map, spacing, equipmentLayout, worldEntry, heldDurability, clock, clock12h, deathScreen, chatStyle); }
        public Features withCompass(boolean v) { return new Features(criticalBorders, v, effects, equipment, offhand, biomeTitle, fullEquipmentSet, performance, strongSelection, size, followWorld, damageDirection, map, spacing, equipmentLayout, worldEntry, heldDurability, clock, clock12h, deathScreen, chatStyle); }
        public Features withEffects(boolean v) { return new Features(criticalBorders, compass, v, equipment, offhand, biomeTitle, fullEquipmentSet, performance, strongSelection, size, followWorld, damageDirection, map, spacing, equipmentLayout, worldEntry, heldDurability, clock, clock12h, deathScreen, chatStyle); }
        public Features withEquipment(boolean v) { return new Features(criticalBorders, compass, effects, v, offhand, biomeTitle, fullEquipmentSet, performance, strongSelection, size, followWorld, damageDirection, map, spacing, equipmentLayout, worldEntry, heldDurability, clock, clock12h, deathScreen, chatStyle); }
        public Features withOffhand(boolean v) { return new Features(criticalBorders, compass, effects, equipment, v, biomeTitle, fullEquipmentSet, performance, strongSelection, size, followWorld, damageDirection, map, spacing, equipmentLayout, worldEntry, heldDurability, clock, clock12h, deathScreen, chatStyle); }
        public Features withBiomeTitle(boolean v) { return new Features(criticalBorders, compass, effects, equipment, offhand, v, fullEquipmentSet, performance, strongSelection, size, followWorld, damageDirection, map, spacing, equipmentLayout, worldEntry, heldDurability, clock, clock12h, deathScreen, chatStyle); }
        public Features withFullEquipmentSet(boolean v) { return new Features(criticalBorders, compass, effects, equipment, offhand, biomeTitle, v, performance, strongSelection, size, followWorld, damageDirection, map, spacing, equipmentLayout, worldEntry, heldDurability, clock, clock12h, deathScreen, chatStyle); }
        public Features withPerformance(boolean v) { return new Features(criticalBorders, compass, effects, equipment, offhand, biomeTitle, fullEquipmentSet, v, strongSelection, size, followWorld, damageDirection, map, spacing, equipmentLayout, worldEntry, heldDurability, clock, clock12h, deathScreen, chatStyle); }
        public Features withStrongSelection(boolean v) { return new Features(criticalBorders, compass, effects, equipment, offhand, biomeTitle, fullEquipmentSet, performance, v, size, followWorld, damageDirection, map, spacing, equipmentLayout, worldEntry, heldDurability, clock, clock12h, deathScreen, chatStyle); }
        public Features withSize(int v) { return new Features(criticalBorders, compass, effects, equipment, offhand, biomeTitle, fullEquipmentSet, performance, strongSelection, v, followWorld, damageDirection, map, spacing, equipmentLayout, worldEntry, heldDurability, clock, clock12h, deathScreen, chatStyle); }
        public Features withFollowWorld(boolean v) { return new Features(criticalBorders, compass, effects, equipment, offhand, biomeTitle, fullEquipmentSet, performance, strongSelection, size, v, damageDirection, map, spacing, equipmentLayout, worldEntry, heldDurability, clock, clock12h, deathScreen, chatStyle); }
        public Features withDamageDirection(boolean v) { return new Features(criticalBorders, compass, effects, equipment, offhand, biomeTitle, fullEquipmentSet, performance, strongSelection, size, followWorld, v, map, spacing, equipmentLayout, worldEntry, heldDurability, clock, clock12h, deathScreen, chatStyle); }
        /** Minimap and waypoints (Settings > HUD). */
        public Features withMap(MapOptions v) { return new Features(criticalBorders, compass, effects, equipment, offhand, biomeTitle, fullEquipmentSet, performance, strongSelection, size, followWorld, damageDirection, v, spacing, equipmentLayout, worldEntry, heldDurability, clock, clock12h, deathScreen, chatStyle); }
        /** Hotbar spacing (Settings > HUD). */
        public Features withSpacing(HotbarLayout.Spacing v) { return new Features(criticalBorders, compass, effects, equipment, offhand, biomeTitle, fullEquipmentSet, performance, strongSelection, size, followWorld, damageDirection, map, v, equipmentLayout, worldEntry, heldDurability, clock, clock12h, deathScreen, chatStyle); }
        public Features withEquipmentLayout(HotbarLayout.EquipmentLayout v) { return new Features(criticalBorders, compass, effects, equipment, offhand, biomeTitle, fullEquipmentSet, performance, strongSelection, size, followWorld, damageDirection, map, spacing, v, worldEntry, heldDurability, clock, clock12h, deathScreen, chatStyle); }
        public Features withWorldEntry(WorldEntry v) { return new Features(criticalBorders, compass, effects, equipment, offhand, biomeTitle, fullEquipmentSet, performance, strongSelection, size, followWorld, damageDirection, map, spacing, equipmentLayout, v, heldDurability, clock, clock12h, deathScreen, chatStyle); }
        /** Settings > HUD > Held item durability. */
        public Features withHeldDurability(HeldDurability v) { return new Features(criticalBorders, compass, effects, equipment, offhand, biomeTitle, fullEquipmentSet, performance, strongSelection, size, followWorld, damageDirection, map, spacing, equipmentLayout, worldEntry, v, clock, clock12h, deathScreen, chatStyle); }
        /** Settings > HUD > Clock. */
        public Features withClock(Clock v) { return new Features(criticalBorders, compass, effects, equipment, offhand, biomeTitle, fullEquipmentSet, performance, strongSelection, size, followWorld, damageDirection, map, spacing, equipmentLayout, worldEntry, heldDurability, v, clock12h, deathScreen, chatStyle); }
        /** Settings > HUD > Clock format: true for 12-hour (AM/PM), false for 24-hour. */
        /** Settings > HUD > Death screen: Nocten's redrawn death screen, or the game's own. */
        public Features withDeathScreen(Skin v) { return new Features(criticalBorders, compass, effects, equipment, offhand, biomeTitle, fullEquipmentSet, performance, strongSelection, size, followWorld, damageDirection, map, spacing, equipmentLayout, worldEntry, heldDurability, clock, clock12h, v, chatStyle); }
        /** Settings > HUD > Chat style: Nocten's glass strips and input field, or the game's flat bars. */
        public Features withChatStyle(Skin v) { return new Features(criticalBorders, compass, effects, equipment, offhand, biomeTitle, fullEquipmentSet, performance, strongSelection, size, followWorld, damageDirection, map, spacing, equipmentLayout, worldEntry, heldDurability, clock, clock12h, deathScreen, v); }
        public Features withClock12h(boolean v) { return new Features(criticalBorders, compass, effects, equipment, offhand, biomeTitle, fullEquipmentSet, performance, strongSelection, size, followWorld, damageDirection, map, spacing, equipmentLayout, worldEntry, heldDurability, clock, v, deathScreen, chatStyle); }
    }

    /**
     * A complete set of HUD preferences. {@code style} is the theme as the Theme editor edits it; its base is always
     * {@code theme} (the preset it starts from).
     */
    public record Profile(Themes theme, LoreModel.Mode loreMode, double curvature, boolean reducedMotion,
                          boolean trackSeen, int seenCapacity, LoreModel.DurationPolicy loreDuration, Features features,
                          ThemeStyle style) {
        public Profile(Themes theme, LoreModel.Mode loreMode, double curvature, boolean reducedMotion,
                       boolean trackSeen, int seenCapacity, LoreModel.DurationPolicy loreDuration) {
            this(theme, loreMode, curvature, reducedMotion, trackSeen, seenCapacity, loreDuration, Features.DEFAULT, null);
        }

        public Profile(Themes theme, LoreModel.Mode loreMode, double curvature, boolean reducedMotion,
                       boolean trackSeen, int seenCapacity, LoreModel.DurationPolicy loreDuration, Features features) {
            this(theme, loreMode, curvature, reducedMotion, trackSeen, seenCapacity, loreDuration, features, null);
        }

        /** A preset: its colours, with the current material, shape, type and motion. */
        public Profile withTheme(Themes v) { return new Profile(v, loreMode, curvature, reducedMotion, trackSeen, seenCapacity, loreDuration, features, style.withBase(v)); }
        public Profile withStyle(ThemeStyle v) { return new Profile(v.base(), loreMode, curvature, reducedMotion, trackSeen, seenCapacity, loreDuration, features, v); }
        public Profile withLoreMode(LoreModel.Mode v) { return new Profile(theme, v, curvature, reducedMotion, trackSeen, seenCapacity, loreDuration, features, style); }
        public Profile withCurvature(double v) { return new Profile(theme, loreMode, v, reducedMotion, trackSeen, seenCapacity, loreDuration, features, style); }
        public Profile withReducedMotion(boolean v) { return new Profile(theme, loreMode, curvature, v, trackSeen, seenCapacity, loreDuration, features, style); }
        public Profile withTrackSeen(boolean v) { return new Profile(theme, loreMode, curvature, reducedMotion, v, seenCapacity, loreDuration, features, style); }
        public Profile withLoreDuration(LoreModel.DurationPolicy v) { return new Profile(theme, loreMode, curvature, reducedMotion, trackSeen, seenCapacity, v, features, style); }

        public Profile withFeatures(Features f) {
            return new Profile(theme, loreMode, curvature, reducedMotion, trackSeen, seenCapacity, loreDuration, f, style);
        }

        public Profile {
            if (features == null) features = Features.DEFAULT;
            Objects.requireNonNull(theme);
            Objects.requireNonNull(loreMode);
            Objects.requireNonNull(loreDuration);
            if (style == null) style = ThemeStyle.of(theme);
            else if (style.base() != theme) style = style.withBase(theme);
            int base = Math.clamp(loreDuration.baseMs(), 0, 60000);
            loreDuration = new LoreModel.DurationPolicy(base,
                    Math.clamp(loreDuration.perCharacterMs(), 0, 1000),
                    Math.clamp(loreDuration.maxMs(), base, 60000));
            curvature = HotbarLayout.clampCurvature(curvature);
            seenCapacity = Math.clamp(seenCapacity, 0, 4096);
        }

        /** The palette this profile draws with (the preset, or the custom colours derived from it). */
        public Themes.Colors colors() { return style.colors(); }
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

    // ---- preferences that belong to the player, not to a profile ----
    /**
     * Reduced motion, Red edges at low health, Death screen and Chat style are the player's, not a profile's: Shift
     * switches profiles on its own in a fight, and an accessibility choice (or the look of the death screen you see when
     * Combat is active) must never flip back with it. They are still stored in each profile (the file format is
     * unchanged, so older Nocten builds read it), but every change to one of them is copied to every profile
     * ({@link #shareGlobals}), and a file whose profiles disagree is unified when read ({@link #unifyGlobals}).
     */
    public static final String[] GLOBAL = {"reducedMotion", "criticalBorders", "deathScreen", "chatStyle"};
    private static final Object[] GLOBAL_DEFAULT = {false, true, Skin.NOCTEN, Skin.NOCTEN};

    private static Object global(Profile p, int i) {
        return switch (i) {
            case 0 -> p.reducedMotion();
            case 1 -> p.features().criticalBorders();
            case 2 -> p.features().deathScreen();
            default -> p.features().chatStyle();
        };
    }

    private static Profile withGlobal(Profile p, int i, Object v) {
        return switch (i) {
            case 0 -> p.withReducedMotion((Boolean) v);
            case 1 -> p.withFeatures(p.features().withCriticalBorders((Boolean) v));
            case 2 -> p.withFeatures(p.features().withDeathScreen((Skin) v));
            default -> p.withFeatures(p.features().withChatStyle((Skin) v));
        };
    }

    private Settings withEverywhere(int i, Object v) {
        Map<String, Profile> next = new HashMap<>(profiles);
        next.replaceAll((id, p) -> Objects.equals(global(p, i), v) ? p : withGlobal(p, i, v));
        return new Settings(activeProfile, next);
    }

    /**
     * {@code after} with every player-wide preference ({@link #GLOBAL}) that changed in any profile since {@code before}
     * copied to every profile. The active profile's change wins when two profiles changed the same preference differently.
     */
    public static Settings shareGlobals(Settings before, Settings after) {
        if (before == null || after == null) return after;
        Settings out = after;
        for (int i = 0; i < GLOBAL.length; i++) {
            Object changed = null;
            for (String id : ordered(after)) {
                Profile was = before.profiles().get(id), now = after.profiles().get(id);
                if (was == null || now == null) continue;
                Object v = global(now, i);
                if (!Objects.equals(global(was, i), v)) { changed = v; break; }
            }
            if (changed != null) out = out.withEverywhere(i, changed);
        }
        return out;
    }

    /**
     * Migration for files written while these preferences were per profile: where the profiles disagree, the choice the
     * player made (the value that is not the default) is kept for every profile, so no one loses Reduced motion, Vanilla
     * screens or switched-off red edges they had set in one profile.
     */
    public static Settings unifyGlobals(Settings s) {
        Settings out = s;
        for (int i = 0; i < GLOBAL.length; i++) {
            Object chosen = null;
            boolean differ = false;
            Object first = null;
            for (String id : ordered(s)) {
                Object v = global(s.profiles().get(id), i);
                if (first == null) first = v; else if (!first.equals(v)) differ = true;
                if (chosen == null && !GLOBAL_DEFAULT[i].equals(v)) chosen = v;
            }
            if (differ && chosen != null) out = out.withEverywhere(i, chosen);
        }
        return out;
    }

    /** The active profile first, then the others by id (a stable order for the rules above). */
    private static java.util.List<String> ordered(Settings s) {
        java.util.List<String> ids = new java.util.ArrayList<>(s.profiles().keySet());
        java.util.Collections.sort(ids);
        ids.remove(s.activeProfile());
        ids.add(0, s.activeProfile());
        return ids;
    }
    public Profile active() { return profiles.get(activeProfile); }

    /** True when any profile keeps the seen list: Shift may have switched away from it before the list is saved. */
    public boolean anyTracksSeen() { return profiles.values().stream().anyMatch(Profile::trackSeen); }

    public static Settings load(Path file) throws IOException {
        Properties data = new Properties();
        try (InputStream input = Files.newInputStream(file)) {
            data.load(input);
        } catch (java.nio.file.NoSuchFileException missing) {
            return defaults();
        } catch (IllegalArgumentException malformed) {
            throw new IOException("Malformed settings properties", malformed);
        }
        if (data.isEmpty()) return defaults();
        int version;
        String declared = data.getProperty("version");
        if (declared == null) {
            // No version: a file with profile.* keys is already v2; only a file of bare keys is the old v1 layout.
            boolean v2 = data.stringPropertyNames().stream().anyMatch(k -> k.startsWith("profile."));
            version = v2 ? VERSION : 1;
        } else {
            try {
                version = Integer.parseInt(declared.strip());
            } catch (NumberFormatException malformed) {
                throw new IOException("Malformed settings version", malformed);
            }
        }
        if (version == 1) migrateV1(data);
        else if (version > VERSION) throw new NewerVersionException("Settings file is version " + version + ", this Nocten reads up to " + VERSION);
        else if (version != VERSION) throw new IOException("Unsupported settings version: " + version);

        Map<String, Profile> profiles = new HashMap<>();
        for (String id : data.getProperty("profiles", EXPLORATION + "," + COMBAT).split(",")) {
            if (validId(id)) profiles.put(id, readProfile(data, id));
        }
        return unifyGlobals(new Settings(data.getProperty("activeProfile"), profiles));
    }

    /** The file was written by a newer Nocten: it is left alone and never overwritten. */
    public static final class NewerVersionException extends IOException {
        public NewerVersionException(String message) { super(message); }
    }

    /**
     * What {@link #loadGuarded} found. {@code readOnly} means the file must not be saved over (its data could not be
     * read, or it belongs to a newer Nocten); {@code backup} is the copy made of a damaged file, or null.
     */
    public record Loaded(Settings settings, boolean readOnly, Path backup, String error) {}

    /** Like {@link #load}, but a failure keeps the user's file: damaged files are copied to a timestamped backup, newer ones stay read-only. */
    public static Loaded loadGuarded(Path file) {
        try {
            return new Loaded(load(file), false, null, null);
        } catch (NewerVersionException newer) {
            return new Loaded(defaults(), true, null, newer.getMessage() + "; settings are not saved to protect that file");
        } catch (IOException | RuntimeException e) {
            Path bak = AtomicFiles.backupCopy(file);
            String why = "Could not read settings, using defaults: " + e.getMessage();
            return bak != null ? new Loaded(defaults(), false, bak, why + " (old file kept as " + bak.getFileName() + ")")
                    : new Loaded(defaults(), true, null, why + "; settings are not saved to protect the file");
        }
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
        Themes theme = enumValue(data, p + "theme", defaults.theme());
        return new Profile(theme,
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
                        bool(data, p + "fullEquipmentSet", defaults.features().fullEquipmentSet()),
                        bool(data, p + "performance", defaults.features().performance()),
                        bool(data, p + "strongSelection", defaults.features().strongSelection()),
                        integer(data, p + "size", defaults.features().size()),
                        bool(data, p + "followWorld", defaults.features().followWorld()),
                        bool(data, p + "damageDirection", defaults.features().damageDirection()),
                        readMap(data, p + "map.", defaults.features().map()),
                        enumValue(data, p + "hotbarSpacing", defaults.features().spacing()),
                        equipmentLayout(data, p, defaults.features().equipmentLayout()),
                        enumValue(data, p + "worldEntry", defaults.features().worldEntry()),
                        enumValue(data, p + "heldDurability", defaults.features().heldDurability()),
                        enumValue(data, p + "clock", defaults.features().clock()),
                        bool(data, p + "clock12h", defaults.features().clock12h()),
                        enumValue(data, p + "deathScreen", defaults.features().deathScreen()),
                        enumValue(data, p + "chatStyle", defaults.features().chatStyle())),
                ThemeStyle.read(data, p + "style.", theme));
    }

    /** Written with every file; the layout list it describes no longer holds Branch. */
    static final String LAYOUT_REVISION = "equipmentLayoutRevision";
    /** The retired Branch layout (a vine above the hotbar): a file that still names it gets the Ward. */
    static final String RETIRED_BRANCH = "BRANCH";

    private static HotbarLayout.EquipmentLayout equipmentLayout(Properties data, String p, HotbarLayout.EquipmentLayout fallback) {
        String raw = data.getProperty(p + "equipmentLayout");
        if (raw != null && raw.trim().equalsIgnoreCase(RETIRED_BRANCH)) return HotbarLayout.EquipmentLayout.WARD;
        return enumValue(data, p + "equipmentLayout", fallback);
    }

    public void save(Path file) throws IOException {
        Properties data = new Properties();
        data.setProperty("version", Integer.toString(VERSION));
        data.setProperty(LAYOUT_REVISION, "2");
        data.setProperty("activeProfile", activeProfile);
        data.setProperty("profiles", String.join(",", profiles.keySet().stream().sorted().toList()));
        profiles.forEach((id, profile) -> writeProfile(data, id, profile));

        AtomicFiles.write(file, ".nocten-", output -> { data.store(output, "Nocten local settings"); });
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
        data.setProperty(p + "performance", Boolean.toString(f.performance()));
        data.setProperty(p + "strongSelection", Boolean.toString(f.strongSelection()));
        data.setProperty(p + "size", Integer.toString(f.size()));
        data.setProperty(p + "followWorld", Boolean.toString(f.followWorld()));
        data.setProperty(p + "damageDirection", Boolean.toString(f.damageDirection()));
        data.setProperty(p + "worldEntry", f.worldEntry().name());
        data.setProperty(p + "heldDurability", f.heldDurability().name());
        data.setProperty(p + "clock", f.clock().name());
        data.setProperty(p + "clock12h", Boolean.toString(f.clock12h()));
        data.setProperty(p + "deathScreen", f.deathScreen().name());
        data.setProperty(p + "chatStyle", f.chatStyle().name());
        data.setProperty(p + "equipmentLayout", f.equipmentLayout().name());
        data.setProperty(p + "hotbarSpacing", f.spacing().name());
        MapOptions m = f.map();
        data.setProperty(p + "map.shown", Boolean.toString(m.shown()));
        data.setProperty(p + "map.square", Boolean.toString(m.square()));
        data.setProperty(p + "map.northUp", Boolean.toString(m.northUp()));
        data.setProperty(p + "map.zoom", Integer.toString(m.zoom()));
        data.setProperty(p + "map.worldMarkers", Boolean.toString(m.worldMarkers()));
        data.setProperty(p + "map.radar", Boolean.toString(m.radar()));
        data.setProperty(p + "map.caves", Boolean.toString(m.caves()));
        profile.style().write(data, p + "style.");
    }

    private static MapOptions readMap(Properties data, String p, MapOptions d) {
        return new MapOptions(bool(data, p + "shown", d.shown()), bool(data, p + "square", d.square()),
                bool(data, p + "northUp", d.northUp()), integer(data, p + "zoom", d.zoom()),
                bool(data, p + "worldMarkers", d.worldMarkers()), bool(data, p + "radar", d.radar()),
                bool(data, p + "caves", d.caves()));
    }

    private static final java.util.regex.Pattern VALID_ID = java.util.regex.Pattern.compile("[a-zA-Z0-9_-]{1,48}");
    private static boolean validId(String id) { return VALID_ID.matcher(id).matches(); }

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
