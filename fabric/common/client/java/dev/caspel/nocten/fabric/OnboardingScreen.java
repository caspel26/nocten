package dev.caspel.nocten.fabric;

import dev.caspel.nocten.core.Themes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Shown once, the first time a world opens: four cards in a carousel over the blurred world, in the language of the
 * approved screens (frosted glass, the thread, diamond markers, Space Grotesk titles, Plex text). The steps sit as
 * diamonds on a thread under the cards; the focused card is large, its neighbours wait at the sides, smaller and dim.
 * 1 Welcome, 2 the hotbar and its lore, 3 the Nocten menu and Nexus, 4 pick a theme (previewed live on the HUD).
 * Keyboard: Left/Right move (on the last card they pick the theme), Enter continues or starts, Esc skips.
 */
public final class OnboardingScreen extends Canvas {
	private record Card(String icon, String eyebrow, String title, String body, String[] keys) {}

	private static final Card[] CARDS = {
		new Card("hud", "Welcome", "Your world, in focus.", "Nocten keeps the hotbar, your health and item lore on one thin thread, "
			+ "so the world stays in view. Everything here can be changed later from the Nocten menu.", new String[] {}),
		new Card("item_lore", "The hotbar", "One thread, one diamond.", "The selected slot is the diamond. Item lore rises above it "
			+ "for a moment: the name and its first line. Hold Alt to read all of it.", new String[] {"Alt", "full lore", "1 to 9", "pick a slot"}),
		new Card("nexus", "Menus", "Everything one key away.", "N opens the Nocten menu: Settings, Theme, HUD Studio, Shift, Pulse, Prism, Echo. "
			+ "The pause menu is the same rail. V turns the hotbar into nine commands.", new String[] {"N", "Nocten menu", "V", "Nexus"}),
		new Card("theme", "Theme", "Pick your colours.", "The HUD behind this card already shows it. Every theme keeps text, "
			+ "selection and danger readable.", new String[] {"← →", "choose", "Enter", "start playing"})};
	private int step, theme;
	private double pos, vel;
	private final Ui.Rect[] themeBoxes = new Ui.Rect[Themes.values().length];
	private final Ui.Rect[] dotBoxes = new Ui.Rect[CARDS.length];
	private Ui.Rect nextBox, backBox, skipBox;

	public OnboardingScreen() {
		super("Welcome to Nocten", null);
		theme = NoctenState.settings().active().theme().ordinal();
	}

	@Override
	protected boolean crispHud() { return step == CARDS.length - 1; }

	private void pick(int i) {
		theme = Math.floorMod(i, Themes.values().length);
		Themes t = Themes.values()[theme];
		NoctenState.preview(t == NoctenState.settings().active().theme() ? null : t);
	}

	private void go(int s) { step = Math.clamp(s, 0, CARDS.length - 1); }

