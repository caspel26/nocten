package dev.caspel.nocten.fabric;

import dev.caspel.nocten.core.HotbarLayout;
import dev.caspel.nocten.core.Settings;
import dev.caspel.nocten.core.Themes;
import dev.caspel.nocten.core.WidgetOffsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * HUD Studio (spec 6.8): the HUD's widgets on the live world, each in a box with its name attached to a corner. Drag a
 * box to move it (edges snap to the centre line); arrows nudge one HUD unit, Shift ten. A compact inspector shows the
 * selected widget: which one (a dropdown), whether it is shown, where it sits relative to its place and a Reset, and for
 * Equipment its layout and the full armour set. Hidden widgets keep a dashed box with "· hidden" inside, so nothing on
 * screen is unlabelled. The keys are said once, quietly, in the inspector.
 *
 * <p>Edits are a draft: Done keeps them; Back or Esc with changes asks Continue editing, Discard or Save, and Discard
 * puts the layout and the widget switches back exactly as they were when Studio opened. Ctrl+Z / Ctrl+Y undo and redo
 * moves (a whole drag, or a burst of nudges, is one step).
 */
public final class StudioScreen extends Canvas {
	/** Studio edits the top widgets, so they stay on screen. */
	@Override
	boolean hudChrome() { return true; }

	private static final List<String> IDS = List.of("compass", "effects", "equipment", "offhand", "biome", "minimap", "clock");
	private static final String[] NAMES = {"Compass", "Effects", "Equipment", "Offhand", "Biome title", "Minimap", "Clock"};
	private static final double SNAP = 4, MARGIN = 8;
	/** How much larger than its widget a box is drawn, in HUD units. */
	private static final float PADDING = 3;
	/** The inspector's width and row pitch, in menu units. */
	private static final float INSPECTOR_W = 174, ROW = 18;

	private static boolean overlaps(float x, float y, float w, float h, float[] r) {
		return x < r[0] + r[2] && r[0] < x + w && y < r[1] + r[3] && r[1] < y + h;
	}

	private int selected;
	private boolean dragging;
	private double grabX, grabY;
	private double startDx, startDy;
	private boolean guideX;
	/** A burst of arrow-key nudges is one undo step; it ends with another key, a click, or a pause of NUDGE_IDLE ms. */
	private static final long NUDGE_IDLE = 800;
	private long lastNudge;
	private boolean nudging;

	/** The draft's starting point: the offsets and every profile's widget switches when Studio opened. */
	private final Map<String, WidgetOffsets.Offset> offsetsAtOpen;
	private final Map<String, Settings.Features> featuresAtOpen = new HashMap<>();

	/** The inspector this frame: its corner in Studio units and its scale (menu units to Studio units). */
	private float ipx, ipy, ims = 1, iph;
	private final Sheet sheet = new Sheet();
	/** Open dropdown in the inspector: 0 none, 1 widget, 2 equipment layout. */
	private int drop;
	private final List<Ui.Rect> dropBoxes = new ArrayList<>();
	private Ui.Rect widgetBox, shownBox, resetBox, layoutBox, fullBox, backBox, doneBox;

	@Override
	protected boolean blurWorld() { return false; }

	public StudioScreen() { this(null); }

	public StudioScreen(net.minecraft.client.gui.screens.Screen parent) {
		super("Nocten Studio", parent);
		offsetsAtOpen = NoctenState.offsets().snapshot();
		for (var e : NoctenState.saved().profiles().entrySet()) featuresAtOpen.put(e.getKey(), e.getValue().features());
	}

	/** Test hook: the Studio-unit centre of a widget's box (Studio draws in the HUD's 360-tall space). */
	public float[] widgetPoint(String id) {
		int[] b = placed(id, Math.round(W), 360)[0];
		return new float[] {b[0] + b[2] / 2f, b[1] + b[3] / 2f};
	}

