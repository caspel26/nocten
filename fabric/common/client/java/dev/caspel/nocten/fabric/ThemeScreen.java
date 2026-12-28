package dev.caspel.nocten.fabric;

import dev.caspel.nocten.core.Settings;
import dev.caspel.nocten.core.ThemeStyle;
import dev.caspel.nocten.core.ThemeStyle.Role;
import dev.caspel.nocten.core.Themes;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

/**
 * Theme editor, laid out as ui/09-theme.png on the sharp world: a frosted panel with Material / Shape / Type / Motion,
 * the five colour roles hanging on a thread across the top, the chosen role's Hue / Color / Light with "Match others to
 * this hue", and four scene thumbnails with the live, measured contrast of the pennant text.
 *
 * <p>Every change is a draft shown live on the real HUD (NoctenState.draft) and in this screen. Enter or "Back to menu"
 * saves it to config/nocten.properties for the chosen scope ("All profiles" or one profile); Esc throws it away.
 */
public final class ThemeScreen extends Canvas {
	/** Text size of ui/07 and ui/09, measured on the references (about 7.8 gu cap-to-descender). */
	private static final float T = 0.82f;
	private static final String[] TABS = {"Material", "Shape", "Type", "Motion"};
	private static final String[] SCENES = {"Day", "Snow", "Night", "Combat"};
	/** Average colour of each scene thumbnail (printed by tools/gen_sprites.py). */
	private static final int[] SCENE_AVG = {0x7B9A7F, 0xBBC3CD, 0x423C27, 0x71605E};
	private static final String[] CHANNELS = {"Hue", "Color", "Light"};

	/** A row of the panel: a slider (value 0..1 with a label) or a choice that cycles. */
	private record Row(String label, boolean slider, java.util.function.DoubleSupplier t, java.util.function.Supplier<String> value,
			java.util.function.DoubleConsumer set, java.util.function.IntConsumer step) {}

	private final Settings orig;
	private Settings.Profile work;
	/** Null: every profile ("All profiles", as ui/09 shows); otherwise one profile id. */
	private String scope;
	private boolean styleTouched, curveTouched, reducedTouched;

	private int tab, role;
	/** Keyboard focus: 0..rows-1 panel rows, then the three inspector channels, then "Match others". */
	private int focus;
	/** Open dropdown: 0 none, 1 presets, 2 scope. */
	private int open;
	private int dragging = -1; // panel row, or 100 + channel
	private double lastMx = -1, lastMy = -1;

	private Ui.Rect[] tabBoxes = new Ui.Rect[TABS.length], roleBoxes = new Ui.Rect[Role.values().length];
	private final List<Ui.Rect> rowBoxes = new ArrayList<>(), sliderBoxes = new ArrayList<>(), menuBoxes = new ArrayList<>();
	private final Ui.Rect[] channelBoxes = new Ui.Rect[3];
	private Ui.Rect matchBox, presetsBox, scopeBox, resetBox, backBox;
	private final List<float[]> frosted = new ArrayList<>();

	public ThemeScreen() { this(null); }

	public ThemeScreen(Screen parent) {
		super("Nocten theme", parent);
		NoctenState.cancelDraft();
		orig = NoctenState.saved();
		work = orig.active();
	}

	/** Test hooks: open on a tab, a role. */
	public ThemeScreen tab(int i) { setTab(i); return this; }

	/** Switches tab. The row boxes drawn for the previous tab are dropped: its rows are not this tab's rows. */
	private void setTab(int i) {
		tab = Math.floorMod(i, TABS.length);
		focus = 0;
		dragging = -1;
		rowBoxes.clear();
		sliderBoxes.clear();
	}

	/** Test hooks: the focused row, and the gu centre of a panel row's label after the first frame. */
	public int focus() { return focus; }
	public float[] rowPoint(int row) {
		if (row >= rowBoxes.size()) return null;
		Ui.Rect b = rowBoxes.get(row);
		return new float[] {b.x() + 14, b.y() + b.h() / 2};
	}
	public ThemeScreen role(int i) { role = Math.floorMod(i, Role.values().length); return this; }

	/** Gu position of a panel slider at value t (for the game test's real mouse drag). */
	public static float[] sliderPoint(int row, double t) { return new float[] {69 + 43 * (float) t, 41.4f + row * 18}; }

