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
		ThemeStyle.Type t = NoctenState.style().type();
		String d = density;
		try { d = densityFor(Minecraft.getInstance().getWindow().getHeight()); } catch (RuntimeException ignored) { /* no window yet */ }
		if (t.equals(synced) && d.equals(density)) return;
		synced = t;
		density = d;
		NAMES = font("names");
		TEXT = t.text() == ThemeStyle.Face.PLEX ? font("ui") : face(t.text(), false);
		STRONG = face(t.text(), t.semibold());
		TITLE = face(t.titles(), true);
		ITEM = face(t.names(), t.semibold());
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

	// ---- palette roles (derived from the active theme) ----
	/**
	 * Secondary text (descriptions, metadata): an opaque light tone tinted toward the structure colour, about #D1CCDF to
	 * #E2DEEB for Lilac Nights (audit #02/#03 asks for at least #D1CCDF). Opaque, so the world behind cannot wash it out.
	 * High contrast: near white.
	 */
	static int dim() {
		if (highContrast()) return solid(0xF0EEF6);
		return solid(mix(mix(0xFFFFFF, colors().structure(), 0.22f), 0xC0C0C0, 0.3f));
	}
	/** Menu hints stay opaque even over the brightest sky. */
	static int faint() { return dim(); }
	static int link() { return solid(mix(colors().structure(), 0xFFFFFF, highContrast() ? 0.78f : 0.55f)); }
	static int glassFill() { return mix(colors().background(), colors().deep(), 0.28f); }

	// ---- accessibility (audit #03): one place decides how much the UI protects its text from the world ----
	/** Settings > Accessibility > High contrast: opaque panels, stronger separators, white focus outlines. */
	static boolean highContrast() { return ClientPrefs.highContrast(); }
	/** Menu veil opacity: 69% (was 31% in Prism, 63% in Settings), opaque with High contrast. */
	static final int VEIL = 0xB0, VEIL_HC = 0xFF;
	/** Local backing behind important labels, on top of the veil. */
	static final int BACKING = 0x70;
	static int veilAlpha() { return highContrast() ? VEIL_HC : VEIL; }
	/** Focus outline colour: the theme's selection, white with High contrast. */
	static int focusColor() { return highContrast() ? WHITE : solid(colors().selection()); }
	/** Hairline separator colour. */
	static int separator() { return alpha(highContrast() ? 0x90 : 0x38, 0xFFFFFF); }

	/**
	 * Guarantees a readable ground under text that sits straight on the world: a soft Shade patch slightly larger than
	 * the text box. It never goes below a minimum opacity, even when the Material tint is 0 (audit #03).
	 */
	static void protect(GuiGraphicsExtractor g, float x, float y, float w, float h) {
		if (highContrast()) { rect(g, x - 2, y - 2, w + 4, h + 4, solid(colors().background())); return; }
		int a = Math.max(BACKING, tinted(BACKING));
		spriteN(g, "soft", x - 12, y - 11, w + 24, h + 22, alpha(a, colors().background()));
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

	// ---- text (gu coordinates, k = size multiplier) ----
	static Component c(String s, Style st) { return Component.literal(s).withStyle(st); }
	static float width(String s, Style st, float k) { return f().width(c(s, st)) * k; }
	static float width(String s, Style st) { return width(s, st, 1f); }

	/** Draws text whose cap line starts near y. Returns the width in gu. */
	static float text(GuiGraphicsExtractor g, String s, float x, float y, float k, int argb, Style st) {
		return text(g, s, x, y, k, argb, st, false);
	}

	static float text(GuiGraphicsExtractor g, String s, float x, float y, float k, int argb, Style st, boolean shadow) {
		drawn[2]++;
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(k, k);
		int col = Fx.apply(argb);
		Component comp = c(s, st); // one Component for the draw and the measure
		if ((col >>> 24) != 0) g.text(f(), comp, 0, 0, col, shadow);
		g.pose().popMatrix();
		return f().width(comp) * k;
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
	static void diamondRing(GuiGraphicsExtractor g, float cx, float cy, float size, int argb) { spriteF(g, "diamond_ring", cx - size / 2, cy - size / 2, size, size, argb); }
	static void icon(GuiGraphicsExtractor g, String name, float x, float y, float size, int argb) { spriteF(g, ICONS.computeIfAbsent(name, n -> "icon_" + n), x, y, size, size, argb); }
	private static final java.util.Map<String, String> ICONS = new java.util.HashMap<>();
	static void mark(GuiGraphicsExtractor g, float x, float y, float size) { spriteF(g, "mark", x, y, size, size, WHITE); }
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
		glassShape(g, x, y, w, h, alpha(highContrast() ? 255 : tinted(a), glassFill()), alpha(edge(0x1E), 0xFFFFFF));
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
		rect(g, 0, 0, w, h, alpha(a, mix(colors().background(), colors().deep(), 0.25f)));
	}

	/**
	 * Elevated panel with the material depth of ui/09 (audit #25): Glass mixed with Shade at about 90%, a soft 5-gu
	 * shadow 2 gu lower, a subtle 10% edge, a 0.5-gu top highlight at 15% white, rounded corners. High contrast: opaque
	 * with a strong edge.
	 */
	static void panel(GuiGraphicsExtractor g, float x, float y, float w, float h) {
		var c = colors();
		boolean hc = highContrast();
		if (!hc) spriteN(g, "soft", x - 12, y - 10 + 2, w + 24, h + 24, alpha(shade(0.5f), c.shadow()));
		int fill = mix(c.deep(), c.background(), 0.55f);
		int a = hc ? 0xFF : Math.max(0xC0, tinted(0xE6));
		glassShape(g, x, y, w, h, alpha(a, fill), alpha(hc ? 0x90 : edge(0x1A), 0xFFFFFF));
		rect(g, x + 5, y + 0.5f, w - 10, 0.5f, alpha(edge(0x26), 0xFFFFFF));
		if (!hc && w > 40 && h > 24) { // depth: a sheen falling from the top edge, and a darker foot
			fadeDown(g, x + 3, y + 1, w - 6, Math.min(h * 0.5f, 70), alpha(edge(0x14), 0xFFFFFF));
			rect(g, x + 4, y + h - 1.2f, w - 8, 0.7f, alpha(edge(0x12), c.shadow()));
		}
		if (!hc && w > 60) { // the signature: a short lit thread on the top edge, with its diamond node
			float cx = x + w / 2, half = Math.min(w * 0.3f, 90);
			if (Fx.lights()) Fx.glowLine(g, cx - half, y + 0.4f, cx + half, y + 0.4f, 4, alpha(0.16f, c.structure()));
			rect(g, cx - half, y + 0.2f, half * 2, 0.7f, alpha(0x80, c.structure()));
			diamond(g, cx, y + 0.5f, 3.2f, alpha(0xE0, c.selection()));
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
		for (String l : lines) { text(g, l, x + 5, ty, SMALL, alpha(opacity, 0xFFFFFF), STRONG); ty += 8.6f; }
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
		rect(g, rail - 0.4f, y - PAD, 0.8f, bottom - y + PAD, solid(colors().structure()));
		diamond(g, rail, bottom, 3, link());
		railTitle(g, title, x, y, rail);
	}

	/** Full page with an inset thread, title and divider. Contents start at y = 40. */
	static void page(GuiGraphicsExtractor g, String title, float left, float right, float bottom) {
		panel(g, left - 20, PAD, right - left + 32, bottom - PAD);
		frame(g, title, left, MARGIN, bottom - GUTTER);
		hairline(g, left, 34, right - left);
	}

	static void card(GuiGraphicsExtractor g, float x, float y, float w, float h, boolean active) {
		int fill = active ? mix(glassFill(), colors().structure(), 0.16f) : glassFill();
		glassShape(g, x, y, w, h, alpha(highContrast() ? 255 : active ? 226 : 184, fill),
				active ? solid(colors().structure()) : separator());
	}

	static float chip(GuiGraphicsExtractor g, String label, float x, float cy, float maxWidth, boolean active) {
		String value = fitLabel(label, STRONG, SMALL, maxWidth - 10);
		float w = width(value, STRONG, SMALL) + 10;
		card(g, x, cy - 6, w, 12, active);
		text(g, value, x + 5, cy - 3.6f, SMALL, active ? WHITE : dim(), STRONG);
		return w;
	}

	// Page titles and subordinate headings share a face, with metadata one step quieter.
	static float header(GuiGraphicsExtractor g, String title, float x, float y) {
		return text(g, title, x, y, ENTRY, WHITE, TITLE);
	}

	static float section(GuiGraphicsExtractor g, String title, float x, float y) {
		return text(g, title, x, y, H2, WHITE, TITLE);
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

	static void selectedRow(GuiGraphicsExtractor g, float x, float cy, float w, float rowHeight) {
		float y = cy - rowHeight / 2 + 1;
		if (Fx.lights()) Fx.glow(g, x + 30, cy, 120, rowHeight + 12, alpha(0.16f, colors().structure()));
		glassShape(g, x, y, w, rowHeight - 2, alpha(highContrast() ? 0.3f : 0.12f, colors().selection()),
			alpha(highContrast() ? 0x90 : 0x22, 0xFFFFFF));
		rect(g, x, y + GAP, 1.6f, rowHeight - 10, highContrast() ? WHITE : solid(colors().structure()));
	}

	static void buttonSurface(GuiGraphicsExtractor g, Rect r, boolean primary, boolean hot) {
		int fill = primary ? colors().highlight() : glassFill();
		int edge = hot ? focusColor() : alpha(highContrast() ? 0x90 : 0x50, WHITE);
		glassShape(g, r.x(), r.y(), r.w(), r.h(), alpha(highContrast() ? 255 : primary ? 240 : 180, fill), edge);
	}

	static float actionLink(GuiGraphicsExtractor g, String label, float x, float y, float k, boolean hot) {
		float w = text(g, label, x, y, k, hot ? WHITE : link(), STRONG);
		if (hot) rect(g, x, y + 10 * k + 1, w, 1, focusColor());
		return w;
	}

	static Rect backLink(GuiGraphicsExtractor g, float x, float y, double mx, double my) {
		Rect box = new Rect(x - 2, y - 3, 40, 14);
		float w = actionLink(g, "Back", x, y, BODY, box.hit(mx, my));
		keycap(g, x + w + 5, y, "Esc", null);
		return box;
	}

	static void timelineNode(GuiGraphicsExtractor g, float x, float y, boolean selected) {
		int accent = solid(colors().structure());
		if (selected) diamond(g, x, y, 12, alpha(0xA0, colors().shadow()));
		float size = selected ? 10 : 6;
		diamond(g, x, y, size, selected ? accent : solid(glassFill()));
		diamondRing(g, x, y, size, selected || highContrast() ? WHITE : accent);
	}

	// ---- controls ----
	/** Row marker: a hollow diamond, filled when the row has focus. */
	static void marker(GuiGraphicsExtractor g, float cx, float cy, boolean focus) {
		if (focus) {
			diamond(g, cx, cy, 7, solid(colors().selection()));
		} else diamondRing(g, cx, cy, 7, alpha(0x70, 0xFFFFFF));
	}

	/** Focus band behind a row: the highlight colour fading out to the right, like the pause rail. */
	static void band(GuiGraphicsExtractor g, float x, float y, float w, float h) {
		if (highContrast()) card(g, x, y, w, h, true);
		else fadeRight(g, x, y, w, h, alpha(0x36, colors().highlight()));
	}

	/** Diamond knob: white with a dark edge (on), or dark with a light ring (off). */
	static void knob(GuiGraphicsExtractor g, float cx, float cy, float size, boolean on) {
		diamond(g, cx, cy, size + 1.6f, alpha(shade(0x90 / 255f), colors().shadow()));
		if (on) diamond(g, cx, cy, size, WHITE);
		else {
			diamond(g, cx, cy, size, solid(mix(colors().deep(), colors().background(), 0.5f)));
			diamondRing(g, cx, cy, size, alpha(0xE6, 0xFFFFFF));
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
		int on = alpha(highContrast() ? 255 : 0xA6, c.structure());
		int fill = t <= 0 ? off : t >= 1 ? on : (Math.round(((off >>> 24) * (1 - t)) + ((on >>> 24) * t)) << 24) | mix(off, c.structure(), t);
		spriteN(g, "track", x, y, w, h, fill);
		spriteN(g, "track_ring", x, y, w, h, alpha(highContrast() ? 0xFF : t >= 0.5f ? 0x50 : 0xB3, 0xFFFFFF));
		float kx = x + 5 + 14 * kt;
		knob(g, kx, cy, 8, t >= 0.5f);
		return new Rect(x - 4, cy - 8, w + 8, 16);
	}

	/** Slider track from x to x+w with t in 0..1. Returns its hit box. */
	static Rect slider(GuiGraphicsExtractor g, float x, float cy, float w, double t, boolean focus) {
		float k = (float) Math.clamp(t, 0, 1) * w;
		rect(g, x, cy - 0.5f, w, 1, alpha(highContrast() ? 255 : 0x88, 0xFFFFFF));
		// the filled part glows, and the knob has a halo while focused
		if (Fx.lights() && k > 0.5f) Fx.glowLine(g, x, cy, x + k, cy, 7, alpha(0.30f, colors().structure()));
		rect(g, x, cy - 0.8f, k, 1.6f, solid(colors().structure()));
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

	/** Choices right-aligned at {@code right}; the chosen one is framed in the thread colour. Returns hit boxes, left to right. */
	static Rect[] choices(GuiGraphicsExtractor g, float right, float y, String[] opts, int chosen, float k) {
		float gap = 7, total = -gap;
		for (String o : opts) total += width(o, STRONG, k) + gap;
		float x = right - total;
		Rect[] out = new Rect[opts.length];
		for (int i = 0; i < opts.length; i++) {
			float w = width(opts[i], STRONG, k);
			boolean on = i == chosen;
			card(g, x - 3, y - 3, w + 6, 14, on);
			text(g, opts[i], x, y, k, on ? WHITE : dim(), STRONG);
			out[i] = new Rect(x - 2, y - 3, w + 4, 14);
			x += w + gap;
		}
		return out;
	}

	/** Keycap: a dark rounded cap with the key in white, then the action in dim text. Returns the end x. */
	static float keycap(GuiGraphicsExtractor g, float x, float y, String key, String action) {
		float kw = width(key, STRONG, SMALL) + 6;
		sprite(g, "pill", Math.round(x), Math.round(y - 2.5f), Math.round(kw), 12, alpha(highContrast() ? 255 : 0xE0, mix(glassFill(), colors().structure(), 0.18f)));
		text(g, key, x + 3, y, SMALL, WHITE, STRONG);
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

	/** Text with a dropdown caret, on a glass backing. Returns the hit box. */
	static Rect dropdown(GuiGraphicsExtractor g, float x, float y, String label, float k) {
		return dropdown(g, x - 3, y - 3, width(label, STRONG, k) + 15, label, k, false);
	}

	static Rect dropdown(GuiGraphicsExtractor g, float x, float y, float w, String label, float k, boolean open) {
		card(g, x, y, w, 15, open);
		text(g, fitLabel(label, STRONG, k, w - 14), x + 3, y + 7.5f - 4.5f * k, k, WHITE, STRONG);
		caret(g, x + w - 6, y + 7.5f, 5, link());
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
		int ring = focused ? focusColor() : alpha(highContrast() ? 0x90 : 0x40, 0xFFFFFF);
		glassShape(g, x, y, w, h, alpha(highContrast() ? 0xFF : focused ? 0x90 : 0x60, mix(c.background(), c.deep(), 0.4f)), ring);
		float ty = y + h / 2 - 4.6f * k;
		icon2(g, "search", x + 5, y + h / 2 - 4.5f, 9, focused ? WHITE : dim());
		float tx = x + 18;
		Rect clear = null;
		if (text.isEmpty()) {
			text(g, placeholder, tx, ty, k, faint(), STRONG);
			if (focused && (System.currentTimeMillis() / 530) % 2 == 0) rect(g, tx, ty - 1, 0.8f, 10.5f * k, solid(c.structure()));
		} else {
			float tw = width(text, STRONG, k);
			if (all) rect(g, tx - 1, ty - 1.5f, tw + 2, 11.5f * k, alpha(0x70, c.structure()));
			text(g, text, tx, ty, k, WHITE, STRONG);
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
		spriteF(g, ICONS.computeIfAbsent(name, n -> "icon_" + n), x, y, size, size, argb);
	}

	/** Brand lockup: the Axis mark, the name, and "by Caspel". */
	static void lockup(GuiGraphicsExtractor g, float x, float y, float markSize) {
		mark(g, x, y, markSize);
		float tx = x + markSize + 1.5f; // "Close" lockup (docs/design/logo): the name sits nearer the mark
		text(g, "Nocten", tx, y + markSize * 0.5f - 6, H1, WHITE, TITLE);
		text(g, "by Caspel", tx + width("Nocten", TITLE, H1) + 5, y + markSize * 0.5f - 3.6f, SMALL, link(), STRONG);
	}
}