	/** Test hooks: an inspector control's centre in Studio units (widget, shown, reset, layout, full, back, done). */
	public float[] inspectorPoint(String control) {
		Ui.Rect r = switch (control) {
			case "widget" -> widgetBox; case "shown" -> shownBox; case "reset" -> resetBox; case "layout" -> layoutBox;
			case "full" -> fullBox; case "back" -> backBox; default -> doneBox;
		};
		return r == null ? null : new float[] {ipx + (r.x() + r.w() / 2) * ims, ipy + (r.y() + r.h() / 2) * ims};
	}
	public String selectedName() { return NAMES[selected]; }
	public boolean dirty() { return changed(); }
	public StudioScreen select(String id) { selected = Math.max(0, IDS.indexOf(id)); return this; }

	@Override
	protected boolean crispHud() { return false; }

	/**
	 * Studio edits the HUD where it is drawn, so its boxes live in the HUD's 360-tall space (not menu units); its
	 * inspector is drawn at menu size inside that space ({@link #menuScale}).
	 */
	@Override
	protected float k() {
		try { return Minecraft.getInstance().getWindow().getGuiScaledHeight() / 360f; } catch (RuntimeException e) { return 1; }
	}

	/** Menu units per Studio unit: the inspector, the toast and the modal keep the menus' size. */
	private float menuScale() { return MenuSpace.guiPerUnit() / k(); }

	@Override
	protected float chromeScale() { return menuScale(); }

	// Studio uses a 360-high canvas even when the bottom HUD has a fixed pixel size.
	private double gearScale = 1;

	private double offsetScale(String id) {
		return id.equals("equipment") || id.equals("offhand") ? gearScale : 1;
	}

	private record Placement(HotbarLayout.Gear row, int bits, HudExtras.GearBox bounds) {}

	private Placement placement(String id) {
		var profile = NoctenState.settings().active();
		var player = Minecraft.getInstance().player;
		int mask = 0;
		if (id.equals("equipment")) {
			if (player != null) mask = HudExtras.equipment(player, profile.features(), Fx.millis());
			if (mask == 0) mask = 15; // keep the empty widget selectable
		}
		double width = W / gearScale;
		var mc = Minecraft.getInstance();
		var row = NoctenHud.layout(360, width, profile).gear(width, profile.features().equipmentLayout(), mask, HudExtras.leftHanded(mc));
		int bits = HudExtras.sockets(row, mask);
		return new Placement(row, bits, HudExtras.gearBox(row, player, bits));
	}

	private int[][] gearBoxes(String id, boolean moved) {
		var placement = placement(id);
		var row = placement.row();
		int bits = placement.bits();
		var player = Minecraft.getInstance().player;
		var shift = HudExtras.gearShift(placement.bounds(), id, W / gearScale, 360 / gearScale);
		boolean split = id.equals("equipment") && row.layout() == HotbarLayout.EquipmentLayout.SPLIT;
		int[][] boxes = new int[split ? 2 : 1][];
		for (int i = 0; i < boxes.length; i++) {
			var box = HudExtras.gearBox(row, player, split ? bits & (i == 0 ? 3 : ~3) : bits);
			double x = box.x() + (moved ? shift.dx() : 0), y = box.y() + (moved ? shift.dy() : 0);
			boxes[i] = new int[] {(int) Math.round(W / 2 + x * gearScale), (int) Math.round(360 + (y - 360) * gearScale),
					(int) Math.round(box.width() * gearScale), (int) Math.round(box.height() * gearScale)};
		}
		return boxes;
	}

	/** Default (offset zero) box of a widget in GUI units: x, y, w, h. */
	private int[] box(String id, int w, int h) {
		double u = h / 360.0;
		int cx = w / 2;
		return switch (id) {
			case "equipment", "offhand" -> gearBoxes(id, false)[0];
			case "compass" -> new int[] {cx - (int) (120 * u), (int) (6 * u), (int) (240 * u), (int) (30 * u)};
			case "effects" -> new int[] {w - (int) (136 * u), (int) (6 * u), (int) (126 * u), (int) (44 * u)};
			case "clock" -> new int[] {cx - (int) ((HudExtras.CLOCK_RIGHT + HudExtras.CLOCK_W) * u), (int) (HudExtras.CLOCK_TOP * u),
				(int) (HudExtras.CLOCK_W * u), (int) (HudExtras.CLOCK_H * u)};
			case "minimap" -> new int[] {w - (int) ((8 + Minimap.D) * u), (int) (Minimap.defaultTop() * u), (int) (Minimap.D * u), (int) (Minimap.D * u)};
			default -> new int[] {cx - (int) (92 * u), (int) (40 * u), (int) (184 * u), (int) (44 * u)};
		};
	}

