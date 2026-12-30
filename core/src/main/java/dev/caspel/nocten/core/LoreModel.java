package dev.caspel.nocten.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Immutable server content. Build presentation snapshots when content or display options change. */
public final class LoreModel {
    public enum Mode { COMPACT, EXPANDED, ORIGINAL, STRUCTURED, DISABLED }
    public enum Direction { LEFT, RIGHT }
    public enum Hint {
        NONE(""), ALT("Alt"), SCROLL("Scroll");
        private final String label;
        Hint(String label) { this.label = label; }
        public String text(int hidden) { return this == NONE ? "" : label + " · " + hidden + " more"; }
    }

    public record Segment(String text, int color, boolean bold, boolean italic) {
        public Segment {
            Objects.requireNonNull(text);
            color &= 0xFFFFFF;
        }
    }

    public record Line(List<Segment> segments) {
        public Line { segments = List.copyOf(segments); }

        public boolean blank() {
            for (int i = 0; i < segments.size(); i++)
                if (!segments.get(i).text().isBlank()) return false;
            return true;
        }

        /** In structured mode the renderer may align the two original styled segments as columns. */
        public boolean keyValue() {
            if (segments.size() != 2 || segments.get(1).text().isBlank()) return false;
            String key = segments.get(0).text().stripTrailing();
            int colon = key.indexOf(':');
            return colon > 0 && colon == key.length() - 1 && !key.substring(0, colon).isBlank();
        }
    }

    public record Row(Line line, boolean columns) {}

    /** Height covers lore rows and footer, in gu. */
    public record View(Segment name, List<Row> rows, boolean originalFont, Direction direction,
                       Hint hint, int hiddenLines, double height, int scrollOffset) {
        public View { rows = List.copyOf(rows); }
        public boolean visible() { return name != null; }
        public String footer() { return hint.text(hiddenLines); }
    }

    public record DurationPolicy(int baseMs, int perCharacterMs, int maxMs) {
        public static final DurationPolicy DEFAULT = new DurationPolicy(1200, 45, 4000);

        public DurationPolicy {
            if (baseMs < 0 || perCharacterMs < 0 || maxMs < baseMs)
                throw new IllegalArgumentException("Invalid lore duration");
        }

        public int milliseconds(long characters) {
            if (characters < 0) throw new IllegalArgumentException("Negative character count");
            if (perCharacterMs == 0) return baseMs;
            if (characters > (maxMs - baseMs) / perCharacterMs) return maxMs;
            return (int) (baseMs + characters * perCharacterMs);
        }
    }

    private static final double FOOTER_HEIGHT = 9;
    private static final double[] LINEAR = new double[256];
    static {
        for (int i = 0; i < LINEAR.length; i++) {
            double channel = i / 255.0;
            LINEAR[i] = channel <= .04045 ? channel / 12.92 : Math.pow((channel + .055) / 1.055, 2.4);
        }
    }

    private final Segment name;
    private final List<Line> lines;
    private final long contentHash;
    private final long characters;
    private final Line firstEnchantment;
    private final int enchantments;

    public LoreModel(Segment name, List<Line> lines) {
        this(name, lines, List.of());
    }

    private LoreModel(Segment name, List<Line> lines, List<String> enchantmentNames) {
        this.name = Objects.requireNonNull(name);
        this.lines = List.copyOf(lines);
        long hash = hashSegment(0xcbf29ce484222325L, name);
        long count = characters(name);
        hash = mix(hash, this.lines.size());
        for (Line line : this.lines) {
            hash = mix(hash, line.segments().size());
            for (Segment segment : line.segments()) {
                hash = hashSegment(hash, segment);
                count += characters(segment);
            }
        }
        // Match only visible, localized enchantments. Hidden components must stay hidden.
        var remaining = new ArrayList<>(enchantmentNames);
        Line first = null;
        for (Line line : this.lines) {
            if (remaining.isEmpty()) break;
            StringBuilder text = new StringBuilder();
            for (Segment segment : line.segments()) text.append(segment.text());
            if (remaining.remove(text.toString().strip()) && first == null) first = line;
        }
        firstEnchantment = first;
        enchantments = enchantmentNames.size() - remaining.size();
        contentHash = mix(hash, enchantments);
        characters = count;
    }

    public static LoreModel parse(Segment name, List<? extends List<Segment>> lines) {
        return new LoreModel(name, lines.stream().map(Line::new).toList());
    }

    public static LoreModel parse(Segment name, List<? extends List<Segment>> lines, List<String> enchantmentNames) {
        return new LoreModel(name, lines.stream().map(Line::new).toList(), enchantmentNames);
    }

    /** Only annotate the actual enchantment summary, never a changed stat or an attribute header. */
    public int moreEnchantments(List<Row> rows) {
        return !rows.isEmpty() && rows.getFirst().line() == firstEnchantment ? enchantments - 1 : 0;
    }

