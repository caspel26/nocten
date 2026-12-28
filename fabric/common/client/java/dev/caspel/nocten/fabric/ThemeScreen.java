package dev.caspel.nocten.fabric;

import dev.caspel.nocten.core.LoreModel;
import dev.caspel.nocten.core.Settings;
import dev.caspel.nocten.core.Themes;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

/**
 * Theme editor laid out like ui/09-theme.png: a glass panel with tabs on the left, the theme's colour roles as
 * diamonds hanging on a thread across the top, an inspector for the chosen role, and scene thumbnails on the right
 * with the measured contrast of the pennant text. Browsing a theme previews it live on the real HUD below.
 */
public final class ThemeScreen extends Canvas {
	private static final String[] TABS = {"Presets", "Shape", "Motion"};
	private static final String[] ROLES = {"Thread", "Selection", "Glass", "Shade", "Danger"};
	private static final String[] SCENES = {"day", "snow", "night", "combat"};
	/** Average colour of each scene thumbnail (printed by tools/gen_sprites.py). */
	private static final int[] SCENE_AVG = {0x7B9A7F, 0xBBC3CD, 0x423C27, 0x71605E};

	private int tab, row, role;
	private int browsed;
	private final List<Ui.Rect> rowBoxes = new ArrayList<>();
	private Ui.Rect[] tabBoxes = new Ui.Rect[TABS.length], roleBoxes = new Ui.Rect[ROLES.length];
	private Ui.Rect resetBox, backBox, profileBox, applyBox;
	private Ui.Rect sliderBox;
	private boolean dragging;
	private double lastMx = -1, lastMy = -1;

	public ThemeScreen() { this(null); }

	public ThemeScreen(Screen parent) {
		super("Nocten theme", parent);
		browsed = NoctenState.settings().active().theme().ordinal();
		row = browsed;
	}

	@Override
	boolean hudChrome() { return false; }

	private static Settings.Profile p() { return NoctenState.settings().active(); }
	private Themes theme() { return Themes.values()[browsed]; }

	private void browse(int i) {
		browsed = Math.floorMod(i, Themes.values().length);
		NoctenState.preview(theme() == p().theme() ? null : theme());
	}

	private void apply() {
		NoctenState.update(p().withTheme(theme()));
		NoctenState.preview(null);
	}

	private int rowCount() { return tab == 0 ? Themes.values().length : 2; }

	@Override
	protected void paint(GuiGraphicsExtractor g) {
		Themes.Colors c = theme().colors();
		Ui.veil(g, W, H, 0x28);
		hover();
		panel(g, c);
		float spanL = 152, spanR = Math.min(525, W - 114);
		thread(g, c, spanL, spanR);
		inspector(g, c, (spanL + spanR) / 2 - 72, 66);
		thumbnails(g, c);
		NoctenHud.previewPennant(g, W / 2f);
	}