	private int[][] placed(String id, int w, int h) {
		if (id.equals("equipment") || id.equals("offhand")) return gearBoxes(id, true);
		int[] b = box(id, w, h);
		var o = NoctenState.offsets().get(id);
		double u = h / 360.0 * offsetScale(id);
		return new int[][] {{b[0] + (int) Math.round(o.dx() * u), b[1] + (int) Math.round(o.dy() * u), b[2], b[3]}};
	}

	private static boolean visible(String id) {
		var f = NoctenState.settings().active().features();
		return switch (id) {
			case "compass" -> f.compass();
			case "effects" -> f.effects();
			case "minimap" -> f.map().shown();
			case "clock" -> f.clock() != Settings.Clock.OFF;
			case "equipment" -> f.equipment();
			case "offhand" -> f.offhand();
			default -> f.biomeTitle();
		};
	}

	private static void toggleVisible(String id) {
		boolean v = !visible(id);
		NoctenState.update(null, p -> p.withFeatures(switch (id) {
			case "compass" -> p.features().withCompass(v);
			case "effects" -> p.features().withEffects(v);
			case "minimap" -> p.features().withMap(p.features().map().withShown(v));
			case "clock" -> p.features().withClock(v ? Settings.Clock.GAME : Settings.Clock.OFF);
			case "equipment" -> p.features().withEquipment(v);
			case "offhand" -> p.features().withOffhand(v);
			default -> p.features().withBiomeTitle(v);
		}));
		Fx.sound(v ? Fx.Sound.ON : Fx.Sound.OFF);
	}

	private void endNudges() {
		if (!nudging) return;
		nudging = false;
		NoctenState.offsets().commitGroup();
	}

	private void nudge(double dx, double dy) {
		if (!nudging) { NoctenState.offsets().beginGroup(); nudging = true; }
		lastNudge = net.minecraft.util.Util.getMillis();
		move(dx, dy, false);
	}

	// ---- the draft ----
	private boolean changed() {
		if (NoctenState.offsets().differs(offsetsAtOpen)) return true;
		for (var e : NoctenState.saved().profiles().entrySet()) {
			Settings.Features f = featuresAtOpen.get(e.getKey());
			if (f != null && !f.equals(e.getValue().features())) return true;
		}
		return false;
	}

	private void keep() {
		endNudges();
		NoctenState.offsets().commitGroup();
		NoctenState.saveOffsets();
		Fx.sound(Fx.Sound.APPLY);
	}

	/** Puts the layout and the switches back exactly as they were when Studio opened. */
	private void discard() {
		endNudges();
		NoctenState.offsets().restore(offsetsAtOpen);
		NoctenState.saveOffsets();
		boolean features = false;
		for (var e : NoctenState.saved().profiles().entrySet()) {
			Settings.Features f = featuresAtOpen.get(e.getKey());
			if (f != null && !f.equals(e.getValue().features())) features = true;
		}
		if (features) NoctenState.updateEach((id, p) -> featuresAtOpen.containsKey(id) ? p.withFeatures(featuresAtOpen.get(id)) : p);
	}

	/** Back or Esc: a clean draft leaves at once; changes ask once (Continue editing, Discard, Save). */
	private void leave() {
		if (!changed()) { keep(); super.onClose(); return; }
		modal("Save your layout?", "You moved, showed or hid HUD widgets. Save keeps the new layout; Discard puts it back as it was.",
			new String[] {"Continue editing", "Discard", "Save"}, 2, 1, i -> {
				if (i == 2) { keep(); super.onClose(); } else if (i == 1) { discard(); super.onClose(); }
			});
	}

	@Override
	protected boolean ownEntrance() { return true; }

	@Override
	protected boolean popoverOpen() { return drop != 0; }

