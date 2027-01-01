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
 * Theme (spec 6.3), on the real world: the editor on the left (preset, editing scope, then Material, Shape &amp; motion
 * and Type), the five colour roles on the thread in the middle with one inspector under it (hue, colour and light, the
 * hex, the saturation / light square with Before, Now and Recent), and on the right how the lore pennant reads over four
 * scenes, judged by the weakest measured text (Clear, Readable, Hard to read; the ratio on hover). The HUD and its
 * pennant show the draft live.
 *
 * <p>Every change is a draft (NoctenState.draft). Editing one profile previews that profile. Save keeps it for the
 * chosen scope; Back or Esc with changes asks Continue editing, Discard or Save; Reset (in the Presets menu) and the
 * per-role reset stay inside the draft. Ctrl+Z / Ctrl+Y undo and redo every change. Reduced motion is not a theme
 * setting: Shape &amp; motion points to Settings › Accessibility. On windows too narrow for the scenes column the scenes
 * open as an opaque drawer.
 *
 * <p>Keyboard: Tab and Shift+Tab move between the tabs, the rows, the roles, the inspector, the buttons and the scenes;
 * arrows move inside each; Enter or Space acts. Page Up / Page Down switch tabs, 1-5 pick a role, K opens the picker.
 */
public final class ThemeScreen extends Canvas {
	private static final String[] TABS = {"Material", "Shape & motion", "Type"};
	private static final String[] SCENES = {"Day", "Snow", "Night", "Combat"};
	/** Average colour of each scene thumbnail (printed by tools/gen_sprites.py); used until the scene is sampled. */
	private static final int[] SCENE_AVG = {0x7B9A7F, 0xBBC3CD, 0x423C27, 0x71605E};
	private static final String[] CHANNELS = {"Hue", "Colour", "Light"};
	private static final int TABZ = 0, PANEL = 1, ROLES = 2, INSPECTOR = 3, BUTTONS = 4, SCENEZ = 5, ZONES = 6;
	/** Editor, inspector and scene column widths; row pitch (spec 6.3, the Settings row). */
	private static final float EDITOR_W = 196, INSPECTOR_W = 190, SCENES_W = 144, ROW = 18;
	/** Slider track inside a row: from the label column to the value column. */
	private static final float TRACK_X = 74, TRACK_W = 64;

	/** A row of the editor: a slider (value 0..1 with a label) or a cycle; reset gives its default back. */
	private record Row(String label, boolean slider, double t, String value, java.util.function.DoubleConsumer set,
			java.util.function.IntConsumer step, Runnable reset) {}

	/** One undoable state of the editor. */
	private record Snap(Settings.Profile work, boolean style, boolean curve) {}

	private Settings orig;
	/** Set when a child screen (Settings › Accessibility) opens from here: on return the saved settings are read again. */
	private boolean away;
	private Settings.Profile work;
	/** Null: every profile; otherwise one profile id. */
	private String scope;
	private boolean styleTouched, curveTouched;

	private int tab, role, zone = PANEL, button, scene;
	/** Keyboard focus: 0..rows-1 editor rows, then the three inspector channels, then "Match other hues". */
	private int focus;
	/** Open popover: 0 none, 1 presets, 2 scope, 3 scenes (narrow windows). */
	private int open, menuFocus;
	private int dragging = -1; // editor row, or 100 + channel, 200 picker square, 201 hue strip
	private double lastMx = -1, lastMy = -1;
	private final Deque<Snap> undo = new ArrayDeque<>(), redo = new ArrayDeque<>();
	/** Hex being typed, or null. */
	private String hexEdit;
	private boolean picker;
	private int pickerBefore = -1;
	private int expanded = -1;
	private String clampNote;
	private long clampUntil;

	private final Sheet editor = new Sheet();
	private float roleX = Float.NaN;
	private boolean narrow;
	private final Ui.Rect[] tabBoxes = new Ui.Rect[TABS.length], roleBoxes = new Ui.Rect[Role.values().length], sceneBoxes = new Ui.Rect[SCENES.length];
	private final List<Ui.Rect> rowBoxes = new ArrayList<>(), sliderBoxes = new ArrayList<>(), menuBoxes = new ArrayList<>(), recentBoxes = new ArrayList<>();
	private final Ui.Rect[] channelBoxes = new Ui.Rect[3];
	private Ui.Rect matchBox, presetsBox, scopeBox, backBox, saveBox, hexBox, swatchBox, squareBox, hueBox, roleResetBox, inspectorBox, motionBox,
		scenesBox, scenesPanel;
	private final List<float[]> frosted = new ArrayList<>();
	private List<Row> rowsCache;
	private int rowsTab = -1;
	private Settings.Profile rowsWork;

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

	/** Test hooks: the focused row, and the centre of an editor row's label after the first frame. */
	public int focus() { return focus; }
	public int zone() { return zone; }
	public float[] rowPoint(int row) {
		if (row >= rowBoxes.size()) return null;
		Ui.Rect b = rowBoxes.get(row);
		return new float[] {b.x() + 14, b.y() + b.h() / 2};
	}
	/** A point on an editor row's slider at value t (the test's real mouse click), after the first frame. */
	public float[] sliderAt(int row, double t) {
		if (row >= sliderBoxes.size() || sliderBoxes.get(row) == null) return null;
		Ui.Rect b = sliderBoxes.get(row);
		return new float[] {b.x() + 5 + (b.w() - 10) * (float) t, b.y() + b.h() / 2};
	}
	public ThemeScreen role(int i) { role = Math.floorMod(i, Role.values().length); return this; }
	public ThemeScreen scope(String id) { setScope(id); return this; }

	/** A point on an inspector channel at value t, and on "Match other hues", after the first frame. */
	public float[] channelPoint(int ch, double t) {
		Ui.Rect b = channelBoxes[ch];
		return b == null ? null : new float[] {b.x() + 5 + (b.w() - 10) * (float) t, b.y() + b.h() / 2};
	}

	public float[] matchPoint() { return center(matchBox); }
	public float[] hexPoint() { return center(hexBox); }
	public float[] swatchPoint() { return center(swatchBox); }
	public float[] motionPoint() { return center(motionBox); }
	public float[] presetsPoint() { return center(presetsBox); }
	public float[] savePoint() { return center(saveBox); }
	/** A point on the picker's saturation / light square (s, l in 0..1), after it opened. */
	public float[] squarePoint(double s, double l) {
		return squareBox == null ? null : new float[] {squareBox.x() + (float) s * squareBox.w(), squareBox.y() + (1 - (float) l) * squareBox.h()};
	}
	public float[] scenePoint(int i) { return center(sceneBoxes[i]); }
	public int expandedScene() { return expanded; }
	public boolean pickerOpen() { return picker; }
	public boolean edited() { return changed(); }
	public String roleHex() { return String.format(Locale.ROOT, "#%06X", roleColor(NoctenState.colors(), Role.values()[role])); }
	/** The scene verdicts as shown (Clear, Readable, Hard to read). */
	public List<String> verdicts() {
		List<String> out = new ArrayList<>();
		for (int i = 0; i < SCENES.length; i++) out.add(NoctenState.style().weakestOver(sceneSamples(i)).verdict());
		return out;
	}
	private static float[] center(Ui.Rect r) { return r == null ? null : new float[] {r.x() + r.w() / 2, r.y() + r.h() / 2}; }