	/** Gu point on an inspector channel at value t, and on "Match others to this hue", after the first frame. */
	public float[] channelPoint(int ch, double t) {
		Ui.Rect b = channelBoxes[ch];
		return b == null ? null : new float[] {b.x() + 5.4f + 66.6f * (float) t, b.y() + b.h() / 2};
	}

	public float[] matchPoint() { return matchBox == null ? null : new float[] {matchBox.x() + 20, matchBox.y() + matchBox.h() / 2}; }

	@Override
	boolean hudChrome() { return false; }

	@Override
	java.util.List<float[]> frosted() { return frosted.isEmpty() ? null : frosted; }

	private ThemeStyle style() { return work.style(); }

	private void setStyle(ThemeStyle s) { work = work.withStyle(s); styleTouched = true; push(); }

	/** Shows the draft live: the working profile's touched values in every profile of the scope. */
	private void push() {
		var profiles = new HashMap<>(orig.profiles());
		profiles.replaceAll((id, p) -> {
			if (scope != null && !scope.equals(id)) return p;
			Settings.Profile q = p;
			if (styleTouched) q = q.withStyle(work.style());
			if (curveTouched) q = q.withCurvature(work.curvature());
			if (reducedTouched) q = q.withReducedMotion(work.reducedMotion());
			return q;
		});
		NoctenState.draft(new Settings(orig.activeProfile(), profiles));
	}

	private void save() { push(); NoctenState.commitDraft(); }

	// ---- rows of each tab: real tokens, honoured by the HUD and every screen ----
	private List<Row> rows() {
		ThemeStyle s = style();
		ThemeStyle.Material m = s.material();
		ThemeStyle.Shape sh = s.shape();
		ThemeStyle.Type ty = s.type();
		return switch (tab) {
			case 0 -> List.of(
				slider("Tint", m.tint() / 200.0, m.tint() + "%", t -> setStyle(s.withMaterial(new ThemeStyle.Material((int) Math.round(t * 40) * 5, m.blur(), m.edge(), m.shadow())))),
				slider("Blur", m.blur() / 10.0, Integer.toString(m.blur()), t -> setStyle(s.withMaterial(new ThemeStyle.Material(m.tint(), (int) Math.round(t * 10), m.edge(), m.shadow())))),
				slider("Edge light", m.edge() / 200.0, m.edge() + "%", t -> setStyle(s.withMaterial(new ThemeStyle.Material(m.tint(), m.blur(), (int) Math.round(t * 40) * 5, m.shadow())))),
				slider("Shadow", m.shadow() / 200.0, m.shadow() + "%", t -> setStyle(s.withMaterial(new ThemeStyle.Material(m.tint(), m.blur(), m.edge(), (int) Math.round(t * 40) * 5)))));
			case 1 -> List.of(
				choice("Slot", sh.slot().label(), d -> setStyle(s.withShape(new ThemeStyle.Shape(cycle(ThemeStyle.Node.values(), sh.slot(), d), sh.corners(), sh.weight())))),
				choice("Corners", sh.corners().label(), d -> setStyle(s.withShape(new ThemeStyle.Shape(sh.slot(), cycle(ThemeStyle.Corners.values(), sh.corners(), d), sh.weight())))),
				slider("Weight", (sh.weight() - 50) / 150.0, sh.weight() + "%", t -> setStyle(s.withShape(new ThemeStyle.Shape(sh.slot(), sh.corners(), 50 + (int) Math.round(t * 30) * 5)))),
				slider("Curve", work.curvature() / 1.6, Math.round(work.curvature() * 100) + "%", t -> { work = work.withCurvature(Math.round(t * 16) / 10.0); curveTouched = true; push(); }));
			case 2 -> List.of(
				choice("Titles", short_(ty.titles()), d -> setStyle(s.withType(new ThemeStyle.Type(cycle(ThemeStyle.Type.TITLE_FACES, ty.titles(), d), ty.text(), ty.names(), ty.semibold())))),
				choice("Text", short_(ty.text()), d -> setStyle(s.withType(new ThemeStyle.Type(ty.titles(), cycle(ThemeStyle.Type.TEXT_FACES, ty.text(), d), ty.names(), ty.semibold())))),
				choice("Weight", ty.semibold() ? "Semibold" : "Medium", d -> setStyle(s.withType(new ThemeStyle.Type(ty.titles(), ty.text(), ty.names(), !ty.semibold())))),
				choice("Item names", short_(ty.names()), d -> setStyle(s.withType(new ThemeStyle.Type(ty.titles(), ty.text(), cycle(ThemeStyle.Type.NAME_FACES, ty.names(), d), ty.semibold())))));
			default -> List.of(
				slider("Stiffness", (s.motion().stiffness() - 50) / 150.0, s.motion().stiffness() + "%", t -> setStyle(s.withMotion(new ThemeStyle.Motion(50 + (int) Math.round(t * 30) * 5)))),
				choice("Reduced", work.reducedMotion() ? "On" : "Off", d -> { work = work.withReducedMotion(!work.reducedMotion()); reducedTouched = true; push(); }));
		};
	}

