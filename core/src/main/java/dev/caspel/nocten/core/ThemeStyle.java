package dev.caspel.nocten.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Properties;

/**
 * A theme as the Theme editor (ui/09) edits it: a preset to start from, the five colour roles in hue / colour / light,
 * and the Material, Shape, Type and Motion tokens. With untouched roles the colours are exactly the preset's.
 * Every value is clamped to a safe range, so no file or slider can produce an unusable HUD.
 */
public record ThemeStyle(Themes base, List<ThemeStyle.Hsl> roles, Material material, Shape shape, Type type, Motion motion) {

    /** The editable roles, in the order the thread in ui/09 shows them, with their safe lightness range. */
    public enum Role {
        THREAD("Thread", 40, 92), SELECTION("Selection", 55, 100), GLASS("Glass", 2, 40), SHADE("Shade", 0, 22), DANGER("Danger", 45, 82);

        private final String label;
        private final int minLight, maxLight;

        Role(String label, int minLight, int maxLight) { this.label = label; this.minLight = minLight; this.maxLight = maxLight; }

        public String label() { return label; }
        public int minLight() { return minLight; }
        public int maxLight() { return maxLight; }
        /** Danger must stay a vivid signal colour. */
        public int minColour() { return this == DANGER ? 35 : 0; }

        int rgb(Themes.Colors c) {
            return switch (this) {
                case THREAD -> c.structure();
                case SELECTION -> c.selection();
                case GLASS -> c.deep();
                case SHADE -> c.background();
                case DANGER -> c.danger();
            };
        }

        Hsl clamp(Hsl v) {
            return new Hsl(v.h(), Math.clamp(v.s(), minColour(), 100), Math.clamp(v.l(), minLight, maxLight));
        }
    }

    /** Hue in degrees (0..359), colour (saturation) and light in percent. */
    public record Hsl(int h, int s, int l) {
        public Hsl {
            h = Math.floorMod(h, 360);
            s = Math.clamp(s, 0, 100);
            l = Math.clamp(l, 0, 100);
        }

        public static Hsl of(int rgb) {
            double[] v = hsl(rgb);
            return new Hsl((int) Math.round(v[0]) % 360, (int) Math.round(v[1] * 100), (int) Math.round(v[2] * 100));
        }

        public int rgb() { return ThemeStyle.rgb(h, s / 100.0, l / 100.0); }
        public Hsl withH(int v) { return new Hsl(v, s, l); }
        public Hsl withS(int v) { return new Hsl(h, v, l); }
        public Hsl withL(int v) { return new Hsl(h, s, v); }
    }

    /** Glass tint, menu blur radius (0..10, the vanilla scale), edge light and shadow strength; percentages 0..200. */
    public record Material(int tint, int blur, int edge, int shadow) {
        public static final Material DEFAULT = new Material(100, 5, 100, 100);
        public Material {
            tint = Math.clamp(tint, 0, 200);
            blur = Math.clamp(blur, 0, 10);
            edge = Math.clamp(edge, 0, 200);
            shadow = Math.clamp(shadow, 0, 200);
        }
        public double tintScale() { return tint / 100.0; }
        public double edgeScale() { return edge / 100.0; }
        public double shadowScale() { return shadow / 100.0; }
    }

    public enum Node { DIAMOND("Diamond"), SQUARE("Square");
        private final String label; Node(String l) { label = l; } public String label() { return label; } }

    public enum Corners { ROUND("Round"), SHARP("Sharp");
        private final String label; Corners(String l) { label = l; } public String label() { return label; } }

    /** The selection slot shape, glass corners (panels and pennant) and thread weight in percent (50..200). */
    public record Shape(Node slot, Corners corners, int weight) {
        public static final Shape DEFAULT = new Shape(Node.DIAMOND, Corners.ROUND, 100);
        public Shape {
            slot = slot == null ? Node.DIAMOND : slot;
            corners = corners == null ? Corners.ROUND : corners;
            weight = Math.clamp(weight, 50, 200);
        }
        public double weightScale() { return weight / 100.0; }
    }

    /** The bundled faces. */
    public enum Face { GROTESK("Space Grotesk"), PLEX("Plex Condensed"), GRENZE("Grenze"), MINECRAFT("Minecraft");
        private final String label; Face(String l) { label = l; } public String label() { return label; } }

