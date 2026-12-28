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

	/** Picks the faces of the theme in effect. Cheap; called once per frame by the HUD and by every screen. */
	static void sync() {
		ThemeStyle.Type t = NoctenState.style().type();
		if (t.equals(synced)) return;
		synced = t;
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
	static final float H1 = 1.22f, H2 = 1.1f, BODY = 0.92f, SMALL = 0.82f;

	static final int WHITE = 0xFFFFFFFF;

	private static Style font(String name) {
		return Style.EMPTY.withFont(new FontDescription.Resource(Identifier.fromNamespaceAndPath("nocten", name)));
	}

	static Font f() { return Minecraft.getInstance().font; }
	static Themes.Colors colors() { return NoctenState.colors(); }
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
	/** Secondary text: white tinted toward the structure colour. */
	static int dim() { return alpha(0xC8, mix(0xFFFFFF, colors().structure(), 0.25f)); }
	static int faint() { return alpha(0x96, mix(0xFFFFFF, colors().structure(), 0.3f)); }
	/** Links and accents on text: a lighter structure tone. */
	static int link() { return solid(mix(colors().structure(), 0xFFFFFF, 0.12f)); }
	static int glassFill() { return mix(colors().background(), colors().deep(), 0.28f); }

	// ---- text (gu coordinates, k = size multiplier) ----
	static Component c(String s, Style st) { return Component.literal(s).withStyle(st); }
	static float width(String s, Style st, float k) { return f().width(c(s, st)) * k; }
	static float width(String s, Style st) { return width(s, st, 1f); }

	/** Draws text whose cap line starts near y. Returns the width in gu. */
	static float text(GuiGraphicsExtractor g, String s, float x, float y, float k, int argb, Style st) {
		return text(g, s, x, y, k, argb, st, false);
	}

	static float text(GuiGraphicsExtractor g, String s, float x, float y, float k, int argb, Style st, boolean shadow) {
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(k, k);
		g.text(f(), c(s, st), 0, 0, argb, shadow);
		g.pose().popMatrix();
		return width(s, st, k);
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

	// ---- shapes ----
	/** Fractional rectangle (fills are integers in the current pose, so scale a unit square). */
	static void rect(GuiGraphicsExtractor g, float x, float y, float w, float h, int argb) {
		if (w <= 0 || h <= 0) return;
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(w, h);
		g.fill(0, 0, 1, 1, argb);
		g.pose().popMatrix();
	}

	static void sprite(GuiGraphicsExtractor g, String name, int x, int y, int w, int h, int argb) {
		HudBridge.blit(g, Identifier.fromNamespaceAndPath("nocten", name), x, y, w, h, argb);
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
	static void icon(GuiGraphicsExtractor g, String name, float x, float y, float size, int argb) { spriteF(g, "icon_" + name, x, y, size, size, argb); }
	static void mark(GuiGraphicsExtractor g, float x, float y, float size) { spriteF(g, "mark", x, y, size, size, WHITE); }
	static void caret(GuiGraphicsExtractor g, float cx, float cy, float size, int argb) { spriteF(g, "caret", cx - size / 2, cy - size / 2, size, size, argb); }

	/** Horizontal fade: argb at the left edge, transparent at the right. */
	static void fadeRight(GuiGraphicsExtractor g, float x, float y, float w, float h, int argb) { spriteF(g, "fade_h", x, y, w, h, argb); }

	static void hairline(GuiGraphicsExtractor g, float x, float y, float w) { rect(g, x, y, w, 0.67f, alpha(0x38, 0xFFFFFF)); }

	/** Frosted glass panel: the blurred world shows through a deep tint, with a faint light edge. */
	static void glass(GuiGraphicsExtractor g, float x, float y, float w, float h) { glass(g, x, y, w, h, 0xD8); }

	static void glass(GuiGraphicsExtractor g, float x, float y, float w, float h, int a) {
		glassShape(g, x, y, w, h, alpha(tinted(a), glassFill()), alpha(edge(0x1E), 0xFFFFFF));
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

	/** Soft darkening of the whole screen so text on the blurred world stays legible. */
	static void veil(GuiGraphicsExtractor g, float w, float h, int a) {
		rect(g, 0, 0, w, h, alpha(a, mix(colors().background(), colors().deep(), 0.25f)));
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
		fadeRight(g, x, y, w, h, alpha(0x7A, colors().highlight()));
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

	/** Toggle, right-aligned at {@code right}: a short track and a diamond knob. Returns its hit box. */
	static Rect toggle(GuiGraphicsExtractor g, float right, float cy, boolean on) {
		float w = 22, x = right - w;
		if (on) {
			rect(g, x, cy - 0.5f, w - 5, 1, solid(colors().selection()));
			knob(g, right - 5, cy, 8, true);
		} else {
			rect(g, x + 5, cy - 0.5f, w - 5, 1, alpha(0x60, 0xFFFFFF));
			knob(g, x + 4, cy, 8, false);
		}
		return new Rect(x - 4, cy - 7, w + 8, 14);
	}

	/** Slider track from x to x+w with t in 0..1. Returns its hit box. */
	static Rect slider(GuiGraphicsExtractor g, float x, float cy, float w, double t, boolean focus) {
		float k = (float) Math.clamp(t, 0, 1) * w;
		rect(g, x, cy - 0.5f, w, 1, alpha(0x55, 0xFFFFFF));
		rect(g, x, cy - 0.5f, k, 1, solid(colors().structure()));
		knob(g, x + k, cy, focus ? 9 : 8, true);
		return new Rect(x - 5, cy - 7, w + 10, 14);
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

	/** Choices right-aligned at {@code right}; the chosen one is white and underlined. Returns hit boxes, left to right. */
	static Rect[] choices(GuiGraphicsExtractor g, float right, float y, String[] opts, int chosen, float k) {
		float gap = 7, total = -gap;
		for (String o : opts) total += width(o, STRONG, k) + gap;
		float x = right - total;
		Rect[] out = new Rect[opts.length];
		for (int i = 0; i < opts.length; i++) {
			float w = width(opts[i], STRONG, k);
			boolean on = i == chosen;
			text(g, opts[i], x, y, k, on ? WHITE : dim(), STRONG);
			if (on) rect(g, x, y + 9.4f * k + 1.2f, w, 1, solid(colors().structure()));
			out[i] = new Rect(x - 2, y - 3, w + 4, 14);
			x += w + gap;
		}
		return out;
	}

	/** Keycap: a dark rounded cap with the key in white, then the action in dim text. Returns the end x. */
	static float keycap(GuiGraphicsExtractor g, float x, float y, String key, String action) {
		float kw = width(key, STRONG, SMALL) + 6;
		sprite(g, "pill", Math.round(x), Math.round(y - 2.5f), Math.round(kw), 12, alpha(0xE0, mix(colors().deep(), 0x3A3740, 0.7f)));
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

	/** Text with a dropdown caret, underlined in the structure colour. Returns the hit box. */
	static Rect dropdown(GuiGraphicsExtractor g, float x, float y, String label, float k) {
		float w = text(g, label, x, y, k, WHITE, STRONG);
		caret(g, x + w + 5, y + 4.2f * k, 6, solid(colors().structure()));
		rect(g, x, y + 9.4f * k + 1.4f, w + 9, 1, solid(colors().structure()));
		return new Rect(x - 2, y - 3, w + 12, 14);
	}

	/** Brand lockup: the Axis mark, the name, and "by Caspel". */
	static void lockup(GuiGraphicsExtractor g, float x, float y, float markSize) {
		mark(g, x, y, markSize);
		float tx = x + markSize + 5;
		text(g, "Nocten", tx, y + markSize * 0.5f - 6, H1, WHITE, TITLE);
		text(g, "by Caspel", tx + width("Nocten", TITLE, H1) + 5, y + markSize * 0.5f - 3.6f, SMALL, link(), STRONG);
	}
}
