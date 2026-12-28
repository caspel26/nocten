package dev.caspel.nocten.core;

/** HUD coordinates are in gu, with x relative to screen centre and y measured from the top. */
public record HotbarLayout(int height, double curvature) {
    public static final int SLOT_COUNT = 9;
    public static final int PITCH = 24;
    public static final int THREAD_EXTENT = 150;

    public HotbarLayout {
        if (height <= 0) throw new IllegalArgumentException("Positive height required");
        curvature = clampCurvature(curvature);
    }

    static double clampCurvature(double curvature) {
        return Double.isNaN(curvature) ? 1 : Math.clamp(curvature, 0, 1.6);
    }

    public double unit() { return height / 360.0; }
    public double snap(double gu) { return Math.round(gu * unit()) / unit(); }

    public double base(double x) {
        double q = x / 70;
        return 351 - 10 * curvature * (Math.sqrt(1 + q * q) - 1);
    }

    static int index(int slot) {
        return java.util.Objects.checkIndex(slot - 1, SLOT_COUNT);
    }

    public static int slotX(int slot) { return (index(slot) - 4) * PITCH; }
    public double slotY(int slot) { return base(slotX(slot)) - 14.5; }
    public double rowY(double x) { return base(x) - 35.5; }
    public static int heartX(int heart) { return -92 + 8 * java.util.Objects.checkIndex(heart, 10); }
    public static int foodX(int food) { return 20 + 8 * java.util.Objects.checkIndex(food, 10); }
    public double heartY(int heart) { return rowY(heartX(heart)); }
    public double absorptionY(int heart) { return heartY(heart) - 8; }
    public double foodY(int food) { return rowY(foodX(food)); }
    public double levelY() { return rowY(0); }
    public double levelBaselineY() { return levelY() + 3.6; }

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