	@Override
	protected void paint(GuiGraphicsExtractor g) {
		gearScale = NoctenHud.unit(g) * 360 / g.guiHeight();
		if (nudging && net.minecraft.util.Util.getMillis() - lastNudge > NUDGE_IDLE) endNudges();
		Themes.Colors c = Ui.colors();
		int w = Math.round(W), h = 360;
		float m = (float) MARGIN;
		Ui.rect(g, 0, 0, W, H, Ui.alpha(0x30, c.background()));
		// one content group (spec 3): the safe area, the boxes and the inspector arrive together
		float fp = Fx.fade(group(GROUP_HEADER));
		float hl = Ui.hair(g, 0.6f);
		int guide = Ui.alpha(Ui.highContrast() ? 0x90 : 0x48, Ui.thread());
		Ui.rect(g, m, m, w - 2 * m, hl, guide);
		Ui.rect(g, m, h - m, w - 2 * m, hl, guide);
		Ui.rect(g, m, m, hl, h - 2 * m, guide);
		Ui.rect(g, w - m, m, hl, h - 2 * m, guide);
		if (guideX) Ui.rect(g, w / 2f - 0.4f, 0, 0.8f, h, Ui.solid(c.selection()));
		Fx.restore(fp);
		// every box, 3 units larger than the widget it frames
		List<float[]> boxes = new ArrayList<>();
		List<Integer> owners = new ArrayList<>();
		for (int i = 0; i < IDS.size(); i++)
			for (int[] b : placed(IDS.get(i), w, h)) { boxes.add(new float[] {b[0] - PADDING, b[1] - PADDING, b[2] + 2 * PADDING, b[3] + 2 * PADDING}); owners.add(i); }
		// The inspector keeps clear of the widgets: first a spot that covers none (their names stay readable), else one
		// that keeps the edited widget clear. On small windows with a large menu size it may draw a little smaller (down
		// to 80%, never below 1.5 physical pixels per menu unit) rather than cover a widget.
		float full = menuScale();
		float floor = Math.max(0.8f, (float) Math.min(1, 1.5 / Math.max(0.1, MenuSpace.ppu())));
		float[] fits = floor < 1 ? new float[] {1, 0.9f, floor} : new float[] {1};
		boolean found = false;
		for (int pass = 0; pass < 2 && !found; pass++) for (int f = 0; f < fits.length && !found; f++) {
			float s0 = full * Math.max(fits[f], floor);
			float pw = INSPECTOR_W * s0, ph = inspectorHeight() * s0;
			float[][] spots = {{m + 8, m + 8}, {m + 8, m + 36}, {m + 8, (h - ph) / 2}, {w - m - 8 - pw, (h - ph) / 2}, {w - m - 8 - pw, m + 60}};
			if (pass == 0 && f == 0) { ims = s0; iph = ph; ipx = spots[0][0]; ipy = spots[0][1]; }
			for (float[] s : spots) {
				boolean clash = false;
				for (int n = 0; n < boxes.size(); n++) if (pass == 1 ? owners.get(n) == selected : true) clash |= overlaps(s[0], s[1] - 14, pw, ph + 14, boxes.get(n));
				if (!clash) { ims = s0; iph = ph; ipx = s[0]; ipy = s[1]; found = true; break; }
			}
		}
		float pw = INSPECTOR_W * ims;
		List<float[]> taken = new ArrayList<>();
		taken.add(new float[] {ipx - 2, ipy - 2, pw + 4, iph + 4});
		float bp = Fx.fade(group(GROUP_CONTENT));
		for (int n = 0; n < boxes.size(); n++) {
			int i = owners.get(n);
			float[] b = boxes.get(n);
			boolean on = i == selected, shown = visible(IDS.get(i));
			boolean hot = !on && b[0] <= mx && mx <= b[0] + b[2] && b[1] <= my && my <= b[1] + b[3] && drop == 0;
			if (!shown) Ui.dashed(g, b[0], b[1], b[2], b[3], Ui.hair(g, 0.6f), Ui.alpha(on ? 0xFF : 0x90, on ? c.selection() : Ui.fg()));
			else {
				if (on) Ui.round(g, b[0], b[1], b[2], b[3], Ui.R_CONTROL, Ui.alpha(0x24, c.selection()), Ui.solid(c.selection()));
				else Ui.round(g, b[0], b[1], b[2], b[3], Ui.R_CONTROL, hot ? Ui.alpha(0x18, Ui.fg()) : 0, Ui.alpha(hot ? 0xB0 : 0x70, Ui.fg()));
			}
			tag(g, c, n == firstBox(owners, i) ? NAMES[i] + (shown ? "" : " · hidden") : null, b, n, owners, boxes, taken, on, shown, w, h);
		}
		Fx.restore(bp);
		float tp = Fx.fade(group(GROUP_HEADER));
		g.pose().pushMatrix();
		g.pose().translate(ipx, ipy);
		g.pose().scale(ims, ims);
		double mx0 = mx, my0 = my;
		mx = (mx - ipx) / ims;
		my = (my - ipy) / ims;
		try { inspector(g); } finally { mx = mx0; my = my0; g.pose().popMatrix(); }
		Fx.restore(tp);
	}