	private static String short_(ThemeStyle.Face f) {
		return switch (f) { case GROTESK -> "Grotesk"; case PLEX -> "Plex"; case GRENZE -> "Grenze"; case MINECRAFT -> "Minecraft"; };
	}

	private static <E> E cycle(E[] all, E now, int d) { return cycle(List.of(all), now, d); }

	private static <E> E cycle(List<E> all, E now, int d) { return all.get(Math.floorMod(all.indexOf(now) + (d == 0 ? 1 : d), all.size())); }

	private Row slider(String label, double t, String value, java.util.function.DoubleConsumer set) {
		return new Row(label, true, () -> t, () -> value, set, d -> set.accept(Math.clamp(t + d * 0.025, 0, 1)));
	}

	private Row choice(String label, String value, java.util.function.IntConsumer step) {
		return new Row(label, false, () -> 0, () -> value, t -> {}, step);
	}

	// ---- drawing ----
	@Override
	protected void paint(GuiGraphicsExtractor g) {
		Themes.Colors c = NoctenState.colors();
		hover();
		frosted.clear();
		panel(g, c);
		float l = 153, r = Math.min(524, W - 115);
		thread(g, c, l, r);
		inspector(g, c, (l + r) / 2 - 81, 66.6f);
		thumbnails(g, c);
		NoctenHud.previewPennant(g, W / 2f, W);
		menu(g, c);
	}

	private void panel(GuiGraphicsExtractor g, Themes.Colors c) {
		float x = 9, y = 9.6f, w = 136, h = 144;
		Ui.glass(g, x, y, w, h, 0xC8);
		frosted.add(new float[] {x, y, w, h});
		// tabs spread across the panel, the chosen one underlined
		float total = 0;
		for (String t : TABS) total += Ui.width(t, Ui.STRONG, T);
		float gap = (w - 14 - total) / (TABS.length - 1), tx = x + 7;
		for (int i = 0; i < TABS.length; i++) {
			boolean on = i == tab;
			float tw = Ui.text(g, TABS[i], tx, y + 8.6f, T, on ? Ui.WHITE : Ui.dim(), Ui.STRONG);
			if (on) Ui.rect(g, tx, y + 19.6f, tw, 1, Ui.solid(c.structure()));
			tabBoxes[i] = new Ui.Rect(tx - 3, y + 4, tw + 6, 18);
			tx += tw + gap;
		}
		rowBoxes.clear();
		sliderBoxes.clear();
		List<Row> rows = rows();
		float right = x + w - 7.6f;
		for (int i = 0; i < rows.size(); i++) {
			Row row = rows.get(i);
			float cy = 41.4f + i * 18;
			boolean on = focus == i;
			rowBoxes.add(new Ui.Rect(x + 3, cy - 8, w - 6, 16));
			Ui.marker(g, x + 11, cy, on);
			Ui.text(g, row.label(), x + 19, cy - 3.9f, T, Ui.WHITE, Ui.STRONG);
			Ui.textRight(g, row.value().get(), right, cy - 3.9f, T, Ui.WHITE, Ui.STRONG);
			if (row.slider()) {
				sliderBoxes.add(sliderTrack(g, c, 69, cy, 43, row.t().getAsDouble(), on));
			} else {
				sliderBoxes.add(null);
				// a choice: the arrows say it cycles (click, or Left / Right)
				float vw = Ui.width(row.value().get(), Ui.STRONG, T);
				Ui.textRight(g, "‹", right - vw - 4, cy - 3.9f, T, on ? Ui.link() : Ui.faint(), Ui.STRONG);
			}
		}
		Ui.hairline(g, x + 7, y + 97.8f, w - 14);
		presetsBox = box(g, c, x + 7.5f, y + 100.8f, 49.5f, "Presets", open == 1);
		scopeBox = box(g, c, x + 63, y + 100.8f, 54, scope == null ? "All profiles" : SettingsScreen.cap(scope), open == 2);
		float by = y + h - 16.4f;
		Ui.text(g, "Reset theme", x + 7.2f, by, T, Ui.link(), Ui.STRONG);
		resetBox = new Ui.Rect(x + 4, by - 3, 60, 14);
		Ui.textRight(g, "Back to menu", right, by, T, Ui.link(), Ui.STRONG);
		backBox = new Ui.Rect(right - 62, by - 3, 64, 14);
	}

