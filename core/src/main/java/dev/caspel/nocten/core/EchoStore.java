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
 * Echo's file (config/nocten-echo.properties): the local session history, newest first. Sessions have optional server address and profile alongside
 * {@code s.N.label}, {@code s.N.start} and {@code s.N.end} (epoch ms), so a server name may hold any character,
 * '|' included. Files of the first format, {@code s.N=label|start|end}, still load: the two times are taken from
 * the right, so a '|' inside the name is kept. Entries that do not parse, or whose times are impossible, are dropped;
 * the rest load.
 */
public final class EchoStore {
    public static final int CAPACITY = 50;

    private EchoStore() {}

    public static List<EchoSessions.Session> load(Path file) throws IOException {
        Properties p = new Properties();
        try (InputStream in = Files.newInputStream(file)) {
            p.load(in);
        } catch (NoSuchFileException missing) {
            return new ArrayList<>();
        } catch (IllegalArgumentException malformed) {
            throw new IOException("Malformed Echo file", malformed);
        }
        return parse(p);
    }

    /** The sessions in {@code p}, newest first, at most {@link #CAPACITY}; bad entries are skipped, not fatal. */
    public static List<EchoSessions.Session> parse(Properties p) {
        List<EchoSessions.Session> out = new ArrayList<>();
        for (int i = 0; i < CAPACITY; i++) {
            EchoSessions.Session s = entry(p, i);
            if (s != null) out.add(s);
        }
        return out;
    }

    private static EchoSessions.Session entry(Properties p, int i) {
        String label = p.getProperty("s." + i + ".label"), start = p.getProperty("s." + i + ".start"), end = p.getProperty("s." + i + ".end");
        if (label == null) { // the first format: label|start|end, times taken from the right
            String v = p.getProperty("s." + i);
            if (v == null) return null;
            int b = v.lastIndexOf('|'), a = b <= 0 ? -1 : v.lastIndexOf('|', b - 1);
            if (a < 0) return null;
            label = v.substring(0, a);
            start = v.substring(a + 1, b);
            end = v.substring(b + 1);
        }
        if (start == null || end == null) return null;
        try {
            return new EchoSessions.Session(label, Long.parseLong(start.strip()), Long.parseLong(end.strip()),
                    p.getProperty("s." + i + ".address"), p.getProperty("s." + i + ".profile"));
        } catch (IllegalArgumentException bad) { // NumberFormatException, or end before start / negative
            return null;
        }
    }

    public static Properties format(List<EchoSessions.Session> sessions) {
        Properties p = new Properties();
        p.setProperty("version", "2");
        for (int i = 0; i < Math.min(CAPACITY, sessions.size()); i++) {
            EchoSessions.Session s = sessions.get(i);
            p.setProperty("s." + i + ".label", s.label());
            if (s.address() != null) p.setProperty("s." + i + ".address", s.address());
            if (s.profile() != null) p.setProperty("s." + i + ".profile", s.profile());
            p.setProperty("s." + i + ".start", Long.toString(s.startedAt()));
            p.setProperty("s." + i + ".end", Long.toString(s.endedAt()));
        }
        return p;
    }

    /** Written atomically: a crash while saving keeps the previous file. */
    public static void save(Path file, List<EchoSessions.Session> sessions) throws IOException {
        AtomicFiles.write(file, ".nocten-", out -> { format(sessions).store(out, "Nocten Echo: local sessions"); });
    }
}
