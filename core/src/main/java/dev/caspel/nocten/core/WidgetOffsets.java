package dev.caspel.nocten.core;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;

/**
 * Per-widget offsets in gu from each widget's default position, edited by the Studio.
 * Values are clamped to +-LIMIT and optionally snapped to a grid. History is bounded.
 */
public final class WidgetOffsets {
    public static final double LIMIT = 240;
    public static final int HISTORY = 64;

    public record Offset(double dx, double dy) {
        public static final Offset ZERO = new Offset(0, 0);
    }

    private final Map<String, Offset> offsets = new HashMap<>();
    private final ArrayDeque<Map<String, Offset>> undo = new ArrayDeque<>();
    private final ArrayDeque<Map<String, Offset>> redo = new ArrayDeque<>();
    /** The state before the open group (a drag, a burst of nudges), or null when no group is open. */
    private Map<String, Offset> group;

    public Offset get(String id) { return offsets.getOrDefault(id, Offset.ZERO); }

    /** Sets an offset. A grid above zero snaps both axes. Returns false when nothing changed. */
    public boolean set(String id, double dx, double dy, double grid) {
        Offset next = new Offset(clamp(snap(dx, grid)), clamp(snap(dy, grid)));
        if (get(id).equals(next)) return false;
        push();
        if (next.equals(Offset.ZERO)) offsets.remove(id); else offsets.put(id, next);
        return true;
    }

    public boolean reset(String id) { return set(id, 0, 0, 0); }

    /** A copy of every offset, for an editor's draft (HUD Studio keeps the state it opened with). */
    public Map<String, Offset> snapshot() { return Map.copyOf(offsets); }

    /** Whether the offsets differ from a {@link #snapshot}. */
    public boolean differs(Map<String, Offset> snapshot) { return !offsets.equals(snapshot); }

    /**
     * Puts a {@link #snapshot} back (Discard): the offsets become exactly that state and the history is dropped, since
     * the edits it recorded are gone. An open group is dropped too.
     */
    public void restore(Map<String, Offset> snapshot) {
        group = null;
        offsets.clear();
        for (var e : snapshot.entrySet()) if (!e.getValue().equals(Offset.ZERO)) offsets.put(e.getKey(), e.getValue());
        undo.clear();
        redo.clear();
    }

    public void resetAll() {
        if (offsets.isEmpty()) return;
        push();
        offsets.clear();
    }

    /**
     * Starts a group: every change until {@link #commitGroup()} becomes one undo step (one drag from press to release,
     * one burst of arrow-key nudges). Starting a group while one is open keeps the open one.
     */
    public void beginGroup() {
        if (group == null) group = copy();
    }

    /** Ends the open group: one history entry if anything changed. Returns true when an entry was recorded. */
    public boolean commitGroup() {
        if (group == null) return false;
        Map<String, Offset> before = group;
        group = null;
        if (before.equals(offsets)) return false;
        record(before);
        return true;
    }

    public boolean inGroup() { return group != null; }

    public boolean undo() {
        commitGroup();
        if (undo.isEmpty()) return false;
        redo.push(copy());
        replace(undo.pop());
        return true;
    }

    public boolean redo() {
        commitGroup();
        if (redo.isEmpty()) return false;
        undo.push(copy());
        replace(redo.pop());
        return true;
    }

    private void push() {
        if (group == null) record(copy());
    }

    private void record(Map<String, Offset> before) {
        undo.push(before);
        while (undo.size() > HISTORY) undo.removeLast();
        redo.clear();
    }

    private Map<String, Offset> copy() { return new HashMap<>(offsets); }
    private void replace(Map<String, Offset> state) { offsets.clear(); offsets.putAll(state); }
    private static double clamp(double v) { return Math.clamp(v, -LIMIT, LIMIT); }
    private static double snap(double v, double grid) { return grid > 0 ? Math.round(v / grid) * grid : v; }

    public static WidgetOffsets load(Path file) throws IOException {
        WidgetOffsets result = new WidgetOffsets();
        Properties data = new Properties();
        try (InputStream in = Files.newInputStream(file)) {
            data.load(in);
        } catch (java.nio.file.NoSuchFileException missing) {
            return result;
        } catch (IllegalArgumentException malformed) {
            throw new IOException("Malformed layout file", malformed);
        }
        for (String key : data.stringPropertyNames()) {
            if (!key.startsWith("widget.")) continue;
            String[] parts = data.getProperty(key).split(",");
            try {
                if (parts.length == 2) {
                    double dx = Double.parseDouble(parts[0].strip()), dy = Double.parseDouble(parts[1].strip());
                    if (Double.isFinite(dx) && Double.isFinite(dy))
                        result.offsets.put(key.substring(7), new Offset(clamp(dx), clamp(dy)));
                }
            } catch (NumberFormatException ignored) { /* skip a bad entry, keep the rest */ }
        }
        return result;
    }

    public void save(Path file) throws IOException {
        Properties data = new Properties();
        data.setProperty("version", "1");
        offsets.forEach((id, o) -> data.setProperty("widget." + id, o.dx() + "," + o.dy()));
        AtomicFiles.write(file, ".nocten-", out -> { data.store(out, "Nocten HUD layout"); });
    }
}