	/** ui/09's slider: a thin track in the thread colour up to a white diamond knob, faint after it. */
	private static Ui.Rect sliderTrack(GuiGraphicsExtractor g, Themes.Colors c, float x, float cy, float w, double t, boolean focus) {
		float k = (float) Math.clamp(t, 0, 1) * w;
		Ui.rect(g, x, cy - 0.45f, w, 0.9f, Ui.alpha(0x50, 0xFFFFFF));
		Ui.rect(g, x, cy - 0.45f, k, 0.9f, Ui.solid(c.structure()));
		Ui.knob(g, x + k, cy, focus ? 7.6f : 6.6f, true);
		return new Ui.Rect(x - 5, cy - 7, w + 10, 14);
	}

	/** The dropdown boxes of ui/09: a dark rounded box, the label and a chevron. */
	private static Ui.Rect box(GuiGraphicsExtractor g, Themes.Colors c, float x, float y, float w, String label, boolean open) {
		Ui.glassShape(g, x, y, w, 15, Ui.alpha(0xF0, Ui.mix(c.background(), c.deep(), 0.45f)), Ui.alpha(open ? 0x90 : 0x30, 0xFFFFFF));
		Ui.text(g, label, x + 4.6f, y + 4f, T, Ui.WHITE, Ui.STRONG);
		Ui.caret(g, x + w - 5.4f, y + 7.6f, 4.6f, Ui.WHITE);
		return new Ui.Rect(x, y, w, 15);
	}

	private static int roleColor(Themes.Colors c, Role r) {
		return switch (r) { case THREAD -> c.structure(); case SELECTION -> c.selection(); case GLASS -> c.deep(); case SHADE -> c.background(); case DANGER -> c.danger(); };
	}

	private static float sag(float t) { float d = 2 * t - 1; return 4.5f + 19.5f * (1 - d * d); }

	private void thread(GuiGraphicsExtractor g, Themes.Colors c, float l, float r) {
		int n = Math.round(r - l);
		for (int i = 0; i <= n; i++) {
			float t = i / (float) n, y = sag(t);
			Ui.rect(g, l + i, y - 0.7f, 1, 2.2f, Ui.alpha(Ui.shade(0.32f), c.shadow()));
			Ui.rect(g, l + i, y - 0.3f, 1, 0.9f, Ui.alpha(0xE0, c.structure()));
		}
		Role[] roles = Role.values();
		for (int k = 0; k < roles.length; k++) {
			float t = 0.135f + k * 0.1825f, x = l + t * n, y = sag(t);
			boolean on = k == role;
			float s = on ? 20 : 17;
			Ui.diamond(g, x, y, s + 2.6f, Ui.alpha(Ui.shade(0.75f), c.shadow()));
			Ui.diamond(g, x, y, s, Ui.solid(roleColor(c, roles[k])));
			Ui.diamondRing(g, x, y, s, on ? Ui.WHITE : Ui.alpha(0x90, 0xFFFFFF));
			Ui.textCenter(g, roles[k].label(), x, y + s / 2 + 3.2f, T, Ui.WHITE, Ui.STRONG);
			roleBoxes[k] = new Ui.Rect(x - 20, y - s / 2 - 2, 40, s + 18);
		}
	}

