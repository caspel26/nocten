package dev.caspel.nocten.fabric;

import dev.caspel.nocten.core.Themes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Shown once, the first time a world opens: the brand lockup on the blurred world, three glass cards for the three
 * keys worth knowing, a theme picker that previews live, and one clear way to start. Keyboard: Left/Right pick a
 * theme, Enter starts. Mouse: click a theme, click Start.
 */
public final class OnboardingScreen extends Canvas {
	private record Card(String key, String icon, String title, String body) {}

	private static final Card[] CARDS = {
		new Card("N", "hud", "The Nocten menu", "Settings, themes, HUD Studio, Prism and Echo. The pause menu opens it too."),
		new Card("V", "nexus", "Nexus", "Your hotbar becomes nine commands. Scroll or press 1 to 9, Enter runs one."),
		new Card("Alt", "item_lore", "Item lore", "Hold Alt to read the full lore of the item in your hand.")};
	private int theme;
	private final Ui.Rect[] themeBoxes = new Ui.Rect[Themes.values().length];
	private Ui.Rect startBox;

	public OnboardingScreen() {
		super("Welcome to Nocten", null);
		theme = NoctenState.settings().active().theme().ordinal();
	}

	@Override
	protected boolean crispHud() { return false; }

	private void pick(int i) {
		theme = Math.floorMod(i, Themes.values().length);
		Themes t = Themes.values()[theme];
		NoctenState.preview(t == NoctenState.settings().active().theme() ? null : t);
	}

	@Override
	protected void paint(GuiGraphicsExtractor g) {
		var c = Ui.colors();
		Ui.veil(g, W, H, 0x96);
		float cx = W / 2;
		// Lockup.
		float m = 36, title = Ui.width("Welcome to Nocten", Ui.TITLE, 1.7f), lw = m + 10 + title;
		float lx = cx - lw / 2;
		Ui.mark(g, lx, 40, m);
		Ui.text(g, "Welcome to Nocten", lx + m + 10, 44, 1.7f, Ui.WHITE, Ui.TITLE);
		Ui.text(g, "Your world, in focus.", lx + m + 11, 63, 1.05f, Ui.link(), Ui.STRONG);
		// The thread with its diamond, as in the identity sheet.
		float tl = cx - 230, tr = cx + 230;
		for (int i = 0; i <= Math.round(tr - tl); i++) {
			float x = tl + i, d = (x - cx) / 140f, y = 104 - 6 * (float) (Math.sqrt(1 + d * d) - 1);
			float fade = Math.min(1, Math.min(i, tr - x) / 50f);
			Ui.rect(g, x, y, 1, 1, Ui.alpha(0.8f * fade, c.structure()));
		}
		Ui.diamond(g, cx, 104, 9, Ui.solid(Ui.mix(c.deep(), c.background(), 0.4f)));
		Ui.diamondRing(g, cx, 104, 9, Ui.solid(c.structure()));
		// Cards.
		float cw = 148, ch = 112, gap = 12, x0 = cx - (cw * 3 + gap * 2) / 2, cy = 122;
		for (int i = 0; i < CARDS.length; i++) {
			Card k = CARDS[i];
			float x = x0 + i * (cw + gap);
			Ui.glass(g, x, cy, cw, ch, 0xD0);
			Ui.icon(g, k.icon(), x + 12, cy + 12, 20, Ui.solid(c.structure()));
			float kw = Ui.width(k.key(), Ui.STRONG, 1f) + 10;
			Ui.sprite(g, "pill", Math.round(x + cw - 12 - kw), Math.round(cy + 14), Math.round(kw), 15, Ui.alpha(0xE8, Ui.mix(c.deep(), 0x3A3740, 0.6f)));
			Ui.sprite(g, "pill_ring", Math.round(x + cw - 12 - kw), Math.round(cy + 14), Math.round(kw), 15, Ui.alpha(0x60, c.structure()));
			Ui.textCenter(g, k.key(), x + cw - 12 - kw / 2, cy + 17.6f, 1f, Ui.WHITE, Ui.STRONG);
			Ui.text(g, k.title(), x + 12, cy + 44, Ui.H2, Ui.WHITE, Ui.TITLE);
			Ui.rect(g, x + 12, cy + 58, 14, 1, Ui.solid(c.structure()));
			Ui.paragraph(g, k.body(), x + 12, cy + 65, Ui.BODY, cw - 24, 10.5f, Ui.dim(), Ui.STRONG);
		}
		// Theme picker.
		float ty = cy + ch + 26;
		Ui.textCenter(g, "Pick a theme", cx, ty - 17, Ui.BODY, Ui.dim(), Ui.STRONG);
		Themes[] all = Themes.values();
		float pitch = 74, tx0 = cx - pitch * (all.length - 1) / 2;
		for (int i = 0; i < all.length; i++) {
			float x = tx0 + i * pitch;
			boolean on = i == theme;
			Themes.Colors tc = all[i].colors();
			Ui.diamond(g, x - 30, ty + 4, on ? 12 : 10, Ui.alpha(0xA0, c.shadow()));
			Ui.diamond(g, x - 30, ty + 4, on ? 10.5f : 8.5f, Ui.solid(tc.structure()));
			if (on) Ui.diamondRing(g, x - 30, ty + 4, 10.5f, Ui.WHITE);
			Ui.text(g, all[i].displayName(), x - 21, ty, 1f, on ? Ui.WHITE : Ui.dim(), Ui.STRONG);
			if (on) Ui.rect(g, x - 21, ty + 10.6f, Ui.width(all[i].displayName(), Ui.STRONG), 1, Ui.solid(tc.structure()));
			themeBoxes[i] = new Ui.Rect(x - 37, ty - 4, pitch - 4, 16);
		}
		// Start.
		float sy = ty + 30, label = Ui.width("Start playing", Ui.TITLE, Ui.H2), sw = label + 50;
		float sx = cx - sw / 2;
		Ui.sprite(g, "glass", Math.round(sx), Math.round(sy), Math.round(sw), 20, Ui.alpha(0xF0, c.highlight()));
		Ui.text(g, "Start playing", sx + 12, sy + 5, Ui.H2, Ui.solid(c.background()), Ui.TITLE);
		Ui.sprite(g, "pill", Math.round(sx + sw - 33), Math.round(sy + 4), 26, 12, Ui.alpha(0x50, c.background()));
		Ui.text(g, "Enter", sx + sw - 30, sy + 6.4f, Ui.SMALL, Ui.solid(c.background()), Ui.STRONG);
		startBox = new Ui.Rect(sx, sy, sw, 20);
		Ui.textCenter(g, "Nocten collects nothing. Your settings stay in the config folder.", cx, sy + 30, Ui.BODY, Ui.faint(), Ui.STRONG);
	}

	@Override
	protected boolean key(int key, int mods) {
		switch (key) {
			case 263 -> pick(theme - 1);
			case 262, 258 -> pick(theme + (shift(mods) ? -1 : 1));
			case 257, 335, 32, 256 -> onClose();
			default -> { return false; }
		}
		return true;
	}

	@Override
	protected boolean click(double x, double y, int button) {
		for (int i = 0; i < themeBoxes.length; i++) if (themeBoxes[i] != null && themeBoxes[i].hit(x, y)) { pick(i); return true; }
		if (startBox != null && startBox.hit(x, y)) { onClose(); return true; }
		return false;
	}

	@Override
	public void onClose() {
		NoctenState.preview(null);
		Themes t = Themes.values()[theme];
		if (t != NoctenState.settings().active().theme()) NoctenState.update(NoctenState.settings().active().withTheme(t));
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