	@Override
	boolean hudChrome() { return false; }

	@Override
	java.util.List<float[]> frosted() { return frosted.isEmpty() ? null : frosted; }

	private ThemeStyle style() { return work.style(); }

	// ---- draft, undo ----
	private Snap snap() { return new Snap(work, styleTouched, curveTouched); }

	private void restoreSnap(Snap s) {
		work = s.work();
		styleTouched = s.style();
		curveTouched = s.curve();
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

	private boolean changed() { return styleTouched || curveTouched; }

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

	/** Leaves toward {@code next} (null: the parent): unchanged at once; changed asks Continue editing, Discard or Save. */
	private void leave(Screen next) {
		Runnable go = () -> { if (next == null) super.onClose(); else { away = true; open(next); } };
		if (!changed()) { discard(); go.run(); return; }
		modal("Save your theme?", "You changed the theme" + (scope == null ? " for every profile" : " for " + SettingsScreen.cap(scope))
				+ ". Save keeps it; Discard puts the saved theme back.", new String[] {"Continue editing", "Discard", "Save"}, 2, 1,
			i -> { if (i == 2) { save(); go.run(); } else if (i == 1) { discard(); go.run(); } });
	}

	private void leave() { leave(null); }

	private void discard() {
		NoctenState.cancelDraft();
		NoctenState.previewProfile(null);
	}

	private void setScope(String id) {
		scope = id;
		// Preview the profile being edited; All profiles previews the one in use.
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
	/** The rows of the current tab, rebuilt only when the tab or the draft changed (not every frame). */
	private List<Row> rows() {
		if (rowsCache != null && rowsTab == tab && rowsWork == work) return rowsCache;
		rowsTab = tab;
		rowsWork = work;
		ThemeStyle s = style();
		ThemeStyle.Material m = s.material();
		ThemeStyle.Shape sh = s.shape();
		ThemeStyle.Type ty = s.type();
		ThemeStyle.Material dm = ThemeStyle.Material.DEFAULT;
		rowsCache = switch (tab) {
			case 0 -> List.of(
				slider("Tint", m.tint() / 200.0, ThemeStyle.offset(m.tint()), t -> setStyle(s.withMaterial(new ThemeStyle.Material((int) Math.round(t * 40) * 5, m.blur(), m.edge(), m.shadow()))),
					() -> setStyle(s.withMaterial(new ThemeStyle.Material(dm.tint(), m.blur(), m.edge(), m.shadow())))),
				slider("Blur", m.blur() / 10.0, Integer.toString(m.blur()), t -> setStyle(s.withMaterial(new ThemeStyle.Material(m.tint(), (int) Math.round(t * 10), m.edge(), m.shadow()))),
					() -> setStyle(s.withMaterial(new ThemeStyle.Material(m.tint(), dm.blur(), m.edge(), m.shadow())))),
				slider("Edge light", m.edge() / 200.0, ThemeStyle.offset(m.edge()), t -> setStyle(s.withMaterial(new ThemeStyle.Material(m.tint(), m.blur(), (int) Math.round(t * 40) * 5, m.shadow()))),
					() -> setStyle(s.withMaterial(new ThemeStyle.Material(m.tint(), m.blur(), dm.edge(), m.shadow())))),
				slider("Shadow", m.shadow() / 200.0, ThemeStyle.offset(m.shadow()), t -> setStyle(s.withMaterial(new ThemeStyle.Material(m.tint(), m.blur(), m.edge(), (int) Math.round(t * 40) * 5))),
					() -> setStyle(s.withMaterial(new ThemeStyle.Material(m.tint(), m.blur(), m.edge(), dm.shadow())))));
			case 1 -> List.of(
				choice("Slot", sh.slot().label(), d -> setStyle(s.withShape(new ThemeStyle.Shape(cycle(ThemeStyle.Node.values(), sh.slot(), d), sh.corners(), sh.weight())))),
				choice("Corners", sh.corners().label(), d -> setStyle(s.withShape(new ThemeStyle.Shape(sh.slot(), cycle(ThemeStyle.Corners.values(), sh.corners(), d), sh.weight())))),
				slider("Weight", (sh.weight() - 50) / 150.0, sh.weight() + "%", t -> setStyle(s.withShape(new ThemeStyle.Shape(sh.slot(), sh.corners(), 50 + (int) Math.round(t * 30) * 5))),
					() -> setStyle(s.withShape(new ThemeStyle.Shape(sh.slot(), sh.corners(), ThemeStyle.Shape.DEFAULT.weight())))),
				slider("Curve", work.curvature() / 1.6, Math.round(work.curvature() * 100) + "%", t -> setCurve(Math.round(t * 16) / 10.0), () -> setCurve(1)),
				slider("Stiffness", (s.motion().stiffness() - 50) / 150.0, s.motion().stiffness() + "%", t -> setStyle(s.withMotion(new ThemeStyle.Motion(50 + (int) Math.round(t * 30) * 5))),
					() -> setStyle(s.withMotion(ThemeStyle.Motion.DEFAULT))));
			default -> List.of(
				choice("Titles", short_(ty.titles()), d -> setStyle(s.withType(new ThemeStyle.Type(cycle(ThemeStyle.Type.TITLE_FACES, ty.titles(), d), ty.text(), ty.names(), ty.semibold())))),
				choice("Text", short_(ty.text()), d -> setStyle(s.withType(new ThemeStyle.Type(ty.titles(), cycle(ThemeStyle.Type.TEXT_FACES, ty.text(), d), ty.names(), ty.semibold())))),
				choice("Weight", ty.semibold() ? "Semibold" : "Medium", d -> setStyle(s.withType(new ThemeStyle.Type(ty.titles(), ty.text(), ty.names(), !ty.semibold())))),
				choice("Item names", short_(ty.names()), d -> setStyle(s.withType(new ThemeStyle.Type(ty.titles(), ty.text(), cycle(ThemeStyle.Type.NAME_FACES, ty.names(), d), ty.semibold())))));
		};
		return rowsCache;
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
		return new Row(label, true, t, value, set, d -> set.accept(Math.clamp(t + d * 0.025, 0, 1)), reset);
	}

	private Row choice(String label, String value, java.util.function.IntConsumer step) {
		return new Row(label, false, 0, value, t -> {}, step, null);
	}

	// ---- drawing ----
	@Override
	protected boolean ownEntrance() { return true; }

	@Override
	protected boolean popoverOpen() { return open != 0 || expanded >= 0; }

	@Override
	protected void paint(GuiGraphicsExtractor g) {
		Themes.Colors c = NoctenState.colors();
		hover();
		frosted.clear();
		float m = Math.min(margin(), 16);
		narrow = W < EDITOR_W + INSPECTOR_W + SCENES_W + 2 * m + 24;
		// the upper world darkens a little behind the palette and fades out (the editors read on any sky)
		Ui.fadeDown(g, 0, 0, W, 90, Ui.alpha(Ui.highContrast() ? 0xD0 : 0x70, Ui.light() ? Ui.veilColor() : c.background()));
		float hp = enterGroup(g, GROUP_HEADER);
		editor(g, m);
		leave(g, hp);
		// the inspector sits between the editor and the scenes, the thread over it
		float colL = editor.x + editor.w + 12, colR = narrow ? W - m : W - m - SCENES_W - 12;
		float ix = Math.max(colL, (colL + colR) / 2 - INSPECTOR_W / 2);
		float tp = enterGroup(g, GROUP_NAV);
		thread(g, c, ix - 4, ix + INSPECTOR_W + 4, m);
		inspector(g, c, ix, m + 52);
		leave(g, tp);
		float np = enterGroup(g, GROUP_CONTENT);
		if (!narrow) scenes(g, c, W - m - SCENES_W, m, false);
		else { scenesPanel = null; for (int i = 0; i < SCENES.length; i++) sceneBoxes[i] = null; }
		leave(g, np);
		// the sample pennant is the HUD's, drawn where the HUD would put it; not when the picker is open or the editors reach it
		if (!picker && editor.y + editor.h < H - MenuSpace.fromHud(150) && (inspectorBox == null || inspectorBox.y() + inspectorBox.h() < H - MenuSpace.fromHud(150))) {
			float s = k(), hu = (float) MenuSpace.hudUnit();
			g.pose().pushMatrix();
			g.pose().scale(1 / s, 1 / s);
			g.pose().translate(0, NoctenHud.bottomShift(g, hu));
			g.pose().scale(hu, hu);
			float hudW = g.guiWidth() / hu;
			NoctenHud.previewPennant(g, hudW / 2f, hudW);
			g.pose().popMatrix();
		}
		if (open == 3) scenesDrawer(g, c);
		menu(g);
		if (expanded >= 0) expandedScene(g, c);
		if (zone == PANEL && focus < rows().size()) { Row fr = rows().get(focus); narrateFocus(fr.label() + ", " + fr.value()); }
	}

	/** The editor (left): preset, scope, the three tabs and their rows, the footer with Back and Save. */
	private void editor(GuiGraphicsExtractor g, float m) {
		float body = 2 * ROW + 8 + 16 + 6 + 5 * ROW + ROW + 10;
		editor.at(m, m, EDITOR_W, Math.min(H - 2 * m, Sheet.HEADER + body + Sheet.FOOTER));
		frosted.add(new float[] {editor.x, editor.y, editor.w, editor.h});
		float te = editor.draw(g, "Theme");
		if (changed()) editor.meta(g, "Edited", te, Ui.link());
		editor.headerRule(g);
		float l = editor.left, r = editor.right, y = editor.bodyTop;
		// preset and scope: label and dropdown on one row each, like Settings' Editing control
		String preset = style().customColours() ? "Custom" : style().base().displayName();
		presetsBox = labelled(g, "Preset", preset, y + ROW / 2, open == 1);
		ring(g, "presets", presetsBox, zone == BUTTONS && button == 0);
		String sc = scope == null ? "All profiles" : SettingsScreen.cap(scope);
		scopeBox = labelled(g, "Editing", sc, y + ROW * 1.5f, open == 2);
		ring(g, "scope", scopeBox, zone == BUTTONS && button == 1);
		y += 2 * ROW + 8;
		// tabs: a segmented choice across the editor, its underline sliding between them
		Ui.Rect[] t = Ui.segments(g, l, Ui.capTop(y + 6, Ui.TEXT_BODY), TABS, tab, Ui.TEXT_BODY, open == 0 ? mx : -1, my,
			anim("tab", tab, dev.caspel.nocten.core.MenuMotion.UNDERLINE, true));
		System.arraycopy(t, 0, tabBoxes, 0, TABS.length);
		ring(g, "tab", tabBoxes[tab], zone == TABZ);
		y += 16 + 6;
		rowBoxes.clear();
		sliderBoxes.clear();
		List<Row> rows = rows();
		float trackX = l + TRACK_X;
		for (int i = 0; i < rows.size(); i++) {
			Row row = rows.get(i);
			float cy = y + ROW / 2 + i * ROW;
			boolean on = focus == i;
			Ui.Rect rb = new Ui.Rect(l - 4, cy - ROW / 2 + 1, r - l + 8, ROW - 2);
			rowBoxes.add(rb);
			boolean hot = rb.hit(mx, my) && open == 0;
			if (hot || on && keyboard && zone == PANEL) Ui.hoverFill(g, rb.x(), rb.y(), rb.w(), rb.h(), 1);
			if (on) ring(g, "row", rb, zone == PANEL);
			Ui.text(g, row.label(), l, Ui.capTop(cy, Ui.TEXT_BODY), Ui.TEXT_BODY, on && zone == PANEL || hot ? Ui.ink() : Ui.dim(), Ui.TITLE);
			if (row.slider()) {
				sliderBoxes.add(Ui.slider(g, trackX, cy, TRACK_W, row.t(), on));
				Ui.textRight(g, counted("row" + tab + i, row.value()), r, Ui.capTop(cy, Ui.TEXT_BODY), Ui.TEXT_BODY, Ui.ink(), Ui.STRONG);
			} else {
				sliderBoxes.add(null);
				// a cycle (spec 2.6): both chevrons, each its own half of the row's control
				float vw = Ui.width(row.value(), Ui.STRONG, Ui.TEXT_BODY);
				Ui.textRight(g, "›", r, Ui.capTop(cy, Ui.TEXT_BODY), Ui.TEXT_BODY, hot || on ? Ui.link() : Ui.dim(), Ui.STRONG);
				Ui.textRight(g, row.value(), r - 9, Ui.capTop(cy, Ui.TEXT_BODY), Ui.TEXT_BODY, Ui.ink(), Ui.STRONG);
				Ui.textRight(g, "‹", r - 14 - vw, Ui.capTop(cy, Ui.TEXT_BODY), Ui.TEXT_BODY, hot || on ? Ui.link() : Ui.dim(), Ui.STRONG);
			}
		}
		float ly = y + rows.size() * ROW + 4;
		motionBox = null;
		if (tab == 1) { // Reduced motion lives in Accessibility (one place): a pointer, not a second switch
			boolean reduced = work.reducedMotion();
			String s = reduced ? "Reduced motion is on" : "Reduced motion";
			float cy = ly + 6;
			float lw = Ui.width("Accessibility →", Ui.STRONG, Ui.CAPTION);
			motionBox = new Ui.Rect(l - 4, cy - 7, r - l + 8, 14);
			boolean hot = motionBox.hit(mx, my) && open == 0;
			Ui.quietFill(g, motionBox, hot, pressed(motionBox));
			Ui.text(g, s, l, Ui.capTop(cy, Ui.CAPTION), Ui.CAPTION, Ui.dim(), Ui.STRONG);
			Ui.textRight(g, "Accessibility →", r, Ui.capTop(cy, Ui.CAPTION), Ui.CAPTION, hot ? Ui.ink() : Ui.link(), Ui.STRONG);
			ly += 16;
		}
		// what the HUD shows now: the profile being edited, or that the profiles differ
		String pv = scope != null ? "The HUD previews " + SettingsScreen.cap(scope) + "." : mixed() ? "The profiles differ; Save gives them all this theme." : null;
		if (pv != null) Ui.text(g, Ui.fitLabel(pv, Ui.STRONG, Ui.CAPTION, r - l), l, Ui.capTop(ly + 6, Ui.CAPTION), Ui.CAPTION, Ui.dim(), Ui.STRONG);
		scenesBox = null;
		if (narrow) { // no room for the scenes column: their verdict here, opening the scenes as a drawer
			ThemeStyle.Check worst = worst();
			String s = "Lore: " + worst.verdict().toLowerCase(Locale.ROOT) + " on every scene";
			if (!worst.passes()) s = "Lore is hard to read on a scene";
			float cy = editor.bodyBottom - 8;
			scenesBox = new Ui.Rect(l - 4, cy - 7, r - l + 8, 14);
			boolean hot = scenesBox.hit(mx, my) && open == 0;
			Ui.quietFill(g, scenesBox, hot, pressed(scenesBox));
			Ui.text(g, Ui.fitLabel(s, Ui.STRONG, Ui.CAPTION, r - l - 30), l, Ui.capTop(cy, Ui.CAPTION), Ui.CAPTION, worst.passes() ? Ui.dim() : Ui.dangerText(), Ui.STRONG);
			Ui.textRight(g, "Scenes", r, Ui.capTop(cy, Ui.CAPTION), Ui.CAPTION, hot ? Ui.ink() : Ui.link(), Ui.STRONG);
			ring(g, "scenes", scenesBox, zone == SCENEZ);
		}
		editor.footerRule(g);
		backBox = editor.back(g, mx, my);
		ring(g, "back", backBox, zone == BUTTONS && button == 2);
		saveBox = editor.button(g, "Save", r, true, false, mx, my, saveBox != null && pressed(saveBox));
		ring(g, "save", saveBox, zone == BUTTONS && button == 3);
	}

	/** A label on the left and a dropdown on the right of an editor row; returns the dropdown's box. */
	private Ui.Rect labelled(GuiGraphicsExtractor g, String label, String value, float cy, boolean openNow) {
		Ui.text(g, label, editor.left, Ui.capTop(cy, Ui.TEXT_BODY), Ui.TEXT_BODY, Ui.dim(), Ui.TITLE);
		float w = Math.min(editor.right - editor.left - 60, Math.max(84, Ui.dropdownWidth(value, Ui.TEXT_BODY)));
		return Ui.dropdown(g, editor.right - w, cy - 7.5f, w, value, Ui.TEXT_BODY, openNow);
	}

	private static int roleColor(Themes.Colors c, Role r) {
		return switch (r) { case THREAD -> c.structure(); case SELECTION -> c.selection(); case GLASS -> c.deep(); case SHADE -> c.background(); case DANGER -> c.danger(); };
	}

	private static float sag(float t) { float d = 2 * t - 1; return 4.5f + 19.5f * (1 - d * d); }

	/** The five roles hanging on the thread, labels on one baseline under the lowest node (spec 6.3). */
	private void thread(GuiGraphicsExtractor g, Themes.Colors c, float l, float r, float top) {
		int segs = 48;
		float[] xs = THREAD_X, ys = THREAD_Y;
		for (int i = 0; i <= segs; i++) { float t = i / (float) segs; xs[i] = l + t * (r - l); ys[i] = top - 4 + sag(t); }
		Ui.polyline(g, xs, ys, 0.9f, Ui.alpha(0xE0, Ui.thread()));
		Role[] roles = Role.values();
		float n = r - l;
		float ly = top - 4 + sag(0.5f) + 10 + 4;
		for (int k = 0; k < roles.length; k++) {
			float t = 0.1f + k * 0.2f, x = l + t * n, y = top - 4 + sag(t);
			boolean on = k == role;
			float s = on ? 16 : 13;
			Ui.diamond(g, x, y, s + 2, Ui.alpha(Ui.shade(0.6f), c.shadow()));
			Ui.diamond(g, x, y, s, Ui.solid(roleColor(c, roles[k])));
			Ui.diamondRing(g, x, y, s, Ui.alpha(on ? 0xF0 : 0xA0, 0xFFFFFF));
			String label = roles[k].label();
			float lw = Ui.width(label, Ui.STRONG, Ui.CAPTION);
			Ui.protect(g, x - lw / 2, ly, lw, 7);
			Ui.textCenter(g, label, x, ly, Ui.CAPTION, on ? Ui.ink() : Ui.dim(), Ui.STRONG);
			if (on) Ui.underline(g, x - lw / 2, ly + 8, lw, 1);
			Ui.Rect box = new Ui.Rect(x - 18, y - s / 2 - 2, 36, ly + 10 - (y - s / 2 - 2));
			roleBoxes[k] = box;
			if (on) roleX = x;
			if (on) ring(g, "role", new Ui.Rect(x - s / 2 - 1, y - s / 2 - 1, s + 2, s + 2), zone == ROLES);
			if (!on && box.hit(mx, my) && open == 0) Ui.hoverFill(g, box.x(), ly - 2, box.w(), 11, 1);
		}
	}

	private static final float[] THREAD_X = new float[49], THREAD_Y = new float[49];

	/** One inspector for the chosen role: swatch, name, hex; hue, colour, light; the picker folded in; match and reset. */
	private void inspector(GuiGraphicsExtractor g, Themes.Colors c, float x, float y) {
		float w = INSPECTOR_W, pad = 10;
		float pickH = picker ? 92 : 0;
		float h = 26 + 3 * 16 + 6 + pickH + 18 + (clampNote != null && Fx.millis() < clampUntil ? 12 : 0) + 4;
		Ui.panel(g, x, y, w, h);
		inspectorBox = new Ui.Rect(x, y, w, h);
		frosted.add(new float[] {x, y, w, h});
		Role r = Role.values()[role];
		ThemeStyle.Hsl v = style().role(r);
		int rgb = roleColor(c, r);
		float hy = y + 13;
		// the swatch opens and folds the picker
		swatchBox = new Ui.Rect(x + pad - 3, hy - 8, 16, 16);
		Ui.quietFill(g, swatchBox, swatchBox.hit(mx, my) && open == 0, pressed(swatchBox));
		Ui.diamond(g, x + pad + 5, hy, 10, Ui.solid(rgb));
		Ui.diamondRing(g, x + pad + 5, hy, 10, picker ? Ui.ink() : Ui.alpha(0x90, Ui.fg()));
		Ui.text(g, r.label(), x + pad + 16, Ui.capTop(hy, Ui.HEADING), Ui.HEADING, Ui.ink(), Ui.TITLE);
		// the hex: click to type (Ctrl+V pastes, Ctrl+C copies: said on hover)
		String hex = hexEdit != null ? "#" + hexEdit : String.format(Locale.ROOT, "#%06X", rgb);
		float hw = Ui.width("#BBBBBB", Ui.STRONG, Ui.TEXT_BODY);
		float hx = x + w - pad - hw - 4;
		hexBox = new Ui.Rect(hx - 4, hy - 7.5f, hw + 8, 15);
		boolean hexHot = hexBox.hit(mx, my) && open == 0;
		Ui.round(g, hexBox.x(), hexBox.y(), hexBox.w(), hexBox.h(), Ui.R_SMALL, hexEdit != null ? Ui.alpha(Ui.highContrast() ? 255 : 0xC0, Ui.ground()) : 0,
			hexEdit != null ? Ui.focusColor() : Ui.alpha(hexHot ? 0x70 : 0x38, Ui.fg()));
		float tw = Ui.text(g, hex, hx, Ui.capTop(hy, Ui.TEXT_BODY), Ui.TEXT_BODY, Ui.ink(), Ui.STRONG);
		if (hexEdit != null && (System.currentTimeMillis() / 530) % 2 == 0) Ui.rect(g, hx + tw + 0.5f, hy - 5, 0.8f, 10, Ui.solid(Ui.accent()));
		String[] vals = {v.h() + "°", v.s() + "%", v.l() + "%"};
		double[] ts = {v.h() / 359.0, v.s() / 100.0, v.l() / 100.0};
		int[][] stops = {
			{0xF08C8C, 0xF0D08C, 0x9CE09C, 0x8CD8E0, 0x8C9CF0, 0xD08CF0, 0xF08CB8},
			{ThemeStyle.rgb(v.h(), 0, v.l() / 100.0), ThemeStyle.rgb(v.h(), 1, Math.clamp(v.l() / 100.0, 0.45, 0.7))},
			{0x000000, ThemeStyle.rgb(v.h(), v.s() / 100.0, 0.5), 0xFFFFFF}};
		float trackX = x + pad + 40, trackW = w - 2 * pad - 40 - 34;
		int rowsN = rows().size();
		for (int i = 0; i < 3; i++) {
			float cy = y + 26 + 8 + i * 16;
			boolean on = focus == rowsN + i && zone == INSPECTOR;
			Ui.Rect rb = new Ui.Rect(x + 4, cy - 7.5f, w - 8, 15);
			if (on && keyboard || rb.hit(mx, my) && open == 0) Ui.hoverFill(g, rb.x(), rb.y(), rb.w(), rb.h(), 1);
			ring(g, "ch", rb, on);
			Ui.text(g, CHANNELS[i], x + pad, Ui.capTop(cy, Ui.TEXT_BODY), Ui.TEXT_BODY, on ? Ui.ink() : Ui.dim(), Ui.TITLE);
			Ui.gradientTrack(g, trackX, cy, trackW, stops[i], ts[i]);
			Ui.textRight(g, vals[i], x + w - pad, Ui.capTop(cy, Ui.TEXT_BODY), Ui.TEXT_BODY, Ui.ink(), Ui.STRONG);
			channelBoxes[i] = new Ui.Rect(trackX - 5, cy - 8, trackW + 10, 16);
		}
		float py = y + 26 + 3 * 16 + 6;
		if (picker) picker(g, c, x + pad, py, w - 2 * pad, r, v);
		float ay = py + pickH + 9;
		Ui.hairline(g, x + pad, ay - 9, w - 2 * pad);
		// quiet contextual actions: match the other hues to this one; this role back to its preset (only when it differs)
		boolean mOn = focus == rowsN + 3 && zone == INSPECTOR;
		String match = "Match other hues";
		float mw = Ui.width(match, Ui.STRONG, Ui.CAPTION);
		matchBox = new Ui.Rect(x + pad - 3, ay - 6, mw + 6, 12);
		boolean mHot = matchBox.hit(mx, my) && open == 0;
		Ui.quietFill(g, matchBox, mHot, pressed(matchBox));
		Ui.text(g, match, x + pad, Ui.capTop(ay, Ui.CAPTION), Ui.CAPTION, mHot ? Ui.ink() : Ui.link(), Ui.STRONG);
		ring(g, "match", matchBox, mOn);
		roleResetBox = null;
		if (!v.equals(ThemeStyle.of(style().base()).role(r))) {
			String rl = "Reset " + r.label().toLowerCase(Locale.ROOT);
			float rw = Ui.width(rl, Ui.STRONG, Ui.CAPTION);
			roleResetBox = new Ui.Rect(x + w - pad - rw - 3, ay - 6, rw + 6, 12);
			boolean rHot = roleResetBox.hit(mx, my) && open == 0;
			Ui.quietFill(g, roleResetBox, rHot, pressed(roleResetBox));
			Ui.textRight(g, rl, x + w - pad, Ui.capTop(ay, Ui.CAPTION), Ui.CAPTION, rHot ? Ui.ink() : Ui.link(), Ui.STRONG);
		}
		if (clampNote != null && Fx.millis() < clampUntil)
			Ui.text(g, Ui.fitLabel(clampNote, Ui.STRONG, Ui.CAPTION, w - 2 * pad), x + pad, Ui.capTop(ay + 13, Ui.CAPTION), Ui.CAPTION, Ui.dim(), Ui.STRONG);
		if (hexHot && hexEdit == null && open == 0) Ui.tooltip(g, "Click to type a colour. Ctrl+C copies it, Ctrl+V pastes one.", hexBox.x() - 40, hexBox.y() + hexBox.h() + 4, 150, 1, W);
	}

	/** The picker, folded into the inspector: saturation / light square, hue strip, Before, Now and Recent as diamonds. */
	private void picker(GuiGraphicsExtractor g, Themes.Colors c, float x, float y, float w, Role r, ThemeStyle.Hsl v) {
		float sw = w - 60, sh = 60;
		int nx = 24, ny = 14;
		for (int i = 0; i < nx; i++) for (int j = 0; j < ny; j++) {
			double s = (i + 0.5) / nx, l = 1 - (j + 0.5) / ny;
			Ui.rect(g, x + i * sw / nx, y + j * sh / ny, sw / nx + 0.05f, sh / ny + 0.05f, Ui.solid(ThemeStyle.rgb(v.h(), s, l)));
		}
		squareBox = new Ui.Rect(x, y, sw, sh);
		// the role's safe range: the light band outside it is dimmed
		float top = y + (1 - r.maxLight() / 100f) * sh, bottom = y + (1 - r.minLight() / 100f) * sh;
		Ui.rect(g, x, y, sw, Math.max(0, top - y), Ui.alpha(0x90, c.background()));
		Ui.rect(g, x, bottom, sw, Math.max(0, y + sh - bottom), Ui.alpha(0x90, c.background()));
		float kx = x + v.s() / 100f * sw, ky = y + (1 - v.l() / 100f) * sh;
		Ui.diamond(g, kx, ky, 7, Ui.alpha(0xA0, c.shadow()));
		Ui.diamondRing(g, kx, ky, 6, Ui.WHITE);
		float hy = y + sh + 6;
		for (int i = 0; i < 48; i++) Ui.rect(g, x + i * sw / 48, hy, sw / 48 + 0.05f, 6, Ui.solid(ThemeStyle.rgb(i * 359.0 / 47, 0.75, 0.6)));
		hueBox = new Ui.Rect(x, hy - 2, sw, 10);
		Ui.diamondRing(g, x + v.h() / 359f * sw, hy + 3, 6, Ui.WHITE);
		// Before, Now, Recent: diamond swatches 6 u from their labels
		float bx = x + sw + 10;
		int before = pickerBefore < 0 ? v.rgb() : pickerBefore;
		swatch(g, "Before", bx, y + 4, before);
		swatch(g, "Now", bx, y + 18, roleColor(c, r));
		Ui.text(g, "Recent", bx, Ui.capTop(y + 34, Ui.CAPTION), Ui.CAPTION, Ui.dim(), Ui.STRONG);
		recentBoxes.clear();
		List<Integer> recent = ClientPrefs.recentColours();
		for (int i = 0; i < Math.min(6, recent.size()); i++) {
			float rx = bx + 4 + (i % 3) * 14, ry = y + 46 + (i / 3) * 13;
			Ui.diamond(g, rx, ry, 9, Ui.solid(recent.get(i)));
			Ui.diamondRing(g, rx, ry, 9, Ui.alpha(0x70, Ui.fg()));
			recentBoxes.add(new Ui.Rect(rx - 6, ry - 6, 12, 12));
		}
		if (recent.isEmpty()) Ui.text(g, "None yet", bx, Ui.capTop(y + 46, Ui.CAPTION), Ui.CAPTION, Ui.dim(), Ui.STRONG);
	}

	private static void swatch(GuiGraphicsExtractor g, String label, float x, float cy, int rgb) {
		float lw = Ui.text(g, label, x, Ui.capTop(cy, Ui.CAPTION), Ui.CAPTION, Ui.dim(), Ui.STRONG);
		Ui.diamond(g, x + Math.max(lw, 24) + 6 + 4, cy, 9, Ui.solid(rgb));
		Ui.diamondRing(g, x + Math.max(lw, 24) + 6 + 4, cy, 9, Ui.alpha(0x90, Ui.fg()));
	}

	// ---- scenes: how the lore pennant reads, measured on each scene ----
	private static final Map<String, int[]> samples = new HashMap<>();

	/**
	 * Colours of a scene right behind the pennant text: the scene texture is read once and sampled on a 6 x 2 grid over
	 * the band where the thumbnail draws the pennant. Falls back to the scene's average colour.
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

	private ThemeStyle.Check worst() {
		ThemeStyle st = NoctenState.style();
		ThemeStyle.Check worst = null;
		for (int i = 0; i < SCENES.length; i++) { ThemeStyle.Check k = st.weakestOver(sceneSamples(i)); if (worst == null || k.ratio() < worst.ratio()) worst = k; }
		return worst;
	}

	/** The scenes column (or the drawer's content): a thumbnail with the real HUD in it, the scene, its verdict. */
	private void scenes(GuiGraphicsExtractor g, Themes.Colors c, float x, float y, boolean drawer) {
		ThemeStyle st = NoctenState.style();
		float w = SCENES_W, pitch = 34, h = 26 + SCENES.length * pitch + 4;
		if (drawer) Ui.modalSurface(g, x, y, w, h);
		else Ui.panel(g, x, y, w, h);
		scenesPanel = new Ui.Rect(x, y, w, h);
		frosted.add(new float[] {x, y, w, h});
		Ui.text(g, "How your lore reads", x + 10, Ui.capTop(y + 13, Ui.TEXT_BODY), Ui.TEXT_BODY, Ui.ink(), Ui.TITLE);
		Ui.hairline(g, x + 10, y + 24, w - 20);
		int hot = -1;
		for (int i = 0; i < SCENES.length; i++) {
			float ry = y + 28 + i * pitch, tw = 58, th = 24, tx = x + 8, ty = ry + 2;
			Ui.Rect row = new Ui.Rect(x + 4, ry, w - 8, pitch - 2);
			sceneBoxes[i] = row;
			boolean ptr = row.hit(mx, my) && (open == 0 || drawer);
			if (ptr) { Ui.hoverFill(g, row.x(), row.y(), row.w(), row.h(), 1); hot = i; }
			if (i == scene) ring(g, "scene", row, zone == SCENEZ);
			int ix = Math.round(tx), iy = Math.round(ty);
			Ui.sprite(g, "scene_" + SCENES[i].toLowerCase(Locale.ROOT), ix, iy, Math.round(tw), Math.round(th), Ui.WHITE);
			if (!realHud(g, tx, ty, tw, th)) miniHud(g, c, tx, ty, tw, th);
			Ui.round(g, ix - 0.5f, iy - 0.5f, Math.round(tw) + 1, Math.round(th) + 1, Ui.R_SMALL, 0, Ui.alpha(0x50, Ui.fg()));
			ThemeStyle.Check k = st.weakestOver(sceneSamples(i));
			float lx = tx + tw + 8, cy = ry + pitch / 2 - 1;
			Ui.text(g, SCENES[i], lx, Ui.capTop(cy - 5, Ui.TEXT_BODY), Ui.TEXT_BODY, Ui.ink(), Ui.TITLE);
			int vc = k.passes() ? Ui.dim() : Ui.dangerText();
			if (!k.passes()) Ui.diamond(g, lx + 2, cy + 5.5f, 4, Ui.solid(Ui.colors().danger()));
			Ui.text(g, k.verdict(), lx + (k.passes() ? 0 : 7), Ui.capTop(cy + 6, Ui.CAPTION), Ui.CAPTION, vc, Ui.STRONG);
		}
		if (hot >= 0) { // the measured ratio, for the curious: on hover
			ThemeStyle.Check k = st.weakestOver(sceneSamples(hot));
			String s = "Weakest text: " + k.role().toLowerCase(Locale.ROOT) + ", " + String.format(Locale.ROOT, "%.1f:1", k.ratio()) + ". Click to enlarge.";
			float tx = drawer ? x + 10 : x - 154;
			Ui.tooltipBeside(g, s, tx, sceneBoxes[hot].y() + sceneBoxes[hot].h() / 2, 150, 1, W);
		}
	}

	/** Narrow windows: the scenes as an opaque drawer beside the editor. */
	private void scenesDrawer(GuiGraphicsExtractor g, Themes.Colors c) {
		float a = anim("scenes", 1, Ui.DROPDOWN_MS, false);
		float prev = Fx.fade(a);
		try { scenes(g, c, editor.x + editor.w + 8, Math.max(editor.y, (scenesBox == null ? editor.y : scenesBox.y()) - 120) - (1 - a) * (Fx.travel() ? 4 : 0), true); }
		finally { Fx.restore(prev); }
	}

	/**
	 * The thumbnail drawn by the HUD itself: the production HUD path renders into the thumbnail, scaled and clipped to the
	 * bottom 115 gu of the screen around the hotbar, with the held item's compact pennant. Returns false when there is no
	 * player (the title screen), where the drawn miniature stands in.
	 */
	private boolean realHud(GuiGraphicsExtractor g, float x, float y, float w, float h) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return false;
		float s = k();
		float regionW = MenuSpace.fromHud(300), regionH = MenuSpace.fromHud(115), rx0 = W / 2 - regionW / 2, ry0 = H - regionH;
		float kk = Math.min(w / regionW, h / regionH);
		Fx.clip(g, x, y, x + w, y + h);
		g.pose().pushMatrix();
		g.pose().translate(x + (w - regionW * kk) / 2, y + (h - regionH * kk) / 2);
		g.pose().scale(kk, kk);
		g.pose().translate(-rx0, -ry0);
		g.pose().scale(1 / s, 1 / s);
		float hu = (float) MenuSpace.hudUnit(), hudW = g.guiWidth() / hu;
		g.pose().pushMatrix();
		g.pose().translate(0, NoctenHud.bottomShift(g, hu));
		g.pose().scale(hu, hu);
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
		Fx.unclip(g);
		return true;
	}

	/** A click on a scene shows it large, with the real HUD in it; a click or Esc closes it. */
	private void expandedScene(GuiGraphicsExtractor g, Themes.Colors c) {
		float a = anim("expand", 1, Ui.PANEL_MS, false);
		Ui.rect(g, 0, 0, W, H, Ui.alpha(0.88f * a, Ui.light() ? Ui.veilColor() : c.background()));
		float w = Math.min(W - 40, 420), h = w * 38.4f / 99, x = W / 2 - w / 2, y = H / 2 - h / 2 - 20;
		float prev = Fx.fade(a);
		Ui.shadow(g, x, y, w, h);
		Ui.sprite(g, "scene_" + SCENES[expanded].toLowerCase(Locale.ROOT), Math.round(x), Math.round(y), Math.round(w), Math.round(h), Ui.WHITE);
		if (!realHud(g, x, y, w, h)) miniHud(g, c, x, y, w, h);
		ThemeStyle.Check k = NoctenState.style().weakestOver(sceneSamples(expanded));
		Ui.text(g, SCENES[expanded], x, Ui.capTop(y + h + 12, Ui.HEADING), Ui.HEADING, Ui.ink(), Ui.TITLE);
		Ui.textRight(g, k.verdict() + " · weakest text: " + k.role().toLowerCase(Locale.ROOT) + ", " + String.format(Locale.ROOT, "%.1f:1", k.ratio()),
			x + w, Ui.capTop(y + h + 12, Ui.TEXT_BODY), Ui.TEXT_BODY, k.passes() ? Ui.dim() : Ui.dangerText(), Ui.STRONG);
		Ui.textCenter(g, "Click or Esc to close", W / 2, Ui.capTop(y + h + 30, Ui.CAPTION), Ui.CAPTION, Ui.dim(), Ui.STRONG);
		Fx.restore(prev);
	}

	/** The HUD in miniature, for the title screen where there is no player to draw the real HUD for. */
	private static void miniHud(GuiGraphicsExtractor g, Themes.Colors c, float x, float y, float w, float h) {
		float cx = x + w / 2, base = y + h - 6, k = w / 100f;
		int pen = Ui.alpha(Ui.tinted(0xD4), Ui.mix(c.background(), c.deep(), 0.4f));
		Ui.glassShape(g, cx - 44 * k, y + 4.4f * k, 88 * k, 7.6f * k, pen, Ui.alpha(Ui.edge(0x18), 0xFFFFFF));
		Ui.diamond(g, cx - 40.6f * k, y + 8.2f * k, 2.2f * k, Ui.solid(c.dangerText()));
		for (int i = 0; i < 10; i++) Ui.diamond(g, cx - 31.5f * k + i * 2.7f * k, y + 16.4f * k, 2.4f * k, Ui.solid(c.danger()));
		for (int i = 0; i < 10; i++) Ui.diamond(g, cx + 6 * k + i * 2.7f * k, y + 16.4f * k, 2.4f * k, Ui.solid(0xE0A050));
		for (float px = -34 * k; px <= 34 * k; px++) {
			float yy = base - 2.6f * k * (float) (Math.sqrt(1 + (px / (18.0 * k)) * (px / (18.0 * k))) - 1);
			Ui.rect(g, cx + px, yy, 1, 0.55f, Ui.alpha(0xD0, px < -4 ? c.structure() : 0xFFFFFF));
		}
		Ui.diamond(g, cx, base - 3.4f * k, 7 * k, Ui.alpha(0xD0, c.deep()));
		Ui.diamondRing(g, cx, base - 3.4f * k, 7 * k, Ui.solid(c.selection()));
	}

	// ---- popovers: Presets (with Reset inside the draft) and the editing scope, each item with a note ----
	private void menu(GuiGraphicsExtractor g) {
		menuBoxes.clear();
		if (open != 1 && open != 2) return;
		Ui.Rect anchor = open == 1 ? presetsBox : scopeBox;
		float a = anim("menu" + open, 1, Ui.DROPDOWN_MS, false);
		int n = menuCount();
		float itemH = 22, w = Math.max(anchor.w(), 150), x = anchor.x() + anchor.w() - w;
		float h = n * itemH + 6 + (open == 1 ? 5 : 0), y = anchor.y() + anchor.h() + 3 - (1 - a) * (Fx.travel() ? dev.caspel.nocten.core.MenuMotion.POPOVER_TRAVEL : 0);
		float prevA = Fx.fade(a);
		Ui.popover(g, x, y, w, h);
		float iy = y + 3;
		for (int i = 0; i < n; i++) {
			if (open == 1 && i == Themes.values().length) { Ui.hairline(g, x + 8, iy + 2, w - 16); iy += 5; }
			Ui.Rect b = new Ui.Rect(x + 2, iy, w - 4, itemH);
			boolean chosen = open == 1 ? i < Themes.values().length && Themes.values()[i] == style().base() && !style().customColours() : scopeIndex() == i;
			boolean hot = b.hit(mx, my) || i == menuFocus && keyboard;
			if (hot) Ui.hoverFill(g, b.x(), b.y(), b.w(), b.h(), 1);
			if (chosen) Ui.selectBar(g, b.x() + 2, b.y() + itemH / 2, 1);
			String label = menuLabel(i), note = menuNote(i);
			boolean danger = open == 1 && i == Themes.values().length;
			Ui.text(g, label, b.x() + 8, Ui.capTop(b.y() + 7.5f, Ui.TEXT_BODY), Ui.TEXT_BODY, danger ? Ui.link() : chosen || hot ? Ui.ink() : Ui.dim(), Ui.TITLE);
			if (note != null) Ui.text(g, Ui.fitLabel(note, Ui.STRONG, Ui.CAPTION, b.w() - 16 - (open == 1 ? 30 : 0)), b.x() + 8, Ui.capTop(b.y() + 16, Ui.CAPTION), Ui.CAPTION, Ui.dim(), Ui.STRONG);
			if (open == 1 && i < Themes.values().length) { // the preset's four roles as diamonds
				Themes.Colors tc = Themes.values()[i].colors();
				int[] sw = {tc.structure(), tc.selection(), tc.deep(), tc.danger()};
				for (int k = 0; k < sw.length; k++) Ui.diamond(g, x + w - 30 + k * 6.2f, b.y() + itemH / 2, 5, Ui.solid(sw[k]));
			}
			menuBoxes.add(b);
			iy += itemH;
		}
		Fx.restore(prevA);
	}

	private int menuCount() { return open == 1 ? Themes.values().length + 1 : 1 + profileIds().size(); }

	private String menuLabel(int i) {
		if (open == 1) return i < Themes.values().length ? Themes.values()[i].displayName() : "Reset to " + style().base().displayName();
		return i == 0 ? "All profiles" : SettingsScreen.cap(profileIds().get(i - 1));
	}

	private String menuNote(int i) {
		if (open == 1) return i < Themes.values().length ? (i == style().base().ordinal() && style().customColours() ? "Your colours are based on it" : null) : "Back to the preset, inside this draft";
		if (i == 0) return "Every profile gets this theme";
		String id = profileIds().get(i - 1);
		return switch (id) { case "combat" -> "Only while Shift is on Combat"; case "exploration" -> "Only while Shift is on Exploration"; default -> "Only for this profile"; };
	}

	private List<String> profileIds() { return orig.profiles().keySet().stream().sorted().toList(); }

	private int scopeIndex() { return scope == null ? 0 : 1 + profileIds().indexOf(scope); }

	private void openMenu(int which) {
		open = which;
		menuFocus = which == 1 ? style().base().ordinal() : which == 2 ? scopeIndex() : 0;
	}

	private void pick(int i) {
		if (open == 1 && i >= Themes.values().length) { setStyle(style().reset()); toast("Theme reset to " + style().base().displayName(), this::undoStep); }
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
			clampNote = r.label() + " stays in its safe range: " + String.format(Locale.ROOT, "#%06X", got.rgb()) + " is used.";
			clampUntil = Fx.millis() + 2500;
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
		if (open == 3) { if (key == 256 || key == 258) open = 0; else if (activate(key)) { expanded = scene; open = 0; } else if (key == 265 || key == 264) scene = Math.floorMod(scene + (key == 264 ? 1 : -1), SCENES.length); return true; }
		if (open != 0) {
			int items = menuCount();
			switch (key) {
				case 265, 264 -> menuFocus = Math.floorMod(menuFocus + (key == 264 ? 1 : -1), items);
				case 257, 335, 32 -> pick(menuFocus);
				case 256 -> open = 0;
				case 258 -> { open = 0; zone = Math.floorMod(zone + (shift(mods) ? -1 : 1), ZONES); }
				default -> { return false; }
			}
			keyboard = true;
			if (open != 0) narrateFocus(menuLabel(menuFocus));
			return true;
		}
		if (ctrl(mods)) {
			switch (key) {
				case 'Z' -> { if (shift(mods)) redoStep(); else if (!undoToast()) undoStep(); return true; }
				case 'Y' -> { redoStep(); return true; }
				case 'C' -> { Minecraft.getInstance().keyboardHandler.setClipboard(roleHex()); toast("Copied " + roleHex(), null); return true; }
				case 'V' -> { applyHex(Minecraft.getInstance().keyboardHandler.getClipboard()); return true; }
				default -> { }
			}
		}
		switch (key) {
			case 256 -> { if (picker) picker = false; else leave(); return true; }
			case 257, 335 -> { // Enter saves the draft; on the buttons and scenes it presses the focused one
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
					if (r.slider()) r.set().accept(Math.clamp(r.t() + d * (shift(mods) ? 0.1 : 0.025), 0, 1));
					else r.step().accept(d);
				} else if (focus < rows + 3) nudgeChannel(focus - rows, d * big);
				else role = Math.floorMod(role + d, Role.values().length);
			}
			case 261 -> { if (focus < rows && rows().get(focus).reset() != null) rows().get(focus).reset().run(); }
			default -> {
				if (!activate(key)) return false;
				if (focus < rows) { Row r = rows().get(focus); if (!r.slider()) r.step().accept(1); }
				else if (focus == rows + 3) setStyle(style().matchHue(Role.values()[role]));
			}
		}
		return true;
	}

