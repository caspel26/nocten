package dev.caspel.nocten.fabric;

import dev.caspel.nocten.core.HotbarLayout;
import dev.caspel.nocten.core.Themes;
import dev.caspel.nocten.core.WidgetOffsets;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Studio: move HUD widgets on the live world. Drag with the mouse, or Tab to pick and arrows to nudge
 * (Shift = 8 gu). Edges snap to the screen centre line and the safe margin. Ctrl+Z / Ctrl+Y undo and redo, R resets, Esc saves.
 * H shows or hides the picked widget (the same switches as Settings > HUD; H on a hidden Clock shows game time); F on
 * Equipment shows the full armour set.
 */
public final class StudioScreen extends Canvas {
	/** Studio edits the top widgets, so they stay on screen. */
	@Override
	boolean hudChrome() { return true; }

	private static final List<String> IDS = List.of("compass", "effects", "equipment", "offhand", "biome", "minimap", "clock");
	private static final double SNAP = 4, MARGIN = 8;
	/** How much larger than its widget a box is drawn, in gu. */
	private static final float PADDING = 3;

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

	@Override
	protected boolean blurWorld() { return false; }

	public StudioScreen() { this(null); }

	public StudioScreen(net.minecraft.client.gui.screens.Screen parent) { super("Nocten Studio", parent); }

	/** Test hook: the GUI-unit centre of a widget's box (Studio draws in GUI units of a 360-tall screen). */
	public float[] widgetPoint(String id) {
		int[] b = placed(id, Math.round(W), 360)[0];
		return new float[] {b[0] + b[2] / 2f, b[1] + b[3] / 2f};
	}

	@Override
	protected boolean crispHud() { return false; }

	/**
	 * Studio edits the HUD where it is drawn, so its boxes live in the HUD's 360-tall space (not menu units); its tool
	 * panel is drawn at menu size inside that space ({@link #menuScale}).
	 */
	@Override
	protected float k() {
		try { return Minecraft.getInstance().getWindow().getGuiScaledHeight() / 360f; } catch (RuntimeException e) { return 1; }
	}

	/** Menu units per Studio unit: the tool panel keeps the menus' size. */
	private float menuScale() { return MenuSpace.guiPerUnit() / k(); }

	// Studio uses a 360-high canvas even when the bottom HUD has a fixed pixel size.
	private double gearScale = 1;

	private double offsetScale(String id) {
		return id.equals("equipment") || id.equals("offhand") ? gearScale : 1;
	}

	private record Placement(HotbarLayout.Gear row, int bits, HudExtras.GearBox bounds) {}

	private Placement placement(String id) {
		var profile = NoctenState.settings().active();
		var player = net.minecraft.client.Minecraft.getInstance().player;
		int mask = 0;
		if (id.equals("equipment")) {
			if (player != null) mask = HudExtras.equipment(player, profile.features(), Fx.millis());
			if (mask == 0) mask = 15; // keep the empty widget selectable
		}
		double width = W / gearScale;
		var mc = net.minecraft.client.Minecraft.getInstance();
		var row = NoctenHud.layout(360, width, profile).gear(width, profile.features().equipmentLayout(), mask, HudExtras.leftHanded(mc));
		int bits = HudExtras.sockets(row, mask);
		return new Placement(row, bits, HudExtras.gearBox(row, player, bits));
	}

	private int[][] gearBoxes(String id, boolean moved) {
		var placement = placement(id);
		var row = placement.row();
		int bits = placement.bits();
		var player = net.minecraft.client.Minecraft.getInstance().player;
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

	private static final String[] NAMES = {"Compass", "Effects", "Equipment", "Offhand", "Biome title", "Minimap", "Clock"};

	private static boolean visible(String id) {
		var f = NoctenState.settings().active().features();
		return switch (id) {
			case "compass" -> f.compass();
			case "effects" -> f.effects();
			case "minimap" -> f.map().shown();
			case "clock" -> f.clock() != dev.caspel.nocten.core.Settings.Clock.OFF;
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
			case "clock" -> p.features().withClock(v ? dev.caspel.nocten.core.Settings.Clock.GAME : dev.caspel.nocten.core.Settings.Clock.OFF);
			case "equipment" -> p.features().withEquipment(v);
			case "offhand" -> p.features().withOffhand(v);
			default -> p.features().withBiomeTitle(v);
		}));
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

	@Override
	protected boolean ownEntrance() { return true; }