	private void inspector(GuiGraphicsExtractor g, Themes.Colors c, float x, float y) {
		float w = 142.5f, h = 94.5f;
		Ui.glass(g, x, y, w, h, 0xC8);
		frosted.add(new float[] {x, y, w, h});
		Role r = Role.values()[role];
		ThemeStyle.Hsl v = style().role(r);
		int rgb = roleColor(c, r);
		Ui.diamondRing(g, x + 10.6f, y + 12.6f, 6.4f, Ui.alpha(0x90, 0xFFFFFF));
		Ui.textCenter(g, r.label(), x + 54, y + 8, T, Ui.WHITE, Ui.STRONG);
		String hex = String.format(Locale.ROOT, "#%06X", rgb);
		float hw = Ui.width(hex, Ui.STRONG, T);
		Ui.text(g, hex, x + 125.4f - hw, y + 8, T, Ui.WHITE, Ui.STRONG);
		Ui.rect(g, x + 125.4f - hw - 1, y + 19.2f, hw + 7, 0.7f, Ui.alpha(0x60, 0xFFFFFF));
		String[] vals = {v.h() + "°", v.s() + "%", v.l() + "%"};
		double[] ts = {v.h() / 359.0, v.s() / 100.0, v.l() / 100.0};
		int[][] stops = {
			{0xF08C8C, 0xF0D08C, 0x9CE09C, 0x8CD8E0, 0x8C9CF0, 0xD08CF0, 0xF08CB8},
			{ThemeStyle.rgb(v.h(), 0, v.l() / 100.0), ThemeStyle.rgb(v.h(), 1, Math.clamp(v.l() / 100.0, 0.45, 0.7))},
			{0x000000, ThemeStyle.rgb(v.h(), v.s() / 100.0, 0.5), 0xFFFFFF}};
		for (int i = 0; i < 3; i++) {
			float cy = y + 28.8f + i * 18;
			boolean on = focus == rows().size() + i;
			Ui.text(g, CHANNELS[i], x + 6.7f, cy - 3.9f, T, Ui.WHITE, Ui.STRONG);
			Ui.gradientTrack(g, x + 45.4f, cy, 66.6f, stops[i], ts[i]);
			if (on) Ui.diamondRing(g, x + 45.4f + (float) ts[i] * 66.6f, cy, 9.5f, Ui.solid(c.selection()));
			Ui.textRight(g, vals[i], x + 135, cy - 3.9f, T, Ui.WHITE, Ui.STRONG);
			channelBoxes[i] = new Ui.Rect(x + 40, cy - 7, 77, 14);
		}
		boolean mOn = focus == rows().size() + 3;
		float mw = Ui.text(g, "Match others to this hue", x + 6.7f, y + 78, T, mOn ? Ui.WHITE : Ui.link(), Ui.STRONG);
		if (mOn) Ui.rect(g, x + 6.7f, y + 88.6f, mw, 0.8f, Ui.solid(c.structure()));
		matchBox = new Ui.Rect(x + 4, y + 75, mw + 6, 14);
	}