	private static int firstBox(List<Integer> owners, int i) { return owners.indexOf(i); }

	/**
	 * A box's name, attached to it (spec 6.8): a small tab on its top left corner; when that spot is taken or off screen,
	 * its top right, then under it, then inside. A hidden widget's name sits inside its dashed box.
	 */
	private void tag(GuiGraphicsExtractor g, Themes.Colors c, String name, float[] b, int n, List<Integer> owners, List<float[]> boxes,
			List<float[]> taken, boolean on, boolean shown, int w, int h) {
		if (name == null) return;
		// the menus' caption at menu size (the inspector's scale), raised by Ui.legible like every caption
		float k = Ui.CAPTION * ims;
		float pad = 4 * ims;
		float lw = Ui.width(name, Ui.STRONG, k) + 2 * pad, th = 10 * Ui.legible(k) + 2 * ims;
		float[][] spots = shown
			? new float[][] {{b[0], b[1] - th}, {b[0] + b[2] - lw, b[1] - th}, {b[0], b[1] + b[3]}, {b[0] + b[2] - lw, b[1] + b[3]}, {b[0] + 2, b[1] + 2}}
			: new float[][] {{b[0] + 3, b[1] + 3}, {b[0], b[1] - th}, {b[0], b[1] + b[3]}};
		float tx = spots[0][0], ty = spots[0][1];
		for (int s = 0; s < spots.length; s++) {
			tx = spots[s][0];
			ty = spots[s][1];
			if (s == spots.length - 1) break;
			if (ty < 2 || ty + th > h - 2 || tx < 2 || tx + lw > w - 2) continue;
			boolean clash = false;
			for (float[] t : taken) clash |= overlaps(tx, ty, lw, th, t);
			for (int q = 0; q < boxes.size() && !clash; q++) clash = q != n && !owners.get(q).equals(owners.get(n)) && overlaps(tx, ty, lw, th, boxes.get(q));
			if (!clash) break;
		}
		taken.add(new float[] {tx, ty, lw, th});
		int fill = on ? Ui.solid(c.selection()) : Ui.alpha(Ui.highContrast() ? 255 : 0xE8, Ui.surface());
		Ui.round(g, tx, ty, lw, th, Ui.R_SMALL * ims, fill, on ? 0 : Ui.panelEdge());
		Ui.text(g, name, tx + pad, Ui.capTop(ty + th / 2, k), k, on ? Ui.solid(c.background()) : shown ? Ui.ink() : Ui.dim(), Ui.STRONG);
	}

	private boolean equipment() { return IDS.get(selected).equals("equipment"); }

	private float inspectorHeight() { return Sheet.HEADER + 3 * ROW + 6 + (equipment() ? 2 * ROW : 0) + 26 + Sheet.FOOTER; }