    /** Font per role: titles, text, item names (pennant), and the text weight. */
    public record Type(Face titles, Face text, Face names, boolean semibold) {
        public static final List<Face> TITLE_FACES = List.of(Face.GROTESK, Face.PLEX, Face.GRENZE, Face.MINECRAFT);
        public static final List<Face> TEXT_FACES = List.of(Face.PLEX, Face.GROTESK, Face.MINECRAFT);
        public static final List<Face> NAME_FACES = List.of(Face.PLEX, Face.GRENZE, Face.MINECRAFT);
        public static final Type DEFAULT = new Type(Face.GROTESK, Face.PLEX, Face.PLEX, true);
        public Type {
            titles = titles != null && TITLE_FACES.contains(titles) ? titles : Face.GROTESK;
            text = text != null && TEXT_FACES.contains(text) ? text : Face.PLEX;
            names = names != null && NAME_FACES.contains(names) ? names : Face.PLEX;
        }
    }

    /** Spring stiffness in percent of the approved springs (MOTION.md), 50..200. Reduced motion lives in the profile. */
    public record Motion(int stiffness) {
        public static final Motion DEFAULT = new Motion(100);
        public Motion { stiffness = Math.clamp(stiffness, 50, 200); }
        /** For a critically damped spring, scaling omega equals scaling time. */
        public double scale() { return stiffness / 100.0; }
    }

    public ThemeStyle {
        Objects.requireNonNull(base);
        List<Hsl> clamped = new ArrayList<>(Role.values().length);
        for (Role r : Role.values()) {
            Hsl v = roles != null && roles.size() > r.ordinal() && roles.get(r.ordinal()) != null ? roles.get(r.ordinal()) : presetRole(base, r);
            clamped.add(v.equals(presetRole(base, r)) ? v : r.clamp(v));
        }
        roles = List.copyOf(clamped);
        material = material == null ? Material.DEFAULT : material;
        shape = shape == null ? Shape.DEFAULT : shape;
        type = type == null ? Type.DEFAULT : type;
        motion = motion == null ? Motion.DEFAULT : motion;
    }

    public static ThemeStyle of(Themes preset) { return new ThemeStyle(preset, null, null, null, null, null); }

    static Hsl presetRole(Themes base, Role r) { return Hsl.of(r.rgb(base.colors())); }

    public Hsl role(Role r) { return roles.get(r.ordinal()); }

    public ThemeStyle withRole(Role r, Hsl v) {
        List<Hsl> next = new ArrayList<>(roles);
        next.set(r.ordinal(), r.clamp(v));
        return new ThemeStyle(base, next, material, shape, type, motion);
    }

    /** Another preset's colours; material, shape, type and motion stay. */
    public ThemeStyle withBase(Themes preset) { return new ThemeStyle(preset, null, material, shape, type, motion); }
    public ThemeStyle withMaterial(Material v) { return new ThemeStyle(base, roles, v, shape, type, motion); }
    public ThemeStyle withShape(Shape v) { return new ThemeStyle(base, roles, material, v, type, motion); }
    public ThemeStyle withType(Type v) { return new ThemeStyle(base, roles, material, shape, v, motion); }
    public ThemeStyle withMotion(Motion v) { return new ThemeStyle(base, roles, material, shape, type, v); }

    /** "Reset theme": the preset as shipped, every token at its default. */
    public ThemeStyle reset() { return of(base); }

    /**
     * "Match others to this hue": the other roles take the chosen role's hue and keep their own colour and light.
     * Danger keeps its hue unless it is the chosen role, so the warning colour stays a warning.
     */
    public ThemeStyle matchHue(Role chosen) {
        int hue = role(chosen).h();
        ThemeStyle out = this;
        for (Role r : Role.values()) {
            if (r == chosen || r == Role.DANGER) continue;
            out = out.withRole(r, out.role(r).withH(hue));
        }
        return out;
    }

    /** True when any colour role differs from the preset. */
    public boolean customColours() {
        for (Role r : Role.values()) if (!role(r).equals(presetRole(base, r))) return true;
        return false;
    }

    /** "Custom" once a colour was changed, otherwise the preset's name. */
    public String displayName() { return customColours() ? "Custom" : base.displayName(); }

