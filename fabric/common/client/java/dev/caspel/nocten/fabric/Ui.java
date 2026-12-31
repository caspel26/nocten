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
	static Style TEXT = font("ui"), STRONG = font("strong"), TITLE = font("title"), NAMES = font("names"), ITEM = STRONG;
	private static ThemeStyle.Type synced;

	/**
	 * Font rasterisation density (audit #01). Minecraft samples TrueType glyph sheets with NEAREST filtering and no
	 * mipmaps, so a glyph sheet much finer than the screen is minified by dropping texels: uneven stems and jagged
	 * diagonals. Each face therefore exists at several oversample levels (font/ui_o2.json ... ui.json = 6) and the one
	 * closest to the window's physical pixels per gu is used: 720p 2, 1080p 3, 1440p 4, 4K 6.
	 */
	private static String density = "";

	static String densityFor(int windowHeight) {
		double ppu = windowHeight / 360.0;
		return ppu < 2.5 ? "_o2" : ppu < 3.5 ? "_o3" : ppu < 4.75 ? "_o4" : "";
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
		synced = t;
		density = d;
		clearRuns(); // the faces change: their runs (widths) belong to the old ones
		NAMES = font("names");
		TEXT = t.text() == ThemeStyle.Face.PLEX ? font("ui") : face(t.text(), false);
		STRONG = face(t.text(), t.semibold());
		TITLE = face(t.titles(), true);
		ITEM = face(t.names(), t.semibold());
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

	static final int WHITE = 0xFFFFFFFF;

	private static Style font(String name) {
		return Style.EMPTY.withFont(new FontDescription.Resource(Identifier.fromNamespaceAndPath("nocten", name + (density == null ? "" : density))));
	}

	static Font f() { return Minecraft.getInstance().font; }
	static Themes.Colors colors() { return NoctenState.shownColors(); }
	static int alpha(int a, int rgb) { return (Math.clamp(a, 0, 255) << 24) | (rgb & 0xFFFFFF); }
	static int alpha(float a, int rgb) { return alpha(Math.round(a * 255), rgb); }
	static int solid(int rgb) { return 0xFF000000 | rgb; }
	static float scale(GuiGraphicsExtractor g) { return Math.max(1f, g.guiHeight() / 360f); }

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
	static final int HOVER_MS = 80, FOCUS_MS = 100, TOGGLE_MS = 120, DROPDOWN_MS = 140, PANEL_MS = 200, TOOLTIP_DELAY_MS = 350;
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
	 * Text is never drawn smaller than it can be read: body text (requested at {@link #BODY} or larger) keeps a cap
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
		float min = (k >= BODY - 1e-3f ? MIN_BODY_PX : MIN_CAPTION_PX) / (CAP_GU * ppu);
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
	static void mark(GuiGraphicsExtractor g, float x, float y, float size) { spriteF(g, "mark", x, y, size, size, onSurface(WHITE)); }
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
	static void veil(GuiGraphicsExtractor g, float w, float h, int a) {
		if (highContrast()) a = VEIL_HC;
		// on a light surface the veil is a pale sheet, never thinner than ink needs over the darkest world
		else if (light) {
			// the sheet thins out over the HUD's band at the bottom, so the hotbar, hearts and thread (drawn for the world,
			// not for paper) keep the blurred world behind them; menus put nothing but surfaced chips there
			a = Math.round(a * lightPalette().screenVeilA() / (float) VEIL);
			rect(g, 0, 0, w, h - 96, alpha(a, veilColor()));
			fadeDown(g, 0, h - 96, w, 56, alpha(a, veilColor()));
			return;
		}
		rect(g, 0, 0, w, h, alpha(a, veilColor()));
	}

	/**
	 * Elevated panel with the material depth of ui/09 (audit #25): Glass mixed with Shade at about 90%, a soft 5-gu
	 * shadow 2 gu lower, a subtle 10% edge, a 0.5-gu top highlight at 15% white, rounded corners. High contrast: opaque
	 * with a strong edge.
	 */
	static void panel(GuiGraphicsExtractor g, float x, float y, float w, float h) { panel(g, x, y, w, h, Float.NaN); }

	/**
	 * {@link #panel}, with its top-edge thread and diamond node at {@code accentX} instead of the middle: a panel that
	 * belongs to something above it (the Theme inspector under its swatch) points at it. NaN: the middle; negative
	 * infinity: no node on the top edge (the caller puts it elsewhere, see {@link #tooltipBeside}).
	 */
	static void panel(GuiGraphicsExtractor g, float x, float y, float w, float h, float accentX) {
		var c = colors();
		boolean hc = highContrast();
		if (!hc) spriteN(g, "soft", x - 12, y - 10 + 2, w + 24, h + 24, alpha(shade(0.5f), c.shadow()));
		int fill = light ? lightPalette().card() : mix(c.deep(), c.background(), 0.55f);
		int a = hc ? 0xFF : light ? Math.max(0xEC, tinted(0xF5)) : Math.max(0xC0, tinted(0xE6));
		glassShape(g, x, y, w, h, alpha(a, fill), light ? alpha(hc ? 0xFF : edge(0x40), lightPalette().edge()) : alpha(hc ? 0x90 : edge(0x1A), 0xFFFFFF));
		rect(g, x + 5, y + 0.5f, w - 10, 0.5f, alpha(edge(light ? 0x60 : 0x26), 0xFFFFFF));
		if (!hc && w > 40 && h > 24) { // depth: a sheen falling from the top edge, and a darker foot
			if (!light) fadeDown(g, x + 3, y + 1, w - 6, Math.min(h * 0.5f, 70), alpha(edge(0x14), 0xFFFFFF));
			rect(g, x + 4, y + h - 1.2f, w - 8, 0.7f, alpha(edge(0x12), c.shadow()));
		}
		if (!hc && w > 60 && accentX != Float.NEGATIVE_INFINITY) { // the signature: a short lit thread on the top edge, with its diamond node
			float half = Math.min(w * 0.3f, 90);
			float cx = Float.isNaN(accentX) ? x + w / 2 : Math.clamp(accentX, x + 8, x + w - 8);
			// the lit thread stays on the edge, shortened where the node sits near a corner
			float lo = Math.max(x + 5, cx - half), hi = Math.min(x + w - 5, cx + half);
			if (Fx.lights()) Fx.glowLine(g, lo, y + 0.4f, hi, y + 0.4f, 4, alpha(0.16f, accent()));
			rect(g, lo, y + 0.2f, hi - lo, 0.7f, alpha(0x80, accent()));
			diamond(g, cx, y + 0.5f, 3.2f, alpha(0xE0, lightTone()));
		}
	}

	/** Outline of a keyboard focus: 1 gu in the selection colour, 2 gu outside the control (audit #11). */
	static void focusRing(GuiGraphicsExtractor g, Rect r) { focusRing(g, r.x(), r.y(), r.w(), r.h(), 1f); }

	static void focusRing(GuiGraphicsExtractor g, float x, float y, float w, float h, float opacity) {
		if (opacity <= 0.01f) return;
		int col = alpha(opacity * ((focusColor() >>> 24) / 255f), focusColor());
		float o = 2, t = 1;
		x -= o; y -= o; w += 2 * o; h += 2 * o;
		if (!sharp()) {
			// rounded like the controls it frames (Shape tab); the second, slightly inset ring gives it its 1-gu weight
			spriteN(g, "glass_ring", x, y, w, h, col);
			spriteN(g, "glass_ring", x + 0.5f, y + 0.5f, w - 1, h - 1, col);
			return;
		}
		rect(g, x + 1, y, w - 2, t, col);
		rect(g, x + 1, y + h - t, w - 2, t, col);
		rect(g, x, y + 1, t, h - 2, col);
		rect(g, x + w - t, y + 1, t, h - 2, col);
	}

	/** A short explanation box (tooltips, hover descriptions). */
	static void tooltip(GuiGraphicsExtractor g, String s, float x, float y, float maxW, float opacity, float screenW) {
		if (opacity <= 0.01f) return;
		List<String> lines = wrap(s, STRONG, SMALL, maxW - 10);
		float w = 0;
		for (String l : lines) w = Math.max(w, width(l, STRONG, SMALL));
		w += 10;
		float h = lines.size() * 8.6f + 7;
		x = Math.clamp(x, 4, Math.max(4, screenW - w - 4));
		panel(g, x, y, w, h);
		float ty = y + 4.4f;
		for (String l : lines) { text(g, l, x + 5, ty, SMALL, alpha(opacity, fg()), STRONG); ty += 8.6f; }
	}

	/**
	 * A short explanation beside the thing it explains: vertically centred on {@code cy}, its diamond node on its left
	 * edge level with that row (pointing at it) instead of on the top edge.
	 */
	static void tooltipBeside(GuiGraphicsExtractor g, String s, float x, float cy, float maxW, float opacity, float screenW) {
		if (opacity <= 0.01f) return;
		List<String> lines = wrap(s, STRONG, SMALL, maxW - 10);
		float w = 0;
		for (String l : lines) w = Math.max(w, width(l, STRONG, SMALL));
		w += 10;
		float h = lines.size() * 8.6f + 7, y = cy - h / 2;
		x = Math.clamp(x, 4, Math.max(4, screenW - w - 4));
		panel(g, x, y, w, h, Float.NEGATIVE_INFINITY);
		if (!highContrast()) {
			var c = colors();
			if (Fx.lights()) Fx.glowLine(g, x + 0.4f, cy - h * 0.35f, x + 0.4f, cy + h * 0.35f, 4, alpha(0.16f, accent()));
			rect(g, x + 0.2f, cy - h * 0.35f, 0.7f, h * 0.7f, alpha(0x80, accent()));
			diamond(g, x + 0.5f, cy, 3.4f, alpha(0xE0, lightTone()));
		} else diamond(g, x + 0.5f, cy, 3.4f, ink());
		float ty = y + 4.4f;
		for (String l : lines) { text(g, l, x + 6, ty, SMALL, alpha(opacity, fg()), STRONG); ty += 8.6f; }
	}

	/** The rail passes through the title and continues to the end of the content group. */
	static void railTitle(GuiGraphicsExtractor g, String title, float x, float y, float rail) {
		diamond(g, rail, y + 6, 12, solid(glassFill()));
		diamondRing(g, rail, y + 6, 12, focusColor());
		diamond(g, rail, y + 6, 5, link());
		header(g, title, x, y);
	}

	static void frame(GuiGraphicsExtractor g, String title, float x, float y, float bottom) {
		float rail = x - GUTTER;
		rect(g, rail - 0.4f, y - PAD, 0.8f, bottom - y + PAD, solid(thread()));
		diamond(g, rail, bottom, 3, link());
		railTitle(g, title, x, y, rail);
	}

	/** Full page with an inset thread, title and divider. Contents start at y = 40. */
	static void page(GuiGraphicsExtractor g, String title, float left, float right, float bottom) {
		panel(g, left - 20, PAD, right - left + 32, bottom - PAD);
		frame(g, title, left, MARGIN, bottom - GUTTER);
		hairline(g, left, 34, right - left);
	}

	/**
	 * A glass card. {@code active} is the selection language's "lit" state: the face fills with the structure colour
	 * and its edge brightens a little; it never gets a coloured outline (focus has its own single cue).
	 */
	static void card(GuiGraphicsExtractor g, float x, float y, float w, float h, boolean active) {
		if (active) { litFace(g, x, y, w, h, 1); return; }
		glassShape(g, x, y, w, h, alpha(highContrast() ? 255 : 184, glassFill()), separator());
	}

	/** The lit face of a selected card or chip, {@code t} 0..1 for its ease. High contrast: opaque. */
	static void litFace(GuiGraphicsExtractor g, float x, float y, float w, float h, float t) {
		var c = colors();
		if (highContrast()) {
			glassShape(g, x, y, w, h, solid(mix(glassFill(), accent(), (light ? 0.12f : 0.5f) * t)), alpha(light ? 0xFF : 0x90, fg()));
			return;
		}
		if (light) { // a warm wash of the secondary on the card, its edge in the secondary too
			glassShape(g, x, y, w, h, alpha(Math.round(200 + 40 * t), mix(glassFill(), c.secondary(), 0.06f + 0.12f * t)), alpha(Math.round(0x50 + 0x70 * t), c.secondary()));
			return;
		}
		int fill = mix(glassFill(), c.structure(), 0.16f + 0.2f * t);
		glassShape(g, x, y, w, h, alpha(Math.round(184 + 52 * t), fill), alpha(edge(Math.round(0x22 + 0x26 * t)), 0xFFFFFF));
		if (w > 8 && h > 6) rect(g, x + 3, y + 0.6f, w - 6, hair(g, 0.5f), alpha(edge(Math.round(0x30 * t)), 0xFFFFFF)); // the light catches its top edge
	}

	static float chip(GuiGraphicsExtractor g, String label, float x, float cy, float maxWidth, boolean active) {
		return chip(g, label, x, cy, maxWidth, active, null);
	}

	/** The width {@link #chip} will take for this label (to right-align chips by their real width). */
	static float chipWidth(String label, float maxWidth, String icon) {
		float iw = icon == null ? 0 : 10;
		return width(fitLabel(label, STRONG, SMALL, maxWidth - 10 - iw), STRONG, SMALL) + 10 + iw;
	}

	/** A chip with an optional leading line icon (8 gu, 60% ink, white when lit). */
	static float chip(GuiGraphicsExtractor g, String label, float x, float cy, float maxWidth, boolean active, String icon) {
		float iw = icon == null ? 0 : 10;
		String value = fitLabel(label, STRONG, SMALL, maxWidth - 10 - iw);
		float w = width(value, STRONG, SMALL) + 10 + iw;
		card(g, x, cy - 6, w, 12, active);
		if (icon != null) icon2(g, icon, x + 4, cy - 4, 8, active ? alpha(0.9f, fg()) : alpha(0.6f, fg()));
		text(g, value, x + 5 + iw, cy - 3.6f, SMALL, active ? ink() : dim(), STRONG);
		return w;
	}

	// ---- the selection language (owner feedback, one cue per state) ----
	// selected (the value in effect): lit, a filled face or a lit underline; never an outline.
	// focus (where the pointer or the keyboard is): a backlight, a soft light behind the entry; small controls take one
	//   ring instead (keyboard only). Never a ring and a light together, never a leading mark.
	// hover: a faint lift.

	/**
	 * The selector: a dim, diffuse light behind the focused entry, as if it leaked from behind the text. Wide and faint,
	 * brightest a little in from the left, gone by the right end and soft at the top and bottom; a faint lit sliver at
	 * {@code x} anchors it (on a thread, pass the thread's x). {@code t} is its 0..1 ease: callers animate it, so it
	 * eases in. High contrast: an opaque band with a crisp edge instead of light.
	 */
	static void backlight(GuiGraphicsExtractor g, float x, float cy, float w, float h, float t) {
		if (t <= 0.01f) return;
		var c = colors();
		if (highContrast()) {
			glassShape(g, x, cy - h / 2, w, h, alpha(t, mix(glassFill(), accent(), light ? 0.12f : 0.45f)), alpha(t * 0.56f, fg()));
			rect(g, x, cy - h / 2 + 2, 1.2f, h - 4, alpha(t, fg()));
			return;
		}
		float e = ease(t);
		if (light) { // on paper a light cannot glow: a faint warm wash in the secondary, and an ink sliver as its anchor
			spriteF(g, "backlight", x - 4, cy - h * 0.95f, w + 8, h * 1.9f, alpha(0.2f * e, c.secondary()));
			Fx.streak(g, x, cy - h * 0.45f, x, cy + h * 0.45f, 2.2f, alpha(0.6f * e, c.secondary()));
			return;
		}
		// the wash, taller than the row so it has no edge
		spriteF(g, "backlight", x - 4, cy - h * 0.95f, w + 8, h * 1.9f, alpha(0.42f * e, c.structure()));
		// its source, a warmer core behind the start of the label
		Fx.glow(g, x + Math.min(w * 0.2f, 34), cy, Math.min(w * 0.55f, 96), h * 1.7f, alpha(0.16f * e, c.selection()));
		// the anchor: a faint lit sliver that fades at both ends
		Fx.streak(g, x, cy - h * 0.45f, x, cy + h * 0.45f, 2.2f, alpha(0.55f * e, c.selection()));
		Fx.streak(g, x, cy - h * 0.3f, x, cy + h * 0.3f, 0.8f, alpha(0.5f * e, 0xFFFFFF));
	}

	/** A centred light behind a tab, a card or a column head (the focus cue where a row backlight does not fit). */
	static void halo(GuiGraphicsExtractor g, float cx, float cy, float w, float h, float t) {
		if (t <= 0.01f) return;
		var c = colors();
		if (highContrast()) {
			glassShape(g, cx - w / 2, cy - h / 2, w, h, alpha(t, mix(glassFill(), accent(), light ? 0.12f : 0.45f)), alpha(t * 0.56f, fg()));
			return;
		}
		float e = ease(t);
		Fx.glow(g, cx, cy, w * 1.5f, h * 2.2f, alpha((light ? 0.14f : 0.24f) * e, accent()));
		Fx.glow(g, cx, cy, w * 0.8f, h * 1.3f, alpha((light ? 0.08f : 0.14f) * e, lightTone()));
	}

	/** The lit underline of a chosen tab or segment, growing from its centre with {@code t}. */
	static void underline(GuiGraphicsExtractor g, float x, float y, float w, float t) {
		if (t <= 0.01f) return;
		var c = colors();
		float e = ease(t), cw = w * (Fx.travel() ? 0.35f + 0.65f * e : 1), cx = x + w / 2;
		if (highContrast()) { rect(g, cx - cw / 2, y - 0.2f, cw, hair(g, 1.4f), alpha(t, fg())); return; }
		Fx.glowLine(g, cx - cw / 2, y + 0.4f, cx + cw / 2, y + 0.4f, 6, alpha((light ? 0.2f : 0.38f) * e, lightTone()));
		rect(g, cx - cw / 2, y, cw, hair(g, 1.1f), alpha(e, light ? c.secondary() : mix(c.structure(), 0xFFFFFF, 0.25f)));
	}

	/**
	 * A small line icon for menu entries: {@code size} gu square, 60% ink that brightens to white with {@code lit}
	 * (0..1). Icons sit in their own column, so text never shifts between rows with and without one.
	 */
	static void glyph(GuiGraphicsExtractor g, String name, float x, float cy, float size, float lit, boolean enabled) {
		if (name == null) return;
		float a = enabled ? 0.6f + 0.4f * lit : 0.32f;
		int col = highContrast() ? alpha(enabled ? 1f : 0.6f, fg()) : alpha(a, light ? fg() : mix(0xFFFFFF, colors().selection(), 0.2f * (1 - lit)));
		icon2(g, name, x, cy - size / 2, size, col);
	}

	/**
	 * A dropdown item in the selection language: the backlight under the pointer or keyboard focus, the current choice
	 * in white with a small lit diamond at the right end (diamonds are the only ornament), the others dim. Returns the
	 * text's left edge.
	 */
	static float menuItem(GuiGraphicsExtractor g, Rect b, String label, boolean chosen, boolean focus) { return menuItem(g, b, label, chosen, focus, 0); }

	/** {@code inset} keeps the diamond clear of what the caller draws at the right end (swatches). */
	static float menuItem(GuiGraphicsExtractor g, Rect b, String label, boolean chosen, boolean focus, float inset) {
		if (focus) backlight(g, b.x(), b.y() + b.h() / 2, b.w(), b.h(), 1);
		float cy = b.y() + b.h() / 2;
		text(g, label, b.x() + 6, cy - 4.6f, BODY, chosen || focus ? ink() : dim(), STRONG);
		if (chosen) diamond(g, b.x() + b.w() - 7.5f - inset, cy, 4.4f, alpha(0.85f, light ? colors().secondary() : mix(0xFFFFFF, colors().selection(), 0.4f)));
		return b.x() + 6;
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

	/** The focused row of a list: the backlight, anchored on the row's left edge ({@code t} its ease). */
	static void selectedRow(GuiGraphicsExtractor g, float x, float cy, float w, float rowHeight) { selectedRow(g, x, cy, w, rowHeight, 1); }

	static void selectedRow(GuiGraphicsExtractor g, float x, float cy, float w, float rowHeight, float t) {
		backlight(g, x, cy, w, rowHeight - 2, t);
	}

	static void buttonSurface(GuiGraphicsExtractor g, Rect r, boolean primary, boolean hot) {
		int fill = primary ? colors().highlight() : glassFill();
		int edge = hot ? focusColor() : alpha(highContrast() ? 0x90 : 0x50, fg());
		glassShape(g, r.x(), r.y(), r.w(), r.h(), alpha(highContrast() ? 255 : primary ? 240 : 180, fill), edge);
	}

	static float actionLink(GuiGraphicsExtractor g, String label, float x, float y, float k, boolean hot) {
		float w = text(g, label, x, y, k, hot ? ink() : link(), STRONG);
		if (hot) rect(g, x, y + 10 * k + 1, w, 1, focusColor());
		return w;
	}

	static Rect backLink(GuiGraphicsExtractor g, float x, float y, double mx, double my) {
		Rect box = new Rect(x - 2, y - 3, 40, 14);
		float w = actionLink(g, "Back", x, y, BODY, box.hit(mx, my));
		keycap(g, x + w + 5, y, "Esc", null);
		return box;
	}

	/** A node on a timeline: hollow, or lit (filled, with a soft light behind it) when it is the focused one. */
	static void timelineNode(GuiGraphicsExtractor g, float x, float y, boolean selected) {
		int accent = solid(colors().structure());
		if (selected && Fx.lights()) Fx.glowDiamond(g, x, y, 26, alpha(0.4f, colors().selection()));
		float size = selected ? 10 : 6;
		diamond(g, x, y, size, selected ? solid(mix(colors().structure(), 0xFFFFFF, 0.2f)) : solid(glassFill()));
		if (!selected || highContrast()) diamondRing(g, x, y, size, highContrast() ? ink() : accent);
	}

	// ---- controls ----
	/** A list bullet: a small hollow diamond (content, not a selector; focus is the backlight). */
	static void marker(GuiGraphicsExtractor g, float cx, float cy, boolean focus) {
		diamondRing(g, cx, cy, focus ? 6 : 5, alpha(focus ? 0xC0 : 0x70, fg()));
	}

	/** The hover or focus light behind a row (dropdown items, the title-screen entry): the backlight. */
	static void band(GuiGraphicsExtractor g, float x, float y, float w, float h) { backlight(g, x, y + h / 2, w, h, 1); }

	/** Diamond knob: white with a dark edge (on), or dark with a light ring (off). */
	static void knob(GuiGraphicsExtractor g, float cx, float cy, float size, boolean on) {
		diamond(g, cx, cy, size + 1.6f, alpha(shade(0x90 / 255f), colors().shadow()));
		if (on && light) { diamond(g, cx, cy, size, solid(lightPalette().card())); diamondRing(g, cx, cy, size, solid(fg())); }
		else if (on) diamond(g, cx, cy, size, WHITE);
		else {
			diamond(g, cx, cy, size, solid(light ? lightPalette().card() : mix(colors().deep(), colors().background(), 0.5f)));
			diamondRing(g, cx, cy, size, alpha(0xE6, fg()));
		}
	}

	/** Toggle, right-aligned at {@code right}. Returns its hit box. */
	static Rect toggle(GuiGraphicsExtractor g, float right, float cy, boolean on) { return toggle(g, right, cy, on ? 1 : 0); }

	/**
	 * A real switch (audit #22): a 24 x 10 gu track, filled with Thread at 65% when on, and the diamond knob of ui/08
	 * on the left (off) or right (on). {@code t} animates between 0 (off) and 1 (on). The hit box is at least 16 gu tall.
	 */
	static Rect toggle(GuiGraphicsExtractor g, float right, float cy, float t) { return toggle(g, right, cy, t, t >= 0.5f); }

	/**
	 * The switch, with the knob snapping into place with a small overshoot (about 6%) toward {@code on}; the track
	 * colour follows {@code t} linearly. A soft glow sits under the track while it is on.
	 */
	static Rect toggle(GuiGraphicsExtractor g, float right, float cy, float t, boolean on) {
		var c = colors();
		float kt = (float) (on ? dev.caspel.nocten.core.Ease.outBack(t, 1.2) : 1 - dev.caspel.nocten.core.Ease.outBack(1 - t, 1.2));
		if (Fx.lights() && t > 0.01f) Fx.glow(g, right - 12, cy, 40, 20, alpha(0.22f * t, c.structure()));
		return toggleAt(g, right, cy, t, kt);
	}

	private static Rect toggleAt(GuiGraphicsExtractor g, float right, float cy, float t, float kt) {
		var c = colors();
		float w = 24, h = 10, x = right - w, y = cy - h / 2;
		int off = highContrast() ? solid(glassFill()) : alpha(0, 0xFFFFFF);
		int on = alpha(highContrast() ? 255 : 0xA6, accent());
		int fill = t <= 0 ? off : t >= 1 ? on : (Math.round(((off >>> 24) * (1 - t)) + ((on >>> 24) * t)) << 24) | mix(off, accent(), t);
		spriteN(g, "track", x, y, w, h, fill);
		spriteN(g, "track_ring", x, y, w, h, alpha(highContrast() ? 0xFF : t >= 0.5f ? 0x50 : 0xB3, fg()));
		float kx = x + 5 + 14 * kt;
		knob(g, kx, cy, 8, t >= 0.5f);
		return new Rect(x - 4, cy - 8, w + 8, 16);
	}

	/** Slider track from x to x+w with t in 0..1. Returns its hit box. */
	static Rect slider(GuiGraphicsExtractor g, float x, float cy, float w, double t, boolean focus) {
		float k = (float) Math.clamp(t, 0, 1) * w;
		rect(g, x, cy - 0.5f, w, 1, alpha(highContrast() ? 255 : 0x88, fg()));
		// the filled part glows, and the knob has a halo while focused
		if (Fx.lights() && k > 0.5f) Fx.glowLine(g, x, cy, x + k, cy, 7, alpha(0.30f, colors().structure()));
		rect(g, x, cy - 0.8f, k, 1.6f, solid(accent()));
		if (Fx.lights() && focus) Fx.glow(g, x + k, cy, 22, 22, alpha(0.35f, colors().selection()));
		knob(g, x + k, cy, focus ? 9 : 8, true);
		return new Rect(x - 5, cy - 8, w + 10, 16);
	}

	/** Gradient track (read-out of a colour channel): stops sampled across the width, a tick at t. */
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

	/** Choices right-aligned at {@code right}: a segmented choice with the chosen one lit. Returns hit boxes, left to right. */
	static Rect[] choices(GuiGraphicsExtractor g, float right, float y, String[] opts, int chosen, float k) {
		return choices(g, right, y, opts, chosen, k, -1, -1);
	}

	static float choicesWidth(String[] opts, float k) {
		float total = -SEG_GAP;
		for (String o : opts) total += width(o, STRONG, k) + SEG_GAP;
		return total;
	}

	private static final float SEG_GAP = 10;

	/**
	 * A segmented choice: the options as text on one faint shared baseline; the chosen one is lit (white, a lit
	 * underline on the baseline and a soft light behind it). No outlines, no pills. The option under the pointer
	 * ({@code mx}, {@code my}) lifts faintly.
	 */
	static Rect[] choices(GuiGraphicsExtractor g, float right, float y, String[] opts, int chosen, float k, double mx, double my) {
		return segments(g, right - choicesWidth(opts, k), y, opts, chosen, k, mx, my);
	}

	/** {@link #choices}, left-aligned at {@code x}. */
	static Rect[] segments(GuiGraphicsExtractor g, float x, float y, String[] opts, int chosen, float k, double mx, double my) {
		float total = choicesWidth(opts, k), base = y + 10 * k + 1.6f;
		// the baseline starts 3 gu before the first option and ends with the last one (at the content's right edge)
		rect(g, x - 3, base, total + 3, hair(g, 0.6f), alpha(highContrast() ? 0x90 : light ? 0x40 : 0x2C, fg()));
		Rect[] out = new Rect[opts.length];
		for (int i = 0; i < opts.length; i++) {
			float w = width(opts[i], STRONG, k);
			boolean on = i == chosen;
			Rect r = new Rect(x - SEG_GAP / 2 + 1, y - 3, w + SEG_GAP - 2, 14);
			boolean hot = !on && r.hit(mx, my);
			if (on) {
				if (highContrast()) rect(g, x - 3, y - 2.5f, w + 6, base - y + 2.5f, solid(mix(glassFill(), accent(), light ? 0.12f : 0.45f)));
				else if (Fx.lights()) Fx.glow(g, x + w / 2, y + 4.5f * k, w + 22, 20, alpha(light ? 0.12f : 0.2f, accent()));
				underline(g, x - 1, base - 0.3f, w + 2, 1);
			} else if (hot) rect(g, x - 1, base - 0.2f, w + 2, hair(g, 0.6f), alpha(0x60, fg()));
			text(g, opts[i], x, y, k, on ? ink() : hot ? link() : dim(), STRONG);
			out[i] = r;
			x += w + SEG_GAP;
		}
		return out;
	}

	/** Keycap: a dark rounded cap with the key in white, then the action in dim text. Returns the end x. */
	static float keycap(GuiGraphicsExtractor g, float x, float y, String key, String action) {
		float kw = width(key, STRONG, SMALL) + 6;
		sprite(g, "pill", Math.round(x), Math.round(y - 2.5f), Math.round(kw), 12, alpha(highContrast() ? 255 : 0xE0, mix(glassFill(), accent(), light ? 0.1f : 0.18f)));
		text(g, key, x + 3, y, SMALL, ink(), STRONG);
		float end = x + kw + 3;
		if (action != null) end += text(g, action, end, y, SMALL, dim(), STRONG) + 9;
		return end;
	}

	static float keycapsWidth(String... pairs) {
		float w = 0;
		for (int i = 0; i < pairs.length; i += 2) w += width(pairs[i], STRONG, SMALL) + 9 + width(pairs[i + 1], STRONG, SMALL) + 9;
		return w - 9;
	}

	/** A row of keycaps centred on cx. */
	static void keycaps(GuiGraphicsExtractor g, float cx, float y, String... pairs) {
		float x = cx - keycapsWidth(pairs) / 2;
		for (int i = 0; i < pairs.length; i += 2) x = keycap(g, x, y, pairs[i], pairs[i + 1]);
	}

	/** A dropdown's inner padding, the same before the text and after the caret. */
	static final float DROP_PAD = 5;

	/** Text with a dropdown caret, on a glass backing; the text starts at {@code x}. Returns the hit box. */
	static Rect dropdown(GuiGraphicsExtractor g, float x, float y, String label, float k) {
		return dropdown(g, x - DROP_PAD, y - 3, dropdownWidth(label, k), label, k, false);
	}

	/** The outer width of {@link #dropdown(GuiGraphicsExtractor, float, float, String, float)} for this label. */
	static float dropdownWidth(String label, float k) { return width(label, STRONG, k) + 2 * DROP_PAD + 9; }

	static Rect dropdown(GuiGraphicsExtractor g, float x, float y, float w, String label, float k, boolean open) {
		card(g, x, y, w, 15, open);
		text(g, fitLabel(label, STRONG, k, w - 2 * DROP_PAD - 9), x + DROP_PAD, y + 7.5f - 4.5f * k, k, ink(), STRONG);
		caret(g, x + w - DROP_PAD - 2.5f, y + 7.5f, 5, link());
		return new Rect(x, y, w, 15);
	}

	/**
	 * A visible text field (audit #23): a rounded well with a magnifying glass, the text or a placeholder, a caret at
	 * {@code caret} when focused, a selection when {@code all}, and a clear button once there is text.
	 * Returns {field, clear-or-null}.
	 */
	static Rect[] field(GuiGraphicsExtractor g, float x, float y, float w, float h, String text, String placeholder, boolean focused,
			int caret, boolean all, float k) {
		var c = colors();
		int ring = focused ? focusColor() : alpha(highContrast() ? 0x90 : 0x40, fg());
		glassShape(g, x, y, w, h, light ? alpha(0xFF, glassFill()) : alpha(highContrast() ? 0xFF : focused ? 0x90 : 0x60, mix(c.background(), c.deep(), 0.4f)), ring);
		float ty = y + h / 2 - 4.6f * k;
		icon2(g, "search", x + 5, y + h / 2 - 4.5f, 9, focused ? ink() : dim());
		float tx = x + 18;
		Rect clear = null;
		if (text.isEmpty()) {
			text(g, placeholder, tx, ty, k, faint(), STRONG);
			if (focused && (System.currentTimeMillis() / 530) % 2 == 0) rect(g, tx, ty - 1, 0.8f, 10.5f * k, solid(c.structure()));
		} else {
			float tw = width(text, STRONG, k);
			if (all) rect(g, tx - 1, ty - 1.5f, tw + 2, 11.5f * k, alpha(0x70, c.structure()));
			text(g, text, tx, ty, k, ink(), STRONG);
			if (focused && !all && (System.currentTimeMillis() / 530) % 2 == 0) {
				float cx = tx + width(text.substring(0, Math.clamp(caret, 0, text.length())), STRONG, k);
				rect(g, cx + 0.3f, ty - 1, 0.8f, 10.5f * k, solid(c.structure()));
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
		text(g, "Nocten", tx, y + markSize * 0.5f - 6, H1, WHITE, TITLE);
		text(g, "by Caspel", tx + width("Nocten", TITLE, H1) + 5, y + markSize * 0.5f - 3.6f, SMALL, link(), STRONG);
	}
}
