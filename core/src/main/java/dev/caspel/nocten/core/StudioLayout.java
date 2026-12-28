package dev.caspel.nocten.core;

import java.util.ArrayDeque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Layout editor state. Widget offsets are relative to the selected anchor within the safe area. */
public final class StudioLayout {
    public enum Anchor {
        TOP_LEFT(0, 0), TOP(.5, 0), TOP_RIGHT(1, 0),
        LEFT(0, .5), CENTER(.5, .5), RIGHT(1, .5),
        BOTTOM_LEFT(0, 1), BOTTOM(.5, 1), BOTTOM_RIGHT(1, 1);

        private final double x;
        private final double y;

        Anchor(double x, double y) {
            this.x = x;
            this.y = y;
        }
    }

    public record Rect(double x, double y, double width, double height) {
        public Rect {
            if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(width)
                    || !Double.isFinite(height) || width <= 0 || height <= 0
                    || !Double.isFinite(x + width) || !Double.isFinite(y + height))
                throw new IllegalArgumentException("Invalid rectangle");
        }

        public double right() { return x + width; }
        public double bottom() { return y + height; }

        public boolean overlaps(Rect other) {
            return x < other.right() && right() > other.x && y < other.bottom() && bottom() > other.y;
        }
    }

    public record Widget(String id, Anchor anchor, double offsetX, double offsetY, double width, double height) {
        public Widget {
            if (Objects.requireNonNull(id).isBlank()) throw new IllegalArgumentException("Empty widget ID");
            Objects.requireNonNull(anchor);
            new Rect(offsetX, offsetY, width, height);
        }

        public Rect bounds(Rect safeArea) {
            return new Rect(safeArea.x() + anchor.x * (safeArea.width() - width) + offsetX,
                    safeArea.y() + anchor.y * (safeArea.height() - height) + offsetY, width, height);
        }
    }

    public record Guides(List<Double> vertical, List<Double> horizontal) {
        public Guides {
            vertical = List.copyOf(vertical);
            horizontal = List.copyOf(horizontal);
        }
    }

    public record Preset(String name, List<Widget> widgets) {
        public Preset {
            Objects.requireNonNull(name);
            widgets = List.copyOf(widgets);
        }
    }

    private final Rect safeArea;
    private final List<Rect> reserved;
    private final int historyLimit;
    private final ArrayDeque<Map<String, Widget>> undo = new ArrayDeque<>();
    private final ArrayDeque<Map<String, Widget>> redo = new ArrayDeque<>();
    private Map<String, Widget> widgets = Map.of();

    public StudioLayout(Rect safeArea, List<Rect> reserved, int historyLimit) {
        this.safeArea = Objects.requireNonNull(safeArea);
        this.reserved = List.copyOf(reserved);
        if (historyLimit < 0) throw new IllegalArgumentException("Negative history limit");
        this.historyLimit = historyLimit;
    }

    public Rect safeArea() { return safeArea; }
    public List<Rect> reserved() { return reserved; }
    public Map<String, Widget> widgets() { return widgets; }
    public Preset preset(String name) { return new Preset(name, List.copyOf(widgets.values())); }

    public Guides guides() {
        return new Guides(List.of(safeArea.x(), safeArea.x() + safeArea.width() / 2, safeArea.right()),
                List.of(safeArea.y(), safeArea.y() + safeArea.height() / 2, safeArea.bottom()));
    }

    public boolean put(Widget widget, double snapDistance) {
        Widget fitted = fit(widget, snapDistance);
        if (fitted == null) return false;
        Map<String, Widget> next = new LinkedHashMap<>(widgets);
        next.put(fitted.id(), fitted);
        apply(next);
        return true;
    }

    public boolean remove(String id) {
        if (!widgets.containsKey(id)) return false;
        Map<String, Widget> next = new LinkedHashMap<>(widgets);
        next.remove(id);
        apply(next);
        return true;
    }

    /** Applies a preset as a single edit, or leaves the layout intact if any widget cannot fit. */
    public boolean applyPreset(Preset preset) {
        Map<String, Widget> next = new LinkedHashMap<>();
        for (Widget widget : preset.widgets()) {
            Widget fitted = fit(widget, 0);
            if (fitted == null || next.putIfAbsent(fitted.id(), fitted) != null) return false;
        }
        apply(next);
        return true;
    }

    private Widget fit(Widget widget, double snapDistance) {
        if (!Double.isFinite(snapDistance) || snapDistance < 0)
            throw new IllegalArgumentException("Invalid snap distance");
        Rect original = widget.bounds(safeArea);
        double width = Math.min(original.width(), safeArea.width());
        double height = Math.min(original.height(), safeArea.height());
        double x = Math.clamp(original.x(), safeArea.x(), safeArea.right() - width);
        double y = Math.clamp(original.y(), safeArea.y(), safeArea.bottom() - height);
        if (snapDistance > 0) {
            Guides guides = guides();
            x = Math.clamp(snap(x, width, guides.vertical(), snapDistance), safeArea.x(), safeArea.right() - width);
            y = Math.clamp(snap(y, height, guides.horizontal(), snapDistance), safeArea.y(), safeArea.bottom() - height);
        }
        Rect bounds = new Rect(x, y, width, height);
        for (Rect exclusion : reserved)
            if (bounds.overlaps(exclusion)) return null;
        Anchor anchor = widget.anchor();
        return new Widget(widget.id(), anchor, x - (safeArea.x() + anchor.x * (safeArea.width() - width)),
                y - (safeArea.y() + anchor.y * (safeArea.height() - height)), width, height);
    }

    private static double snap(double start, double size, List<Double> guides, double threshold) {
        double best = threshold;
        double result = start;
        for (double guide : guides) {
            for (int edge = 0; edge <= 2; edge++) {
                double candidate = guide - size * edge / 2;
                double distance = Math.abs(candidate - start);
                if (distance <= best) {
                    best = distance;
                    result = candidate;
                }
            }
        }
        return result;
    }

    private void apply(Map<String, Widget> next) {
        if (widgets.equals(next)) return;
        if (historyLimit > 0) {
            if (undo.size() == historyLimit) undo.removeLast();
            undo.push(widgets);
        }
        redo.clear();
        widgets = java.util.Collections.unmodifiableMap(next);
    }

    public boolean undo() {
        if (undo.isEmpty()) return false;
        redo.push(widgets);
        widgets = undo.pop();
        return true;
    }

    public boolean redo() {
        if (redo.isEmpty()) return false;
        undo.push(widgets);
        widgets = redo.pop();
        return true;
    }
}
