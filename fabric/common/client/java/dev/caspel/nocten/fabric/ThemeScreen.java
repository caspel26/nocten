package dev.caspel.nocten.fabric;

import com.mojang.blaze3d.platform.NativeImage;
import dev.caspel.nocten.core.HotbarLayout;
import dev.caspel.nocten.core.LoreModel;
import dev.caspel.nocten.core.Settings;
import dev.caspel.nocten.core.ThemeStyle;
import dev.caspel.nocten.core.ThemeStyle.Role;
import dev.caspel.nocten.core.Themes;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.Identifier;

/**
 * Theme editor, laid out as ui/09-theme.png on the sharp world: a panel with Material / Shape / Type / Motion, the five
 * colour roles hanging on a thread across the top, the chosen role's Hue / Color / Light with "Match others to this
 * hue", and four scene thumbnails with the live, measured contrast of the pennant text.
 *
 * <p>Every change is a draft shown live on the real HUD (NoctenState.draft). Editing one profile previews that profile
 * (audit #26). Enter or "Back to menu" saves it for the chosen scope; Esc with changes asks Save, Discard or Continue
 * editing (audit #09). Ctrl+Z / Ctrl+Y undo and redo every change.
 *
 * <p>Colour editing (audit #27): click the hex to type one (or paste with Ctrl+V; Ctrl+C copies), click the role's
 * swatch for a saturation / light square with a hue strip, before / now swatches, recent colours and a per-role reset;
 * a double click on any slider restores its default. Colours outside a role's safe range show the colour actually used.
 *
 * <p>Keyboard (audit #11): Tab and Shift+Tab move between the tabs, the panel rows, the roles, the inspector, the
 * buttons and the scenes; arrows move inside each; Enter or Space acts. PageUp / PageDown switch tabs, 1-5 pick a role.
 */
public final class ThemeScreen extends Canvas {
	/** Text size of ui/07 and ui/09, measured on the references (about 7.8 gu cap-to-descender). */
	private static final float T = Ui.SMALL;
	private static final float SLIDER_X = 72, SLIDER_W = 40, ROW_Y = 68, ROW_STEP = 18;
	private static final String[] TABS = {"Material", "Shape", "Type", "Motion"};
	private static final String[] TAB_ICONS = {"material", "shape", "type", "motion"};
	private static final String[] SCENES = {"Day", "Snow", "Night", "Combat"};
	/** Average colour of each scene thumbnail (printed by tools/gen_sprites.py); used until the scene is sampled. */
	private static final int[] SCENE_AVG = {0x7B9A7F, 0xBBC3CD, 0x423C27, 0x71605E};
	private static final String[] CHANNELS = {"Hue", "Colour", "Light"};
	private static final int TABZ = 0, PANEL = 1, ROLES = 2, INSPECTOR = 3, BUTTONS = 4, SCENEZ = 5, ZONES = 6;

	/** A row of the panel: a slider (value 0..1 with a label) or a choice that cycles; reset gives its default back. */
	private record Row(String label, boolean slider, java.util.function.DoubleSupplier t, java.util.function.Supplier<String> value,
			java.util.function.DoubleConsumer set, java.util.function.IntConsumer step, Runnable reset) {}

	/** One undoable state of the editor. */
	private record Snap(Settings.Profile work, boolean style, boolean curve, boolean reduced) {}

	private final Settings orig;
	private Settings.Profile work;
	/** Null: every profile ("All profiles", as ui/09 shows); otherwise one profile id. */
	private String scope;
	private boolean styleTouched, curveTouched, reducedTouched;

	private int tab, role, zone = PANEL, button, scene;
	/** Keyboard focus: 0..rows-1 panel rows, then the three inspector channels, then "Match others". */
	private int focus;
	/** Open dropdown: 0 none, 1 presets, 2 scope. */
	private int open, menuFocus;
	private int dragging = -1; // panel row, or 100 + channel, 200 picker square, 201 hue strip
	private double lastMx = -1, lastMy = -1;
	private final Deque<Snap> undo = new ArrayDeque<>(), redo = new ArrayDeque<>();
	/** Hex being typed, or null. */
	private String hexEdit;
	private boolean picker;
	private int pickerBefore = -1;
	private int expanded = -1;
	private String clampNote;
	private long clampUntil;

