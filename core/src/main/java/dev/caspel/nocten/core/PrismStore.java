package dev.caspel.nocten.core;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;

/**
 * Prism presets ("Everyday" in ui/07), the active one, and "Only on this server" choices (server address to preset),
 * stored in config/nocten-prism.properties and written atomically. Local only.
 */
public final class PrismStore {
    public static final String DEFAULT_NAME = "Everyday";
    public static final int MAX_PRESETS = 32;

    private final Map<String, PrismMix> presets = new LinkedHashMap<>();
    private final Map<String, String> servers = new LinkedHashMap<>();
    private String active = DEFAULT_NAME;

    public PrismStore() { presets.put(DEFAULT_NAME, PrismMix.empty(DEFAULT_NAME)); }

    public List<PrismMix> presets() { return List.copyOf(presets.values()); }
    public PrismMix active() { return presets.get(active); }
    public String activeName() { return active; }
    public PrismMix preset(String name) { return presets.get(name); }

    public void activate(String name) { if (presets.containsKey(name)) active = name; }

    /** Replaces (or adds) a preset by its name. */
    public void put(PrismMix mix) {
        if (!presets.containsKey(mix.name()) && presets.size() >= MAX_PRESETS) throw new IllegalStateException("Too many presets");
        presets.put(mix.name(), mix);
    }

    /** "Save as new": a copy of {@code mix} under the first free name "Mix 2", "Mix 3", ..., made active. */
    public PrismMix saveAsNew(PrismMix mix) {
        int n = 2;
        while (presets.containsKey("Mix " + n)) n++;
        PrismMix copy = mix.named("Mix " + n);
        put(copy);
        active = copy.name();
        return copy;
    }

    /**
     * The mix in effect on {@code server} (null: single player or the menus): the preset fixed for that server, or the
     * active preset. Leaving a server with its own mix therefore gives the active preset back.
     */
    public PrismMix effective(String server) {
        String fixed = server(server);
        PrismMix m = fixed == null ? null : presets.get(fixed);
        return m != null ? m : active();
    }

    /** Removes a preset (never the last one); the active preset and server choices that named it fall back. */
    public boolean remove(String name) {
        if (presets.size() <= 1 || !presets.containsKey(name)) return false;
        presets.remove(name);
        if (name.equals(active)) active = presets.keySet().iterator().next();
        servers.values().removeIf(name::equals);
        return true;
    }

    /** The preset fixed for a server address, or null. */
    public String server(String address) { return address == null ? null : servers.get(address.toLowerCase(Locale.ROOT)); }

    public void server(String address, String presetOrNull) {
        String key = address.toLowerCase(Locale.ROOT);
        if (presetOrNull == null) servers.remove(key); else servers.put(key, presetOrNull);
    }

    public static PrismStore load(Path file) throws IOException {
        PrismStore s = new PrismStore();
        Properties p = new Properties();
        try (InputStream in = Files.newInputStream(file)) {
            p.load(in);
        } catch (NoSuchFileException missing) {
            return s;
        } catch (IllegalArgumentException malformed) {
            throw new IOException("Malformed Prism file", malformed);
        }
        for (int i = 0; i < MAX_PRESETS; i++) {
            String name = p.getProperty("preset." + i + ".name");
            if (name == null || name.isBlank()) continue;
            String k = "preset." + i + ".";
            Map<PrismMix.Kind, String> choices = new EnumMap<>(PrismMix.Kind.class);
            for (PrismMix.Kind kind : PrismMix.Kind.values()) {
                String v = p.getProperty(k + "kind." + kind.name().toLowerCase(Locale.ROOT));
                if (v != null && !v.isBlank()) choices.put(kind, v.strip());
            }
            s.presets.put(name.strip(), new PrismMix(name, list(p.getProperty(k + "out")), list(p.getProperty(k + "in")),
                    list(p.getProperty(k + "order")), choices));
        }
        s.presets.putIfAbsent(DEFAULT_NAME, PrismMix.empty(DEFAULT_NAME));
        s.activate(p.getProperty("active", DEFAULT_NAME).strip());
        for (int i = 0; i < 500; i++) {
            String v = p.getProperty("server." + i);
            if (v == null) break;
            int eq = v.lastIndexOf('=');
            if (eq > 0 && s.presets.containsKey(v.substring(eq + 1))) s.servers.put(v.substring(0, eq), v.substring(eq + 1));
        }
        return s;
    }

    public void save(Path file) throws IOException {
        Properties p = new Properties();
        p.setProperty("version", "1");
        p.setProperty("active", active);
        int i = 0;
        for (PrismMix m : presets.values()) {
            String k = "preset." + i++ + ".";
            p.setProperty(k + "name", m.name());
            p.setProperty(k + "out", String.join("|", m.out()));
            p.setProperty(k + "in", String.join("|", m.in()));
            p.setProperty(k + "order", String.join("|", m.order()));
            m.choices().forEach((kind, id) -> p.setProperty(k + "kind." + kind.name().toLowerCase(Locale.ROOT), id));
        }
        int j = 0;
        for (var e : servers.entrySet()) p.setProperty("server." + j++, e.getKey() + "=" + e.getValue());
        Path target = file.toAbsolutePath();
        Files.createDirectories(target.getParent());
        Path temp = Files.createTempFile(target.getParent(), ".nocten-prism-", ".tmp");
        try {
            try (OutputStream out = Files.newOutputStream(temp)) { p.store(out, "Nocten Prism presets (local only; your pack list is never edited)"); }
            Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private static List<String> list(String v) {
        if (v == null || v.isBlank()) return List.of();
        List<String> out = new ArrayList<>();
        for (String s : Arrays.asList(v.split("\\|"))) if (!s.isBlank()) out.add(s.strip());
        return out;
    }
}
