package dev.caspel.nocten.core;

/**
 * HUD coordinates are in gu, with x relative to screen centre and y measured from the top.
 *
 * <p>{@code pitch} is the distance between two slots (Settings > HUD > Hotbar spacing). The design was drawn at
 * {@link #PITCH}; a wider pitch stretches the thread's curve, its length, the experience stroke and the side modules
 * horizontally by the same factor, so the arc keeps its shape and every slot sits on the curve at the same height
 * as before: the node, the knot and the rows above them do not move up or down.
 */
public record HotbarLayout(int height, double curvature, double pitch) {
    public static final int SLOT_COUNT = 9;
    /** The pitch of the approved design (Compact). */
    public static final int PITCH = 24;
    /** The thread's half-length at {@link #PITCH}. */
    public static final int THREAD_EXTENT = 150;
    /** Widest pitch accepted (Airy). */
    public static final double MAX_PITCH = 30;
    // Allow the gear row to shrink to 80% before narrowing the chosen hotbar pitch.
    private static final int SLOT_CLEARANCE = 20;
    static final double GROUP_HALF = 4 * PITCH + SLOT_CLEARANCE + 0.8 * Gear.WIDTH + 12;

    /** Hotbar spacing, a per-profile preference. Comfortable is the default. */
    public enum Spacing {
        COMPACT(24, "Compact"), COMFORTABLE(28, "Comfortable"), AIRY(30, "Airy");
        public final int pitch;
        public final String label;
        Spacing(int pitch, String label) { this.pitch = pitch; this.label = label; }
        public static final Spacing DEFAULT = COMFORTABLE;
    }

    public HotbarLayout(int height, double curvature) { this(height, curvature, PITCH); }

    public HotbarLayout {
        if (height <= 0) throw new IllegalArgumentException("Positive height required");
        curvature = clampCurvature(curvature);
        pitch = Double.isNaN(pitch) ? PITCH : Math.clamp(pitch, PITCH, MAX_PITCH);
    }

    /**
     * The layout for a screen {@code widthGu} wide: the chosen spacing, narrowed (never below Compact) when the
     * wider group would not fit between the screen's edges.
     */
    public static HotbarLayout fitted(int height, double curvature, Spacing spacing, double widthGu) {
        return new HotbarLayout(height, curvature, fitPitch(spacing == null ? Spacing.DEFAULT.pitch : spacing.pitch, widthGu));
    }

    /** The widest pitch up to {@code wanted} whose bottom group fits a screen {@code widthGu} wide. */
    public static double fitPitch(double wanted, double widthGu) {
        if (Double.isNaN(wanted) || Double.isNaN(widthGu)) return PITCH;
        double room = widthGu / 2 - GROUP_HALF; // slots 1 and 9 move out by 4 gu per gu of pitch
        return Math.clamp(Math.min(wanted, PITCH + room / 4), PITCH, MAX_PITCH);
    }

    static double clampCurvature(double curvature) {
        return Double.isNaN(curvature) ? 1 : Math.clamp(curvature, 0, 1.6);
    }

    public double unit() { return height / 360.0; }
    public double snap(double gu) { return Math.round(gu * unit()) / unit(); }

    /** Horizontal stretch against the design pitch (1 at Compact). */
    public double scale() { return pitch / PITCH; }
    /** How far slots 1 and 9 (and the modules beside them) moved outward against Compact. */
    public double spread() { return 4 * (pitch - PITCH); }
    /** Half-length of the thread. */
    public double threadExtent() { return THREAD_EXTENT * scale(); }
    /** The experience stroke runs from {@code -xpExtent()} to {@code +xpExtent()}. */
    public double xpExtent() { return 106 * scale(); }

    public double base(double x) {
        double q = x / (70 * scale());
        return 351 - 10 * curvature * (Math.sqrt(1 + q * q) - 1);
    }

    static int index(int slot) {
        return java.util.Objects.checkIndex(slot - 1, SLOT_COUNT);
    }