	/** The inspector, in menu units from its corner: the widget, Shown, its position and Reset, Equipment's options, the keys. */
	private void inspector(GuiGraphicsExtractor g) {
		sheet.at(0, 0, INSPECTOR_W, inspectorHeight());
		sheet.draw(g, "HUD Studio");
		sheet.headerRule(g);
		float l = sheet.left, r = sheet.right, y = sheet.bodyTop;
		String id = IDS.get(selected);
		// the widget: a dropdown of every widget
		float cy = y + ROW / 2;
		widgetBox = Ui.dropdown(g, l - 4, cy - 7.5f, r - l + 4, NAMES[selected], Ui.TEXT_BODY, drop == 1);
		cy += ROW;
		Ui.text(g, "Shown", l, Ui.capTop(cy, Ui.TEXT_BODY), Ui.TEXT_BODY, Ui.dim(), Ui.TITLE);
		shownBox = Ui.toggle(g, r, cy, anim("shown" + selected, visible(id) ? 1 : 0, Ui.TOGGLE_MS, false), visible(id));
		cy += ROW;
		var o = NoctenState.offsets().get(id);
		long ox = Math.round(o.dx()), oy = Math.round(o.dy());
		boolean moved = ox != 0 || oy != 0 || (id.equals("equipment") || id.equals("offhand")) && o.dx() != 0;
		Ui.text(g, "Position", l, Ui.capTop(cy, Ui.TEXT_BODY), Ui.TEXT_BODY, Ui.dim(), Ui.TITLE);
		float rw = Ui.width("Reset", Ui.STRONG, Ui.CAPTION);
		resetBox = new Ui.Rect(r - rw - 3, cy - 6, rw + 6, 12);
		boolean rh = moved && resetBox.hit(mx, my) && drop == 0;
		if (moved) Ui.quietFill(g, resetBox, rh, pressed(resetBox));
		Ui.textRight(g, "Reset", r, Ui.capTop(cy, Ui.CAPTION), Ui.CAPTION, !moved ? Ui.alpha(0.45f, Ui.fg()) : rh ? Ui.ink() : Ui.link(), Ui.STRONG);
		String pos = moved ? "x " + signed(ox) + "   y " + signed(oy) : "In its place";
		Ui.textRight(g, pos, r - rw - 12, Ui.capTop(cy, Ui.TEXT_BODY), Ui.TEXT_BODY, moved ? Ui.ink() : Ui.dim(), Ui.STRONG);
		layoutBox = fullBox = null;
		if (equipment()) {
			var f = NoctenState.settings().active().features();
			cy += ROW;
			Ui.text(g, "Layout", l, Ui.capTop(cy, Ui.TEXT_BODY), Ui.TEXT_BODY, Ui.dim(), Ui.TITLE);
			float dw = 84;
			layoutBox = Ui.dropdown(g, r - dw, cy - 7.5f, dw, f.equipmentLayout().label, Ui.TEXT_BODY, drop == 2);
			cy += ROW;
			Ui.text(g, "Full armour set", l, Ui.capTop(cy, Ui.TEXT_BODY), Ui.TEXT_BODY, Ui.dim(), Ui.TITLE);
			fullBox = Ui.toggle(g, r, cy, anim("full", f.fullEquipmentSet() ? 1 : 0, Ui.TOGGLE_MS, false), f.fullEquipmentSet());
		}
		// the keys, once, quietly
		float hy = cy + ROW / 2 + 8;
		Ui.text(g, "Drag a box to move it. Arrows nudge, Shift ×10.", l, Ui.capTop(hy, Ui.CAPTION), Ui.CAPTION, Ui.dim(), Ui.STRONG);
		Ui.text(g, "Tab next · H show · R reset · Ctrl+Z undo", l, Ui.capTop(hy + 10, Ui.CAPTION), Ui.CAPTION, Ui.dim(), Ui.STRONG);
		sheet.footerRule(g);
		backBox = sheet.back(g, mx, my);
		doneBox = sheet.button(g, "Done", r, true, false, mx, my, doneBox != null && pressed(doneBox));
		dropdown(g);
	}

	/**
	 * Reset (the inspector's Reset or R): the selected widget back in its place, with a 6-s Undo toast like every reset
	 * in Settings. Undo puts the widget where it was; Ctrl+Z does the same while the toast is up.
	 */
	private void resetWidget() {
		endNudges();
		String id = IDS.get(selected);
		var before = NoctenState.offsets().get(id);
		if (!NoctenState.offsets().reset(id)) return;
		Fx.sound(Fx.Sound.CLICK);
		String name = NAMES[selected];
		toast(name + " back in its place", () -> NoctenState.offsets().set(id, before.dx(), before.dy(), 0));
	}

