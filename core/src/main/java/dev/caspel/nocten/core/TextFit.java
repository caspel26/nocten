package dev.caspel.nocten.core;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToDoubleBiFunction;
import java.util.function.ToDoubleFunction;

/**
 * Fits text into a width, ending it with an ellipsis. The width of a string comes from the caller (the renderer's
 * font), so this stays independent of Minecraft. Used for pennants, which must never be wider than the screen.
 */
public final class TextFit {
    public static final String ELLIPSIS = "…";

    private TextFit() {}

    /** {@code s} itself when it fits, otherwise its longest prefix that fits with "…" appended; "" if not even "…" fits. */
    public static String clip(String s, double maxW, ToDoubleFunction<String> width) {
        if (width.applyAsDouble(s) <= maxW) return s;
        if (width.applyAsDouble(ELLIPSIS) > maxW) return "";
        int lo = 0, hi = s.length(); // longest prefix length that fits with the ellipsis, by bisection
        while (lo < hi) {
            int mid = (lo + hi + 1) >>> 1;
            if (width.applyAsDouble(prefix(s, mid) + ELLIPSIS) <= maxW) lo = mid; else hi = mid - 1;
        }
        return prefix(s, lo).stripTrailing() + ELLIPSIS;
    }

    /** Never splits a surrogate pair. */
    private static String prefix(String s, int n) {
        if (n > 0 && n < s.length() && Character.isHighSurrogate(s.charAt(n - 1))) n--;
        return s.substring(0, n);
    }

    /** Total width of a lore line, segment by segment. */
    public static double width(LoreModel.Line line, ToDoubleBiFunction<LoreModel.Segment, String> width) {
        double w = 0;
        for (LoreModel.Segment s : line.segments()) w += width.applyAsDouble(s, s.text());
        return w;
    }

    /**
     * A lore line cut to {@code maxW}: whole segments while they fit, the segment that crosses the edge clipped with
     * "…" (in its own colour), the rest dropped. Returns the line itself when it fits and null when nothing fits.
     */
    public static LoreModel.Line clip(LoreModel.Line line, double maxW, ToDoubleBiFunction<LoreModel.Segment, String> width) {
        if (width(line, width) <= maxW) return line;
        List<LoreModel.Segment> out = new ArrayList<>();
        double used = 0;
        for (LoreModel.Segment s : line.segments()) {
            double w = width.applyAsDouble(s, s.text());
            if (used + w + width.applyAsDouble(s, ELLIPSIS) <= maxW) { out.add(s); used += w; continue; }
            String cut = clip(s.text(), maxW - used, t -> width.applyAsDouble(s, t));
            if (!cut.isEmpty()) out.add(new LoreModel.Segment(cut, s.color(), s.bold(), s.italic()));
            else if (!out.isEmpty()) { // no room for "…" in this segment's style: the previous one, kept with room for it, ends with it
                LoreModel.Segment last = out.remove(out.size() - 1);
                out.add(new LoreModel.Segment(last.text().stripTrailing() + ELLIPSIS, last.color(), last.bold(), last.italic()));
            }
            break;
        }
        return out.isEmpty() ? null : new LoreModel.Line(out);
    }
}
