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
    /** Index zero is nearest the offhand. The points crest follows the last visible piece. */
    public record Gear(double offhandX, double y, double scale) {
        public static final int RADIUS = 10, STEP = 26, HAND_STEP = 34;
        static final int WIDTH = 2 * RADIUS + HAND_STEP + 4 * STEP;

        public double equipmentX(int index) { return offhandX - (HAND_STEP + STEP * index) * scale; }
    }

    public Gear gear(double widthGu) {
        double room = widthGu / 2 - 6;
        double right = slotX(1) - SLOT_CLEARANCE;
        // Reserve the entire set even when only one warning is visible.
        double fit = Math.min(1, (room + right) / Gear.WIDTH);
        if (fit < 0.7) {
            // Portrait windows: move together above the status rows, clear of the selected slot.
            fit = Math.clamp(2 * room / Gear.WIDTH, 0.01, 1);
            return new Gear(-room + (Gear.WIDTH - Gear.RADIUS) * fit, 248, fit);
        }
        // The thread is highest at its ends. Clear even the largest node (17 gu below centre).
        return new Gear(right - Gear.RADIUS * fit, base(-threadExtent()) - 22, fit);
    }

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