	// ---- scene thumbnails with the measured contrast of the pennant text ----
	private void thumbnails(GuiGraphicsExtractor g, Themes.Colors c) {
		ThemeStyle st = NoctenState.style();
		float x = W - 107, w = 99, h = 38.4f;
		ThemeStyle.Check worst = null;
		int worstScene = 0;
		for (int i = 0; i < SCENES.length; i++) {
			float y = 7.2f + i * 41.4f;
			int ix = Math.round(x), iy = Math.round(y);
			Ui.sprite(g, "scene_" + SCENES[i].toLowerCase(Locale.ROOT), ix, iy, Math.round(w), Math.round(h), Ui.WHITE);
			Ui.sprite(g, "glass_ring", ix - 1, iy - 1, Math.round(w) + 2, Math.round(h) + 2, i == 0 ? Ui.WHITE : Ui.alpha(0x40, 0xFFFFFF));
			miniHud(g, c, x, y, w, h);
			Ui.text(g, SCENES[i], x + 4, y + h - 10.4f, T, Ui.WHITE, Ui.STRONG, true);
			ThemeStyle.Check k = st.weakest(SCENE_AVG[i]);
			if (worst == null || k.ratio() < worst.ratio()) { worst = k; worstScene = i; }
			String r = String.format(Locale.ROOT, "%.1f:1", k.ratio());
			Ui.text(g, r, x + w - 4 - Ui.width(r, Ui.STRONG, T), y + h - 10.4f, T, k.passes() ? Ui.WHITE : Ui.solid(c.dangerText()), Ui.STRONG, true);
		}
		if (worst != null && !worst.passes()) {
			float y = 7.2f + 4 * 41.4f + 1;
			Ui.glass(g, x, y, w, 30, 0xE0);
			Ui.diamond(g, x + 6, y + 7.4f, 4.4f, Ui.solid(c.danger()));
			Ui.text(g, "Below AA (4.5:1)", x + 11, y + 3.4f, Ui.SMALL, Ui.solid(c.dangerText()), Ui.STRONG);
			Ui.paragraph(g, worst.role() + " on " + SCENES[worstScene] + " is " + String.format(Locale.ROOT, "%.1f:1", worst.ratio()) + ".",
				x + 5, y + 13.4f, Ui.SMALL, w - 10, 8, Ui.dim(), Ui.STRONG);
		}
	}

	/** The HUD in miniature, as the thumbnails of ui/09 draw it: pennant, hearts, food, thread and node. */
	private static void miniHud(GuiGraphicsExtractor g, Themes.Colors c, float x, float y, float w, float h) {
		float cx = x + w / 2, base = y + h - 6;
		int pen = Ui.alpha(Ui.tinted(0xD4), Ui.mix(c.background(), c.deep(), 0.4f));
		Ui.glassShape(g, cx - 44, y + 4.4f, 88, 7.6f, pen, Ui.alpha(Ui.edge(0x18), 0xFFFFFF));
		Ui.diamond(g, cx - 40.6f, y + 8.2f, 2.2f, Ui.solid(c.dangerText()));
		float nw = Ui.text(g, "HAUNTED SCYTHE", cx - 38.4f, y + 6, 0.34f, Ui.solid(c.dangerText()), Ui.STRONG);
		Ui.rect(g, cx - 38.4f + nw + 1.6f, y + 6, 0.4f, 4, Ui.alpha(0x60, 0xFFFFFF));
		Ui.text(g, "➡ +20% Extra Damage to Monsters", cx - 38.4f + nw + 3.4f, y + 6, 0.32f, Ui.solid(c.dangerText()), Ui.STRONG);
		Ui.text(g, "+11", cx + 38, y + 6, 0.32f, Ui.alpha(0xC0, 0xFFFFFF), Ui.STRONG);
		for (int k = 0; k < 10; k++) Ui.diamond(g, cx - 31.5f + k * 2.7f, y + 16.4f, 2.4f, Ui.solid(c.danger()));
		Ui.text(g, "27", cx - 1.7f, y + 16, 0.34f, Ui.solid(c.highlight()), Ui.STRONG);
		for (int k = 0; k < 10; k++) Ui.diamond(g, cx + 6 + k * 2.7f, y + 16.4f, 2.4f, Ui.solid(0xE0A050));
		for (int px = -34; px <= 34; px++) {
			float yy = base - 2.6f * (float) (Math.sqrt(1 + (px / 18.0) * (px / 18.0)) - 1);
			Ui.rect(g, cx + px, yy, 1, 0.55f, Ui.alpha(0xD0, px < -4 ? c.structure() : 0xFFFFFF));
		}
		for (int s = -4; s <= 4; s++) if (s != 0) Ui.diamond(g, cx + s * 6.4f, base - 3.4f - Math.abs(s) * 0.4f, 2.2f, Ui.alpha(0xB0, 0xE8E0D0));
		Ui.diamond(g, cx, base - 3.4f, 7, Ui.alpha(0xD0, c.deep()));
		Ui.diamondRing(g, cx, base - 3.4f, 7, Ui.solid(c.selection()));
	}