    private static boolean heading(Line line) {
        for (int i = line.segments().size() - 1; i >= 0; i--) {
            String text = line.segments().get(i).text().stripTrailing();
            if (!text.isEmpty()) return text.endsWith(":") || text.endsWith("：");
        }
        return true;
    }

    private static int characters(Segment segment) {
        return segment.text().codePointCount(0, segment.text().length());
    }

    private static long hashSegment(long hash, Segment segment) {
        hash = mix(hash, segment.text().length());
        for (int i = 0; i < segment.text().length(); i++) hash = mix(hash, segment.text().charAt(i));
        hash = mix(hash, segment.color());
        return mix(hash, (segment.bold() ? 1 : 0) | (segment.italic() ? 2 : 0));
    }

    private static long mix(long hash, int value) { return (hash ^ value) * 0x100000001b3L; }

    public Segment name() { return name; }
    public List<Line> lines() { return lines; }
    public long contentHash() { return contentHash; }
    public long characters() { return characters; }
    public int nameCharacters() { return characters(name); }

    public static Direction direction(int slot) {
        return HotbarLayout.index(slot) < 4 ? Direction.LEFT : Direction.RIGHT;
    }

    public static int maxHeight(int slot) {
        return HotbarLayout.index(slot) == 4 ? 76 : 236;
    }

    public View view(int slot, Mode mode, boolean combat, boolean alt, boolean nameOnly, int scroll) {
        Direction direction = direction(slot);
        boolean original = mode == Mode.ORIGINAL;
        if (mode == Mode.DISABLED || (mode == Mode.COMPACT && combat && !alt) || (nameOnly && !alt))
            return new View(mode == Mode.DISABLED ? null : name, List.of(), original, direction, Hint.NONE, 0, 0, 0);

        boolean compact = mode == Mode.COMPACT && !alt;
        List<Row> rows = new ArrayList<>();
        int hidden = 0;
        for (Line line : lines) {
            if (compact && heading(line)) continue;
            if (compact && rows.size() == 2) hidden++;
            else rows.add(new Row(line, mode == Mode.STRUCTURED && line.keyValue()));
        }
        if (compact && firstEnchantment != null && !rows.isEmpty() && rows.getFirst().line() != firstEnchantment) {
            rows.remove(new Row(firstEnchantment, false));
            rows.addFirst(new Row(firstEnchantment, false));
            if (rows.size() > 2) rows.removeLast();
        }
        Hint hint = hidden > 0 ? Hint.ALT : Hint.NONE;
        double lineHeight = original ? 10 : 10.2;
        double cap = maxHeight(slot);
        // Keep the last full page reachable without scrolling past its first row.
        int lastStart = rows.size();
        double tail = 0;
        while (lastStart > 0) {
            double next = tail + rowHeight(rows.get(lastStart - 1), lineHeight);
            if (next > cap) break;
            tail = next;
            lastStart--;
        }
        int start = alt ? Math.clamp(scroll, 0, lastStart) : 0;
        int end = start;
        double height = 0;
        while (end < rows.size()) {
            double next = height + rowHeight(rows.get(end), lineHeight);
            if (next > cap) break;
            height = next;
            end++;
        }
        if (end < rows.size()) {
            while (end > start && height + FOOTER_HEIGHT > cap)
                height -= rowHeight(rows.get(--end), lineHeight);
            for (int i = end; i < rows.size(); i++)
                if (!rows.get(i).line().blank()) hidden++;
            if (hidden > 0) hint = Hint.SCROLL;
        }
        return new View(name, rows.subList(start, end), original, direction, hint, hidden,
                height + (hint == Hint.NONE ? 0 : FOOTER_HEIGHT), start);
    }

    private static double rowHeight(Row row, double lineHeight) { return row.line().blank() ? 4.5 : lineHeight; }

    public static double luminance(int rgb) {
        return .2126 * LINEAR[rgb >>> 16 & 255] + .7152 * LINEAR[rgb >>> 8 & 255] + .0722 * LINEAR[rgb & 255];
    }

    public static double contrast(int foreground, int background) {
        double a = luminance(foreground), b = luminance(background);
        return (Math.max(a, b) + .05) / (Math.min(a, b) + .05);
    }

    public static int lift(int rgb, int background) {
        rgb &= 0xFFFFFF;
        double target = 5.2 * (luminance(background) + .05) - .05;
        if (contrast(rgb, background) >= 5.2) return rgb;
        if (target > 1) return 0xFFFFFF;
        int low = 0, high = 255;
        while (low < high) {
            int mid = (low + high) / 2;
            if (luminance(towardWhite(rgb, mid)) >= target) high = mid;
            else low = mid + 1;
        }
        return towardWhite(rgb, low);
    }

    private static int towardWhite(int rgb, int amount) {
        int r = rgb >>> 16, g = rgb >>> 8 & 255, b = rgb & 255;
        return (r + ((255 - r) * amount + 127) / 255) << 16
                | (g + ((255 - g) * amount + 127) / 255) << 8
                | (b + ((255 - b) * amount + 127) / 255);
    }
}