    /** The derived palette. Untouched roles keep the preset's exact RGB; related tones follow their role's change. */
    public Themes.Colors colors() {
        Themes.Colors p = base.colors();
        int[] rgb = new int[Role.values().length];
        for (Role r : Role.values()) {
            Hsl from = presetRole(base, r), to = role(r);
            rgb[r.ordinal()] = from.equals(to) ? r.rgb(p) : to.rgb();
        }
        Hsl t0 = presetRole(base, Role.THREAD), t1 = role(Role.THREAD);
        Hsl s0 = presetRole(base, Role.SHADE), s1 = role(Role.SHADE);
        Hsl d0 = presetRole(base, Role.DANGER), d1 = role(Role.DANGER);
        return new Themes.Colors(rgb[Role.THREAD.ordinal()], follow(p.accent(), t0, t1), follow(p.secondary(), t0, t1),
                rgb[Role.GLASS.ordinal()], rgb[Role.SHADE.ordinal()], follow(p.highlight(), t0, t1), rgb[Role.SELECTION.ordinal()],
                follow(p.shadow(), s0, s1), rgb[Role.DANGER.ordinal()], follow(p.dangerText(), d0, d1));
    }

    /** Moves a related tone by the same hue turn, colour ratio and light shift as its role. */
    static int follow(int rgb, Hsl from, Hsl to) {
        if (from.equals(to)) return rgb;
        double[] v = hsl(rgb);
        double h = v[0] + (to.h() - from.h());
        double s = from.s() == 0 ? to.s() / 100.0 : v[1] * to.s() / (double) from.s();
        double l = v[2] + (to.l() - from.l()) / 100.0;
        return rgb(h, Math.clamp(s, 0, 1), Math.clamp(l, 0, 1));
    }

    // ---- contrast, measured live for the thumbnails of ui/09 ----

    /** One text role's measured contrast on a scene. */
    public record Check(String role, double ratio) {
        public static final double AA_TEXT = 4.5, CLEAR = 7;
        public boolean passes() { return ratio >= AA_TEXT; }

        /** The player-facing verdict (spec 6.3): Clear at 7:1 and above, Readable at 4.5:1, Hard to read below. */
        public String verdict() { return ratio >= CLEAR ? "Clear" : ratio >= AA_TEXT ? "Readable" : "Hard to read"; }
    }

    /**
     * A material multiplier (100 = the preset) as an offset from the preset (spec 6.3): 160 reads {@code +60%}, 100
     * {@code 0%}, 80 {@code −20%} (a real minus sign).
     */
    public static String offset(int percent) {
        int d = percent - 100;
        return d == 0 ? "0%" : (d > 0 ? "+" : "\u2212") + Math.abs(d) + "%";
    }

    /**
     * The pennant glass over a scene of average colour {@code scene}: {@code mix(background, deep, 0.4)} at 83% times the
     * tint (Material), as NoctenHud draws it.
     */
    public int pennantGround(int scene) {
        Themes.Colors c = colors();
        double alpha = Math.min(1, 0xD4 / 255.0 * material.tintScale());
        return Contrast.over(mix(c.background(), c.deep(), 0.4), alpha, scene);
    }

    /** Every text role drawn on the pennant, weakest first. */
    public List<Check> textChecks(int scene) {
        Themes.Colors c = colors();
        int ground = pennantGround(scene);
        List<Check> out = new ArrayList<>(List.of(
                new Check("Text", Contrast.ratio(0xFFFFFF, ground)),
                new Check("Secondary text", Contrast.ratio(Contrast.over(mix(0xFFFFFF, c.structure(), 0.25), 0xC8 / 255.0, ground), ground)),
                new Check("Selection", Contrast.ratio(c.selection(), ground)),
                new Check("Danger text", Contrast.ratio(c.dangerText(), ground))));
        out.sort((a, b) -> Double.compare(a.ratio(), b.ratio()));
        return out;
    }

    /** The weakest text role on that scene. */
    public Check weakest(int scene) { return textChecks(scene).getFirst(); }

    /**
     * The weakest text role over several colours sampled from the scene right behind the pennant text (audit #28): a
     * single average can hide a bright patch under one word, so every sample is measured and the worst one wins.
     */
    public Check weakestOver(int[] samples) {
        if (samples == null || samples.length == 0) throw new IllegalArgumentException("no samples");
        Check worst = null;
        for (int rgb : samples) {
            Check c = weakest(rgb & 0xFFFFFF);
            if (worst == null || c.ratio() < worst.ratio()) worst = c;
        }
        return worst;
    }

    /** The same palette with one role back at its preset value (the Theme editor's per-role reset). */
    public ThemeStyle resetRole(Role r) { return withRole(r, of(base).role(r)); }

    // ---- persistence (inside config/nocten.properties, written atomically by Settings) ----