    /** A slot's x at the design pitch: the slot controller's springs work in these units. */
    public static int nominalX(int slot) { return (index(slot) - 4) * PITCH; }
    /** A nominal x (see {@link #nominalX}) at this layout's pitch. */
    public double fromNominal(double x) { return x * scale(); }
    public double slotX(int slot) { return (index(slot) - 4) * pitch; }
    public double slotY(int slot) { return base(slotX(slot)) - 14.5; }
    public double rowY(double x) { return base(x) - 35.5; }

    /** The hearts and food rows keep their 8-gu step; their centres move outward with the slots under them. */
    double rowShift() { return 56 * (scale() - 1); }
    public double heartX(int heart) { return -92 - rowShift() + 8 * java.util.Objects.checkIndex(heart, 10); }
    public double foodX(int food) { return 20 + rowShift() + 8 * java.util.Objects.checkIndex(food, 10); }
    /** Right edge for text that sits left of the hearts (the critical number, {@code 31 / 40}). */
    public double heartsLeft() { return heartX(0) - 8; }
    /** Where the first short-lived effect pill starts, right of the food row. */
    public double foodRight() { return foodX(9) + 12; }
    public double heartY(int heart) { return rowY(heartX(heart)); }
    public double absorptionY(int heart) { return heartY(heart) - 8; }
    public double foodY(int food) { return rowY(foodX(food)); }
    public double levelY() { return rowY(0); }
    public double levelBaselineY() { return levelY() + 3.6; }
    public enum EquipmentLayout {
        BRANCH("Branch"), THREAD("Thread"), SPLIT("Split"), SQUARE("Square"), RAIL("Rail"), HALO("Halo");

        public static final EquipmentLayout DEFAULT = BRANCH;
        public final String label;
        EquipmentLayout(String label) { this.label = label; }
        public EquipmentLayout next() { return values()[(ordinal() + 1) % values().length]; }
    }

    /** Armour slots run head to feet. The hand and score have their own sockets. */
    public record Socket(double x, double y) {}

    public record Gear(EquipmentLayout layout, double scale, java.util.List<Socket> sockets) {
        public static final int RADIUS = 10, HAND = 4, SCORE = 5;
        static final int STEP = 26, WIDTH = 2 * RADIUS + 5 * STEP;
        public boolean branching() {
            return layout == EquipmentLayout.BRANCH || (layout == EquipmentLayout.RAIL && at(SCORE).x() != at(HAND).x());
        }
        public Socket root() { return new Socket(at(SCORE).x(), at(HAND).y() + 20); }
        public Socket at(int id) { return sockets.get(id); }
    }

    public Gear gear(double widthGu) { return gear(widthGu, EquipmentLayout.DEFAULT, 15); }