	// ---- left panel ----
	private void panel(GuiGraphicsExtractor g, Themes.Colors c) {
		float x = 9, y = 10, w = 136, h = 168;
		Ui.glass(g, x, y, w, h);
		float tx = x + 9;
		for (int i = 0; i < TABS.length; i++) {
			boolean on = i == tab;
			float tw = Ui.text(g, TABS[i], tx, y + 9, 1f, on ? Ui.WHITE : Ui.dim(), Ui.STRONG);
			if (on) Ui.rect(g, tx, y + 21, tw, 1, Ui.solid(c.selection()));
			tabBoxes[i] = new Ui.Rect(tx - 3, y + 5, tw + 6, 18);
			tx += tw + 12;
		}
		Ui.hairline(g, x + 9, y + 22.5f, w - 18);
		rowBoxes.clear();
		float right = x + w - 9;
		for (int i = 0; i < rowCount(); i++) {
			float cy = y + 38 + i * 18;
			boolean on = i == row;
			Ui.Rect box = new Ui.Rect(x + 3, cy - 8, w - 6, 16);
			rowBoxes.add(box);
			if (on) Ui.band(g, x + 3, cy - 8, w - 6, 16);
			Ui.marker(g, x + 13, cy, on);
			if (tab == 0) {
				Themes t = Themes.values()[i];
				Ui.text(g, t.displayName(), x + 22, cy - 4.6f, 1f, on ? Ui.WHITE : Ui.alpha(0xE8, 0xFFFFFF), Ui.STRONG);
				Themes.Colors tc = t.colors();
				int[] sw = {tc.structure(), tc.selection(), tc.deep(), tc.danger()};
				for (int k = 0; k < sw.length; k++) {
					float dx = right - 4 - (sw.length - 1 - k) * 8.5f;
					Ui.diamond(g, dx, cy, 8, Ui.alpha(0x90, c.shadow()));
					Ui.diamond(g, dx, cy, 6.5f, Ui.solid(sw[k]));
				}
			} else {
				String label = tab == 1 ? (i == 0 ? "Curve" : "Lore") : (i == 0 ? "Reduced" : "Lore time");
				Ui.text(g, label, x + 22, cy - 4.6f, 1f, on ? Ui.WHITE : Ui.alpha(0xE8, 0xFFFFFF), Ui.STRONG);
				control(g, i, right, cy, on);
			}
		}
		float ly = y + 38 + 5 * 18 - 4;
		Ui.hairline(g, x + 9, ly, w - 18);
		Ui.text(g, "Profile", x + 9, ly + 8, Ui.BODY, Ui.dim(), Ui.STRONG);
		profileBox = Ui.dropdown(g, x + 9 + Ui.width("Profile", Ui.STRONG, Ui.BODY) + 6, ly + 8, SettingsScreen.cap(NoctenState.settings().activeProfile()), Ui.BODY);
		float by = y + h - 15;
		Ui.text(g, "Reset theme", x + 9, by, Ui.BODY, Ui.link(), Ui.STRONG);
		resetBox = new Ui.Rect(x + 6, by - 3, 60, 14);
		Ui.textRight(g, "Back to menu", right, by, Ui.BODY, Ui.link(), Ui.STRONG);
		backBox = new Ui.Rect(right - 62, by - 3, 64, 14);
	}

	/** Shape and Motion rows: real settings of the active profile. */
	private void control(GuiGraphicsExtractor g, int i, float right, float cy, boolean on) {
		if (tab == 1 && i == 0) {
			Ui.textRight(g, Math.round(p().curvature() * 100) + "%", right, cy - 4.4f, 1f, Ui.WHITE, Ui.STRONG);
			sliderBox = Ui.slider(g, right - 74, cy, 44, p().curvature() / 1.6, on);
		} else if (tab == 1) {
			Ui.textRight(g, SettingsScreen.cap(p().loreMode() == LoreModel.Mode.DISABLED ? "off" : p().loreMode().name()) + "  →", right, cy - 4.4f, 1f, Ui.WHITE, Ui.STRONG);
		} else if (i == 0) {
			Ui.toggle(g, right, cy, p().reducedMotion());
		} else {
			Ui.textRight(g, String.format(Locale.ROOT, "%.1f s", p().loreDuration().baseMs() / 1000.0), right, cy - 4.4f, 1f, Ui.WHITE, Ui.STRONG);
			sliderBox = Ui.slider(g, right - 74, cy, 44, (p().loreDuration().baseMs() - 400) / 3600.0, on);
		}
	}

	private void step(int i, int d) {
		var prof = p();
		if (tab == 1 && i == 0) setCurve(prof.curvature() / 1.6 + d / 16.0);
		else if (tab == 1) { var m = LoreModel.Mode.values(); NoctenState.update(prof.withLoreMode(m[Math.floorMod(prof.loreMode().ordinal() + (d == 0 ? 1 : d), m.length)])); }
		else if (i == 0) NoctenState.update(prof.withReducedMotion(!prof.reducedMotion()));
		else setLore((prof.loreDuration().baseMs() - 400) / 3600.0 + d / 16.0);
	}

	private void setCurve(double t) { NoctenState.update(p().withCurvature(Math.round(Math.clamp(t, 0, 1) * 16) / 10.0)); }

	private void setLore(double t) {
		var ld = p().loreDuration();
		int base = (int) Math.round((400 + Math.clamp(t, 0, 1) * 3600) / 100) * 100;
		NoctenState.update(p().withLoreDuration(new LoreModel.DurationPolicy(base, ld.perCharacterMs(), Math.max(base, ld.maxMs()))));
	}