	@Override
	protected void paint(GuiGraphicsExtractor g) {
		gearScale = NoctenHud.unit(g) * 360 / g.guiHeight();
		if (nudging && net.minecraft.util.Util.getMillis() - lastNudge > NUDGE_IDLE) endNudges();
		Themes.Colors c = Ui.colors();
		int w = Math.round(W), h = 360;
		float m = (float) MARGIN;
		Ui.rect(g, 0, 0, W, H, Ui.alpha(0x30, c.background()));
		// Safe area and centre guide: thin lilac threads with diamond corners.
		int guide = Ui.alpha(0x60, c.structure());
		// one content group (spec 3): the safe area, the boxes and the tool panel arrive together
		float fp = Fx.fade(group(GROUP_HEADER));
		float hl = Ui.hair(g, 0.7f);
		Ui.rect(g, m, m, w - 2 * m, hl, guide);
		Ui.rect(g, m, h - m, w - 2 * m, hl, guide);
		Ui.rect(g, m, m, hl, h - 2 * m, guide);
		Ui.rect(g, w - m, m, hl, h - 2 * m, guide);
		if (guideX) Ui.rect(g, w / 2f - 0.4f, 0, 0.8f, h, Ui.solid(c.selection()));
		Fx.restore(fp);
		// Tool panel, top left inside the safe area (laid out first: the name tags keep clear of it).
		// wide enough for its longest row of keys, so "Shift faster" never runs into the edge
		float keys = Math.max(Ui.keycapsWidth("Tab", "pick", "Arrows", "nudge", "Shift", "faster"), Ui.keycapsWidth("Ctrl+Z", "undo", "R", "reset", "Esc", "save"));
		keys = Math.max(keys, Ui.keycapsWidth("H", "show", "F", "critical only"));
		keys = Math.max(keys, Ui.keycapsWidth("L", "layout · " + NoctenState.settings().active().features().equipmentLayout().label));
		float ms = menuScale();
		float px = Math.max(m + 8, (float) (36 * gearScale)), py = m + 30, pw = Math.max(168, keys + 22) * ms, ph = (IDS.get(selected).equals("equipment") ? 98 : 84) * ms;
		// Keep the tip and its name tag accessible at larger fixed HUD scales.
		for (int[] b : placed("equipment", w, h)) {
			if (b[1] - 14 < py + ph && b[1] + b[3] > py && b[0] < px + pw && b[0] + b[2] > px
					&& b[0] + b[2] + 8 + pw <= w - m)
				px = b[0] + b[2] + 8;
		}
		// every box, 3 gu larger than the widget it frames (the Ward's tags and tip touched the tight one)
		java.util.List<float[]> boxes = new java.util.ArrayList<>();
		java.util.List<Integer> owners = new java.util.ArrayList<>();
		for (int i = 0; i < IDS.size(); i++)
			for (int[] b : placed(IDS.get(i), w, h)) { boxes.add(new float[] {b[0] - PADDING, b[1] - PADDING, b[2] + 2 * PADDING, b[3] + 2 * PADDING}); owners.add(i); }
		java.util.List<float[]> taken = new java.util.ArrayList<>();
		taken.add(new float[] {px - 2, py - 2, pw + 4, ph + 4});
		for (int n = 0; n < boxes.size(); n++) {
			int i = owners.get(n);
			float[] b = boxes.get(n);
			boolean on = i == selected, shown = visible(IDS.get(i));
			float bp = Fx.fade(group(GROUP_CONTENT));
			Ui.round(g, b[0], b[1], b[2], b[3], Ui.R_CONTROL, Ui.alpha(on ? 0x50 : shown ? 0x28 : 0x10, c.highlight()), on ? Ui.solid(c.selection()) : Ui.alpha(shown ? 0x90 : 0x40, c.structure()));
			String name = shown ? NAMES[i] : NAMES[i] + " · hidden";
			float lw = Ui.width(name, Ui.STRONG, Ui.SMALL) + 10;
			// the name tag sits just above the box, clear of the widget it names; when that spot is off screen, on the
			// tool panel, on another box or on another tag, it tries below, the right end, the left side, then inside
			float[][] spots = {{b[0], b[1] - 14}, {b[0], b[1] + b[3] + 2}, {b[0] + b[2] - lw, b[1] - 14}, {b[0] + b[2] - lw, b[1] + b[3] + 2},
				{b[0] - lw - 3, b[1]}, {b[0] + b[2] + 3, b[1]}, {b[0] + 3, b[1] + 3}};
			float tx = 0, ty = 0;
			for (int s = 0; s < spots.length; s++) {
				tx = Math.clamp(spots[s][0], m, Math.max(m, w - m - lw));
				ty = Math.clamp(spots[s][1], 2, h - 14);
				if (s == spots.length - 1) break;
				if (spots[s][1] < 2 || spots[s][1] > h - 14 || spots[s][0] < 2 || spots[s][0] + lw > w - 2) continue;
				boolean clash = false;
				for (float[] t : taken) clash |= overlaps(tx, ty, lw, 12, t);
				for (int k = 0; k < boxes.size() && !clash; k++) clash = k != n && owners.get(k) != i && overlaps(tx, ty, lw, 12, boxes.get(k));
				if (!clash) break;
			}
			taken.add(new float[] {tx, ty, lw, 12});
			// the name tag: a small attached tab (radius 2), not a pill
			Ui.round(g, tx, ty, lw, 12, Ui.R_SMALL, Ui.alpha(Ui.highContrast() ? 255 : 0xE8, on ? c.highlight() : Ui.light() ? Ui.ground() : Ui.mix(c.deep(), c.background(), 0.4f)), 0);
			Ui.text(g, name, tx + 5, ty + 3.4f, Ui.SMALL, on ? Ui.solid(c.background()) : shown ? Ui.ink() : Ui.dim(), Ui.STRONG);
			Fx.restore(bp);
		}
		float tp = Fx.fade(group(GROUP_HEADER));
		// the tool panel at menu size: its contents are laid out in menu units from its corner
		g.pose().pushMatrix();
		g.pose().translate(px, py);
		g.pose().scale(ms, ms);
		px = 0;
		py = 0;
		pw /= ms;
		ph /= ms;
		Ui.panel(g, px, py, pw, ph);
		Ui.frame(g, "HUD Studio", px + 22, py + 7, py + 21);
		Ui.hairline(g, px + Ui.PAD, py + 22, pw - 2 * Ui.PAD);
		float nw = Ui.chip(g, NAMES[selected], px + 9, py + 31, 78, true);
		var o = NoctenState.offsets().get(IDS.get(selected));
		long ox = Math.round(o.dx()), oy = Math.round(o.dy());
		Ui.text(g, ox == 0 && oy == 0 ? "In its place" : "Moved " + ox + ", " + oy, px + 9 + nw + 8, py + 27, 1f, Ui.dim(), Ui.STRONG);
		float ky = py + 42;
		float x = Ui.keycap(g, px + 9, ky, "Tab", "pick");
		x = Ui.keycap(g, x, ky, "Arrows", "nudge");
		Ui.keycap(g, x, ky, "Shift", "faster");
		ky += 14;
		x = Ui.keycap(g, px + 9, ky, "Ctrl+Z", "undo");
		x = Ui.keycap(g, x, ky, "R", "reset");
		Ui.keycap(g, x, ky, "Esc", "save");
		ky += 14;
		x = Ui.keycap(g, px + 9, ky, "H", visible(IDS.get(selected)) ? "hide" : "show");
		if (IDS.get(selected).equals("equipment")) {
			Ui.keycap(g, x, ky, "F", NoctenState.settings().active().features().fullEquipmentSet() ? "critical only" : "full set");
			Ui.keycap(g, px + 9, ky + 14, "L", "layout · " + NoctenState.settings().active().features().equipmentLayout().label);
		}
		g.pose().popMatrix();
		Fx.restore(tp);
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

	@Override
	protected boolean click(double x, double y, int button) {
		if (button != LEFT) return false;
		endNudges();
		for (int i = IDS.size() - 1; i >= 0; i--) {
			for (int[] b : placed(IDS.get(i), Math.round(W), 360)) {
				if (x >= b[0] && x <= b[0] + b[2] && y >= b[1] - 14 && y <= b[1] + b[3]) {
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
		double step = shift ? 8 : 1;
		boolean arrow = key == 263 || key == 262 || key == 265 || key == 264;
		if (!arrow) endNudges();
		if (dragging && !arrow) { NoctenState.offsets().commitGroup(); dragging = false; guideX = false; }
		switch (key) {
			case 258 -> selected = Math.floorMod(selected + (shift ? -1 : 1), IDS.size());
			case 263 -> nudge(-step, 0);
			case 262 -> nudge(step, 0);
			case 265 -> nudge(0, -step);
			case 264 -> nudge(0, step);
			case 90 -> { if (ctrl) NoctenState.offsets().undo(); }
			case 89 -> { if (ctrl) NoctenState.offsets().redo(); }
			case 82 -> NoctenState.offsets().reset(IDS.get(selected));
			case 72 -> toggleVisible(IDS.get(selected));
			case 76 -> {
				if (IDS.get(selected).equals("equipment"))
					NoctenState.update(null, p -> p.withFeatures(p.features().withEquipmentLayout(p.features().equipmentLayout().next())));
			}
			case 70 -> { if (IDS.get(selected).equals("equipment")) NoctenState.update(null, p -> p.withFeatures(p.features().withFullEquipmentSet(!p.features().fullEquipmentSet()))); }
			default -> { return false; }
		}
		return true;
	}

	@Override
	public void onClose() {
		endNudges();
		NoctenState.offsets().commitGroup();
		NoctenState.saveOffsets();
		super.onClose();
	}

}