	@Override
	protected void paint(GuiGraphicsExtractor g) {
		var c = Ui.colors();
		Ui.veil(g, W, H, step == CARDS.length - 1 ? 0x70 : 0xA0);
		double[] s = spring(pos, vel, step, 24, dt);
		pos = s[0]; vel = s[1];
		float cx = W / 2;
		Ui.lockup(g, 18, 14, 14);
		skipBox = null;
		if (step < CARDS.length - 1) {
			float sw = Ui.width("Skip", Ui.STRONG, Ui.BODY);
			Ui.text(g, "Skip", W - 18 - sw - Ui.width("Esc", Ui.STRONG, Ui.BODY) - 5, 18, Ui.BODY, Ui.dim(), Ui.STRONG);
			Ui.textRight(g, "Esc", W - 18, 18, Ui.BODY, Ui.link(), Ui.STRONG);
			skipBox = new Ui.Rect(W - 70, 14, 56, 14);
		}
		// Cards: the focused one in front, neighbours to the sides.
		float cw = 300, ch = 152, cy = 50, pitch = 326;
		for (int i = CARDS.length - 1; i >= 0; i--) {
			float d = (float) (i - pos), ad = Math.abs(d);
			if (ad > 1.6f) continue;
			float k = 1 - 0.12f * Math.min(1, ad), w = cw * k, h = ch * k;
			float x = cx + d * pitch - w / 2, y = cy + (ch - h) / 2;
			float a = Math.max(0, 1 - 0.65f * ad);
			card(g, CARDS[i], i, x, y, w, h, a, ad < 0.5f);
		}
		// Steps: diamonds on a thread.
		float ty = cy + ch + 20, tw = 150, tl = cx - tw / 2;
		for (int i = 0; i <= Math.round(tw + 60); i++) {
			float x = tl - 30 + i, fade = Math.min(1, Math.min(i, tw + 60 - i) / 24f);
			Ui.rect(g, x, ty, 1, 1, Ui.alpha(0.8f * fade, c.structure()));
		}
		for (int i = 0; i < CARDS.length; i++) {
			float x = tl + tw * i / (CARDS.length - 1);
			boolean on = i == step;
			Ui.diamond(g, x, ty + 0.5f, on ? 11 : 7, Ui.alpha(0xA0, c.shadow()));
			Ui.diamond(g, x, ty + 0.5f, on ? 9.5f : 6, i <= step ? Ui.solid(c.structure()) : Ui.solid(Ui.mix(c.deep(), c.background(), 0.4f)));
			Ui.diamondRing(g, x, ty + 0.5f, on ? 9.5f : 6, on ? Ui.WHITE : Ui.solid(c.structure()));
			dotBoxes[i] = new Ui.Rect(x - 8, ty - 8, 16, 16);
		}
		// Back and next.
		float ny = ty + 18;
		backBox = null;
		if (step > 0) {
			Ui.text(g, "← Back", tl - 30, ny, 1f, Ui.dim(), Ui.STRONG);
			backBox = new Ui.Rect(tl - 32, ny - 3, 44, 14);
		}
		String next = step == CARDS.length - 1 ? "Start playing" : "Next";
		float lw = Ui.width(next, Ui.TITLE, Ui.H2), bw = lw + 50, bx = tl + tw + 30 - bw;
		Ui.sprite(g, "glass", Math.round(bx), Math.round(ny - 5), Math.round(bw), 20, Ui.alpha(0xF0, c.highlight()));
		Ui.text(g, next, bx + 12, ny, Ui.H2, Ui.solid(c.background()), Ui.TITLE);
		Ui.sprite(g, "pill", Math.round(bx + bw - 33), Math.round(ny - 1), 26, 12, Ui.alpha(0x50, c.background()));
		Ui.text(g, "Enter", bx + bw - 30, ny + 1.4f, Ui.SMALL, Ui.solid(c.background()), Ui.STRONG);
		nextBox = new Ui.Rect(bx, ny - 5, bw, 20);
		Ui.textCenter(g, "Nocten collects nothing. Your settings stay in the config folder.", cx, ny + 26, Ui.SMALL, Ui.faint(), Ui.STRONG);
	}

	private void card(GuiGraphicsExtractor g, Card k, int index, float x, float y, float w, float h, float a, boolean front) {
		var c = Ui.colors();
		int alpha = Math.round(0xD8 * a);
		Ui.glass(g, x, y, w, h, alpha);
		if (front) Ui.sprite(g, "glass_ring", Math.round(x), Math.round(y), Math.round(w), Math.round(h), Ui.alpha(0x50, c.structure()));
		if (!front) {
			Ui.icon(g, k.icon(), x + w / 2 - 12, y + h / 2 - 22, 24, Ui.alpha(a * 0.8f, c.structure()));
			Ui.textCenter(g, k.eyebrow(), x + w / 2, y + h / 2 + 10, Ui.H2, Ui.alpha(a, 0xFFFFFF), Ui.TITLE);
			return;
		}
		float p = 18;
		Ui.icon(g, k.icon(), x + p, y + p, 22, Ui.solid(c.structure()));
		String count = (index + 1) + " of " + CARDS.length;
		Ui.textRight(g, count, x + w - p, y + p + 6, Ui.BODY, Ui.dim(), Ui.STRONG);
		Ui.text(g, k.eyebrow().toUpperCase(java.util.Locale.ROOT), x + p, y + p + 32, Ui.SMALL, Ui.link(), Ui.STRONG);
		Ui.text(g, k.title(), x + p, y + p + 43, 1.5f, Ui.WHITE, Ui.TITLE);
		Ui.rect(g, x + p, y + p + 62, 16, 1, Ui.solid(c.structure()));
		float by = Ui.paragraph(g, k.body(), x + p, y + p + 70, Ui.BODY, w - 2 * p, 10.5f, Ui.dim(), Ui.STRONG);
		if (index == 0) motif(g, x + p, y + h - p - 6, w - 2 * p);
		if (index == CARDS.length - 1) themes(g, x + p, y + h - p - 10, w - 2 * p);
		else if (k.keys().length > 0) {
			float kx = x + p;
			for (int i = 0; i < k.keys().length; i += 2) kx = Ui.keycap(g, kx, Math.max(by + 6, y + h - p - 10), k.keys()[i], k.keys()[i + 1]);
		}
	}

