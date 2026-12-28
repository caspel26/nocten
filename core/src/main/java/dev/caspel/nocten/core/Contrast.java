package dev.caspel.nocten.core;

/** WCAG 2.x relative luminance and contrast ratio for opaque 24-bit RGB, plus alpha compositing. */
public final class Contrast {
    private Contrast() {}

    public static double luminance(int rgb) {
        return 0.2126 * channel((rgb >> 16) & 255) + 0.7152 * channel((rgb >> 8) & 255) + 0.0722 * channel(rgb & 255);
    }

    private static double channel(int v) {
        double c = v / 255.0;
        return c <= 0.03928 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
    }

    public static double ratio(int a, int b) {
        double la = luminance(a), lb = luminance(b);
        return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05);
    }

    /** Source {@code rgb} at {@code alpha} (0..1) over an opaque {@code ground}. */
    public static int over(int rgb, double alpha, int ground) {
        int r = mix((rgb >> 16) & 255, (ground >> 16) & 255, alpha);
        int g = mix((rgb >> 8) & 255, (ground >> 8) & 255, alpha);
        int b = mix(rgb & 255, ground & 255, alpha);
        return (r << 16) | (g << 8) | b;
    }

    private static int mix(int src, int dst, double a) { return (int) Math.round(src * a + dst * (1 - a)); }
}
