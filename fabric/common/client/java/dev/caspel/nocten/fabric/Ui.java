package dev.caspel.nocten.fabric;

import dev.caspel.nocten.core.ThemeStyle;
import dev.caspel.nocten.core.Themes;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;

/**
 * Nocten's screen kit, drawn in gu (the screen is 360 gu tall, see {@link Canvas}). The look follows ui/*.png:
 * text straight on the blurred world, thin lilac threads, diamond markers and knobs, underlined choices,
 * and frosted glass only where the design has a panel. All shapes are tinted white sprites.
 */
final class Ui {
	private Ui() {}

	record Rect(float x, float y, float w, float h) {
		boolean hit(double px, double py) { return px >= x && px < x + w && py >= y && py < y + h; }
	}

	// Brand type: Space Grotesk titles, IBM Plex Sans Condensed text, Grenze for display numbers. The Theme editor's
	// Type tab can swap each role among the bundled faces, so these follow the theme ({@link #sync()}).
	/** One Style per face and density, kept: runs are keyed by Style identity (declared before the faces that use it). */
	private static final java.util.Map<String, Style> STYLES = new java.util.HashMap<>();
	static Style TEXT = font("ui"), STRONG = font("strong"), TITLE = font("title"), NAMES = font("names"), ITEM = STRONG;
	private static ThemeStyle.Type synced;

	/**
	 * Font rasterisation density (audit #01). Minecraft samples TrueType glyph sheets with NEAREST filtering and no
	 * mipmaps, so a glyph sheet much finer than the screen is minified by dropping texels: uneven stems and jagged
	 * diagonals. Each face therefore exists at several oversample levels (font/ui_o2.json ... ui.json = 6) and the one
	 * closest to the window's physical pixels per gu is used: 720p 2, 1080p 3, 1440p 4, 4K 6.
	 */
	private static String density = "";

	static String densityFor(int windowHeight) { return densityForPpu(windowHeight / 360.0); }

	/** The oversample level for text drawn at {@code ppu} physical pixels per unit. */
	static String densityForPpu(double ppu) { return ppu < 2.5 ? "_o2" : ppu < 3.5 ? "_o3" : ppu < 4.75 ? "_o4" : ""; }

	/** Sheet codes (sixteenths of an oversample) that exist as font/*_m<code>.json: tools/gen_menu_fonts.py builds the same table. */
	private static final int[] MENU_CODES = menuCodes();

	private static int[] menuCodes() {
		java.util.TreeSet<Integer> set = new java.util.TreeSet<>();
		for (double base : new double[] {dev.caspel.nocten.core.MenuMetrics.MIN_BASE, 1.5, 2.25, dev.caspel.nocten.core.MenuMetrics.MAX_BASE})
			for (dev.caspel.nocten.core.MenuMetrics.Size size : dev.caspel.nocten.core.MenuMetrics.Size.values())
				set.add((int) Math.round(base * size.factor * TEXT_BODY * 16));
		return set.stream().mapToInt(Integer::intValue).toArray();
	}

	/**
	 * The glyph sheet for the menus' body text: one texel per screen pixel (Minecraft samples glyph sheets with NEAREST
	 * filtering, so any other ratio drops or doubles texels). The nearest existing sheet, for fractional GUI scales.
	 */
	static String menuDensityFor(double ppu) {
		double want = ppu * TEXT_BODY * 16;
		int best = MENU_CODES[0];
		for (int c : MENU_CODES) if (Math.abs(c - want) < Math.abs(best - want)) best = c;
		return "_m" + best;
	}

	/**
	 * Switches the faces to the raster that suits the menus' density (MenuSpace), which differs from the HUD's: Canvas
	 * calls it after {@link #sync}. The styles are cached per density, so switching back and forth within a frame keeps
	 * their identity and their measured runs (nothing is cleared, nothing allocated).
	 */
	static void menuDensity() {
		double ppu = MenuSpace.ppu();
		pixelsPerGu(ppu);
		String d = menuDensityFor(ppu);
		if (d.equals(density)) return;
		density = d;
		faces(NoctenState.style().type());
	}

	private static void faces(ThemeStyle.Type t) {
		NAMES = font("names");
		TEXT = t.text() == ThemeStyle.Face.PLEX ? font("ui") : face(t.text(), false);
		STRONG = face(t.text(), t.semibold());
		TITLE = face(t.titles(), true);
		ITEM = face(t.names(), t.semibold());
	}

	/** Picks the faces of the theme in effect. Cheap; called once per frame by the HUD and by every screen. */
	static void sync() {
		long now = System.currentTimeMillis();
		if (now - runsSince > RUN_TTL_MS) { clearRuns(); runsSince = now; } // once per frame, not per text
		reloadWatch();
		ThemeStyle.Type t = NoctenState.style().type();
		String d = density;
		try {
			int wh = Minecraft.getInstance().getWindow().getHeight();
			d = densityFor(wh);
			pixelsPerGu(wh / 360.0); // screens are 360 gu tall; the HUD corrects this for its own Size
		} catch (RuntimeException ignored) { /* no window yet */ }
		if (t.equals(synced) && d.equals(density)) return;
		if (!t.equals(synced)) clearRuns(); // other faces: their runs (widths) belong to the old ones
		synced = t;
		density = d;
		faces(t);
	}

	private static final java.util.Map<String, Style> DISPLAY = new java.util.HashMap<>();

	/**
	 * A face rasterised for text drawn {@code k} times the body size (display titles): the oversample level is chosen
	 * for the glyphs' real size on screen, so a large title is not a magnified body raster. Cached, so the Style keeps
	 * its identity (the text runs are keyed by it). Call when laying out, not per frame.
	 */
	static Style displayFace(String name, float k) {
		String d;
		try { d = densityFor(Math.round(Minecraft.getInstance().getWindow().getHeight() * Math.max(1, k))); } catch (RuntimeException e) { d = ""; }
		return DISPLAY.computeIfAbsent(name + d, n -> Style.EMPTY.withFont(new FontDescription.Resource(Identifier.fromNamespaceAndPath("nocten", n))));
	}

	static Style face(ThemeStyle.Face f, boolean semibold) {
		return switch (f) {
			case GROTESK -> font("title");
			case PLEX -> font(semibold ? "strong" : "ui");
			case GRENZE -> font("names");
			case MINECRAFT -> Style.EMPTY;
		};
	}

	static ThemeStyle.Material material() { return NoctenState.style().material(); }
	static boolean sharp() { return NoctenState.style().shape().corners() == ThemeStyle.Corners.SHARP; }
	/** Type scale in gu: title 11, heading 10, body 8.6, small 7.6. Fonts are authored at 9 to 10 gu. */
	static final float ENTRY = 1.34f, H1 = 1.22f, H2 = 1.1f, BODY = 0.92f, SMALL = 0.86f;

	static final float GAP = 4, PAD = 2 * GAP, GUTTER = 3 * GAP, MARGIN = 4 * GAP;

	/**
	 * The menus' type scale in units (spec 2.2), as size multipliers of a 9.5-unit face: caption 6.75, body 8, section
	 * heading 9, screen title 12, display 16. {@link #legible} still raises them on very small densities.
	 */
	static final float CAPTION = 6.75f / 9.5f, TEXT_BODY = 8f / 9.5f, HEADING = 9f / 9.5f, TITLE_K = 12f / 9.5f, DISPLAY_K = 16f / 9.5f;
	/** Geometry tokens (spec 2.3): spacing, radii, strokes. */
	static final float SPACE_1 = 2, SPACE_2 = 4, SPACE_3 = 6, SPACE_4 = 8, SPACE_5 = 12, SPACE_6 = 18, SPACE_7 = 24;
	static final float R_SMALL = 2, R_CONTROL = 3, R_PANEL = 6;
	static final float HAIRLINE = 0.5f, THREAD = 0.8f, FOCUS = 1, ACTIVE = 2;

	/** Where to draw text of size {@code k} so its capitals are centred on {@code cy} (caps start 1.75 units down, 6.65 tall). */
	static float capTop(float cy, float k) { return cy - 5.05f * legible(k); }

	static final int WHITE = 0xFFFFFFFF;

	private static Style font(String name) {
		return STYLES.computeIfAbsent(name + (density == null ? "" : density),
			n -> Style.EMPTY.withFont(new FontDescription.Resource(Identifier.fromNamespaceAndPath("nocten", n))));
	}

	static Font f() { return Minecraft.getInstance().font; }
	static Themes.Colors colors() { return NoctenState.shownColors(); }
	static int alpha(int a, int rgb) { return (Math.clamp(a, 0, 255) << 24) | (rgb & 0xFFFFFF); }
	static int alpha(float a, int rgb) { return alpha(Math.round(a * 255), rgb); }
	static int solid(int rgb) { return 0xFF000000 | rgb; }