    /** Reserve space for all six sockets even while Thread is showing just one warning. */
    public Gear gear(double widthGu, EquipmentLayout layout, int mask) {
        double room = Math.max(1, widthGu / 2 - 6);
        double edge = slotX(9) + SLOT_CLEARANCE;
        if (layout == EquipmentLayout.BRANCH && room >= edge + 48) {
            double trunk = slotX(1) - 38;
            double root = base(trunk);
            var nodes = new Socket[6];
            nodes[Gear.HAND] = new Socket(trunk - 19, root - 20);
            int rank = 0;
            for (int i = 3; i >= 0; i--) {
                nodes[i] = new Socket(trunk + (rank % 2 == 0 ? -19 : 19), root - 60 - 26 * rank);
                if ((mask & (1 << i)) != 0) rank++;
            }
            nodes[Gear.SCORE] = new Socket(trunk, root - 74 - 26 * rank);
            return new Gear(layout, 1, java.util.List.of(nodes));
        }
        int columns = switch (layout) {
            case THREAD -> 6;
            case SPLIT, SQUARE -> 3;
            case HALO -> 4;
            case BRANCH, RAIL -> 1;
        };
        double fit = Math.min(1, (room - edge) / (20 + Gear.STEP * (columns - 1)));
        // A left-edge rail ends above the status rows, even in portrait.
        if (fit < 0.7 || layout == EquipmentLayout.RAIL || layout == EquipmentLayout.BRANCH) {
            if (room >= 40) {
                double leaf = -room + 30;
                return new Gear(EquipmentLayout.RAIL, 1, java.util.List.of(
                        new Socket(leaf, 124), new Socket(leaf, 164), new Socket(leaf, 204),
                        new Socket(leaf, 244), new Socket(leaf, 284), new Socket(leaf - 19, 84)));
            }
            double k = Math.min(1, room / 14);
            double x = -room + 14 * k;
            return new Gear(EquipmentLayout.RAIL, k, java.util.List.of(
                    new Socket(x, 84), new Socket(x, 124), new Socket(x, 164), new Socket(x, 204),
                    new Socket(x, 284), new Socket(x, 244)));
        }
        double x = -edge - Gear.RADIUS * fit, step = Gear.STEP * fit;
        // Keep the bottom of a compact cluster clear of the rising thread.
        double y = base(x - 2 * step) - 14.5;
        Socket hand = hanging(x);
        return switch (layout) {
            case THREAD -> {
                var sockets = new Socket[6];
                sockets[Gear.HAND] = hand;
                int n = 0;
                for (int i = 3; i >= 0; i--) {
                    if ((mask & (1 << i)) != 0) n++;
                    sockets[i] = hanging(x - n * step);
                }
                sockets[Gear.SCORE] = hanging(x - (n + 1) * step);
                yield new Gear(layout, fit, java.util.List.of(sockets));
            }
            case SPLIT -> new Gear(layout, fit, java.util.List.of(
                    hanging(x - step), hand, hanging(-x), hanging(-x + step),
                    hanging(x - 2 * step), hanging(-x + 2 * step)));
            case SQUARE -> new Gear(layout, fit, java.util.List.of(
                    new Socket(x - 2 * step, y - 40 * fit), new Socket(x - step, y - 40 * fit),
                    new Socket(x - 2 * step, y), new Socket(x - step, y), hand,
                    new Socket(x, y - 40 * fit)));
            case HALO -> new Gear(layout, fit, java.util.List.of(
                    new Socket(x - 2 * step, y - 80 * fit), new Socket(x - 3 * step, y - 40 * fit),
                    new Socket(x - step, y - 40 * fit), new Socket(x - 2 * step, y),
                    hand, new Socket(x - 2 * step, y - 40 * fit)));
            case BRANCH, RAIL -> throw new AssertionError();
        };
    }

    private Socket hanging(double x) { return new Socket(x, base(x) - 14.5); }

    public double pennantBase(int slot, boolean absorption, boolean alt, boolean actionBar) {
        return base(slotX(slot)) - 46 - (absorption || alt ? 8 : 0) - (actionBar ? 17 : 0);
    }

    /**
     * Left edge of a span {@code width} wide centred on {@code centre}, kept between the margins of a screen
     * {@code screenW} wide. Never throws: a span wider than the room between the margins starts at the left margin.
     */
    public static double clampSpan(double centre, double width, double screenW, double margin) {
        double left = centre - width / 2, max = screenW - margin - width;
        if (!(max > margin) || !(left > margin)) return margin;
        return Math.min(max, left);
    }

    /** Integer sprite scale, budgeted separately from the continuous layout unit. */
    public int guiScale(int width) {
        return guiScale(width, height, 320, 344, 8);
    }

    public static int guiScale(int width, int height, int contentWidth, int contentHeight, int margin) {
        if (Math.min(Math.min(width, height), Math.min(contentWidth, contentHeight)) <= 0 || margin < 0)
            throw new IllegalArgumentException("Invalid scale bounds");
        long fit = Math.min(width / (contentWidth + 2L * margin), height / (contentHeight + 2L * margin));
        return (int) Math.max(1, fit);
    }
}