	private String zoneName() {
		return switch (zone) { case TABZ -> "Tabs"; case PANEL -> TABS[tab]; case ROLES -> "Colour roles"; case INSPECTOR -> "Colour";
			case BUTTONS -> "Preset, scope, back and save"; default -> "Scenes"; };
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
		if (zone == SCENEZ) { if (narrow) openMenu(3); else expanded = scene; return true; }
		return false;
	}

	private void togglePicker() {
		picker = !picker;
		pickerBefore = picker ? roleColor(NoctenState.colors(), Role.values()[role]) : -1;
	}

	/** Settings › Accessibility, where Reduced motion lives; a changed draft is settled first (one modal). */
	private void openAccessibility() {
		leave(new SettingsScreen(this).category("Accessibility").focus("Reduced motion"));
	}

	@Override
	protected void init() {
		super.init();
		if (!away) return;
		away = false; // back from Settings: start a fresh draft from what is saved now
		orig = NoctenState.saved();
		work = scope != null && orig.profiles().containsKey(scope) ? orig.profiles().get(scope) : orig.active();
		styleTouched = curveTouched = false;
		undo.clear();
		redo.clear();
		if (scope != null) NoctenState.previewProfile(scope);
	}

	@Override
	protected boolean click(double x, double y, int button) {
		if (hexEdit != null && (hexBox == null || !hexBox.hit(x, y))) hexEdit = null;
		if (expanded >= 0) { expanded = -1; return true; }
		if (open == 3) {
			for (int i = 0; i < sceneBoxes.length; i++) if (sceneBoxes[i] != null && sceneBoxes[i].hit(x, y)) { scene = i; expanded = i; open = 0; return true; }
			if (scenesPanel != null && scenesPanel.hit(x, y)) return true;
			open = 0;
			return true;
		}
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
		for (int i = 0; i < TABS.length; i++) if (tabBoxes[i] != null && tabBoxes[i].hit(x, y)) { if (i != tab) setTab(i); zone = TABZ; Fx.sound(Fx.Sound.CLICK); return true; }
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
		if (motionBox != null && motionBox.hit(x, y)) { openAccessibility(); return true; }
		if (scenesBox != null && scenesBox.hit(x, y)) { openMenu(3); return true; }
		if (backBox != null && backBox.hit(x, y)) { leave(); return true; }
		if (saveBox != null && saveBox.hit(x, y)) { save(); super.onClose(); return true; }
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
			else { // a cycle: the left chevron (or a right click) steps back, the rest steps on
				float half = editor.right - 9 - Ui.width(r.value(), Ui.STRONG, Ui.TEXT_BODY) / 2;
				r.step().accept(button == RIGHT || x < half ? -1 : 1);
			}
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
		channel(dragging - 100, (x - (b.x() + 5)) / (b.w() - 10));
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
		// opening Settings › Accessibility from here settles the draft first (leave), so nothing is lost on the way
		NoctenState.cancelDraft();
		NoctenState.previewProfile(null);
		super.removed();
	}
}
