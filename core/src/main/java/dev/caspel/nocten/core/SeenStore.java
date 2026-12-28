package dev.caspel.nocten.core;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/**
 * Persists {@link SeenItems} between sessions as a small properties file of hexadecimal content hashes.
 * Writes are atomic (temp file then move); reads tolerate a missing or damaged file and never grow past the capacity.
 */
public final class SeenStore {
    public static final int VERSION = 1;

    private SeenStore() {}

    public static long[] load(Path file, int capacity) throws IOException {
        Properties data = new Properties();
        try (InputStream in = Files.newInputStream(file)) {
            data.load(in);
        } catch (NoSuchFileException missing) {
            return new long[0];
        } catch (IllegalArgumentException malformed) {
            throw new IOException("Malformed seen-items file", malformed);
        }
        List<Long> out = new ArrayList<>();
        for (String part : data.getProperty("recent", "").split(",")) {
            if (out.size() >= capacity) break;
            String hex = part.strip();
            if (hex.isEmpty()) continue;
            try { out.add(Long.parseUnsignedLong(hex, 16)); } catch (NumberFormatException ignored) { /* skip damaged entry */ }
        }
        long[] result = new long[out.size()];
        for (int i = 0; i < result.length; i++) result[i] = out.get(i);
        return result;
    }

    public static void save(Path file, long[] recentFirst, int capacity) throws IOException {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(capacity, recentFirst.length); i++) {
            if (i > 0) sb.append(',');
            sb.append(Long.toHexString(recentFirst[i]));
        }
        Properties data = new Properties();
        data.setProperty("version", Integer.toString(VERSION));
        data.setProperty("recent", sb.toString());
        Path target = file.toAbsolutePath();
        Files.createDirectories(target.getParent());
        Path temp = Files.createTempFile(target.getParent(), ".nocten-seen-", ".tmp");
        try {
            try (OutputStream out = Files.newOutputStream(temp)) { data.store(out, "Nocten: items whose lore you have already read (content hashes only)"); }
            Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
    }
}
