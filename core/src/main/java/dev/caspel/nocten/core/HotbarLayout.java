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
        WARD("Ward"), THREAD("Thread"), SPLIT("Split"), SQUARE("Square"), RAIL("Rail"), HALO("Halo");

        public static final EquipmentLayout DEFAULT = WARD;
        public final String label;
        EquipmentLayout(String label) { this.label = label; }
        public EquipmentLayout next() { return values()[(ordinal() + 1) % values().length]; }
    }

    /** Armour slots run head to feet. The hand and score have their own sockets. */
    public record Socket(double x, double y) {}

    public record Gear(EquipmentLayout layout, double scale, java.util.List<Socket> sockets) {
        public static final int RADIUS = 10, HAND = 4, SCORE = 5;
        /**
         * The Ward: one diamond of half-diagonal {@code WARD_R} whose four edges are the armour gauges, and the
         * offhand medallion of radius {@code MEDALLION_R} on the other flank.
         */
        public static final double WARD_R = 12, MEDALLION_R = 11;
        static final int STEP = 26, WIDTH = 2 * RADIUS + 5 * STEP;
        public Socket at(int id) { return sockets.get(id); }
    }

    public Gear gear(double widthGu) { return gear(widthGu, EquipmentLayout.DEFAULT, 15); }

    public Gear gear(double widthGu, EquipmentLayout layout, int mask) { return gear(widthGu, layout, mask, false); }

    /** How far the Ward and the medallion sit from the centre: 1.5 pitches outside slots 1 and 9. */
    public double wardX() { return slotX(1) - 1.5 * pitch; }

    /**
     * The Ward layout. Sockets 0..3 (the armour) and the score are the Ward's centre; the hand is the medallion's
     * centre. Both rest their bottom on the thread ({@code base(x)}), 1.5 pitches outside the end slots: the Ward
     * outside slot 1, the medallion outside slot 9 ({@code leftHanded} mirrors them, as the game's Main Hand setting
     * does). On a screen too narrow for that, both stand at the screen's edges above the status rows instead.
     */
    public Gear ward(double widthGu, boolean leftHanded) {
        double room = Math.max(1, widthGu / 2 - 6);
        double r = Gear.WARD_R, m = Gear.MEDALLION_R;
        double side = leftHanded ? -1 : 1;
        double xw = wardX(), xm = -wardX();
        // the Ward never comes nearer than 10 gu to slot 1's item; it moves in only as far as that allows
        double inner = slotX(1) - 8 - 10;
        if (-xw + r > room) xw = -(room - r);
        if (xm + m > room) xm = room - m;
        Socket ward, hand;
        if (xw + r <= inner && xm - m >= -inner) {
            ward = new Socket(side * xw, base(xw) - r);
            hand = new Socket(side * xm, base(xm) - m);
        } else {
            // narrow: both stand at the edges, above the hearts and food rows
            double y = rowY(slotX(1)) - 34;
            double x = Math.max(r, room - r);
            ward = new Socket(-side * x, y);
            hand = new Socket(side * Math.max(m, room - m), y + r - m);
        }
        return new Gear(EquipmentLayout.WARD, 1, java.util.List.of(ward, ward, ward, ward, hand, ward));
    }

    /** The gap between the Ward and its detail card at Compact (it widens with the spacing), and the card's screen margin. */
    public static final double DETAIL_GAP = 4, DETAIL_MARGIN = 4;

    /** Where the Ward's detail card opens (see {@link #wardDetailPlace}). */
    public enum DetailPlace { OUTSIDE, INSIDE, ABOVE }

    /** The gap between the Ward's side vertex and its card: 4 gu at Compact, 4.7 at Comfortable, 5 at Airy. */
    public double detailGap() { return DETAIL_GAP * scale(); }

    /** The width free for the card beside the Ward on its outer side (away from the hotbar), up to the screen margin. */
    public double wardDetailRoom(Gear ward, double widthGu) {
        return widthGu / 2 - DETAIL_MARGIN - (Math.abs(ward.at(Gear.SCORE).x()) + Gear.WARD_R + detailGap());
    }

    /**
     * Where a card {@code w} gu wide opens. {@link DetailPlace#OUTSIDE}: beside the Ward on its outer side, flush
     * against its outer vertex, on the hotbar's row (its bottom on the Ward's bottom, the thread). When the window is
     * too narrow for that: {@link DetailPlace#INSIDE} for the narrow fallback at a screen edge (the Ward stands above
     * the status rows, so its inner side is free), or {@link DetailPlace#ABOVE} while the Ward rests on the thread
     * (its inner side is the hotbar's first slot): above the Ward, clear of it, the hearts and the slots.
     */
    public DetailPlace wardDetailPlace(Gear ward, double w, double widthGu) {
        if (w <= wardDetailRoom(ward, widthGu) + 1e-9) return DetailPlace.OUTSIDE;
        return wardOnThread(ward) ? DetailPlace.ABOVE : DetailPlace.INSIDE;
    }

    /** The detail card's top-left corner (see {@link #wardDetailPlace}); it always stays {@link #DETAIL_MARGIN} inside the screen. */
    public Socket wardDetail(Gear ward, double w, double h, double widthGu) {
        return new Socket(wardDetailX(ward, w, widthGu), wardDetailY(ward, w, h, widthGu));
    }

    /** The detail card's left edge (see {@link #wardDetail}); no allocation, for the per-frame draw. */
    public double wardDetailX(Gear ward, double w, double widthGu) {
        var c = ward.at(Gear.SCORE);
        double r = Gear.WARD_R, g = detailGap(), half = widthGu / 2 - DETAIL_MARGIN;
        boolean leftFlank = c.x() < 0;
        double x = switch (wardDetailPlace(ward, w, widthGu)) {
            case OUTSIDE -> leftFlank ? c.x() - r - g - w : c.x() + r + g;
            case INSIDE -> leftFlank ? c.x() + r + g : c.x() - r - g - w;
            case ABOVE -> leftFlank ? c.x() + r - w : c.x() - r; // grows away from the hotbar from the Ward's inner edge
        };
        return Math.max(-half, Math.min(x, half - w));
    }

    /** The detail card's top edge (see {@link #wardDetail}). */
    public double wardDetailY(Gear ward, double w, double h, double widthGu) {
        var c = ward.at(Gear.SCORE);
        double y = wardDetailPlace(ward, w, widthGu) == DetailPlace.ABOVE ? c.y() - Gear.WARD_R - detailGap() - h : c.y() + Gear.WARD_R - h;
        return Math.max(DETAIL_MARGIN, y);
    }

    /** True when the Ward and its medallion rest on the thread (not the narrow-screen fallback). */
    public boolean wardOnThread(Gear gear) {
        return Math.abs(gear.at(Gear.SCORE).y() + Gear.WARD_R - base(gear.at(Gear.SCORE).x())) < 1e-6;
    }

    /** Reserve space for all six sockets even while Thread is showing just one warning. */
    public Gear gear(double widthGu, EquipmentLayout layout, int mask, boolean leftHanded) {
        if (layout == EquipmentLayout.WARD) return ward(widthGu, leftHanded);
        double room = Math.max(1, widthGu / 2 - 6);
        double edge = slotX(9) + SLOT_CLEARANCE;
        int columns = switch (layout) {
            case THREAD -> 6;
            case SPLIT, SQUARE -> 3;
            case HALO -> 4;
            case RAIL, WARD -> 1;
        };
        double fit = Math.min(1, (room - edge) / (20 + Gear.STEP * (columns - 1)));
        // A left-edge rail, a plain column of crests that ends above the status rows, even in portrait; it is also
        // where any layout goes when the window is too narrow for it.
        if (fit < 0.7 || layout == EquipmentLayout.RAIL) {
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
            case RAIL, WARD -> throw new AssertionError();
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