	static int mix(int a, int b, float t) {
		int r = Math.round(((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
		int gg = Math.round(((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
		int bb = Math.round((a & 255) * (1 - t) + (b & 255) * t);
		return (r << 16) | (gg << 8) | bb;
	}

	// ---- light surfaces (Paper) ----
	/**
	 * Paper is the light theme: a surface drawn while {@link #light(boolean)} is on (the introduction card in Paper)
	 * takes the light mapping of core {@link dev.caspel.nocten.core.InventoryPalette}: a near-white card, warm ink text,
	 * links and focus in the theme's secondary. Every role below and every control in this class follows it, so a
	 * screen only switches the surface on and draws its text with {@link #ink()} instead of {@link #WHITE}. Off (the
	 * default) everything is exactly the night look.
	 */
	private static boolean light;
	private static dev.caspel.nocten.core.InventoryPalette lightPal;
	private static Themes.Colors lightFor;
	private static boolean lightHc;

	/** Whether the theme in effect (or previewed) is Paper, the light theme. */
	static boolean paper() { return NoctenState.style().base() == Themes.PAPER; }

	/** Whether controls are being drawn on a light surface. */
	static boolean light() { return light; }

	/** Switches the light surface on or off; returns the previous state for a try/finally restore. */
	static boolean light(boolean on) { boolean prev = light; light = on; return prev; }

	/** The light mapping of the current colours (cached: only rebuilt when the colours or High contrast change). */
	static dev.caspel.nocten.core.InventoryPalette lightPalette() {
		Themes.Colors c = colors();
		boolean hc = highContrast();
		if (lightPal == null || !c.equals(lightFor) || hc != lightHc) { lightPal = dev.caspel.nocten.core.InventoryPalette.of(c, true, hc, true); lightFor = c; lightHc = hc; }
		return lightPal;
	}

	/** Primary text: white at night, the warm ink on a light surface. */
	static int ink() { return light ? solid(lightPalette().ink()) : WHITE; }

	/** The RGB that strokes, rings and hairlines use: white at night, the ink on a light surface. */
	static int fg() { return light ? lightPalette().ink() : 0xFFFFFF; }

	/**
	 * Pure white on a light surface becomes the ink (alpha kept); every other colour passes through. Text, line icons,
	 * the mark and diamond rings go through this, so a screen written for the night (white labels, white rings) reads
	 * on Paper without hand-editing each colour. Sprites that carry their own picture (scene thumbnails, favicons) and
	 * plain fills do not: a fill that must follow the surface asks for {@link #fg()} or {@link #ground()}.
	 */
	static int onSurface(int argb) {
		return light && (argb & 0xFFFFFF) == 0xFFFFFF ? (argb & 0xFF000000) | (lightPalette().ink() & 0xFFFFFF) : argb;
	}

	/** {@link #fg()} at alpha {@code a} (0..255): a white line at night, an ink line on a light surface. */
	static int fg(int a) { return alpha(a, fg()); }

	/**
	 * The opaque ground of small hollow things (a hollow node's face, a field behind typed text, a pill): the night
	 * shade, or the card on a light surface.
	 */
	static int ground() { return light ? lightPalette().card() : mix(colors().deep(), colors().background(), 0.5f); }

	/** The colour of the full-screen veil: the night shade, or a pale sheet of the card on a light surface. */
	static int veilColor() { return light ? lightPalette().screenVeil() : mix(colors().background(), colors().deep(), 0.25f); }

	/** Error and warning text: the theme's light danger tone at night, a deep red that keeps 4.5:1 on a light surface. */
	static int dangerText() { return light ? solid(lightPalette().danger()) : solid(colors().dangerText()); }

	/** The colour of a menu's thread (rails, frames): the structure at night, the theme's secondary on a light surface. */
	static int thread() { return light ? colors().secondary() : colors().structure(); }

	/** An accent that reads on the surface: the structure at night, the theme's secondary on a light surface. */
	static int accent() { return light ? (highContrast() ? lightPalette().ink() : colors().secondary()) : colors().structure(); }

	/** A light (glow, sheen) that shows on the surface: the selection at night, the secondary on a light surface. */
	static int lightTone() { return light ? colors().secondary() : colors().selection(); }

	// ---- palette roles (derived from the active theme) ----
	/**
	 * Secondary text (descriptions, metadata): an opaque light tone tinted toward the structure colour, about #D1CCDF to
	 * #E2DEEB for Lilac Nights (audit #02/#03 asks for at least #D1CCDF). Opaque, so the world behind cannot wash it out.
	 * High contrast: near white.
	 */
	static int dim() {
		if (light) return solid(lightPalette().ink2());
		if (highContrast()) return solid(0xF0EEF6);
		return solid(mix(mix(0xFFFFFF, colors().structure(), 0.22f), 0xC0C0C0, 0.3f));
	}
	/** Menu hints stay opaque even over the brightest sky. */
	static int faint() { return dim(); }
	static int link() { return light ? solid(lightPalette().link()) : solid(mix(colors().structure(), 0xFFFFFF, highContrast() ? 0.78f : 0.55f)); }
	static int glassFill() { return light ? lightPalette().well() : mix(colors().background(), colors().deep(), 0.28f); }

	// ---- accessibility (audit #03): one place decides how much the UI protects its text from the world ----
	/** Settings > Accessibility > High contrast: opaque panels, stronger separators, white focus outlines. */
	static boolean highContrast() { return ClientPrefs.highContrast(); }
	/** Menu veil opacity: 69% (was 31% in Prism, 63% in Settings), opaque with High contrast. */
	static final int VEIL = 0xB0, VEIL_HC = 0xFF;
	/** Local backing behind important labels, on top of the veil. */
	static final int BACKING = 0x70;
	static int veilAlpha() { return highContrast() ? VEIL_HC : VEIL; }
	/** Focus outline colour: the theme's selection, white with High contrast. */
	static int focusColor() { return light ? solid(lightPalette().focus()) : highContrast() ? WHITE : solid(colors().selection()); }
	/** Hairline separator colour. */
	static int separator() { return alpha(highContrast() ? 0x90 : 0x38, fg()); }

	/**
	 * Guarantees a readable ground under text that sits straight on the world: a soft Shade patch slightly larger than
	 * the text box. It never goes below a minimum opacity, even when the Material tint is 0 (audit #03).
	 */
	static void protect(GuiGraphicsExtractor g, float x, float y, float w, float h) {
		int ground = light ? lightPalette().card() : colors().background();
		if (highContrast()) { rect(g, x - 2, y - 2, w + 4, h + 4, solid(ground)); return; }
		int a = Math.max(BACKING, tinted(light ? 0xB0 : BACKING));
		spriteN(g, "soft", x - 12, y - 11, w + 24, h + 22, alpha(a, ground));
	}

	// ---- motion (audit #38): one set of timings for every screen ----
	static final int HOVER_MS = dev.caspel.nocten.core.MenuMotion.HOVER_IN, FOCUS_MS = dev.caspel.nocten.core.MenuMotion.FOCUS,
		TOGGLE_MS = dev.caspel.nocten.core.MenuMotion.TOGGLE, DROPDOWN_MS = dev.caspel.nocten.core.MenuMotion.POPOVER_OPEN,
		PANEL_MS = dev.caspel.nocten.core.MenuMotion.ENTER, TOOLTIP_DELAY_MS = dev.caspel.nocten.core.MenuMotion.TOOLTIP_DELAY;
	static boolean reducedMotion() { return NoctenState.settings().active().reducedMotion(); }

	/**
	 * Moves {@code cur} toward {@code target} so that a full 0..1 change takes {@code ms}. Travel and scale animations
	 * ({@code travel} true) jump with Reduced motion; opacity feedback keeps its short fade.
	 */
	static float approach(float cur, float target, double dt, int ms, boolean travel) {
		if ((travel && reducedMotion()) || ms <= 0) return target;
		float step = (float) (dt * 1000 / ms);
		return cur < target ? Math.min(target, cur + step) : Math.max(target, cur - step);
	}

	/** Smoothstep easing for 0..1 animation values. */
	static float ease(float t) { t = Math.clamp(t, 0f, 1f); return t * t * (3 - 2 * t); }

	// ---- minimum text size (one rule for every Nocten text) ----
	/**
	 * Text is never drawn smaller than it can be read: body text (requested at {@link #TEXT_BODY} or larger) keeps a cap
	 * height of at least {@value #MIN_BODY_PX} physical pixels, anything smaller (captions, counts, key labels) at least
	 * {@value #MIN_CAPTION_PX}. Measured in physical pixels, so it holds at every GUI scale; at 854x480 (GUI scale 2,
	 * 1.33 px per gu) {@link #BODY} and {@link #SMALL} sit right on the two floors and only the 0.6 to 0.78 captions grow.
	 * The floor raises a size by at most a third, so a very small window gets smaller text rather than broken layouts.
	 * {@link #width} applies the same rule, so centred and right-aligned text stays aligned. Captions at the floor are
	 * drawn in opaque colours by their callers (higher contrast instead of more size). Decorative miniatures that are
	 * meant to be unreadable (the Theme editor's toy HUD) use {@link #textFixed}.
	 */
	static final float MIN_BODY_PX = 8, MIN_CAPTION_PX = 7;
	/** Cap height in gu of a size-1 Nocten face (the faces are 9.5 units, caps about 0.7 em). */
	static final float CAP_GU = 6.65f;
	private static float ppu = 3;

	/** Physical pixels per gu for the text drawn next (set by {@link #sync} for screens and by the HUD for its Size). */
	static void pixelsPerGu(double v) { ppu = (float) Math.max(0.25, v); }

	/** {@code k}, raised to the legible minimum for the current pixel density. */
	static float legible(float k) {
		if (k <= 0) return k;
		float min = (k >= TEXT_BODY - 1e-3f ? MIN_BODY_PX : MIN_CAPTION_PX) / (CAP_GU * ppu); // the menus' body (8 u) is body text too
		return k >= min ? k : Math.min(min, k * 1.34f);
	}

	// ---- text (gu coordinates, k = size multiplier) ----
	/**
	 * A laid-out text run: the styled Component (immutable, so it is drawn again and again; it also keeps its own
	 * visual-order cache) and its advance width at size 1. The HUD and the menus draw the same few hundred strings every
	 * frame, and building a Component and walking its glyphs for each draw and each measure was the largest source of
	 * per-frame garbage (audit: performance pass).
	 */
	record Run(Component comp, int width) {}

	/**
	 * Runs by style (identity: Nocten's faces are a handful of shared Style instances, and Style.hashCode allocates) and
	 * text. Bounded: cleared at {@link #RUN_CAP} entries, when the faces change ({@link #sync}), during and right after
	 * a resource reload ({@link #reloadWatch}) and every {@link #RUN_TTL_MS} (Force Unicode and other font option
	 * changes, which do not show the loading overlay).
	 */
	private static final java.util.IdentityHashMap<Style, java.util.HashMap<String, Run>> RUNS = new java.util.IdentityHashMap<>();
	private static Style lastRunStyle;
	private static java.util.HashMap<String, Run> lastRuns;
	private static int runCount;
	/** 0, not Long.MIN_VALUE: {@code now - Long.MIN_VALUE} overflows to a negative number and the TTL never fired. */
	private static long runsSince = 0;
	/** Whether the loading overlay (any resource reload: F3+T, Prism, a language or pack change) was up last frame. */
	private static boolean reloadSeen;
	static final int RUN_CAP = 4096;
	static final long RUN_TTL_MS = 5000;
	/** Run lookups and misses since start (read by the profile). */
	static long runHits, runMisses;

	/**
	 * Clears the runs while a resource reload runs and once more when it ends, so widths measured with the old glyphs
	 * (a font pack, a language whose font differs) are not kept for up to {@link #RUN_TTL_MS}. The loading overlay is
	 * the one signal every reload shares (F3+T, Prism, the language and pack screens), so no reload listener or loader
	 * hook is needed and the shared code stays loader-free.
	 */
	private static void reloadWatch() {
		boolean up;
		try { Minecraft mc = Minecraft.getInstance(); up = mc != null && mc.gui != null && mc.gui.overlay() != null; }
		catch (RuntimeException e) { up = false; }
		if (up || reloadSeen) clearRuns();
		reloadSeen = up;
	}

	static void clearRuns() {
		RUNS.clear();
		runCount = 0;
		lastRunStyle = null;
		lastRuns = null;
	}

	static Run run(String s, Style st) {
		if (runCount >= RUN_CAP) clearRuns();
		java.util.HashMap<String, Run> m = lastRuns;
		if (st != lastRunStyle || m == null) {
			m = RUNS.get(st);
			if (m == null) RUNS.put(st, m = new java.util.HashMap<>());
			lastRunStyle = st;
			lastRuns = m;
		}
		Run r = m.get(s);
		if (r != null) { runHits++; return r; }
		runMisses++;
		Component comp = Component.literal(s).withStyle(st);
		r = new Run(comp, f().width(comp));
		m.put(s, r);
		runCount++;
		return r;
	}

	static Component c(String s, Style st) { return run(s, st).comp(); }
	static float width(String s, Style st, float k) { return run(s, st).width() * legible(k); }

	private static final String[] NUMS = new String[1025];

	/** {@code n} as text, from a table for 0..1024 (counts, levels, armour points, percentages): no per-frame strings. */
	static String num(int n) {
		if (n < 0 || n >= NUMS.length) return Integer.toString(n);
		String s = NUMS[n];
		return s != null ? s : (NUMS[n] = Integer.toString(n));
	}

	private static final String[] PERCENT = new String[101];

	/** "n%" for 0..100, from a table. */
	static String percent(int n) {
		if (n < 0 || n > 100) return n + "%";
		String s = PERCENT[n];
		return s != null ? s : (PERCENT[n] = n + "%");
	}
	static float width(String s, Style st) { return width(s, st, 1f); }

	/** Draws text whose cap line starts near y. Returns the width in gu. */
	static float text(GuiGraphicsExtractor g, String s, float x, float y, float k, int argb, Style st) {
		return text(g, s, x, y, k, argb, st, false);
	}

	static float text(GuiGraphicsExtractor g, String s, float x, float y, float k, int argb, Style st, boolean shadow) {
		float lk = legible(k);
		// a raised size keeps its cap line where the caller put it (its baseline moves down by the extra height)
		return textFixed(g, s, x, y, lk, argb, st, shadow);
	}

	/** {@link #text} at exactly {@code k}, outside the minimum-size rule: only for decorative miniatures. */
	static float textFixed(GuiGraphicsExtractor g, String s, float x, float y, float k, int argb, Style st, boolean shadow) {
		drawn[2]++;
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(k, k);
		int col = Fx.apply(argb);
		Run r = run(s, st); // one cached run for the draw and the measure
		if ((col >>> 24) != 0) g.text(f(), r.comp(), 0, 0, onSurface(col), shadow && !light);
		g.pose().popMatrix();
		return r.width() * k;
	}

	static void textRight(GuiGraphicsExtractor g, String s, float right, float y, float k, int argb, Style st) {
		text(g, s, right - width(s, st, k), y, k, argb, st);
	}

	static void textCenter(GuiGraphicsExtractor g, String s, float cx, float y, float k, int argb, Style st) {
		text(g, s, cx - width(s, st, k) / 2, y, k, argb, st);
	}

	/** Word wrap at maxW gu. */
	static List<String> wrap(String s, Style st, float k, float maxW) {
		List<String> out = new ArrayList<>();
		StringBuilder line = new StringBuilder();
		for (String word : s.split(" ")) {
			String next = line.isEmpty() ? word : line + " " + word;
			if (width(next, st, k) > maxW && !line.isEmpty()) { out.add(line.toString()); line = new StringBuilder(word); }
			else line = new StringBuilder(next);
		}
		if (!line.isEmpty()) out.add(line.toString());
		return out;
	}

	static float paragraph(GuiGraphicsExtractor g, String s, float x, float y, float k, float maxW, float lead, int argb, Style st) {
		lead *= legible(k) / k; // a raised size keeps its line spacing in proportion
		for (String l : wrap(s, st, k, maxW)) { text(g, l, x, y, k, argb, st); y += lead; }
		return y;
	}

	/** Primitives submitted since start: [0] fills, [1] sprites, [2] texts (read by the profile). */
	static final long[] drawn = new long[3];

	// ---- shapes ----
	/** Fractional rectangle (fills are integers in the current pose, so scale a unit square). */
	static void rect(GuiGraphicsExtractor g, float x, float y, float w, float h, int argb) {
		if (w <= 0 || h <= 0) return;
		drawn[0]++;
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(w, h);
		int col = Fx.apply(argb);
		if ((col >>> 24) != 0) g.fill(0, 0, 1, 1, col);
		g.pose().popMatrix();
	}

	private static final java.util.Map<String, Identifier> IDS = new java.util.HashMap<>();

	static void sprite(GuiGraphicsExtractor g, String name, int x, int y, int w, int h, int argb) {
		int col = Fx.apply(argb);
		if ((col >>> 24) == 0) return;
		drawn[1]++;
		Identifier id = IDS.get(name);
		if (id == null) IDS.put(name, id = Identifier.fromNamespaceAndPath("nocten", name));
		HudBridge.blit(g, id, x, y, w, h, col);
	}

	/** Stretched sprite at fractional size (diamonds, ramps, icons). */
	static void spriteF(GuiGraphicsExtractor g, String name, float x, float y, float w, float h, int argb) {
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(w / 64f, h / 64f);
		sprite(g, name, 0, 0, 64, 64, argb);
		g.pose().popMatrix();
	}

	static void diamond(GuiGraphicsExtractor g, float cx, float cy, float size, int argb) { spriteF(g, "diamond", cx - size / 2, cy - size / 2, size, size, argb); }
	static void diamondRing(GuiGraphicsExtractor g, float cx, float cy, float size, int argb) { spriteF(g, "diamond_ring", cx - size / 2, cy - size / 2, size, size, onSurface(argb)); }
	static void icon(GuiGraphicsExtractor g, String name, float x, float y, float size, int argb) { spriteF(g, ICONS.computeIfAbsent(name, n -> "icon_" + n), x, y, size, size, onSurface(argb)); }
	private static final java.util.Map<String, String> ICONS = new java.util.HashMap<>();
	/** The mark in the theme's colours (frame in structure, Axis in selection; link and ink on a light surface). */
	static void mark(GuiGraphicsExtractor g, float x, float y, float size) {
		Themes.Colors c = colors();
		if (light) BrandArt.mark(g, x, y, size, solid(lightPalette().link()), ink(), true);
		else BrandArt.mark(g, x, y, size, solid(c.structure()), solid(c.selection()), true);
	}
	static void caret(GuiGraphicsExtractor g, float cx, float cy, float size, int argb) { spriteF(g, "caret", cx - size / 2, cy - size / 2, size, size, argb); }

	/** Nine-sliced sprite at fractional position and size (soft shadow, switch track). */
	static void spriteN(GuiGraphicsExtractor g, String name, float x, float y, float w, float h, int argb) {
		if (w <= 0 || h <= 0) return;
		int iw = Math.max(1, Math.round(w)), ih = Math.max(1, Math.round(h));
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(w / iw, h / ih);
		sprite(g, name, 0, 0, iw, ih, argb);
		g.pose().popMatrix();
	}

	/** Vertical fade: argb at the top, transparent at the bottom. */
	static void fadeDown(GuiGraphicsExtractor g, float x, float y, float w, float h, int argb) { spriteF(g, "fade_v", x, y, w, h, argb); }

	/**
	 * A straight stroke from (x0, y0) to (x1, y1), drawn as one rotated quad instead of a staircase of 1-gu rectangles
	 * (audit #13). A faint wider quad under it softens the edge where the GUI pipeline has no anti-aliasing.
	 */
	static void line(GuiGraphicsExtractor g, float x0, float y0, float x1, float y1, float th, int argb) {
		float dx = x1 - x0, dy = y1 - y0, len = (float) Math.sqrt(dx * dx + dy * dy);
		if (len < 1e-3f) return;
		g.pose().pushMatrix();
		g.pose().translate(x0, y0);
		g.pose().rotate((float) Math.atan2(dy, dx));
		int a = argb >>> 24;
		rect(g, -0.2f, -th / 2 - 0.8f, len + 0.4f, th + 1.6f, alpha(Math.round(a * 0.10f), argb)); // a wide soft skirt, then the tighter one: a smoother edge
		rect(g, -0.15f, -th / 2 - 0.35f, len + 0.3f, th + 0.7f, alpha(Math.round(a * 0.28f), argb));
		rect(g, -0.1f, -th / 2, len + 0.2f, th, argb);
		g.pose().popMatrix();
	}

	/**
	 * One physical pixel in the current pose's units (gu inside the HUD and Canvas screens). A 0.5-gu hairline is a
	 * single pixel at 1080p but half a pixel at 854x480, GUI scale 2, where it vanished: strokes use at least this.
	 */
	static float pixel(GuiGraphicsExtractor g) {
		var m = g.pose();
		float sx = (float) Math.sqrt(m.m00() * m.m00() + m.m01() * m.m01());
		double gs;
		try { gs = Minecraft.getInstance().getWindow().getGuiScale(); } catch (RuntimeException e) { gs = 1; }
		return 1f / (float) Math.max(1e-3, sx * Math.max(1, gs));
	}

	/** {@code gu}, but never thinner than one physical pixel. */
	static float hair(GuiGraphicsExtractor g, float gu) { return Math.max(gu, pixel(g)); }

	/** One rotated quad from (x0, y0) to (x1, y1), {@code th} thick (centred on the line); no under-stroke. */
	static void bar(GuiGraphicsExtractor g, float x0, float y0, float x1, float y1, float th, int argb) {
		float dx = x1 - x0, dy = y1 - y0, len = (float) Math.sqrt(dx * dx + dy * dy);
		if (len < 1e-4f || th <= 0) return;
		th = hair(g, th);
		g.pose().pushMatrix();
		g.pose().translate(x0, y0);
		g.pose().rotate((float) Math.atan2(dy, dx));
		// the "stroke" sprite has soft edges (half coverage at 10 % / 90 %), so 1.25x th shows th and bilinear sampling
		// anti-aliases the rotated edge; the plain rect stayed as a stair of pixels
		float h = th * 1.25f;
		g.pose().translate(0, -h / 2);
		g.pose().scale(len, h);
		sprite(g, "stroke", 0, 0, 1, 1, argb);
		g.pose().popMatrix();
	}

	/** A curve through the given points, as joined rotated strokes. */
	static void polyline(GuiGraphicsExtractor g, float[] xs, float[] ys, float th, int argb) {
		for (int i = 1; i < xs.length; i++) line(g, xs[i - 1], ys[i - 1], xs[i], ys[i], th, argb);
	}

	/** Horizontal fade: argb at the left edge, transparent at the right. */
	static void fadeRight(GuiGraphicsExtractor g, float x, float y, float w, float h, int argb) { spriteF(g, "fade_h", x, y, w, h, argb); }

	/** A dashed rectangle outline (3-u dashes, 2-u gaps): a thing that is there but hidden (HUD Studio's hidden widgets). */
	static void dashed(GuiGraphicsExtractor g, float x, float y, float w, float h, float th, int argb) {
		float dash = 3, step = 5;
		for (float t = 0; t < w; t += step) { float l = Math.min(dash, w - t); rect(g, x + t, y, l, th, argb); rect(g, x + t, y + h - th, l, th, argb); }
		for (float t = 0; t < h; t += step) { float l = Math.min(dash, h - t); rect(g, x, y + t, th, l, argb); rect(g, x + w - th, y + t, th, l, argb); }
	}

	static void hairline(GuiGraphicsExtractor g, float x, float y, float w) { rect(g, x, y, w, hair(g, highContrast() ? 1f : 0.67f), separator()); }

	/** Frosted glass panel: the blurred world shows through a deep tint, with a faint light edge. */
	static void glass(GuiGraphicsExtractor g, float x, float y, float w, float h) { glass(g, x, y, w, h, 0xD8); }

	static void glass(GuiGraphicsExtractor g, float x, float y, float w, float h, int a) {
		glassShape(g, x, y, w, h, alpha(highContrast() ? 255 : light ? Math.max(0xD0, tinted(a)) : tinted(a), glassFill()),
			light ? alpha(highContrast() ? 0xFF : edge(0x40), lightPalette().edge()) : alpha(edge(0x1E), 0xFFFFFF));
	}

	/** Glass alpha scaled by the Material tint (100% = as designed). */
	static int tinted(int a) { return (int) Math.clamp(Math.round(a * material().tintScale()), 0, 255); }
	/** Edge-light alpha scaled by the Material edge light. */
	static int edge(int a) { return (int) Math.clamp(Math.round(a * material().edgeScale()), 0, 255); }
	/** Shadow alpha scaled by the Material shadow. */
	static float shade(float a) { return (float) Math.clamp(a * material().shadowScale(), 0, 1); }

	/** A glass body and its edge, with round or sharp corners (Shape tab). Colours are final ARGB. */
	static void glassShape(GuiGraphicsExtractor g, float x, float y, float w, float h, int fill, int ring) {
		int ix = Math.round(x), iy = Math.round(y), iw = Math.round(w), ih = Math.round(h);
		if (sharp()) {
			rect(g, ix, iy, iw, ih, fill);
			if ((ring >>> 24) == 0) return;
			rect(g, ix, iy, iw, 1, ring);
			rect(g, ix, iy + ih - 1, iw, 1, ring);
			rect(g, ix, iy + 1, 1, ih - 2, ring);
			rect(g, ix + iw - 1, iy + 1, 1, ih - 2, ring);
			return;
		}
		sprite(g, "glass", ix, iy, iw, ih, fill);
		if ((ring >>> 24) != 0) sprite(g, "glass_ring", ix, iy, iw, ih, ring);
	}

	/** Soft darkening of the whole screen so text on the blurred world stays legible. Never lighter than High contrast asks. */
	static void veil(GuiGraphicsExtractor g, float w, float h, int a) { veil(g, w, h, a, MenuSpace.fromHud(96), MenuSpace.fromHud(56)); }

	/** {@link #veil} where the HUD's band at the bottom is {@code band} tall in the caller's units (fading over {@code soft}). */
	static void veil(GuiGraphicsExtractor g, float w, float h, int a, float band, float soft) {
		if (highContrast()) a = VEIL_HC;
		// on a light surface the veil is a pale sheet, never thinner than ink needs over the darkest world
		else if (light) {
			// the sheet thins out over the HUD's band at the bottom, so the hotbar, hearts and thread (drawn for the world,
			// not for paper) keep the blurred world behind them; menus put nothing but surfaced chips there
			a = Math.round(a * lightPalette().screenVeilA() / (float) VEIL);
			rect(g, 0, 0, w, h - band, alpha(a, veilColor()));
			fadeDown(g, 0, h - band, w, soft, alpha(a, veilColor()));
			return;
		}
		rect(g, 0, 0, w, h, alpha(a, veilColor()));
	}

	// ---- surfaces (spec 2.4): one hairline edge, one shadow, no sheen, no glow, no ornament ----

	/**
	 * A rounded rectangle of radius {@code r} units (the glass nine-slice scaled so its corner is {@code r}); square
	 * with the Shape tab's sharp corners. {@code ring} (ARGB, 0 for none) draws its edge.
	 */
	static void round(GuiGraphicsExtractor g, float x, float y, float w, float h, float r, int fill, int ring) {
		if (w <= 0 || h <= 0) return;
		if (sharp() || r <= 0.2f) {
			rect(g, x, y, w, h, fill);
			if ((ring >>> 24) != 0) {
				float t = hair(g, HAIRLINE);
				rect(g, x, y, w, t, ring);
				rect(g, x, y + h - t, w, t, ring);
				rect(g, x, y + t, t, h - 2 * t, ring);
				rect(g, x + w - t, y + t, t, h - 2 * t, ring);
			}
			return;
		}
		// the glass sprite's corner is about 6 of its 7-unit border: scale it so the corner is r
		float k = Math.max(0.05f, r / 6f);
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(k, k);
		spriteN(g, "glass", 0, 0, w / k, h / k, fill);
		if ((ring >>> 24) != 0) spriteN(g, "glass_ring", 0, 0, w / k, h / k, ring);
		g.pose().popMatrix();
	}

	/** The one shadow of a floating surface: offset 3 u down, about 8 u soft, 22% black (15% on Paper). None with High contrast. */
	static void shadow(GuiGraphicsExtractor g, float x, float y, float w, float h) {
		if (highContrast()) return;
		spriteN(g, "soft", x - 8, y - 8 + 3, w + 16, h + 16, alpha(shade(light ? 0.15f : 0.22f) * 1.6f, 0x000000));
	}

	/** Panel edge: the ink at 18% (24% on Paper); solid with High contrast. */
	static int panelEdge() { return highContrast() ? alpha(light ? 0xFF : 0xC0, fg()) : alpha(light ? 0x3D : 0x2E, fg()); }

	/** The glass colour of menu surfaces: the theme's deep glass, the card on Paper. */
	static int surface() { return light ? lightPalette().card() : mix(colors().deep(), colors().background(), 0.55f); }

	/**
	 * The primary surface of a screen: 92% glass (Material tint honoured, never thinner than text needs), one hairline
	 * edge and one shadow. High contrast: opaque. No sheen, no inner glow, no ornament: the screen's thread is its mark.
	 */
	static void panel(GuiGraphicsExtractor g, float x, float y, float w, float h) {
		shadow(g, x, y, w, h);
		int a = highContrast() ? 0xFF : light ? Math.max(0xEC, tinted(0xF5)) : Math.max(0xC8, tinted(0xEB));
		round(g, x, y, w, h, R_PANEL, alpha(a, surface()), panelEdge());
	}

	/** {@link #panel}; {@code accentX} is kept for callers and no longer draws a node on the edge (spec 1, Remove). */
	static void panel(GuiGraphicsExtractor g, float x, float y, float w, float h, float accentX) { panel(g, x, y, w, h); }

	/** A popover (dropdown, drawer, tooltip, toast): 98% glass, a hairline edge and one shadow, so nothing shows through. */
	static void popover(GuiGraphicsExtractor g, float x, float y, float w, float h) {
		shadow(g, x, y, w, h);
		round(g, x, y, w, h, R_PANEL - 2, alpha(highContrast() ? 0xFF : 0xFA, surface()), panelEdge());
	}

	/** A modal's surface: opaque, with a hairline edge and one shadow. */
	static void modalSurface(GuiGraphicsExtractor g, float x, float y, float w, float h) {
		shadow(g, x, y, w, h);
		round(g, x, y, w, h, R_PANEL, solid(surface()), panelEdge());
	}

	/**
	 * Keyboard focus (spec 2.5): a 1-u ring (1.5 u with High contrast) 1.5 u outside the target, in the focus colour.
	 * Rounded like the controls it frames.
	 */
	static void focusRing(GuiGraphicsExtractor g, Rect r) { focusRing(g, r.x(), r.y(), r.w(), r.h(), 1f); }

	static void focusRing(GuiGraphicsExtractor g, float x, float y, float w, float h, float opacity) {
		if (opacity <= 0.01f) return;
		int col = alpha(opacity * ((focusColor() >>> 24) / 255f), focusColor());
		float o = 1.5f, t = highContrast() ? 1.5f : 1f;
		x -= o + t; y -= o + t; w += 2 * (o + t); h += 2 * (o + t);
		if (sharp()) {
			rect(g, x, y, w, t, col);
			rect(g, x, y + h - t, w, t, col);
			rect(g, x, y + t, t, h - 2 * t, col);
			rect(g, x + w - t, y + t, t, h - 2 * t, col);
			return;
		}
		// the ring sprite is a hairline: two nested rings give the 1-u stroke
		float k = (R_CONTROL + o + t) / 6f;
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(k, k);
		for (float i = 0; i < t - 0.01f; i += 0.5f) spriteN(g, "glass_ring", i / k, i / k, (w - 2 * i) / k, (h - 2 * i) / k, col);
		g.pose().popMatrix();
	}

	/** A short explanation (tooltip, hover description): an opaque popover, caption text. */
	static void tooltip(GuiGraphicsExtractor g, String s, float x, float y, float maxW, float opacity, float screenW) {
		if (opacity <= 0.01f) return;
		float k = CAPTION, lead = 9;
		List<String> lines = wrap(s, STRONG, k, maxW - 12);
		float w = 0;
		for (String l : lines) w = Math.max(w, width(l, STRONG, k));
		w += 12;
		float h = lines.size() * lead + 8;
		x = Math.clamp(x, 4, Math.max(4, screenW - w - 4));
		float prev = Fx.fade(opacity);
		try {
			popover(g, x, y, w, h);
			float ty = y + 4.5f;
			for (String l : lines) { text(g, l, x + 6, ty, k, ink(), STRONG); ty += lead; }
		} finally { Fx.restore(prev); }
	}

	/** {@link #tooltip} beside the thing it explains, vertically centred on {@code cy}. */
	static void tooltipBeside(GuiGraphicsExtractor g, String s, float x, float cy, float maxW, float opacity, float screenW) {
		if (opacity <= 0.01f) return;
		float k = CAPTION, lead = 9;
		List<String> lines = wrap(s, STRONG, k, maxW - 12);
		tooltip(g, s, x, cy - (lines.size() * lead + 8) / 2, maxW, opacity, screenW);
	}

	/** The rail passes through the title: one node on the thread marks the screen you are on. */
	static void railTitle(GuiGraphicsExtractor g, String title, float x, float y, float rail) {
		diamond(g, rail, y + 6, 7, solid(surface()));
		diamondRing(g, rail, y + 6, 7, solid(accent()));
		diamond(g, rail, y + 6, 3, solid(accent()));
		header(g, title, x, y);
	}

	/** The screen's frame thread, from the title down to {@code bottom}. */
	static void frame(GuiGraphicsExtractor g, String title, float x, float y, float bottom) {
		float rail = x - GUTTER;
		rect(g, rail - THREAD / 2, y - PAD, hair(g, THREAD), bottom - y + PAD, alpha(0xD0, thread()));
		railTitle(g, title, x, y, rail);
	}

	/** Full page with an inset thread, title and divider. Contents start at y = 40. */
	static void page(GuiGraphicsExtractor g, String title, float left, float right, float bottom) {
		panel(g, left - 20, PAD, right - left + 32, bottom - PAD);
		frame(g, title, left, MARGIN, bottom - GUTTER);
		hairline(g, left, 34, right - left);
	}

	/**
	 * A quiet glass card. {@code active}: the selected state of a card (a choice among cards): the thread colour on its
	 * edge and a faint thread fill. No light, no outline glow.
	 */
	static void card(GuiGraphicsExtractor g, float x, float y, float w, float h, boolean active) {
		if (active) { litFace(g, x, y, w, h, 1); return; }
		round(g, x, y, w, h, R_CONTROL, alpha(highContrast() ? 255 : light ? 0xC0 : 0x9C, glassFill()), separator());
	}

	/** The selected face of a card, {@code t} 0..1: a faint thread fill and a thread edge. High contrast: opaque and solid. */
	static void litFace(GuiGraphicsExtractor g, float x, float y, float w, float h, float t) {
		if (t <= 0.01f) return;
		if (highContrast()) {
			round(g, x, y, w, h, R_CONTROL, solid(mix(glassFill(), accent(), (light ? 0.14f : 0.45f) * t)), alpha(t, fg()));
			return;
		}
		round(g, x, y, w, h, R_CONTROL, alpha(Math.round((light ? 0xD8 : 0xB0) * Math.max(t, 0.6f)), mix(glassFill(), accent(), (light ? 0.10f : 0.16f) * t)),
			alpha(0.35f + 0.55f * t, accent()));
	}

	/** A fact with an optional leading line icon: plain text, no capsule (spec 1); {@code active} draws it as ink. */
	static float chip(GuiGraphicsExtractor g, String label, float x, float cy, float maxWidth, boolean active) {
		return chip(g, label, x, cy, maxWidth, active, null);
	}

	/** The width {@link #chip} takes for this label. */
	static float chipWidth(String label, float maxWidth, String icon) {
		float iw = icon == null ? 0 : 10;
		return width(fitLabel(label, STRONG, SMALL, maxWidth - 10 - iw), STRONG, SMALL) + 10 + iw;
	}

	static float chip(GuiGraphicsExtractor g, String label, float x, float cy, float maxWidth, boolean active, String icon) {
		float iw = icon == null ? 0 : 10;
		String value = fitLabel(label, STRONG, SMALL, maxWidth - 10 - iw);
		float w = width(value, STRONG, SMALL) + 10 + iw;
		if (icon != null) icon2(g, icon, x + 4, cy - 4, 8, active ? alpha(0.9f, fg()) : alpha(0.6f, fg()));
		text(g, value, x + 5 + iw, capTop(cy, SMALL), SMALL, active ? ink() : dim(), STRONG);
		return w;
	}

	// ---- interaction states (spec 2.5): selection, hover and keyboard focus are independent ----
	// selected / current: a 2-u thread bar 12 u tall at the row's start, ink text.
	// hover: a 6% ink fill (7% on Paper), radius 3 u. Keyboard focus: that fill plus a 1-u ring 1.5 u outside.
	// pressed: 10% (12% on Paper). Disabled: ink at 45%, no fill. High contrast: an opaque band, the bar kept.

	/** The hover (or focus) fill, {@code t} its 0..1 fade. */
	static void hoverFill(GuiGraphicsExtractor g, float x, float y, float w, float h, float t) {
		if (t <= 0.01f) return;
		if (highContrast()) { round(g, x, y, w, h, R_CONTROL, alpha(t, mix(glassFill(), accent(), light ? 0.16f : 0.42f)), alpha(0.6f * t, fg())); return; }
		round(g, x, y, w, h, R_CONTROL, alpha((light ? 0.07f : 0.06f) * t, fg()), 0);
	}

	/** The pressed fill. */
	static void pressFill(GuiGraphicsExtractor g, float x, float y, float w, float h) {
		if (highContrast()) { round(g, x, y, w, h, R_CONTROL, solid(mix(glassFill(), accent(), light ? 0.24f : 0.55f)), solid(fg())); return; }
		round(g, x, y, w, h, R_CONTROL, alpha(light ? 0.12f : 0.10f, fg()), 0);
	}

	/** Hover or pressed fill of a quiet control (a link, an action, a count). */
	static void quietFill(GuiGraphicsExtractor g, Rect r, boolean hot, boolean pressed) {
		if (pressed) pressFill(g, r.x(), r.y(), r.w(), r.h());
		else if (hot) hoverFill(g, r.x(), r.y(), r.w(), r.h(), 1);
	}

	/** The current / selected mark: a 2-u thread bar, 12 u tall, centred on {@code cy} at {@code x}. */
	static void selectBar(GuiGraphicsExtractor g, float x, float cy, float t) {
		if (t <= 0.01f) return;
		float h = 12;
		rect(g, x - ACTIVE / 2, cy - h / 2, ACTIVE, h, alpha(t, highContrast() ? fg() : accent()));
	}

	/** The fill of the focused row of a list ({@code t} its fade), the row {@code h} tall centred on {@code cy}. */
	static void backlight(GuiGraphicsExtractor g, float x, float cy, float w, float h, float t) { hoverFill(g, x, cy - h / 2, w, h, t); }

	/** The fill behind a focused tab, card or column head, centred on (cx, cy). */
	static void halo(GuiGraphicsExtractor g, float cx, float cy, float w, float h, float t) { hoverFill(g, cx - w / 2, cy - h / 2, w, h, t); }

	/** The chosen tab's or segment's underline: 1.2 u in the thread colour, no glow; {@code t} fades it. */
	static void underline(GuiGraphicsExtractor g, float x, float y, float w, float t) {
		if (t <= 0.01f) return;
		rect(g, x, y, w, hair(g, highContrast() ? 1.5f : 1.2f), alpha(t, highContrast() ? fg() : accent()));
	}

	/**
	 * A small line icon for menu entries: {@code size} units square, 60% ink that brightens with {@code lit} (0..1).
	 * Icons sit in their own column, so text never shifts between rows with and without one.
	 */
	static void glyph(GuiGraphicsExtractor g, String name, float x, float cy, float size, float lit, boolean enabled) {
		if (name == null) return;
		float a = enabled ? 0.62f + 0.38f * lit : 0.45f;
		int col = highContrast() ? alpha(enabled ? 1f : 0.6f, fg()) : alpha(a, fg());
		icon2(g, name, x, cy - size / 2, size, col);
	}

	/** A dropdown item: the hover or focus fill, the current value marked by the thread bar and ink, the others secondary. */
	static float menuItem(GuiGraphicsExtractor g, Rect b, String label, boolean chosen, boolean focus) { return menuItem(g, b, label, chosen, focus, 0); }

	/** {@code inset} keeps the right end clear for what the caller draws there (swatches). */
	static float menuItem(GuiGraphicsExtractor g, Rect b, String label, boolean chosen, boolean focus, float inset) {
		if (focus) hoverFill(g, b.x(), b.y(), b.w(), b.h(), 1);
		float cy = b.y() + b.h() / 2;
		if (chosen) selectBar(g, b.x() + 2, cy, 1);
		text(g, fitLabel(label, STRONG, BODY, b.w() - 14 - inset), b.x() + 8, capTop(cy, BODY), BODY, chosen || focus ? ink() : dim(), STRONG);
		return b.x() + 8;
	}

	// Page titles and subordinate headings share a face, with metadata one step quieter.
	static float header(GuiGraphicsExtractor g, String title, float x, float y) {
		return text(g, title, x, y, ENTRY, ink(), TITLE);
	}

	static float section(GuiGraphicsExtractor g, String title, float x, float y) {
		return text(g, title, x, y, H2, ink(), TITLE);
	}

	/** Keep the right-hand value clear, even with a long world name or a wider theme font. */
	static String fitLabel(String label, Style style, float k, float available) {
		if (width(label, style, k) <= available) return label;
		if (width("…", style, k) > available) return "";
		int end = 0, limit = label.length();
		while (end < limit) {
			int mid = (end + limit + 1) / 2;
			if (width(label.substring(0, mid) + "…", style, k) <= available) end = mid;
			else limit = mid - 1;
		}
		if (end > 0 && Character.isHighSurrogate(label.charAt(end - 1))) end--;
		return label.substring(0, end) + "…";
	}

	/** The focused row of a list: the fill, inset 1 u from the row's edges ({@code t} its fade). */
	static void selectedRow(GuiGraphicsExtractor g, float x, float cy, float w, float rowHeight) { selectedRow(g, x, cy, w, rowHeight, 1); }

	static void selectedRow(GuiGraphicsExtractor g, float x, float cy, float w, float rowHeight, float t) {
		hoverFill(g, x, cy - (rowHeight - 2) / 2, w, rowHeight - 2, t);
	}

	/**
	 * A button (spec 2.6). Primary: the thread fill with the highest-contrast ink, one per surface. Otherwise quiet:
	 * transparent with a hairline edge, the hover fill, the pressed fill. {@code danger} draws its label in danger text.
	 */
	static void button(GuiGraphicsExtractor g, Rect r, String label, boolean primary, boolean danger, boolean hot, boolean pressed, float k) {
		if (primary) {
			int fill = highContrast() ? fg() : accent();
			if (pressed) fill = mix(fill, 0x000000, 0.08f);
			else if (hot) fill = mix(fill, light ? 0x000000 : 0xFFFFFF, 0.08f);
			float in = pressed ? 0.5f : 0;
			round(g, r.x() + in, r.y() + in, r.w() - 2 * in, r.h() - 2 * in, R_CONTROL, solid(fill), 0);
			int ink = light || highContrast() ? solid(light ? lightPalette().card() : colors().background()) : solid(colors().background());
			textCenter(g, label, r.x() + r.w() / 2, capTop(r.y() + r.h() / 2, k), k, ink, STRONG);
			return;
		}
		round(g, r.x(), r.y(), r.w(), r.h(), R_CONTROL, 0, highContrast() ? alpha(0xC0, fg()) : alpha(light ? 0x50 : 0x40, fg()));
		quietFill(g, r, hot, pressed);
		textCenter(g, label, r.x() + r.w() / 2, capTop(r.y() + r.h() / 2, k), k, danger ? dangerText() : ink(), STRONG);
	}

	/** The surface of a button drawn by its caller: {@link #button}'s primary or quiet look without the label. */
	static void buttonSurface(GuiGraphicsExtractor g, Rect r, boolean primary, boolean hot) {
		if (primary) { round(g, r.x(), r.y(), r.w(), r.h(), R_CONTROL, solid(hot ? mix(accent(), light ? 0x000000 : 0xFFFFFF, 0.08f) : accent()), 0); return; }
		round(g, r.x(), r.y(), r.w(), r.h(), R_CONTROL, 0, alpha(light ? 0x50 : 0x40, fg()));
		if (hot) hoverFill(g, r.x(), r.y(), r.w(), r.h(), 1);
	}

	/** The label colour on a {@link #buttonSurface}: the surface's ink on the primary fill. */
	static int onPrimary() { return solid(light ? lightPalette().card() : colors().background()); }

	/** A quiet action (spec 2.6): link-coloured text, the hover fill behind it. Returns the text width. */
	static float actionLink(GuiGraphicsExtractor g, String label, float x, float y, float k, boolean hot) {
		float w = width(label, STRONG, k);
		if (hot) hoverFill(g, x - 3, y - 2.5f, w + 6, 10 * legible(k) + 4, 1);
		text(g, label, x, y, k, hot ? ink() : link(), STRONG);
		return w;
	}

	/** The one Back control (spec 4): "← Back" and its Esc keycap. Returns its hit box. */
	static Rect backLink(GuiGraphicsExtractor g, float x, float y, double mx, double my) {
		float tw = width("← Back", STRONG, BODY);
		Rect box = new Rect(x - 3, y - 3, tw + 6 + 4 + keycapWidth("Esc"), 10 * legible(BODY) + 5);
		boolean hot = box.hit(mx, my);
		if (hot) hoverFill(g, box.x(), box.y(), box.w(), box.h(), 1);
		text(g, "← Back", x, y, BODY, hot ? ink() : link(), STRONG);
		keycap(g, x + tw + 4, y + 0.6f, "Esc", null);
		return box;
	}

	/** A node on a timeline: hollow, or filled when it is the focused one. No light. */
	static void timelineNode(GuiGraphicsExtractor g, float x, float y, boolean selected) {
		float size = selected ? 9 : 6;
		diamond(g, x, y, size, selected ? solid(accent()) : solid(glassFill()));
		if (!selected || highContrast()) diamondRing(g, x, y, size, highContrast() ? ink() : solid(accent()));
	}

	// ---- controls (spec 2.6) ----
	/** A list bullet. Lists are not decorated with diamonds (spec 1): nothing is drawn; kept for callers' spacing. */
	static void marker(GuiGraphicsExtractor g, float cx, float cy, boolean focus) {}

	/** The hover or focus fill behind a row (dropdown items, the title-screen entry). */
	static void band(GuiGraphicsExtractor g, float x, float y, float w, float h) { hoverFill(g, x, y, w, h, 1); }

	/** Diamond knob: solid ink (on), or the glass with an ink edge (off). */
	static void knob(GuiGraphicsExtractor g, float cx, float cy, float size, boolean on) {
		if (on) { diamond(g, cx, cy, size, solid(light ? lightPalette().card() : colors().background())); diamondRing(g, cx, cy, size, solid(fg())); }
		else {
			diamond(g, cx, cy, size, solid(light ? lightPalette().card() : mix(colors().deep(), colors().background(), 0.5f)));
			diamondRing(g, cx, cy, size, alpha(0xE6, fg()));
		}
	}

	/** Toggle, right-aligned at {@code right}. Returns its hit box. */
	static Rect toggle(GuiGraphicsExtractor g, float right, float cy, boolean on) { return toggle(g, right, cy, on ? 1 : 0); }

	static Rect toggle(GuiGraphicsExtractor g, float right, float cy, float t) { return toggle(g, right, cy, t, t >= 0.5f); }

	/**
	 * The switch (spec 2.6): a 22 x 10 u track with 3-u corners, a 7-u diamond knob travelling 12 u. Off: an outlined
	 * track; on: the solid thread with a glass-coloured knob and an ink edge. {@code t} is the animation's linear
	 * progress toward on (Canvas animates it over 120 ms); the knob eases out (outCubic), no overshoot, no glow.
	 */
	static Rect toggle(GuiGraphicsExtractor g, float right, float cy, float t, boolean on) {
		t = Math.clamp(t, 0f, 1f);
		float kt = Fx.travel() ? (float) (on ? dev.caspel.nocten.core.Ease.outCubic(t) : 1 - dev.caspel.nocten.core.Ease.outCubic(1 - t)) : (on ? 1 : 0);
		float w = 22, h = 10, x = right - w, y = cy - h / 2;
		int onCol = highContrast() ? fg() : accent();
		round(g, x, y, w, h, R_CONTROL, alpha(t, onCol), alpha(highContrast() ? 0xFF : Math.round(0xB0 * (1 - t) + 0xFF * t), t >= 0.5f ? onCol : fg()));
		float kx = x + 5 + 12 * kt;
		if (t >= 0.5f) {
			diamond(g, kx, cy, 7, solid(light ? lightPalette().card() : colors().background()));
			diamondRing(g, kx, cy, 7, solid(light ? lightPalette().ink() : 0xFFFFFF));
		} else {
			diamond(g, kx, cy, 7, solid(light ? lightPalette().card() : mix(colors().deep(), colors().background(), 0.5f)));
			diamondRing(g, kx, cy, 7, alpha(0xE6, fg()));
		}
		return new Rect(x - 3, cy - 8, w + 6, 16);
	}

	/**
	 * Slider track from x to x+w with t in 0..1 (spec 2.6): a 0.8-u inactive line, a 1.6-u active line and an 8-u
	 * diamond knob. No glow. Returns its hit box.
	 */
	static Rect slider(GuiGraphicsExtractor g, float x, float cy, float w, double t, boolean focus) {
		float k = (float) Math.clamp(t, 0, 1) * w;
		rect(g, x, cy - 0.4f, w, hair(g, 0.8f), alpha(highContrast() ? 0xFF : 0x70, fg()));
		rect(g, x, cy - 0.8f, k, 1.6f, solid(highContrast() ? fg() : accent()));
		knob(g, x + k, cy, 8, true);
		return new Rect(x - 5, cy - 8, w + 10, 16);
	}

	/** Gradient track (read-out of a colour channel): stops sampled across the width, a knob at t. */
	static void gradientTrack(GuiGraphicsExtractor g, float x, float cy, float w, int[] stops, double t) {
		int n = Math.round(w);
		for (int i = 0; i < n; i++) {
			float p = i / (float) Math.max(1, n - 1) * (stops.length - 1);
			int a = (int) Math.floor(p), b = Math.min(stops.length - 1, a + 1);
			rect(g, x + i, cy - 0.75f, 1.02f, 1.5f, solid(mix(stops[a], stops[b], p - a)));
		}
		float k = x + (float) Math.clamp(t, 0, 1) * w;
		knob(g, k, cy, 7, true);
	}

	/** Choices right-aligned at {@code right}: a segmented choice. Returns hit boxes, left to right. */
	static Rect[] choices(GuiGraphicsExtractor g, float right, float y, String[] opts, int chosen, float k) {
		return choices(g, right, y, opts, chosen, k, -1, -1);
	}

	static float choicesWidth(String[] opts, float k) {
		float total = -SEG_GAP;
		for (String o : opts) total += width(o, STRONG, k) + SEG_GAP;
		return total;
	}

	/** Between options: 6 u of padding on each side (spec 2.6). */
	private static final float SEG_GAP = 12;

	static Rect[] choices(GuiGraphicsExtractor g, float right, float y, String[] opts, int chosen, float k, double mx, double my) {
		return segments(g, right - choicesWidth(opts, k), y, opts, chosen, k, mx, my, chosen);
	}

	/** {@link #choices} with the underline at {@code shown} (a fractional index, animated by the caller: 120 ms outCubic). */
	static Rect[] choices(GuiGraphicsExtractor g, float right, float y, String[] opts, int chosen, float k, double mx, double my, float shown) {
		return segments(g, right - choicesWidth(opts, k), y, opts, chosen, k, mx, my, shown);
	}

	static Rect[] segments(GuiGraphicsExtractor g, float x, float y, String[] opts, int chosen, float k, double mx, double my) {
		return segments(g, x, y, opts, chosen, k, mx, my, chosen);
	}

	/**
	 * A segmented choice (spec 2.6): the options as text; the chosen one in ink with a 1.2-u underline, which sits at
	 * {@code shown} (it slides between options when the caller animates it); the others secondary, the one under the
	 * pointer on the hover fill. No baseline, no glow, no pills.
	 */
	static Rect[] segments(GuiGraphicsExtractor g, float x, float y, String[] opts, int chosen, float k, double mx, double my, float shown) {
		float base = y + 10 * legible(k) + 1.4f;
		Rect[] out = new Rect[opts.length];
		float[] xs = SEG_X.length >= opts.length ? SEG_X : (SEG_X = new float[opts.length]);
		float[] ws = SEG_W.length >= opts.length ? SEG_W : (SEG_W = new float[opts.length]);
		float cx = x;
		for (int i = 0; i < opts.length; i++) {
			float w = width(opts[i], STRONG, k);
			xs[i] = cx;
			ws[i] = w;
			Rect r = new Rect(cx - SEG_GAP / 2 + 1, y - 3, w + SEG_GAP - 2, base - y + 5);
			boolean on = i == chosen, hot = !on && r.hit(mx, my);
			if (hot) hoverFill(g, r.x(), r.y(), r.w(), r.h(), 1);
			if (on && highContrast()) round(g, cx - 3, y - 2.5f, w + 6, base - y + 3, R_SMALL, solid(mix(glassFill(), accent(), light ? 0.14f : 0.45f)), 0);
			text(g, opts[i], cx, y, k, on ? ink() : dim(), STRONG);
			out[i] = r;
			cx += w + SEG_GAP;
		}
		if (chosen >= 0 && chosen < opts.length) {
			float s = Math.clamp(shown, 0, opts.length - 1);
			int a = (int) Math.floor(s), b = Math.min(opts.length - 1, a + 1);
			float f = s - a, ux = xs[a] + (xs[b] - xs[a]) * f, uw = ws[a] + (ws[b] - ws[a]) * f;
			underline(g, ux, base, uw, 1);
		}
		return out;
	}

	private static float[] SEG_X = new float[8], SEG_W = new float[8];

	/** The width of a keycap for {@code key} (spec 2.6: 3 u of padding each side). */
	static float keycapWidth(String key) { return width(key, STRONG, SMALL) + 6; }

	/** Keycap (spec 2.6): a 3-u-radius cap with a hairline edge, the key in ink, then the action in secondary text. Returns the end x. */
	static float keycap(GuiGraphicsExtractor g, float x, float y, String key, String action) {
		float kw = keycapWidth(key), h = 10 * legible(SMALL) + 1.5f;
		round(g, x, y - 2, kw, h, R_CONTROL, alpha(highContrast() ? 255 : light ? 0xD0 : 0x90, glassFill()), alpha(highContrast() ? 0xC0 : light ? 0x50 : 0x48, fg()));
		text(g, key, x + 3, y, SMALL, ink(), STRONG);
		float end = x + kw + 3;
		if (action != null) end += text(g, action, end, y, SMALL, dim(), STRONG) + 9;
		return end;
	}

	static float keycapsWidth(String... pairs) {
		float w = 0;
		for (int i = 0; i < pairs.length; i += 2) w += keycapWidth(pairs[i]) + 3 + width(pairs[i + 1], STRONG, SMALL) + 9;
		return w - 9;
	}

	/** A row of keycaps centred on cx. */
	static void keycaps(GuiGraphicsExtractor g, float cx, float y, String... pairs) {
		float x = cx - keycapsWidth(pairs) / 2;
		for (int i = 0; i < pairs.length; i += 2) x = keycap(g, x, y, pairs[i], pairs[i + 1]);
	}

	/** A dropdown's inner padding, the same before the text and after the caret. */
	static final float DROP_PAD = 5;

	/** Current value and a downward chevron; the text starts at {@code x}. Returns the hit box. */
	static Rect dropdown(GuiGraphicsExtractor g, float x, float y, String label, float k) {
		return dropdown(g, x - DROP_PAD, y - 3, dropdownWidth(label, k), label, k, false);
	}

	/** The outer width of {@link #dropdown(GuiGraphicsExtractor, float, float, String, float)} for this label. */
	static float dropdownWidth(String label, float k) { return width(label, STRONG, k) + 2 * DROP_PAD + 9; }

	/** A dropdown trigger (spec 2.6): a hairline edge, the value, the chevron; pressed while its list is open. */
	static Rect dropdown(GuiGraphicsExtractor g, float x, float y, float w, String label, float k, boolean open) {
		round(g, x, y, w, 15, R_CONTROL, open ? alpha(light ? 0.12f : 0.10f, fg()) : 0, highContrast() ? alpha(0xC0, fg()) : alpha(light ? 0x50 : 0x44, fg()));
		text(g, fitLabel(label, STRONG, k, w - 2 * DROP_PAD - 9), x + DROP_PAD, capTop(y + 7.5f, k), k, ink(), STRONG);
		caret(g, x + w - DROP_PAD - 2.5f, y + 7.5f, 5, dim());
		return new Rect(x, y, w, 15);
	}

	/**
	 * A text field (spec 2.6): a well with a hairline edge (the focus colour while typing), a magnifying glass, the text
	 * or a placeholder, a caret at {@code caret} when focused, a selection when {@code all}, and a clear button once
	 * there is text. Returns {field, clear-or-null}.
	 */
	static Rect[] field(GuiGraphicsExtractor g, float x, float y, float w, float h, String text, String placeholder, boolean focused,
			int caret, boolean all, float k) {
		var c = colors();
		int ring = focused ? focusColor() : alpha(highContrast() ? 0xC0 : light ? 0x50 : 0x44, fg());
		round(g, x, y, w, h, R_CONTROL, light ? alpha(0xFF, glassFill()) : alpha(highContrast() ? 0xFF : 0x70, mix(c.background(), c.deep(), 0.4f)), ring);
		float ty = capTop(y + h / 2, k);
		icon2(g, "search", x + 5, y + h / 2 - 4.5f, 9, focused ? ink() : dim());
		float tx = x + 18;
		Rect clear = null;
		boolean blink = (System.currentTimeMillis() / 530) % 2 == 0;
		if (text.isEmpty()) {
			text(g, placeholder, tx, ty, k, faint(), STRONG);
			if (focused && blink) rect(g, tx, ty - 1, 0.8f, 10.5f * k, solid(accent()));
		} else {
			float tw = width(text, STRONG, k);
			if (all) rect(g, tx - 1, ty - 1.5f, tw + 2, 11.5f * k, alpha(0x70, accent()));
			text(g, text, tx, ty, k, ink(), STRONG);
			if (focused && !all && blink) {
				float cx = tx + width(text.substring(0, Math.clamp(caret, 0, text.length())), STRONG, k);
				rect(g, cx + 0.3f, ty - 1, 0.8f, 10.5f * k, solid(accent()));
			}
			icon2(g, "close", x + w - 14, y + h / 2 - 4, 8, dim());
			clear = new Rect(x + w - 18, y, 18, h);
		}
		return new Rect[] {new Rect(x, y, w, h), clear};
	}

	/** One of the small line icons (search, close, check, folder), tinted. */
	static void icon2(GuiGraphicsExtractor g, String name, float x, float y, float size, int argb) {
		spriteF(g, ICONS.computeIfAbsent(name, n -> "icon_" + n), x, y, size, size, onSurface(argb));
	}

	/** Brand lockup: the Axis mark, the name, and "by Caspel". */
	static void lockup(GuiGraphicsExtractor g, float x, float y, float markSize) {
		mark(g, x, y, markSize);
		float tx = x + markSize + 1.5f; // "Close" lockup (docs/design/logo): the name sits nearer the mark
		if (!BrandArt.wordmarkAt(g, tx, y + markSize * 0.5f - 6 + 1.75f * H1, CAP_GU * H1, ink())) text(g, "Nocten", tx, y + markSize * 0.5f - 6, H1, WHITE, TITLE);
		text(g, "by Caspel", tx + width("Nocten", TITLE, H1) + 5, y + markSize * 0.5f - 3.6f, SMALL, link(), STRONG);
	}
}