	/** The chosen role's swatch x on the thread this frame (the inspector's node points at it). */
	private float roleX = Float.NaN;
	private Ui.Rect[] tabBoxes = new Ui.Rect[TABS.length], roleBoxes = new Ui.Rect[Role.values().length], sceneBoxes = new Ui.Rect[SCENES.length];
	private final List<Ui.Rect> rowBoxes = new ArrayList<>(), sliderBoxes = new ArrayList<>(), menuBoxes = new ArrayList<>(), recentBoxes = new ArrayList<>();
	private final Ui.Rect[] channelBoxes = new Ui.Rect[3];
	private Ui.Rect matchBox, presetsBox, scopeBox, resetBox, backBox, hexBox, swatchBox, squareBox, hueBox, roleResetBox, inspectorBox;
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
		if (zone == INSPECTOR) zone = PANEL;
		dragging = -1;
		rowBoxes.clear();
		sliderBoxes.clear();
		narrate("Tab " + TABS[tab]);
	}

	/** Test hooks: the focused row, and the gu centre of a panel row's label after the first frame. */
	public int focus() { return focus; }
	public int zone() { return zone; }
	public float[] rowPoint(int row) {
		if (row >= rowBoxes.size()) return null;
		Ui.Rect b = rowBoxes.get(row);
		return new float[] {b.x() + 14, b.y() + b.h() / 2};
	}
	public ThemeScreen role(int i) { role = Math.floorMod(i, Role.values().length); return this; }
	public ThemeScreen scope(String id) { setScope(id); return this; }

	/** Gu position of a panel slider at value t (for the game test's real mouse drag). */
	public static float[] sliderPoint(int row, double t) { return new float[] {SLIDER_X + SLIDER_W * (float) t, ROW_Y + row * ROW_STEP}; }

	/** Gu point on an inspector channel at value t, and on "Match others to this hue", after the first frame. */
	public float[] channelPoint(int ch, double t) {
		Ui.Rect b = channelBoxes[ch];
		return b == null ? null : new float[] {b.x() + 5.4f + 66.6f * (float) t, b.y() + b.h() / 2};
	}

	public float[] matchPoint() { return matchBox == null ? null : new float[] {matchBox.x() + 20, matchBox.y() + matchBox.h() / 2}; }
	public float[] hexPoint() { return hexBox == null ? null : new float[] {hexBox.x() + hexBox.w() / 2, hexBox.y() + hexBox.h() / 2}; }
	public float[] swatchPoint() { return swatchBox == null ? null : new float[] {swatchBox.x() + swatchBox.w() / 2, swatchBox.y() + swatchBox.h() / 2}; }
	/** A point on the picker's saturation / light square (s, l in 0..1), after it opened. */
	public float[] squarePoint(double s, double l) {
		return squareBox == null ? null : new float[] {squareBox.x() + (float) s * squareBox.w(), squareBox.y() + (1 - (float) l) * squareBox.h()};
	}
	public float[] scenePoint(int i) { return sceneBoxes[i] == null ? null : new float[] {sceneBoxes[i].x() + 20, sceneBoxes[i].y() + 10}; }
	public int expandedScene() { return expanded; }
	public boolean pickerOpen() { return picker; }
	public String roleHex() { return String.format(Locale.ROOT, "#%06X", roleColor(NoctenState.colors(), Role.values()[role])); }

	@Override
	boolean hudChrome() { return false; }

	@Override
	java.util.List<float[]> frosted() { return frosted.isEmpty() ? null : frosted; }

	private ThemeStyle style() { return work.style(); }

	// ---- draft, undo ----
	private Snap snap() { return new Snap(work, styleTouched, curveTouched, reducedTouched); }

	private void restoreSnap(Snap s) {
		work = s.work();
		styleTouched = s.style();
		curveTouched = s.curve();
		reducedTouched = s.reduced();
		push();
	}

	/** Records the state before a change (one step per click, key, or whole drag). */
	private void checkpoint() {
		Snap s = snap();
		if (!undo.isEmpty() && undo.peek().equals(s)) return;
		undo.push(s);
		while (undo.size() > 64) undo.removeLast();
		redo.clear();
	}

	private void undoStep() { if (!undo.isEmpty()) { redo.push(snap()); restoreSnap(undo.pop()); narrate("Undone"); } }
	private void redoStep() { if (!redo.isEmpty()) { undo.push(snap()); restoreSnap(redo.pop()); narrate("Redone"); } }

	private boolean changed() { return styleTouched || curveTouched || reducedTouched; }

	private void setStyle(ThemeStyle s) {
		if (dragging < 0) checkpoint();
		work = work.withStyle(s);
		styleTouched = true;
		push();
	}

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

	private void save() {
		push();
		NoctenState.commitDraft();
		Fx.sound(Fx.Sound.APPLY);
		NoctenState.previewProfile(null);
	}

	/** Leaves: unchanged returns at once; changed asks Save, Discard or Continue editing. */
	private void leave() {
		if (!changed()) { discardAndClose(); return; }
		modal("Save your theme?", "You changed the theme" + (scope == null ? " for every profile" : " for " + SettingsScreen.cap(scope))
				+ ". Save keeps it, Discard puts the saved theme back.", new String[] {"Continue editing", "Discard", "Save"}, 2, 1,
			i -> { if (i == 2) { save(); super.onClose(); } else if (i == 1) discardAndClose(); });
	}

	private void discardAndClose() {
		NoctenState.cancelDraft();
		NoctenState.previewProfile(null);
		super.onClose();
	}

	private void setScope(String id) {
		scope = id;
		// Preview the profile being edited (audit #26); All profiles previews the one in use.
		NoctenState.previewProfile(id);
		if (!changed() && id != null && orig.profiles().containsKey(id)) work = orig.profiles().get(id);
		if (changed() && id != null) toast("Your changes now apply to " + SettingsScreen.cap(id), null);
		push();
	}

	/** True when the profiles in scope do not share one theme (shown as "Mixed"). */
	private boolean mixed() {
		if (scope != null) return false;
		ThemeStyle first = null;
		for (Settings.Profile p : orig.profiles().values()) {
			if (first == null) first = p.style();
			else if (!first.equals(p.style())) return true;
		}
		return false;
	}

	// ---- rows of each tab: real tokens, honoured by the HUD and every screen ----
	private List<Row> rows() {
		ThemeStyle s = style();
		ThemeStyle.Material m = s.material();
		ThemeStyle.Shape sh = s.shape();
		ThemeStyle.Type ty = s.type();
		ThemeStyle.Material dm = ThemeStyle.Material.DEFAULT;
		return switch (tab) {
			case 0 -> List.of(
				slider("Tint", m.tint() / 200.0, m.tint() + "%", t -> setStyle(s.withMaterial(new ThemeStyle.Material((int) Math.round(t * 40) * 5, m.blur(), m.edge(), m.shadow()))),
					() -> setStyle(s.withMaterial(new ThemeStyle.Material(dm.tint(), m.blur(), m.edge(), m.shadow())))),
				slider("Blur", m.blur() / 10.0, Integer.toString(m.blur()), t -> setStyle(s.withMaterial(new ThemeStyle.Material(m.tint(), (int) Math.round(t * 10), m.edge(), m.shadow()))),
					() -> setStyle(s.withMaterial(new ThemeStyle.Material(m.tint(), dm.blur(), m.edge(), m.shadow())))),
				slider("Edge light", m.edge() / 200.0, m.edge() + "%", t -> setStyle(s.withMaterial(new ThemeStyle.Material(m.tint(), m.blur(), (int) Math.round(t * 40) * 5, m.shadow()))),
					() -> setStyle(s.withMaterial(new ThemeStyle.Material(m.tint(), m.blur(), dm.edge(), m.shadow())))),
				slider("Shadow", m.shadow() / 200.0, m.shadow() + "%", t -> setStyle(s.withMaterial(new ThemeStyle.Material(m.tint(), m.blur(), m.edge(), (int) Math.round(t * 40) * 5))),
					() -> setStyle(s.withMaterial(new ThemeStyle.Material(m.tint(), m.blur(), m.edge(), dm.shadow())))));
			case 1 -> List.of(
				choice("Slot", sh.slot().label(), d -> setStyle(s.withShape(new ThemeStyle.Shape(cycle(ThemeStyle.Node.values(), sh.slot(), d), sh.corners(), sh.weight())))),
				choice("Corners", sh.corners().label(), d -> setStyle(s.withShape(new ThemeStyle.Shape(sh.slot(), cycle(ThemeStyle.Corners.values(), sh.corners(), d), sh.weight())))),
				slider("Weight", (sh.weight() - 50) / 150.0, sh.weight() + "%", t -> setStyle(s.withShape(new ThemeStyle.Shape(sh.slot(), sh.corners(), 50 + (int) Math.round(t * 30) * 5))),
					() -> setStyle(s.withShape(new ThemeStyle.Shape(sh.slot(), sh.corners(), ThemeStyle.Shape.DEFAULT.weight())))),
				slider("Curve", work.curvature() / 1.6, Math.round(work.curvature() * 100) + "%", t -> setCurve(Math.round(t * 16) / 10.0), () -> setCurve(1)));
			case 2 -> List.of(
				choice("Titles", short_(ty.titles()), d -> setStyle(s.withType(new ThemeStyle.Type(cycle(ThemeStyle.Type.TITLE_FACES, ty.titles(), d), ty.text(), ty.names(), ty.semibold())))),
				choice("Text", short_(ty.text()), d -> setStyle(s.withType(new ThemeStyle.Type(ty.titles(), cycle(ThemeStyle.Type.TEXT_FACES, ty.text(), d), ty.names(), ty.semibold())))),
				choice("Weight", ty.semibold() ? "Semibold" : "Medium", d -> setStyle(s.withType(new ThemeStyle.Type(ty.titles(), ty.text(), ty.names(), !ty.semibold())))),
				choice("Item names", short_(ty.names()), d -> setStyle(s.withType(new ThemeStyle.Type(ty.titles(), ty.text(), cycle(ThemeStyle.Type.NAME_FACES, ty.names(), d), ty.semibold())))));
			default -> List.of(
				slider("Stiffness", (s.motion().stiffness() - 50) / 150.0, s.motion().stiffness() + "%", t -> setStyle(s.withMotion(new ThemeStyle.Motion(50 + (int) Math.round(t * 30) * 5))),
					() -> setStyle(s.withMotion(ThemeStyle.Motion.DEFAULT))),
				choice("Reduced", work.reducedMotion() ? "On" : "Off", d -> { checkpoint(); work = work.withReducedMotion(!work.reducedMotion()); reducedTouched = true; push(); }));
		};
	}

	private void setCurve(double v) {
		if (dragging < 0) checkpoint();
		work = work.withCurvature(v);
		curveTouched = true;
		push();
	}

	private static String short_(ThemeStyle.Face f) {
		return switch (f) { case GROTESK -> "Grotesk"; case PLEX -> "Plex"; case GRENZE -> "Grenze"; case MINECRAFT -> "Minecraft"; };
	}

	private static <E> E cycle(E[] all, E now, int d) { return cycle(List.of(all), now, d); }

	private static <E> E cycle(List<E> all, E now, int d) { return all.get(Math.floorMod(all.indexOf(now) + (d == 0 ? 1 : d), all.size())); }

	private Row slider(String label, double t, String value, java.util.function.DoubleConsumer set, Runnable reset) {
		return new Row(label, true, () -> t, () -> value, set, d -> set.accept(Math.clamp(t + d * 0.025, 0, 1)), reset);
	}

	private Row choice(String label, String value, java.util.function.IntConsumer step) {
		return new Row(label, false, () -> 0, () -> value, t -> {}, step, null);
	}

	// ---- drawing ----
	@Override
	protected boolean ownEntrance() { return true; }

	@Override
	protected void paint(GuiGraphicsExtractor g) {
		Themes.Colors c = NoctenState.colors();
		hover();
		frosted.clear();
		// ui/09: the upper part of the world darkens a little behind the palette, fading out by y = 80 (audit #25).
		Ui.fadeDown(g, 0, 0, W, 80, Ui.alpha(Ui.highContrast() ? 0xD0 : 0x78, Ui.light() ? Ui.veilColor() : c.background()));
		float pp = enterGroup(g, GROUP_HEADER);
		panel(g, c);
		leave(g, pp);
		float l = 153, r = Math.min(524, W - 115);
		float tp = enterGroup(g, GROUP_NAV);
		thread(g, c, l, r);
		inspector(g, c, (l + r) / 2 - 81, 66.6f);
		leave(g, tp);
		float np = enterGroup(g, GROUP_CONTENT);
		thumbnails(g, c);
		leave(g, np);
		if (!picker) { // the sample pennant is the HUD's: drawn in the HUD's own space, where the HUD would put it
			float s = k(), hu = (float) MenuSpace.hudUnit();
			g.pose().pushMatrix();
			g.pose().scale(1 / s, 1 / s);
			g.pose().translate(0, NoctenHud.bottomShift(g, hu));
			g.pose().scale(hu, hu);
			float hudW = g.guiWidth() / hu;
			NoctenHud.previewPennant(g, hudW / 2f, hudW);
			g.pose().popMatrix();
		}
		if (picker) picker(g, c);
		menu(g, c);
		if (expanded >= 0) expandedScene(g, c);
		if (clampNote != null && System.currentTimeMillis() < clampUntil && inspectorBox != null)
			Ui.tooltip(g, clampNote, inspectorBox.x(), inspectorBox.y() + inspectorBox.h() + 4, inspectorBox.w(), 1, W);
		Row fr = focus < rows().size() ? rows().get(focus) : null;
		if (fr != null && zone == PANEL) narrateFocus(fr.label() + ", " + fr.value().get());
	}

	private void panel(GuiGraphicsExtractor g, Themes.Colors c) {
		float x = 12, y = 28, w = 136, h = 152;
		Ui.panel(g, 4, 8, w + 8, h + 20);
		Ui.frame(g, "Theme", 24, 14, y + h - 8);
		frosted.add(new float[] {4, 8, w + 8, h + 20});
		// tabs spread across the panel: an icon over each name, the chosen one lit by its underline and a soft light
		// (brighter while the keyboard is on the tabs); no pills, no rings
		float total = 0;
		for (String t : TABS) total += Ui.width(t, Ui.STRONG, T);
		float gap = (w - 14 - total) / (TABS.length - 1), tx = x + 7;
		for (int i = 0; i < TABS.length; i++) {
			boolean on = i == tab;
			float tw = Ui.width(TABS[i], Ui.STRONG, T);
			tabBoxes[i] = new Ui.Rect(tx - 3, y + 3, tw + 6, 25);
			boolean hot = tabBoxes[i].hit(mx, my);
			// the chosen tab: ink and its underline; hover: the faint fill; keyboard: the ring
			Ui.quietFill(g, tabBoxes[i], hot && !on, pressed(tabBoxes[i]));
			if (on) ring(g, "tab", tabBoxes[i], zone == TABZ);
			Ui.glyph(g, TAB_ICONS[i], tx + tw / 2 - 4.5f, y + 9.5f, 9, on ? 1 : hot ? 0.5f : 0, true);
			Ui.text(g, TABS[i], tx, y + 16, T, on ? Ui.ink() : Ui.dim(), Ui.STRONG);
			if (on) Ui.underline(g, tx, y + 26.4f, tw, 1);
			tx += tw + gap;
		}
		rowBoxes.clear();
		sliderBoxes.clear();
		List<Row> rows = rows();
		float right = x + w - 7.6f;
		for (int i = 0; i < rows.size(); i++) {
			Row row = rows.get(i);
			float cy = ROW_Y + i * ROW_STEP;
			boolean on = focus == i;
			Ui.Rect rb = new Ui.Rect(x + 3, cy - 8, w - 6, 16);
			rowBoxes.add(rb);
			if (on && (keyboard || rb.hit(mx, my))) Ui.hoverFill(g, rb.x(), rb.y(), rb.w(), rb.h(), zone == PANEL ? 1 : 0.6f);
			if (on) ring(g, "row", rb, zone == PANEL);
			Ui.text(g, row.label(), x + 11, cy - 3.9f, T, on ? Ui.ink() : Ui.dim(), Ui.STRONG);
			Ui.textRight(g, row.value().get(), right, cy - 3.9f, T, Ui.ink(), Ui.STRONG);
			if (row.slider()) {
				sliderBoxes.add(Ui.slider(g, SLIDER_X, cy, SLIDER_W, row.t().getAsDouble(), on));
			} else {
				sliderBoxes.add(null);
				// a cycle (spec 2.6): both chevrons, so it never reads as a back link
				float vw = Ui.width(row.value().get(), Ui.STRONG, T);
				Ui.textRight(g, "‹", right - vw - 4, cy - 3.9f, T, on ? Ui.link() : Ui.faint(), Ui.STRONG);
				Ui.text(g, "›", right + 2, cy - 3.9f, T, on ? Ui.link() : Ui.faint(), Ui.STRONG);
			}
		}
		Ui.hairline(g, x + 7, y + 105.8f, w - 14);
		presetsBox = Ui.dropdown(g, x + 8, y + 108, 52, "Presets", T, open == 1);
		scopeBox = Ui.dropdown(g, x + 64, y + 108, 64, scope == null ? "All profiles" : SettingsScreen.cap(scope), T, open == 2);
		ring(g, "presets", presetsBox, zone == BUTTONS && button == 0);
		ring(g, "scope", scopeBox, zone == BUTTONS && button == 1);
		// What the HUD shows now: the profile being edited (audit #26), or that the profiles differ.
		String pv = scope != null ? "Previewing " + SettingsScreen.cap(scope) : mixed() ? "Profiles differ; saving sets them all" : null;
		if (pv != null) Ui.text(g, pv, x + 7.5f, y + 126.6f, Ui.SMALL, scope != null ? Ui.link() : Ui.dim(), Ui.STRONG);
		// the standard footer (spec 4): Back on the left (asks when there are changes), the one primary action on the right
		float by = y + h - 13.4f;
		resetBox = Ui.backLink(g, x + 7.2f, by, mx, my);
		float sw = Ui.width("Save", Ui.STRONG, T) + 16;
		backBox = new Ui.Rect(right - sw, by - 3.5f, sw, 13);
		Ui.button(g, backBox, "Save", true, false, backBox.hit(mx, my), pressed(backBox), T);
		ring(g, "reset", resetBox, zone == BUTTONS && button == 2);
		ring(g, "back", backBox, zone == BUTTONS && button == 3);
		if (changed()) { // unsaved changes: "· Edited" after the title
			float ex = 24 + Ui.width("Theme", Ui.TITLE, Ui.ENTRY) + 6;
			Ui.text(g, "· Edited", ex, 14 + 2.6f, Ui.SMALL, Ui.link(), Ui.STRONG);
		}
	}

	private static int roleColor(Themes.Colors c, Role r) {
		return switch (r) { case THREAD -> c.structure(); case SELECTION -> c.selection(); case GLASS -> c.deep(); case SHADE -> c.background(); case DANGER -> c.danger(); };
	}

	private static float sag(float t) { float d = 2 * t - 1; return 4.5f + 19.5f * (1 - d * d); }

	private void thread(GuiGraphicsExtractor g, Themes.Colors c, float l, float r) {
		// The thread as joined rotated strokes (audit #13), not a staircase of 1-gu steps.
		int segs = 48;
		float[] xs = new float[segs + 1], ys = new float[segs + 1], ysh = new float[segs + 1];
		for (int i = 0; i <= segs; i++) { float t = i / (float) segs; xs[i] = l + t * (r - l); ys[i] = sag(t); ysh[i] = ys[i] + 0.5f; }
		Ui.polyline(g, xs, ysh, 2.2f, Ui.alpha(Ui.shade(0.32f), c.shadow()));
		Ui.polyline(g, xs, ys, 0.9f, Ui.alpha(0xE0, Ui.thread()));
		Role[] roles = Role.values();
		float n = r - l;
		for (int k = 0; k < roles.length; k++) {
			float t = 0.135f + k * 0.1825f, x = l + t * n, y = sag(t);
			boolean on = k == role;
			float s = on ? 20 : 17;
			// soft ambient shadow and a white outline on every swatch (audit #25)
			if (!Ui.highContrast()) Ui.spriteN(g, "soft", x - s / 2 - 10, y - s / 2 - 8, s + 20, s + 20, Ui.alpha(Ui.shade(0.45f), c.shadow()));
			Ui.diamond(g, x, y, s + 2.6f, Ui.alpha(Ui.shade(0.75f), c.shadow()));
			Ui.diamond(g, x, y, s, Ui.solid(roleColor(c, roles[k])));
			Ui.diamondRing(g, x, y, s, Ui.alpha(on ? 0xF0 : 0xC8, 0xFFFFFF));
			String label = roles[k].label();
			float lw = Ui.width(label, Ui.STRONG, T);
			// role names on one baseline under the lowest node (spec 6.3), readable on a bright sky (a protect patch, no pill);
			// the chosen one in ink with its underline, the keyboard adds the ring
			float ly = sag(0.5f) + 20 / 2f + 3.2f;
			Ui.protect(g, x - lw / 2, ly, lw, 8);
			Ui.textCenter(g, label, x, ly, T, on ? Ui.ink() : Ui.dim(), Ui.STRONG);
			if (on) Ui.underline(g, x - lw / 2, ly + 8.6f, lw, 1);
			roleBoxes[k] = new Ui.Rect(x - 20, y - s / 2 - 2, 40, ly + 10 - (y - s / 2 - 2));
			if (on) roleX = x;
			if (on) ring(g, "role", new Ui.Rect(x - s / 2 - 1, y - s / 2 - 1, s + 2, s + 2), zone == ROLES);
		}
	}

	private void inspector(GuiGraphicsExtractor g, Themes.Colors c, float x, float y) {
		float w = 142.5f, h = 94.5f;
		Ui.panel(g, x, y, w, h, roleX); // its node points up at the role it edits
		inspectorBox = new Ui.Rect(x, y, w, h);
		frosted.add(new float[] {x, y, w, h});
		Role r = Role.values()[role];
		ThemeStyle.Hsl v = style().role(r);
		int rgb = roleColor(c, r);
		// the swatch opens the colour picker
		swatchBox = new Ui.Rect(x + 3, y + 5, 15, 15);
		Ui.diamond(g, x + 10.6f, y + 12.6f, 8.4f, Ui.solid(rgb));
		Ui.diamondRing(g, x + 10.6f, y + 12.6f, 8.4f, picker ? Ui.ink() : Ui.alpha(0x90, Ui.fg()));
		Ui.textCenter(g, r.label(), x + 54, y + 8, T, Ui.ink(), Ui.STRONG);
		String hex = hexEdit != null ? "#" + hexEdit : String.format(Locale.ROOT, "#%06X", rgb);
		float hw = Ui.width(hexEdit != null ? "#BBBBBB" : hex, Ui.STRONG, T);
		float hx = x + 125.4f - hw;
		hexBox = new Ui.Rect(hx - 3, y + 4, hw + 10, 16);
		if (hexEdit != null) Ui.glassShape(g, hx - 3, y + 4, hw + 10, 15, Ui.alpha(Ui.highContrast() ? 255 : 0xC0, Ui.light() ? Ui.ground() : c.background()), Ui.focusColor());
		float tw = Ui.text(g, hex, hx, y + 8, T, Ui.WHITE, Ui.STRONG);
		if (hexEdit != null && (System.currentTimeMillis() / 530) % 2 == 0) Ui.rect(g, hx + tw + 0.5f, y + 6.6f, 0.8f, 9, Ui.solid(Ui.thread()));
		Ui.rect(g, hx - 1, y + 19.2f, hw + 7, 0.7f, Ui.alpha(0x60, Ui.fg()));
		String[] vals = {v.h() + "°", v.s() + "%", v.l() + "%"};
		double[] ts = {v.h() / 359.0, v.s() / 100.0, v.l() / 100.0};
		int[][] stops = {
			{0xF08C8C, 0xF0D08C, 0x9CE09C, 0x8CD8E0, 0x8C9CF0, 0xD08CF0, 0xF08CB8},
			{ThemeStyle.rgb(v.h(), 0, v.l() / 100.0), ThemeStyle.rgb(v.h(), 1, Math.clamp(v.l() / 100.0, 0.45, 0.7))},
			{0x000000, ThemeStyle.rgb(v.h(), v.s() / 100.0, 0.5), 0xFFFFFF}};
		for (int i = 0; i < 3; i++) {
			float cy = y + 28.8f + i * 18;
			boolean on = focus == rows().size() + i;
			if (on && zone == INSPECTOR) { Ui.hoverFill(g, x + 4, cy - 7.5f, w - 8, 15, 1); ring(g, "ch", new Ui.Rect(x + 4, cy - 7.5f, w - 8, 15), true); }
			Ui.text(g, CHANNELS[i], x + 6.7f, cy - 3.9f, T, Ui.ink(), Ui.STRONG);
			Ui.gradientTrack(g, x + 45.4f, cy, 66.6f, stops[i], ts[i]);
			Ui.textRight(g, vals[i], x + 135, cy - 3.9f, T, Ui.WHITE, Ui.STRONG);
			channelBoxes[i] = new Ui.Rect(x + 40, cy - 8, 77, 16);
		}
		boolean mOn = focus == rows().size() + 3;
		// "Match others to this hue" and the role's reset share one baseline and one size; together they never run into
		// each other (a 12-gu gap, the two click boxes apart), shrinking a little when the role name is long
		String match = "Match others to this hue";
		boolean reset = !v.equals(ThemeStyle.of(style().base()).role(r));
		String resetLabel = "Reset " + r.label().toLowerCase(Locale.ROOT);
		float lk = T;
		if (reset) {
			float both = Ui.width(match, Ui.STRONG, T) + 12 + Ui.width(resetLabel, Ui.STRONG, T);
			if (both > w - 14) lk = Math.max(0.7f, T * (w - 14) / both);
		}
		float mw = Ui.text(g, match, x + 6.7f, y + 78, lk, mOn ? Ui.WHITE : Ui.link(), Ui.STRONG);
		if (mOn) Ui.rect(g, x + 6.7f, y + 78 + 10 * lk + 1, mw, Ui.hair(g, 0.8f), Ui.solid(Ui.thread()));
		matchBox = new Ui.Rect(x + 4, y + 75, mw + 6, 14);
		// per-role reset, only when the role differs from its preset
		roleResetBox = null;
		if (reset) {
			float rw = Ui.width(resetLabel, Ui.STRONG, lk);
			float rx = Math.max(x + 6.7f + mw + 12, x + w - 7 - rw);
			Ui.text(g, resetLabel, rx, y + 78, lk, Ui.dim(), Ui.STRONG);
			roleResetBox = new Ui.Rect(rx - 2, y + 75, rw + 4, 14);
		}
	}

	/** The colour picker (audit #27): saturation / light square, hue strip, before / now, recent colours, role reset. */
	private void picker(GuiGraphicsExtractor g, Themes.Colors c) {
		if (inspectorBox == null) return;
		Role r = Role.values()[role];
		ThemeStyle.Hsl v = style().role(r);
		float x = inspectorBox.x(), y = inspectorBox.y() + inspectorBox.h() + 4, w = inspectorBox.w(), h = 92;
		float a = anim("picker", 1, Ui.DROPDOWN_MS, false);
		y -= (1 - a) * (Ui.reducedMotion() ? 0 : 4);
		Ui.popover(g, x, y, w, h);
		frosted.add(new float[] {x, y, w, h});
		float sx = x + 7, sy = y + 7, sw = 88, sh = 56;
		int nx = 22, ny = 14;
		for (int i = 0; i < nx; i++) for (int j = 0; j < ny; j++) {
			double s = (i + 0.5) / nx, l = 1 - (j + 0.5) / ny;
			Ui.rect(g, sx + i * sw / nx, sy + j * sh / ny, sw / nx + 0.05f, sh / ny + 0.05f, Ui.solid(ThemeStyle.rgb(v.h(), s, l)));
		}
		squareBox = new Ui.Rect(sx, sy, sw, sh);
		float kx = sx + v.s() / 100f * sw, ky = sy + (1 - v.l() / 100f) * sh;
		Ui.diamond(g, kx, ky, 7, Ui.alpha(0xA0, c.shadow()));
		Ui.diamondRing(g, kx, ky, 6, Ui.WHITE);
		// safe range of the role: the light band outside it is dimmed
		float top = sy + (1 - r.maxLight() / 100f) * sh, bottom = sy + (1 - r.minLight() / 100f) * sh;
		Ui.rect(g, sx, sy, sw, Math.max(0, top - sy), Ui.alpha(0x90, c.background()));
		Ui.rect(g, sx, bottom, sw, Math.max(0, sy + sh - bottom), Ui.alpha(0x90, c.background()));
		// hue strip
		float hy = sy + sh + 5;
		for (int i = 0; i < 44; i++) Ui.rect(g, sx + i * sw / 44, hy, sw / 44 + 0.05f, 6, Ui.solid(ThemeStyle.rgb(i * 359.0 / 43, 0.75, 0.6)));
		hueBox = new Ui.Rect(sx, hy - 2, sw, 10);
		Ui.diamondRing(g, sx + v.h() / 359f * sw, hy + 3, 6, Ui.WHITE);
		// before / now
		float bx = sx + sw + 8;
		int before = pickerBefore < 0 ? v.rgb() : pickerBefore;
		Ui.text(g, "Before", bx, sy + 1, Ui.SMALL, Ui.dim(), Ui.STRONG);
		Ui.glassShape(g, bx + 22, sy, 14, 9, Ui.solid(before), Ui.alpha(0x80, Ui.fg()));
		Ui.text(g, "Now", bx, sy + 13, Ui.SMALL, Ui.dim(), Ui.STRONG);
		Ui.glassShape(g, bx + 22, sy + 12, 14, 9, Ui.solid(roleColor(c, r)), Ui.alpha(0xC0, Ui.fg()));
		// recent colours
		Ui.text(g, "Recent", bx, sy + 26, Ui.SMALL, Ui.dim(), Ui.STRONG);
		recentBoxes.clear();
		List<Integer> recent = ClientPrefs.recentColours();
		for (int i = 0; i < Math.min(6, recent.size()); i++) {
			float rx = bx + (i % 3) * 12, ry = sy + 35 + (i / 3) * 11;
			Ui.glassShape(g, rx, ry, 10, 9, Ui.solid(recent.get(i)), Ui.alpha(0x60, Ui.fg()));
			recentBoxes.add(new Ui.Rect(rx, ry, 10, 9));
		}
		if (recent.isEmpty()) Ui.text(g, "None yet", bx, sy + 36, Ui.SMALL, Ui.faint(), Ui.STRONG);
		Ui.text(g, "Ctrl+C copy · Ctrl+V paste", sx, y + h - 11, Ui.SMALL, Ui.faint(), Ui.STRONG);
	}

	// ---- scene thumbnails with the measured contrast of the pennant text ----
	private static final Map<String, int[]> samples = new HashMap<>();

	/**
	 * Colours of a scene right behind the pennant text (audit #28): the scene texture is read once and sampled on a 6 x 2
	 * grid over the band where the thumbnail draws the pennant. Falls back to the scene's average colour.
	 */
	private static int[] sceneSamples(int i) {
		String name = SCENES[i].toLowerCase(Locale.ROOT);
		return samples.computeIfAbsent(name, n -> {
			try {
				var res = Minecraft.getInstance().getResourceManager().getResource(Identifier.fromNamespaceAndPath("nocten", "textures/gui/sprites/scene_" + n + ".png"));
				if (res.isEmpty()) return new int[] {SCENE_AVG[i]};
				try (var in = res.get().open(); NativeImage img = NativeImage.read(in)) {
					int[] out = new int[12];
					for (int k = 0; k < 12; k++) {
						int px = Math.round(img.getWidth() * (0.32f + 0.36f * (k % 6) / 5f)), py = Math.round(img.getHeight() * (0.36f + 0.12f * (k / 6)));
						int argb = img.getPixel(Math.min(px, img.getWidth() - 1), Math.min(py, img.getHeight() - 1));
						out[k] = argb & 0xFFFFFF;
					}
					return out;
				}
			} catch (Exception e) {
				return new int[] {SCENE_AVG[i]};
			}
		});
	}

	private void thumbnails(GuiGraphicsExtractor g, Themes.Colors c) {
		ThemeStyle st = NoctenState.style();
		float x = W - 108, w = 100, h = 38, pitch = 56;
		ThemeStyle.Check worst = null;
		int worstScene = 0;
		for (int i = 0; i < SCENES.length; i++) {
			float y = 8 + i * pitch;
			int ix = Math.round(x), iy = Math.round(y);
			if (!Ui.highContrast()) Ui.spriteN(g, "soft", x - 10, y - 8, w + 20, h + 20, Ui.alpha(Ui.shade(0.4f), c.shadow()));
			Ui.sprite(g, "scene_" + SCENES[i].toLowerCase(Locale.ROOT), ix, iy, Math.round(w), Math.round(h), Ui.WHITE);
			if (!realHud(g, x, y, w, h)) miniHud(g, c, x, y, w, h);
			// keyboard focus on a scene: its frame lights (one ring); the caption stays as it is
			Ui.sprite(g, "glass_ring", ix - 1, iy - 1, Math.round(w) + 2, Math.round(h) + 2, i == scene && zone == SCENEZ ? Ui.WHITE : Ui.alpha(i == 0 ? 0xC0 : 0x40, Ui.fg()));
			Ui.protect(g, x, y + h + 3, w, 8);
			Ui.text(g, SCENES[i], x + 4, y + h + 3, T, Ui.ink(), Ui.STRONG);
			ThemeStyle.Check k = st.weakestOver(sceneSamples(i));
			if (worst == null || k.ratio() < worst.ratio()) { worst = k; worstScene = i; }
			String r = String.format(Locale.ROOT, "≈%.1f:1", k.ratio());
			Ui.text(g, r, x + w - 4 - Ui.width(r, Ui.STRONG, T), y + h + 3, T, k.passes() ? Ui.ink() : Ui.dangerText(), Ui.STRONG);
			sceneBoxes[i] = new Ui.Rect(x, y, w, h + 13);
		}
		float ny = 8 + SCENES.length * pitch;
		if (worst != null && !worst.passes()) {
			Ui.panel(g, x, ny, w, 30);
			Ui.diamond(g, x + 6, ny + 7.4f, 4.4f, Ui.solid(c.danger()));
			Ui.text(g, "Below AA (4.5:1)", x + 11, ny + 3.4f, Ui.SMALL, Ui.dangerText(), Ui.STRONG);
			Ui.paragraph(g, worst.role() + " on " + SCENES[worstScene] + " is about " + String.format(Locale.ROOT, "%.1f:1", worst.ratio()) + ".",
				x + 5, ny + 13.4f, Ui.SMALL, w - 10, 8, Ui.dim(), Ui.STRONG);
			ny += 33;
		}
		// the caption never runs past the thumbnails' column (it used to be clipped by the screen edge)
		String note = Ui.fitLabel("How your lore reads", Ui.STRONG, Ui.SMALL, w - 8);
		Ui.protect(g, x, ny + 2.5f, w, 8);
		Ui.text(g, note, x + 4, ny + 2.5f, Ui.SMALL, Ui.dim(), Ui.STRONG);
	}

	/**
	 * The thumbnail drawn by the HUD itself (audit #28): the production HUD path renders into the thumbnail, scaled and
	 * clipped to the bottom 115 gu of the screen around the hotbar, with the held item's compact pennant. Returns false
	 * when there is no player (the title screen), where the drawn miniature stands in.
	 */
	private boolean realHud(GuiGraphicsExtractor g, float x, float y, float w, float h) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return false;
		float s = k(); // GUI units per menu unit
		// the region of the HUD to show: 300 x 115 HUD gu around the hotbar, in menu units
		float regionW = MenuSpace.fromHud(300), regionH = MenuSpace.fromHud(115), rx0 = W / 2 - regionW / 2, ry0 = H - regionH;
		float k = Math.min(w / regionW, h / regionH);
		g.enableScissor(Math.round(x), Math.round(y), Math.round(x + w), Math.round(y + h));
		g.pose().pushMatrix();
		g.pose().translate(x + (w - regionW * k) / 2, y + (h - regionH * k) / 2);
		g.pose().scale(k, k);
		g.pose().translate(-rx0, -ry0);
		// from here on the HUD's own space: GUI units, then HUD gu (its Size), so the pennant sits where the HUD puts it
		g.pose().scale(1 / s, 1 / s);
		float hu = (float) MenuSpace.hudUnit(), hudW = g.guiWidth() / hu;
		g.pose().pushMatrix();
		g.pose().translate(0, NoctenHud.bottomShift(g, hu));
		g.pose().scale(hu, hu);
		// the held item's compact pennant, where the HUD puts it
		var p = mc.player;
		int sel = p.getInventory().getSelectedSlot();
		if (!p.getMainHandItem().isEmpty()) {
			LoreModel m = NoctenHud.model(mc, p, p.getMainHandItem());
			if (m != null) {
				LoreModel.View v = m.view(sel + 1, LoreModel.Mode.COMPACT, false, false, false, 0);
				if (v.visible()) {
					HotbarLayout lay = NoctenHud.layout(360, hudW, NoctenState.settings().active());
					double base = lay.pennantBase(sel + 1, p.getAbsorptionAmount() > 0, false, false);
					int hidden = m.moreEnchantments(v.rows());
					NoctenHud.drawPennant(g, v.name(), v.rows(), false, hidden, v.originalFont(), (float) (hudW / 2 + lay.slotX(sel + 1)), (float) (base - 5), hudW, NoctenState.colors(), false);
				}
			}
		}
		g.pose().popMatrix();
		try { NoctenHud.extract(g); Ui.menuDensity(); } catch (RuntimeException ignored) { /* the miniature is a preview; never break the screen */ }
		g.pose().popMatrix();
		g.disableScissor();
		return true;
	}

	/** A click on a scene shows it large, with the real HUD in it; a click or Esc closes it. */
	private void expandedScene(GuiGraphicsExtractor g, Themes.Colors c) {
		float a = anim("expand", 1, Ui.PANEL_MS, false);
		Ui.rect(g, 0, 0, W, H, Ui.alpha(0.88f * a, Ui.light() ? Ui.veilColor() : c.background()));
		float w = Math.min(W - 40, 420), h = w * 38.4f / 99, x = W / 2 - w / 2, y = H / 2 - h / 2 - 20;
		if (!Ui.highContrast()) Ui.spriteN(g, "soft", x - 12, y - 10, w + 24, h + 24, Ui.alpha(Ui.shade(0.6f), c.shadow()));
		Ui.sprite(g, "scene_" + SCENES[expanded].toLowerCase(Locale.ROOT), Math.round(x), Math.round(y), Math.round(w), Math.round(h), Ui.WHITE);
		if (!realHud(g, x, y, w, h)) miniHud(g, c, x, y, w, h);
		Ui.sprite(g, "glass_ring", Math.round(x) - 1, Math.round(y) - 1, Math.round(w) + 2, Math.round(h) + 2, Ui.WHITE);
		ThemeStyle.Check k = NoctenState.style().weakestOver(sceneSamples(expanded));
		Ui.section(g, SCENES[expanded], x, y + h + 6);
		Ui.textRight(g, "Weakest text: " + k.role() + ", about " + String.format(Locale.ROOT, "%.1f:1", k.ratio()) + (k.passes() ? "" : " (below AA)"),
			x + w, y + h + 7, Ui.BODY, k.passes() ? Ui.dim() : Ui.dangerText(), Ui.STRONG);
		Ui.textCenter(g, "Click or Esc to close", W / 2, y + h + 22, Ui.SMALL, Ui.faint(), Ui.STRONG);
	}

	/** The HUD in miniature, for the title screen where there is no player to draw the real HUD for. */
	private static void miniHud(GuiGraphicsExtractor g, Themes.Colors c, float x, float y, float w, float h) {
		float cx = x + w / 2, base = y + h - 6;
		int pen = Ui.alpha(Ui.tinted(0xD4), Ui.mix(c.background(), c.deep(), 0.4f));
		Ui.glassShape(g, cx - 44, y + 4.4f, 88, 7.6f, pen, Ui.alpha(Ui.edge(0x18), 0xFFFFFF));
		Ui.diamond(g, cx - 40.6f, y + 8.2f, 2.2f, Ui.solid(c.dangerText()));
		float nw = Ui.textFixed(g, "DIAMOND SWORD", cx - 38.4f, y + 6, 0.34f, Ui.solid(c.dangerText()), Ui.STRONG, false); // a toy, not text to read
		Ui.rect(g, cx - 38.4f + nw + 1.6f, y + 6, Ui.hair(g, 0.4f), 4, Ui.alpha(0x60, 0xFFFFFF));
		Ui.textFixed(g, "Sharpness V", cx - 38.4f + nw + 3.4f, y + 6, 0.32f, Ui.solid(c.dangerText()), Ui.STRONG, false);
		for (int k = 0; k < 10; k++) Ui.diamond(g, cx - 31.5f + k * 2.7f, y + 16.4f, 2.4f, Ui.solid(c.danger()));
		for (int k = 0; k < 10; k++) Ui.diamond(g, cx + 6 + k * 2.7f, y + 16.4f, 2.4f, Ui.solid(0xE0A050));
		for (int px = -34; px <= 34; px++) {
			float yy = base - 2.6f * (float) (Math.sqrt(1 + (px / 18.0) * (px / 18.0)) - 1);
			Ui.rect(g, cx + px, yy, 1, 0.55f, Ui.alpha(0xD0, px < -4 ? c.structure() : 0xFFFFFF));
		}
		Ui.diamond(g, cx, base - 3.4f, 7, Ui.alpha(0xD0, c.deep()));
		Ui.diamondRing(g, cx, base - 3.4f, 7, Ui.solid(c.selection()));
	}

	// ---- dropdown menus (Presets, scope) ----
	private void menu(GuiGraphicsExtractor g, Themes.Colors c) {
		menuBoxes.clear();
		if (open == 0) return;
		List<String> items = menuItems();
		Ui.Rect anchor = open == 1 ? presetsBox : scopeBox;
		float a = anim("menu" + open, 1, Ui.DROPDOWN_MS, false);
		float x = anchor.x(), y = anchor.y() + 17 - (1 - a) * (Ui.reducedMotion() ? 0 : 4), w = 92, h = items.size() * 13 + 6;
		float prevA = Fx.fade(a);
		Ui.popover(g, x, y, w, h);
		for (int i = 0; i < items.size(); i++) {
			float cy = y + 9.5f + i * 13;
			boolean chosen = open == 1 ? i < Themes.values().length && Themes.values()[i] == style().base() : scopeIndex() == i;
			Ui.Rect b = new Ui.Rect(x + 2, cy - 6.5f, w - 4, 13);
			boolean swatches = open == 1 && i < Themes.values().length;
			Ui.menuItem(g, b, items.get(i), chosen, b.hit(mx, my) || i == menuFocus, swatches ? 26 : 0);
			if (swatches) {
				Themes.Colors tc = Themes.values()[i].colors();
				int[] sw = {tc.structure(), tc.selection(), tc.deep(), tc.danger()};
				for (int k = 0; k < sw.length; k++) Ui.diamond(g, x + w - 26 + k * 6.2f, cy, 5, Ui.solid(sw[k]));
			}
			menuBoxes.add(b);
		}
		if (open == 1 && style().customColours())
			Ui.text(g, "Now: Custom, from " + style().base().displayName(), x + 4, y + h + 3, Ui.SMALL, Ui.dim(), Ui.STRONG);
		Fx.restore(prevA);
	}

	@Override
	protected boolean popoverOpen() { return open != 0 || picker || expanded >= 0; }

	private List<String> menuItems() {
		List<String> out = new ArrayList<>();
		if (open == 1) { for (Themes t : Themes.values()) out.add(t.displayName()); out.add("Reset theme"); }
		else {
			out.add("All profiles");
			for (String id : profileIds()) out.add(SettingsScreen.cap(id));
		}
		return out;
	}

	private List<String> profileIds() { return orig.profiles().keySet().stream().sorted().toList(); }

	private int scopeIndex() { return scope == null ? 0 : 1 + profileIds().indexOf(scope); }

	private void openMenu(int which) {
		open = which;
		menuFocus = which == 1 ? style().base().ordinal() : scopeIndex();
	}

	private void pick(int i) {
		if (open == 1 && i >= Themes.values().length) setStyle(style().reset());
		else if (open == 1) setStyle(style().withBase(Themes.values()[i]));
		else setScope(i == 0 ? null : profileIds().get(i - 1));
		open = 0;
	}

	// ---- editing ----
	private void channel(int ch, double t) {
		Role r = Role.values()[role];
		ThemeStyle.Hsl v = style().role(r);
		t = Math.clamp(t, 0, 1);
		v = switch (ch) { case 0 -> v.withH((int) Math.round(t * 359)); case 1 -> v.withS((int) Math.round(t * 100)); default -> v.withL((int) Math.round(t * 100)); };
		setRole(r, v);
	}

	/** Sets a role and says so when the role's safe range changed what was asked for. */
	private void setRole(Role r, ThemeStyle.Hsl wanted) {
		setStyle(style().withRole(r, wanted));
		ThemeStyle.Hsl got = style().role(r);
		if (!got.equals(wanted) && wanted.rgb() != got.rgb()) {
			clampNote = r.label() + " keeps within its safe range: " + String.format(Locale.ROOT, "#%06X", got.rgb()) + " is used.";
			clampUntil = System.currentTimeMillis() + 2500;
		}
	}

	private void nudgeChannel(int ch, int d) {
		Role r = Role.values()[role];
		ThemeStyle.Hsl v = style().role(r);
		setRole(r, switch (ch) { case 0 -> v.withH(v.h() + d); case 1 -> v.withS(v.s() + d); default -> v.withL(v.l() + d); });
		rememberColour();
	}

	/** A colour edit finished: keep it among the recent colours. */
	private void rememberColour() { ClientPrefs.addRecent(roleColor(NoctenState.colors(), Role.values()[role])); }

	private void applyHex(String hex) {
		String h = hex.strip();
		if (h.startsWith("#")) h = h.substring(1);
		if (!h.matches("[0-9a-fA-F]{6}")) { toast("Not a colour: use six hex digits, like B9A0E7", null); return; }
		int rgb = Integer.parseInt(h, 16);
		setRole(Role.values()[role], ThemeStyle.Hsl.of(rgb));
		rememberColour();
	}

	private void resetRole() {
		setStyle(style().resetRole(Role.values()[role]));
		narrate(Role.values()[role].label() + " reset");
	}

	private void hover() {
		if (mx == lastMx && my == lastMy) return;
		lastMx = mx; lastMy = my;
		if (open != 0 || expanded >= 0 || modalOpen()) return;
		int n = rows().size();
		for (int i = 0; i < Math.min(rowBoxes.size(), n); i++) if (rowBoxes.get(i).hit(mx, my)) { focus = i; zone = PANEL; return; }
	}

	private boolean hexKey(int key, int mods) {
		if (key == 256) { hexEdit = null; return true; }
		if (key == 257 || key == 335) { String h = hexEdit; hexEdit = null; applyHex(h); return true; }
		if (key == 259) { if (!hexEdit.isEmpty()) hexEdit = hexEdit.substring(0, hexEdit.length() - 1); return true; }
		if (ctrl(mods) && key == 'V') { hexEdit = null; applyHex(Minecraft.getInstance().keyboardHandler.getClipboard()); return true; }
		return true; // the field keeps every key; hex digits arrive through typed()
	}

	@Override
	protected boolean typed(String s) {
		if (hexEdit == null) return false;
		for (char ch : s.toCharArray()) if (Character.digit(ch, 16) >= 0 && hexEdit.length() < 6) hexEdit += Character.toUpperCase(ch);
		if (hexEdit.length() == 6) { String h = hexEdit; hexEdit = null; applyHex(h); }
		return true;
	}

	@Override
	protected boolean key(int key, int mods) {
		if (hexEdit != null) return hexKey(key, mods);
		if (expanded >= 0) { if (key == 256 || activate(key)) expanded = -1; return true; }
		int rows = rows().size(), n = rows + 4;
		int big = shift(mods) ? 10 : 2;
		if (open != 0) {
			List<String> items = menuItems();
			switch (key) {
				case 265, 264 -> menuFocus = Math.floorMod(menuFocus + (key == 264 ? 1 : -1), items.size());
				case 257, 335, 32 -> pick(menuFocus);
				case 256 -> open = 0;
				case 258 -> { open = 0; zone = Math.floorMod(zone + (shift(mods) ? -1 : 1), ZONES); }
				default -> { return false; }
			}
			if (open != 0) narrateFocus(items.get(menuFocus));
			return true;
		}
		if (ctrl(mods)) {
			switch (key) {
				case 'Z' -> { if (shift(mods)) redoStep(); else undoStep(); return true; }
				case 'Y' -> { redoStep(); return true; }
				case 'C' -> { Minecraft.getInstance().keyboardHandler.setClipboard(roleHex()); toast("Copied " + roleHex(), null); return true; }
				case 'V' -> { applyHex(Minecraft.getInstance().keyboardHandler.getClipboard()); return true; }
				default -> { }
			}
		}
		switch (key) {
			case 256 -> { if (picker) picker = false; else leave(); return true; }
			case 257, 335 -> { // Enter commits the draft (audit #09); on the buttons and scenes it presses the focused one
				if (zone == BUTTONS || zone == SCENEZ) return activateZone();
				save(); super.onClose(); return true;
			}
			case 258 -> { zone = Math.floorMod(zone + (shift(mods) ? -1 : 1), ZONES); if (zone == PANEL) focus = Math.min(focus, rows - 1); if (zone == INSPECTOR && focus < rows) focus = rows; narrate(zoneName()); return true; }
			case 266, 267 -> { setTab(tab + (key == 267 ? 1 : -1)); return true; }
			case 'P' -> { openMenu(1); return true; }
			case 'K' -> { togglePicker(); return true; }
			case 'R' -> { if (shift(mods)) resetRole(); else setStyle(style().reset()); return true; }
			default -> { }
		}
		if (key >= '1' && key <= '5') { role = key - '1'; return true; }
		switch (zone) {
			case TABZ -> {
				if (key == 263 || key == 262) { setTab(tab + (key == 262 ? 1 : -1)); return true; }
				if (key == 264) { zone = PANEL; focus = 0; return true; }
				return activate(key);
			}
			case ROLES -> {
				if (key == 263 || key == 262) { role = Math.floorMod(role + (key == 262 ? 1 : -1), Role.values().length); narrate(Role.values()[role].label()); return true; }
				if (key == 264) { zone = INSPECTOR; focus = rows; return true; }
				if (key == 32) { togglePicker(); return true; }
				if (key == 261) { resetRole(); return true; }
				return false;
			}
			case BUTTONS -> {
				if (key == 263 || key == 262 || key == 265 || key == 264) { button = Math.floorMod(button + (key == 262 || key == 264 ? 1 : -1), 4); return true; }
				return activateZone();
			}
			case SCENEZ -> {
				if (key == 265 || key == 264) { scene = Math.floorMod(scene + (key == 264 ? 1 : -1), SCENES.length); return true; }
				return activateZone();
			}
			default -> { }
		}
		switch (key) {
			case 265 -> { focus = Math.floorMod(focus - 1, n); zone = focus < rows ? PANEL : INSPECTOR; }
			case 264 -> { focus = Math.floorMod(focus + 1, n); zone = focus < rows ? PANEL : INSPECTOR; }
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
			default -> {
				if (!activate(key)) return false;
				if (focus < rows) { Row r = rows().get(focus); if (!r.slider()) r.step().accept(1); }
				else if (focus == rows + 3) setStyle(style().matchHue(Role.values()[role]));
			}
		}
		return true;
	}

	private String zoneName() {
		return switch (zone) { case TABZ -> "Tabs"; case PANEL -> TABS[tab] + " settings"; case ROLES -> "Colour roles"; case INSPECTOR -> "Colour";
			case BUTTONS -> "Presets, scope, back and save"; default -> "Scenes"; };
	}

	/** Enter / Space on the buttons and scenes zones. */
	private boolean activateZone() {
		if (zone == BUTTONS) {
			switch (button) {
				case 0 -> openMenu(1);
				case 1 -> openMenu(2);
				case 2 -> leave();
				default -> { save(); super.onClose(); }
			}
			return true;
		}
		if (zone == SCENEZ) { expanded = scene; return true; }
		return false;
	}

	private void togglePicker() {
		picker = !picker;
		pickerBefore = picker ? roleColor(NoctenState.colors(), Role.values()[role]) : -1;
	}

	@Override
	protected boolean click(double x, double y, int button) {
		if (hexEdit != null && (hexBox == null || !hexBox.hit(x, y))) hexEdit = null;
		if (expanded >= 0) { expanded = -1; return true; }
		if (open != 0) {
			for (int i = 0; i < menuBoxes.size(); i++) if (menuBoxes.get(i).hit(x, y)) { pick(i); return true; }
			open = 0;
			return true;
		}
		if (button != LEFT && button != RIGHT) return false;
		if (picker) {
			if (squareBox != null && squareBox.hit(x, y)) { checkpoint(); dragging = 200; slidePicker(x, y); return true; }
			if (hueBox != null && hueBox.hit(x, y)) { checkpoint(); dragging = 201; slidePicker(x, y); return true; }
			for (int i = 0; i < recentBoxes.size(); i++) if (recentBoxes.get(i).hit(x, y)) {
				setRole(Role.values()[role], ThemeStyle.Hsl.of(ClientPrefs.recentColours().get(i)));
				return true;
			}
		}
		for (int i = 0; i < TABS.length; i++) if (tabBoxes[i] != null && tabBoxes[i].hit(x, y)) { setTab(i); zone = TABZ; return true; }
		for (int i = 0; i < roleBoxes.length; i++) if (roleBoxes[i] != null && roleBoxes[i].hit(x, y)) {
			role = i;
			zone = ROLES;
			if (button == RIGHT) resetRole(); // right click: this role back to its preset
			pickerBefore = picker ? roleColor(NoctenState.colors(), Role.values()[role]) : -1;
			return true;
		}
		if (hexBox != null && hexBox.hit(x, y)) { hexEdit = ""; return true; }
		if (swatchBox != null && swatchBox.hit(x, y)) { togglePicker(); return true; }
		if (roleResetBox != null && roleResetBox.hit(x, y)) { resetRole(); return true; }
		for (int i = 0; i < 3; i++) if (channelBoxes[i] != null && channelBoxes[i].hit(x, y)) {
			focus = rows().size() + i;
			zone = INSPECTOR;
			if (doubleClicked) { // back to the preset's value for this channel
				Role r = Role.values()[role];
				ThemeStyle.Hsl def = ThemeStyle.of(style().base()).role(r), v = style().role(r);
				setRole(r, i == 0 ? v.withH(def.h()) : i == 1 ? v.withS(def.s()) : v.withL(def.l()));
				return true;
			}
			checkpoint();
			dragging = 100 + i;
			slideChannel(x);
			return true;
		}
		if (matchBox != null && matchBox.hit(x, y)) { focus = rows().size() + 3; zone = INSPECTOR; setStyle(style().matchHue(Role.values()[role])); return true; }
		if (presetsBox != null && presetsBox.hit(x, y)) { openMenu(1); return true; }
		if (scopeBox != null && scopeBox.hit(x, y)) { openMenu(2); return true; }
		if (resetBox != null && resetBox.hit(x, y)) { leave(); return true; }
		if (backBox != null && backBox.hit(x, y)) { save(); super.onClose(); return true; }
		for (int i = 0; i < sceneBoxes.length; i++) if (sceneBoxes[i] != null && sceneBoxes[i].hit(x, y)) { scene = i; expanded = i; return true; }
		List<Row> current = rows();
		for (int i = 0; i < Math.min(rowBoxes.size(), current.size()); i++) {
			if (!rowBoxes.get(i).hit(x, y)) continue;
			focus = i;
			zone = PANEL;
			Row r = current.get(i);
			Ui.Rect sb = i < sliderBoxes.size() ? sliderBoxes.get(i) : null;
			if (r.slider() && sb != null && sb.hit(x, y)) {
				if (doubleClicked && r.reset() != null) { r.reset().run(); return true; } // double click: default
				checkpoint();
				dragging = i;
				slideRow(x);
			}
			else if (!r.slider()) r.step().accept(button == RIGHT ? -1 : 1);
			return true;
		}
		return false;
	}

	private void slidePicker(double x, double y) {
		Role r = Role.values()[role];
		ThemeStyle.Hsl v = style().role(r);
		if (dragging == 200) {
			double s = Math.clamp((x - squareBox.x()) / squareBox.w(), 0, 1), l = 1 - Math.clamp((y - squareBox.y()) / squareBox.h(), 0, 1);
			setRole(r, v.withS((int) Math.round(s * 100)).withL((int) Math.round(l * 100)));
		} else {
			setRole(r, v.withH((int) Math.round(Math.clamp((x - hueBox.x()) / hueBox.w(), 0, 1) * 359)));
		}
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
		if (dragging >= 200) slidePicker(x, y);
		else if (dragging >= 100) slideChannel(x);
		else if (dragging < sliderBoxes.size()) slideRow(x);
		return true;
	}

	@Override
	protected void release(double x, double y) {
		if (dragging >= 100) rememberColour();
		dragging = -1;
	}

	/** Esc: leave, asking first when there are changes. */
	@Override
	public void onClose() { leave(); }

	@Override
	public void removed() {
		NoctenState.cancelDraft();
		NoctenState.previewProfile(null);
		super.removed();
	}
}