	// ---- colour roles on a thread ----
	private static int roleColor(Themes.Colors c, int i) {
		return switch (i) { case 0 -> c.structure(); case 1 -> c.selection(); case 2 -> c.deep(); case 3 -> c.background(); default -> c.danger(); };
	}

	private void thread(GuiGraphicsExtractor g, Themes.Colors c, float l, float r) {
		int n = Math.round(r - l);
		for (int i = 0; i <= n; i++) {
			float t = i / (float) n, y = 4 + 20 * (float) Math.sin(Math.PI * t);
			Ui.rect(g, l + i, y - 0.6f, 1, 2.2f, Ui.alpha(0x50, c.shadow()));
			Ui.rect(g, l + i, y, 1, 1, Ui.alpha(0xD0, c.structure()));
		}
		for (int k = 0; k < ROLES.length; k++) {
			float t = 0.14f + k * 0.18f, x = l + t * n, y = 4 + 20 * (float) Math.sin(Math.PI * t);
			boolean on = k == role;
			float s = on ? 17 : 13.5f;
			Ui.diamond(g, x, y, s + 2.4f, Ui.alpha(0xA0, c.shadow()));
			Ui.diamond(g, x, y, s, Ui.solid(roleColor(c, k)));
			Ui.diamondRing(g, x, y, s, on ? Ui.solid(c.selection()) : Ui.alpha(0x70, 0xFFFFFF));
			Ui.textCenter(g, ROLES[k], x, y + s / 2 + 4, 1f, on ? Ui.WHITE : Ui.alpha(0xE8, 0xFFFFFF), Ui.STRONG);
			roleBoxes[k] = new Ui.Rect(x - 18, y - s / 2 - 2, 36, s + 16);
		}
	}

	private void inspector(GuiGraphicsExtractor g, Themes.Colors c, float x, float y) {
		float w = 143, h = 95;
		Ui.glass(g, x, y, w, h);
		int rgb = roleColor(c, role);
		Ui.diamondRing(g, x + 12, y + 13, 7, Ui.alpha(0x90, 0xFFFFFF));
		Ui.text(g, ROLES[role], x + 24, y + 8.6f, 1f, Ui.WHITE, Ui.STRONG);
		String hex = String.format(Locale.ROOT, "#%06X", rgb);
		float hw = Ui.width(hex, Ui.TITLE, 1f);
		Ui.text(g, hex, x + w - 12 - hw, y + 8.6f, 1f, Ui.WHITE, Ui.TITLE);
		Ui.rect(g, x + w - 12 - hw - 4, y + 21, hw + 8, 0.8f, Ui.alpha(0x60, 0xFFFFFF));
		float[] hsl = hsl(rgb);
		String[] names = {"Hue", "Colour", "Light"};
		String[] vals = {Math.round(hsl[0]) + "°", Math.round(hsl[1] * 100) + "%", Math.round(hsl[2] * 100) + "%"};
		double[] ts = {hsl[0] / 360.0, hsl[1], hsl[2]};
		int[][] stops = {
			{0xFF6B6B, 0xFFD36B, 0x8BE38B, 0x6BD8E3, 0x7B8BFF, 0xD07BFF, 0xFF6B9A},
			{grey(hsl[2]), rgbOf(hsl[0], 1f, Math.clamp(hsl[2], 0.35f, 0.7f))},
			{0x000000, rgbOf(hsl[0], hsl[1], 0.5f), 0xFFFFFF}};
		for (int i = 0; i < 3; i++) {
			float cy = y + 33 + i * 17;
			Ui.text(g, names[i], x + 10, cy - 4.4f, 1f, Ui.WHITE, Ui.STRONG);
			Ui.gradientTrack(g, x + 46, cy, w - 46 - 36, stops[i], ts[i]);
			Ui.textRight(g, vals[i], x + w - 10, cy - 4.4f, 1f, Ui.WHITE, Ui.STRONG);
		}
		boolean active = theme() == p().theme();
		String link = active ? theme().displayName() + " is active" : "Apply " + theme().displayName() + "   Enter";
		Ui.text(g, link, x + 10, y + h - 14, Ui.BODY, active ? Ui.dim() : Ui.link(), Ui.STRONG);
		applyBox = new Ui.Rect(x + 6, y + h - 17, w - 12, 14);
	}