	// ---- dropdown menus (Presets, scope) ----
	private void menu(GuiGraphicsExtractor g, Themes.Colors c) {
		menuBoxes.clear();
		if (open == 0) return;
		List<String> items = menuItems();
		Ui.Rect anchor = open == 1 ? presetsBox : scopeBox;
		float x = anchor.x(), y = anchor.y() + 17, w = 92, h = items.size() * 13 + 6;
		Ui.glass(g, x, y, w, h, 0xF0);
		for (int i = 0; i < items.size(); i++) {
			float cy = y + 9.5f + i * 13;
			boolean chosen = open == 1 ? i < Themes.values().length && Themes.values()[i] == style().base() : scopeIndex() == i;
			Ui.Rect b = new Ui.Rect(x + 2, cy - 6.5f, w - 4, 13);
			if (b.hit(mx, my)) Ui.band(g, b.x(), b.y(), b.w(), b.h());
			Ui.marker(g, x + 8, cy, chosen);
			Ui.text(g, items.get(i), x + 15, cy - 4.6f, Ui.BODY, Ui.WHITE, Ui.STRONG);
			if (open == 1 && i < Themes.values().length) {
				Themes.Colors tc = Themes.values()[i].colors();
				int[] sw = {tc.structure(), tc.selection(), tc.deep(), tc.danger()};
				for (int k = 0; k < sw.length; k++) Ui.diamond(g, x + w - 26 + k * 6.2f, cy, 5, Ui.solid(sw[k]));
			}
			menuBoxes.add(b);
		}
		if (open == 1 && style().customColours())
			Ui.text(g, "Now: Custom, from " + style().base().displayName(), x + 4, y + h + 3, Ui.SMALL, Ui.dim(), Ui.STRONG);
	}

	private List<String> menuItems() {
		List<String> out = new ArrayList<>();
		if (open == 1) for (Themes t : Themes.values()) out.add(t.displayName());
		else {
			out.add("All profiles");
			for (String id : profileIds()) out.add(SettingsScreen.cap(id));
		}
		return out;
	}

	private List<String> profileIds() { return orig.profiles().keySet().stream().sorted().toList(); }

	private int scopeIndex() { return scope == null ? 0 : 1 + profileIds().indexOf(scope); }

	private void pick(int i) {
		if (open == 1) setStyle(style().withBase(Themes.values()[i]));
		else {
			scope = i == 0 ? null : profileIds().get(i - 1);
			push();
		}
		open = 0;
	}

	// ---- editing ----
	private void channel(int ch, double t) {
		Role r = Role.values()[role];
		ThemeStyle.Hsl v = style().role(r);
		t = Math.clamp(t, 0, 1);
		v = switch (ch) { case 0 -> v.withH((int) Math.round(t * 359)); case 1 -> v.withS((int) Math.round(t * 100)); default -> v.withL((int) Math.round(t * 100)); };
		setStyle(style().withRole(r, v));
	}

	private void nudgeChannel(int ch, int d) {
		Role r = Role.values()[role];
		ThemeStyle.Hsl v = style().role(r);
		setStyle(style().withRole(r, switch (ch) { case 0 -> v.withH(v.h() + d); case 1 -> v.withS(v.s() + d); default -> v.withL(v.l() + d); }));
	}

	private void hover() {
		if (mx == lastMx && my == lastMy) return;
		lastMx = mx; lastMy = my;
		int n = rows().size();
		for (int i = 0; i < Math.min(rowBoxes.size(), n); i++) if (rowBoxes.get(i).hit(mx, my)) { focus = i; return; }
	}