    public void write(Properties data, String prefix) {
        StringBuilder r = new StringBuilder();
        for (Hsl v : roles) r.append(r.isEmpty() ? "" : ";").append(v.h()).append(',').append(v.s()).append(',').append(v.l());
        data.setProperty(prefix + "roles", r.toString());
        data.setProperty(prefix + "material", material.tint() + "," + material.blur() + "," + material.edge() + "," + material.shadow());
        data.setProperty(prefix + "shape", shape.slot().name() + "," + shape.corners().name() + "," + shape.weight());
        data.setProperty(prefix + "type", type.titles().name() + "," + type.text().name() + "," + type.names().name() + "," + type.semibold());
        data.setProperty(prefix + "motion", Integer.toString(motion.stiffness()));
    }

    /** Reads a style for {@code base}; anything missing or malformed falls back to the default for that token. */
    public static ThemeStyle read(Properties data, String prefix, Themes base) {
        List<Hsl> roles = null;
        String r = data.getProperty(prefix + "roles");
        if (r != null) {
            String[] parts = r.strip().split(";");
            if (parts.length == Role.values().length) {
                roles = new ArrayList<>();
                for (String part : parts) {
                    int[] v = ints(part, 3);
                    if (v == null) { roles = null; break; }
                    roles.add(new Hsl(v[0], v[1], v[2]));
                }
            }
        }
        int[] m = ints(data.getProperty(prefix + "material"), 4);
        Material material = m == null ? null : new Material(m[0], m[1], m[2], m[3]);
        Shape shape = null;
        String[] s = split(data.getProperty(prefix + "shape"), 3);
        if (s != null) {
            try { shape = new Shape(Node.valueOf(s[0]), Corners.valueOf(s[1]), Integer.parseInt(s[2])); }
            catch (IllegalArgumentException ignored) { /* default */ }
        }
        Type type = null;
        String[] t = split(data.getProperty(prefix + "type"), 4);
        if (t != null) {
            try { type = new Type(Face.valueOf(t[0]), Face.valueOf(t[1]), Face.valueOf(t[2]), Boolean.parseBoolean(t[3])); }
            catch (IllegalArgumentException ignored) { /* default */ }
        }
        int[] mo = ints(data.getProperty(prefix + "motion"), 1);
        return new ThemeStyle(base, roles, material, shape, type, mo == null ? null : new Motion(mo[0]));
    }

    private static String[] split(String v, int n) {
        if (v == null) return null;
        String[] p = v.strip().split(",");
        if (p.length != n) return null;
        for (int i = 0; i < n; i++) p[i] = p[i].strip().toUpperCase(Locale.ROOT);
        return p;
    }

    private static int[] ints(String v, int n) {
        if (v == null) return null;
        String[] p = v.strip().split(",");
        if (p.length != n) return null;
        int[] out = new int[n];
        try { for (int i = 0; i < n; i++) out[i] = Integer.parseInt(p[i].strip()); }
        catch (NumberFormatException e) { return null; }
        return out;
    }

    // ---- colour maths ----

    public static int mix(int a, int b, double t) {
        int r = (int) Math.round(((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = (int) Math.round(((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = (int) Math.round((a & 255) * (1 - t) + (b & 255) * t);
        return (r << 16) | (g << 8) | bl;
    }

    /** {h 0..360, s 0..1, l 0..1}. */
    public static double[] hsl(int rgb) {
        double r = ((rgb >> 16) & 255) / 255.0, g = ((rgb >> 8) & 255) / 255.0, b = (rgb & 255) / 255.0;
        double max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b)), l = (max + min) / 2, h = 0, s = 0;
        if (max != min) {
            double d = max - min;
            s = l > 0.5 ? d / (2 - max - min) : d / (max + min);
            if (max == r) h = (g - b) / d + (g < b ? 6 : 0);
            else if (max == g) h = (b - r) / d + 2;
            else h = (r - g) / d + 4;
            h *= 60;
        }
        return new double[] {h, s, l};
    }

    public static int rgb(double h, double s, double l) {
        h = ((h % 360) + 360) % 360;
        double q = l < 0.5 ? l * (1 + s) : l + s - l * s, p = 2 * l - q;
        int out = 0;
        for (int i = 0; i < 3; i++) {
            double t = h / 360 + (1 - i) / 3.0;
            if (t < 0) t += 1;
            if (t > 1) t -= 1;
            double c = t < 1 / 6.0 ? p + (q - p) * 6 * t : t < 0.5 ? q : t < 2 / 3.0 ? p + (q - p) * (2 / 3.0 - t) * 6 : p;
            out = (out << 8) | (int) Math.round(Math.clamp(c, 0, 1) * 255);
        }
        return out;
    }
}