	// ---- scene thumbnails with measured contrast ----
	private void thumbnails(GuiGraphicsExtractor g, Themes.Colors c) {
		boolean night = Minecraft.getInstance().level != null && Minecraft.getInstance().level.isDarkOutside();
		float x = W - 107, w = 99, h = 38;
		for (int i = 0; i < SCENES.length; i++) {
			float y = 7 + i * 41.4f;
			int ix = Math.round(x), iy = Math.round(y);
			Ui.sprite(g, "scene_" + SCENES[i], ix, iy, Math.round(w), Math.round(h), Ui.WHITE);
			boolean on = night ? i == 2 : i == 0;
			Ui.sprite(g, "glass_ring", ix - 1, iy - 1, Math.round(w) + 2, Math.round(h) + 2, on ? Ui.WHITE : Ui.alpha(0x40, 0xFFFFFF));
			// a miniature HUD: pennant, thread, node
			float cx = x + w / 2, base = y + h - 7;
			Ui.sprite(g, "glass", Math.round(cx - 34), Math.round(y + 4), 68, 8, Ui.alpha(0xC0, c.deep()));
			Ui.diamond(g, cx - 30, y + 8, 2.4f, Ui.solid(c.dangerText()));
			float nw = Ui.text(g, "HAUNTED SCYTHE", cx - 27, y + 5.6f, 0.36f, Ui.solid(c.dangerText()), Ui.STRONG);
			Ui.text(g, "+20% Extra Damage", cx - 27 + nw + 3, y + 5.6f, 0.36f, Ui.solid(c.selection()), Ui.STRONG);
			for (int k = 0; k < 10; k++) Ui.diamond(g, cx - 32 + k * 3, y + 17, 2.2f, Ui.solid(c.danger()));
			for (int k = 0; k < 10; k++) Ui.diamond(g, cx + 5 + k * 3, y + 17, 2.2f, Ui.solid(0xE0A050));
			for (int px = -40; px <= 40; px++) {
				float yy = base - 3.2f * (float) (Math.sqrt(1 + (px / 22.0) * (px / 22.0)) - 1);
				Ui.rect(g, cx + px, yy, 1, 0.6f, Ui.alpha(0xD0, px < 0 ? c.structure() : 0xFFFFFF));
			}
			Ui.diamond(g, cx, base - 3, 7, Ui.alpha(0xD0, c.deep()));
			Ui.diamondRing(g, cx, base - 3, 7, Ui.solid(c.selection()));
			Ui.text(g, Character.toUpperCase(SCENES[i].charAt(0)) + SCENES[i].substring(1), x + 4, y + h - 10, 1f, Ui.WHITE, Ui.STRONG, true);
			double ratio = contrast(c.selection(), Ui.mix(SCENE_AVG[i], c.deep(), 0.52f));
			String r = String.format(Locale.ROOT, "%.1f:1", ratio);
			g.pose().pushMatrix();
			Ui.text(g, r, x + w - 4 - Ui.width(r, Ui.STRONG), y + h - 10, 1f, ratio >= 4.5 ? Ui.WHITE : Ui.solid(c.dangerText()), Ui.STRONG, true);
			g.pose().popMatrix();
		}
	}

	// ---- colour maths ----
	private static double lum(int rgb) {
		double[] ch = {((rgb >> 16) & 255) / 255.0, ((rgb >> 8) & 255) / 255.0, (rgb & 255) / 255.0};
		for (int i = 0; i < 3; i++) ch[i] = ch[i] <= 0.03928 ? ch[i] / 12.92 : Math.pow((ch[i] + 0.055) / 1.055, 2.4);
		return 0.2126 * ch[0] + 0.7152 * ch[1] + 0.0722 * ch[2];
	}

	static double contrast(int a, int b) {
		double x = lum(a), y = lum(b);
		return (Math.max(x, y) + 0.05) / (Math.min(x, y) + 0.05);
	}

	private static float[] hsl(int rgb) {
		float r = ((rgb >> 16) & 255) / 255f, gg = ((rgb >> 8) & 255) / 255f, b = (rgb & 255) / 255f;
		float max = Math.max(r, Math.max(gg, b)), min = Math.min(r, Math.min(gg, b)), l = (max + min) / 2, h = 0, s = 0;
		if (max != min) {
			float d = max - min;
			s = l > 0.5f ? d / (2 - max - min) : d / (max + min);
			if (max == r) h = (gg - b) / d + (gg < b ? 6 : 0);
			else if (max == gg) h = (b - r) / d + 2;
			else h = (r - gg) / d + 4;
			h *= 60;
		}
		return new float[] {h, s, l};
	}