	@Override
	protected boolean key(int key, int mods) {
		int rows = rows().size(), n = rows + 4;
		int big = shift(mods) ? 10 : 2;
		if (open != 0) {
			List<String> items = menuItems();
			int at = open == 1 ? style().base().ordinal() : scopeIndex();
			switch (key) {
				case 265, 264 -> { int o = open; pick(Math.floorMod(at + (key == 264 ? 1 : -1), items.size())); open = o; }
				case 256, 257, 335, 32 -> open = 0;
				default -> { return false; }
			}
			return true;
		}
		switch (key) {
			case 256 -> { NoctenState.cancelDraft(); super.onClose(); }
			case 257, 335 -> { save(); super.onClose(); }
			case 258 -> setTab(tab + (shift(mods) ? -1 : 1));
			case 265 -> focus = Math.floorMod(focus - 1, n);
			case 264 -> focus = Math.floorMod(focus + 1, n);
			case 263, 262 -> {
				int d = key == 262 ? 1 : -1;
				if (ctrl(mods)) role = Math.floorMod(role + d, Role.values().length);
				else if (focus < rows) {
					Row r = rows().get(focus);
					if (r.slider()) r.set().accept(Math.clamp(r.t().getAsDouble() + d * (shift(mods) ? 0.1 : 0.025), 0, 1));
					else r.step().accept(d);
				} else if (focus < rows + 3) nudgeChannel(focus - rows, d * big);
				else role = Math.floorMod(role + d, Role.values().length);
			}
			case 'P' -> open = 1;
			case 'R' -> setStyle(style().reset());
			default -> {
				if (key >= '1' && key <= '5') { role = key - '1'; return true; }
				if (!activate(key)) return false;
				if (focus < rows) { Row r = rows().get(focus); if (!r.slider()) r.step().accept(1); }
				else if (focus == rows + 3) setStyle(style().matchHue(Role.values()[role]));
			}
		}
		return true;
	}

	@Override
	protected boolean click(double x, double y, int button) {
		if (open != 0) {
			for (int i = 0; i < menuBoxes.size(); i++) if (menuBoxes.get(i).hit(x, y)) { pick(i); return true; }
			open = 0;
			return true;
		}
		if (button != LEFT && button != RIGHT) return false;
		for (int i = 0; i < TABS.length; i++) if (tabBoxes[i] != null && tabBoxes[i].hit(x, y)) { setTab(i); return true; }
		for (int i = 0; i < roleBoxes.length; i++) if (roleBoxes[i] != null && roleBoxes[i].hit(x, y)) { role = i; return true; }
		for (int i = 0; i < 3; i++) if (channelBoxes[i] != null && channelBoxes[i].hit(x, y)) {
			focus = rows().size() + i; dragging = 100 + i; slideChannel(x); return true;
		}
		if (matchBox != null && matchBox.hit(x, y)) { focus = rows().size() + 3; setStyle(style().matchHue(Role.values()[role])); return true; }
		if (presetsBox != null && presetsBox.hit(x, y)) { open = 1; return true; }
		if (scopeBox != null && scopeBox.hit(x, y)) { open = 2; return true; }
		if (resetBox != null && resetBox.hit(x, y)) { setStyle(style().reset()); return true; }
		if (backBox != null && backBox.hit(x, y)) { save(); super.onClose(); return true; }
		List<Row> current = rows();
		for (int i = 0; i < Math.min(rowBoxes.size(), current.size()); i++) {
			if (!rowBoxes.get(i).hit(x, y)) continue;
			focus = i;
			Row r = current.get(i);
			Ui.Rect sb = i < sliderBoxes.size() ? sliderBoxes.get(i) : null;
			if (r.slider() && sb != null && sb.hit(x, y)) { dragging = i; slideRow(x); }
			else if (!r.slider()) r.step().accept(button == RIGHT ? -1 : 1);
			return true;
		}
		return false;
	}

	private void slideRow(double x) {
		List<Row> current = rows();
		if (dragging < 0 || dragging >= Math.min(sliderBoxes.size(), current.size())) return;
		Ui.Rect sb = sliderBoxes.get(dragging);
		if (sb != null && current.get(dragging).slider()) current.get(dragging).set().accept(Math.clamp((x - sb.x() - 5) / (sb.w() - 10), 0, 1));
	}

	private void slideChannel(double x) {
		Ui.Rect b = channelBoxes[dragging - 100];
		channel(dragging - 100, (x - (b.x() + 5.4)) / 66.6);
	}

	@Override
	protected boolean drag(double x, double y, int button) {
		if (dragging < 0) return false;
		if (dragging >= 100) slideChannel(x);
		else if (dragging < sliderBoxes.size()) slideRow(x);
		return true;
	}

	@Override
	protected void release(double x, double y) { dragging = -1; }

	/** Esc: throw the draft away. */
	@Override
	public void onClose() {
		NoctenState.cancelDraft();
		super.onClose();
	}

	@Override
	public void removed() {
		NoctenState.cancelDraft();
		super.removed();
	}
}