	private static String signed(long v) { return v > 0 ? "+" + v : v < 0 ? "\u2212" + (-v) : "0"; }

	/** The open dropdown (widgets, or equipment layouts), under its trigger. */
	private void dropdown(GuiGraphicsExtractor g) {
		dropBoxes.clear();
		if (drop == 0) return;
		Ui.Rect anchor = drop == 1 ? widgetBox : layoutBox;
		if (anchor == null) { drop = 0; return; }
		int n = drop == 1 ? IDS.size() : HotbarLayout.EquipmentLayout.values().length;
		float a = anim("drop" + drop, 1, Ui.DROPDOWN_MS, false);
		float iw = anchor.w(), x = anchor.x(), y = anchor.y() + anchor.h() + 3 - (1 - a) * (Fx.travel() ? 4 : 0), h = n * 15 + 6;
		float prev = Fx.fade(a);
		Ui.popover(g, x, y, iw, h);
		var f = NoctenState.settings().active().features();
		for (int i = 0; i < n; i++) {
			Ui.Rect b = new Ui.Rect(x + 2, y + 3 + i * 15, iw - 4, 15);
			String label = drop == 1 ? NAMES[i] : HotbarLayout.EquipmentLayout.values()[i].label;
			boolean chosen = drop == 1 ? i == selected : HotbarLayout.EquipmentLayout.values()[i] == f.equipmentLayout();
			Ui.menuItem(g, b, label, chosen, b.hit(mx, my));
			if (drop == 1 && !visible(IDS.get(i))) Ui.textRight(g, "Hidden", b.x() + b.w() - 6, Ui.capTop(b.y() + 7.5f, Ui.CAPTION), Ui.CAPTION, Ui.dim(), Ui.STRONG);
			dropBoxes.add(b);
		}
		Fx.restore(prev);
	}

	private void move(double dx, double dy, boolean snap) {
		String id = IDS.get(selected);
		int w = Math.round(W), h = 360;
		double u = offsetScale(id);
		var cur = NoctenState.offsets().get(id);
		double nx = cur.dx() + dx, ny = cur.dy() + dy;
		if (snap) {
			// snap the widget's horizontal centre to the screen centre
			int[] b = box(id, w, h);
			double centre = (b[0] + b[2] / 2.0) + nx * u;
			guideX = Math.abs(centre - w / 2.0) < SNAP * u;
			if (guideX) nx = (w / 2.0 - (b[0] + b[2] / 2.0)) / u;
		}
		if (id.equals("equipment") || id.equals("offhand")) {
			var bounds = placement(id).bounds();
			var current = HudExtras.gearShift(bounds, id, W / u, 360 / u);
			if (!snap) {
				nx = current.dx() + dx;
				ny = current.dy() + dy;
			}
			var limited = HudExtras.clampShift(bounds, nx, ny, W / u, 360 / u);
			nx = limited.dx();
			ny = limited.dy();
		}
		NoctenState.offsets().set(id, nx, ny, 0);
	}

	/** A click in the inspector, in its menu units; true when it landed there. */
	private boolean inspectorClick(double x, double y) {
		float px = (float) ((x - ipx) / ims), py = (float) ((y - ipy) / ims);
		if (drop != 0) {
			for (int i = 0; i < dropBoxes.size(); i++) if (dropBoxes.get(i).hit(px, py)) {
				if (drop == 1) selected = i;
				else { var next = HotbarLayout.EquipmentLayout.values()[i]; NoctenState.update(null, p -> p.withFeatures(p.features().withEquipmentLayout(next))); }
				Fx.sound(Fx.Sound.CLICK);
				break;
			}
			drop = 0;
			return true;
		}
		if (px < 0 || py < 0 || px > INSPECTOR_W || py > iph / ims) return false;
		String id = IDS.get(selected);
		if (widgetBox != null && widgetBox.hit(px, py)) { drop = 1; return true; }
		if (shownBox != null && shownBox.hit(px, py)) { toggleVisible(id); return true; }
		if (resetBox != null && resetBox.hit(px, py)) { resetWidget(); return true; }
		if (layoutBox != null && layoutBox.hit(px, py)) { drop = 2; return true; }
		if (fullBox != null && fullBox.hit(px, py)) { NoctenState.update(null, p -> p.withFeatures(p.features().withFullEquipmentSet(!p.features().fullEquipmentSet()))); return true; }
		if (backBox != null && backBox.hit(px, py)) { leave(); return true; }
		if (doneBox != null && doneBox.hit(px, py)) { keep(); super.onClose(); return true; }
		return true; // the inspector's own surface keeps the click
	}