	private static int grey(float l) { int v = Math.round(l * 255); return (v << 16) | (v << 8) | v; }

	private static int rgbOf(float h, float s, float l) {
		float q = l < 0.5f ? l * (1 + s) : l + s - l * s, p = 2 * l - q;
		float[] out = new float[3];
		for (int i = 0; i < 3; i++) {
			float t = h / 360f + (1 - i) / 3f;
			if (t < 0) t += 1;
			if (t > 1) t -= 1;
			out[i] = t < 1 / 6f ? p + (q - p) * 6 * t : t < 0.5f ? q : t < 2 / 3f ? p + (q - p) * (2 / 3f - t) * 6 : p;
		}
		return (Math.round(out[0] * 255) << 16) | (Math.round(out[1] * 255) << 8) | Math.round(out[2] * 255);
	}

	// ---- input ----
	private void hover() {
		if (mx == lastMx && my == lastMy) return;
		lastMx = mx; lastMy = my;
		for (int i = 0; i < rowBoxes.size(); i++) if (rowBoxes.get(i).hit(mx, my)) { row = i; if (tab == 0) browse(i); return; }
	}

	@Override
	protected boolean key(int key, int mods) {
		int n = rowCount();
		switch (key) {
			case 265 -> { row = Math.floorMod(row - 1, n); if (tab == 0) browse(row); }
			case 264 -> { row = Math.floorMod(row + 1, n); if (tab == 0) browse(row); }
			case 263 -> { if (tab == 0) role = Math.floorMod(role - 1, ROLES.length); else step(row, -1); }
			case 262 -> { if (tab == 0) role = Math.floorMod(role + 1, ROLES.length); else step(row, 1); }
			case 258 -> { tab = Math.floorMod(tab + (shift(mods) ? -1 : 1), TABS.length); row = tab == 0 ? browsed : 0; }
			default -> {
				if (!activate(key)) return false;
				if (tab == 0) apply(); else step(row, 0);
			}
		}
		return true;
	}

	@Override
	protected boolean click(double x, double y, int button) {
		for (int i = 0; i < TABS.length; i++) if (tabBoxes[i] != null && tabBoxes[i].hit(x, y)) { tab = i; row = tab == 0 ? browsed : 0; return true; }
		for (int i = 0; i < ROLES.length; i++) if (roleBoxes[i] != null && roleBoxes[i].hit(x, y)) { role = i; return true; }
		if (resetBox != null && resetBox.hit(x, y)) { browse(Themes.DEFAULT.ordinal()); row = browsed; apply(); return true; }
		if (backBox != null && backBox.hit(x, y)) { onClose(); return true; }
		if (profileBox != null && profileBox.hit(x, y)) { SettingsScreen.cycleProfile(1); browse(p().theme().ordinal()); return true; }
		if (applyBox != null && applyBox.hit(x, y)) { apply(); return true; }
		for (int i = 0; i < rowBoxes.size(); i++) {
			if (!rowBoxes.get(i).hit(x, y)) continue;
			row = i;
			if (tab == 0) { browse(i); apply(); }
			else if (sliderBox != null && sliderBox.hit(x, y) && (i == 0 && tab == 1 || i == 1 && tab == 2)) { dragging = true; slide(x); }
			else step(i, button == 1 ? -1 : tab == 1 && i == 1 ? 1 : 0);
			return true;
		}
		return false;
	}

	private void slide(double x) {
		double t = (x - sliderBox.x() - 5) / (sliderBox.w() - 10);
		if (tab == 1) setCurve(t); else setLore(t);
	}

	@Override
	protected boolean drag(double x, double y, int button) {
		if (!dragging || sliderBox == null) return false;
		slide(x);
		return true;
	}

	@Override
	protected void release(double x, double y) { dragging = false; }

	@Override
	public void onClose() {
		NoctenState.preview(null);
		super.onClose();
	}

	@Override
	public void removed() {
		NoctenState.preview(null);
		super.removed();
	}
}