	/** The brand motif: the thread with its diamond knot, as on the HUD. */
	private void motif(GuiGraphicsExtractor g, float x, float y, float w) {
		var c = Ui.colors();
		float mid = x + w / 2;
		for (int i = 0; i <= Math.round(w); i++) {
			float px = x + i, d = (px - mid) / 70f, py = y - 4 * (float) (Math.sqrt(1 + d * d) - 1);
			float fade = Math.min(1, Math.min(i, w - i) / 30f);
			Ui.rect(g, px, py, 1, 1, Ui.alpha(0.85f * fade, c.structure()));
		}
		Ui.diamond(g, mid, y - 7, 15, Ui.solid(Ui.mix(c.deep(), c.background(), 0.3f)));
		Ui.diamondRing(g, mid, y - 7, 15, Ui.solid(c.selection()));
		Ui.diamond(g, mid, y - 7, 4.5f, Ui.solid(c.highlight()));
	}

	/** Theme chips: a diamond in the theme's structure colour and its name; the chosen one underlined. */
	private void themes(GuiGraphicsExtractor g, float x, float y, float w) {
		Themes[] all = Themes.values();
		float total = 0, gap;
		for (Themes t : all) total += 13 + Ui.width(t.displayName(), Ui.STRONG, Ui.BODY);
		gap = Math.max(6, (w - total) / (all.length - 1));
		float tx = x;
		for (int i = 0; i < all.length; i++) {
			boolean on = i == theme;
			Themes.Colors tc = all[i].colors();
			Ui.diamond(g, tx + 4, y + 4.5f, on ? 11 : 9, Ui.alpha(0xA0, Ui.colors().shadow()));
			Ui.diamond(g, tx + 4, y + 4.5f, on ? 9.5f : 7.5f, Ui.solid(tc.structure()));
			if (on) Ui.diamondRing(g, tx + 4, y + 4.5f, 9.5f, Ui.WHITE);
			String name = all[i].displayName();
			float nw = Ui.width(name, Ui.STRONG, Ui.BODY);
			Ui.text(g, name, tx + 13, y, Ui.BODY, on ? Ui.WHITE : Ui.dim(), Ui.STRONG);
			if (on) Ui.rect(g, tx + 13, y + 10, nw, 1, Ui.solid(tc.structure()));
			themeBoxes[i] = new Ui.Rect(tx - 2, y - 4, nw + 17, 16);
			tx += 13 + nw + gap;
		}
	}

	@Override
	protected boolean key(int key, int mods) {
		boolean last = step == CARDS.length - 1;
		switch (key) {
			case 263 -> { if (last && theme > 0) pick(theme - 1); else go(step - 1); }
			case 262 -> { if (last) pick(theme + 1); else go(step + 1); }
			case 258 -> { if (last) pick(theme + (shift(mods) ? -1 : 1)); else go(step + (shift(mods) ? -1 : 1)); }
			case 257, 335, 32 -> { if (last) onClose(); else go(step + 1); }
			case 256 -> onClose();
			default -> { return false; }
		}
		return true;
	}

	@Override
	protected boolean click(double x, double y, int button) {
		if (step == CARDS.length - 1) for (int i = 0; i < themeBoxes.length; i++) if (themeBoxes[i] != null && themeBoxes[i].hit(x, y)) { pick(i); return true; }
		for (int i = 0; i < dotBoxes.length; i++) if (dotBoxes[i] != null && dotBoxes[i].hit(x, y)) { go(i); return true; }
		if (nextBox != null && nextBox.hit(x, y)) { if (step == CARDS.length - 1) onClose(); else go(step + 1); return true; }
		if (backBox != null && backBox.hit(x, y)) { go(step - 1); return true; }
		if (skipBox != null && skipBox.hit(x, y)) { onClose(); return true; }
		return false;
	}

	@Override
	public void onClose() {
		NoctenState.preview(null);
		Themes t = Themes.values()[theme];
		if (t != NoctenState.settings().active().theme()) NoctenState.update(null, p -> p.withTheme(t));
		NoctenState.markOnboarded();
		HudBridge.show(Minecraft.getInstance(), null);
	}

	@Override
	public boolean isPauseScreen() { return false; }

	@Override
	public void removed() {
		NoctenState.preview(null);
		super.removed();
	}
}