	@Override
	protected boolean click(double x, double y, int button) {
		if (button != LEFT) return false;
		endNudges();
		if (inspectorClick(x, y)) return true;
		for (int i = IDS.size() - 1; i >= 0; i--) {
			for (int[] b : placed(IDS.get(i), Math.round(W), 360)) {
				if (x >= b[0] - PADDING && x <= b[0] + b[2] + PADDING && y >= b[1] - PADDING && y <= b[1] + b[3] + PADDING) {
					selected = i;
					dragging = true;
					grabX = x;
					grabY = y;
					var o = NoctenState.offsets().get(IDS.get(i));
					startDx = o.dx();
					startDy = o.dy();
					String id = IDS.get(i);
					if (id.equals("equipment") || id.equals("offhand")) {
						var shift = HudExtras.gearShift(placement(id).bounds(), id, W / gearScale, 360 / gearScale);
						startDx = shift.dx();
						startDy = shift.dy();
					}
					NoctenState.offsets().beginGroup(); // the whole drag, press to release, is one undo step
					return true;
				}
			}
		}
		return false;
	}

	@Override
	protected boolean drag(double x, double y, int button) {
		if (!dragging) return false;
		var o = NoctenState.offsets().get(IDS.get(selected));
		double scale = offsetScale(IDS.get(selected));
		move(startDx + (x - grabX) / scale - o.dx(), startDy + (y - grabY) / scale - o.dy(), true);
		return true;
	}

	@Override
	protected void release(double x, double y) {
		if (dragging) NoctenState.offsets().commitGroup();
		dragging = false;
		guideX = false;
	}

	@Override
	protected boolean key(int key, int mods) {
		boolean ctrl = ctrl(mods), shift = shift(mods);
		if (drop != 0) { if (key == 256 || key == 258) { drop = 0; return true; } return true; }
		double step = shift ? 10 : 1;
		boolean arrow = key == 263 || key == 262 || key == 265 || key == 264;
		if (!arrow) endNudges();
		if (dragging && !arrow) { NoctenState.offsets().commitGroup(); dragging = false; guideX = false; }
		switch (key) {
			case 258 -> { selected = Math.floorMod(selected + (shift ? -1 : 1), IDS.size()); narrate(NAMES[selected] + (visible(IDS.get(selected)) ? "" : ", hidden")); }
			case 263 -> nudge(-step, 0);
			case 262 -> nudge(step, 0);
			case 265 -> nudge(0, -step);
			case 264 -> nudge(0, step);
			case 90 -> { if (ctrl) { if (!undoToast()) NoctenState.offsets().undo(); } else return false; }
			case 89 -> { if (ctrl) NoctenState.offsets().redo(); else return false; }
			case 82 -> resetWidget();
			case 72 -> toggleVisible(IDS.get(selected));
			case 76 -> { if (equipment()) NoctenState.update(null, p -> p.withFeatures(p.features().withEquipmentLayout(p.features().equipmentLayout().next()))); }
			case 70 -> { if (equipment()) NoctenState.update(null, p -> p.withFeatures(p.features().withFullEquipmentSet(!p.features().fullEquipmentSet()))); }
			case 257, 335 -> { keep(); super.onClose(); }
			default -> { return false; }
		}
		return true;
	}

	/** Esc: leave, asking once when the draft changed. */
	@Override
	public void onClose() { leave(); }
}
