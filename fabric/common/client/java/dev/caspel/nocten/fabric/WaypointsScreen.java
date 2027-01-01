package dev.caspel.nocten.fabric;

import dev.caspel.nocten.core.MapMath;
import dev.caspel.nocten.core.MapShade;
import dev.caspel.nocten.core.Waypoint;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

/**
 * Waypoints (spec 6.7): this world's waypoints as a scrollable list, sorted by Nearest (other dimensions after the one
 * you are in), Name or Newest. A row is the colour, the name, the distance, and the dimension when it is not the one you are in; hovering or focusing it
 * shows its actions in a column kept free for them (Show or Hide, Rename, the colour, Delete), so nothing moves under the
 * pointer. The selected row unfolds with its coordinates and, between the Overworld and the Nether, the matching
 * coordinates on the other side. Rename happens in place; Delete offers Undo. Every action also has a key: Enter shows
 * or hides, R renames, Left / Right change the colour, Delete removes, Ctrl+Z undoes. Kept on this computer only.
 */
public final class WaypointsScreen extends Canvas {
	private static final float ROW = 18, OPEN = 30;
	private static final String[] SORTS = {"Nearest", "Name", "Newest"};
	/** The sort, kept for the session. */
	private static int sort;
	private final Sheet sheet = new Sheet();
	private int selected;
	private int renaming = -1, caret;
	private String draft = "";
	/** Renaming starts with the whole name selected (typing replaces it); the R that started it is not typed. */
	private boolean renameAll, swallowR;
	/** The colour popover's waypoint (store index), or -1. */
	private int colouring = -1;
	private final List<Ui.Rect> rows = new ArrayList<>();
	private final Ui.Rect[] swatches = new Ui.Rect[Waypoint.COLOURS];
	private Ui.Rect[] sortBoxes = new Ui.Rect[0];
	private Ui.Rect backBox, addBox, showBox, renameBox, colourBox, deleteBox;
	/** The row the action boxes belong to this frame. */
	private int actionRow = -1;
	private float popX, popY;
	private final List<Integer> order = new ArrayList<>();
	private int orderSort = -1, orderSize = -1;
	private long orderAt;

	public WaypointsScreen(Screen parent) { super("Nocten Waypoints", parent); }

	@Override
	boolean hudChrome() { return false; }

	/** Test hooks. */
	public int selected() { return selected; }
	public boolean renaming() { return renaming >= 0; }
	public int size() { return Waypoints.store().inWorld(Waypoints.world()).size(); }
	public float[] actionPoint(String action) {
		Ui.Rect r = switch (action) { case "show" -> showBox; case "rename" -> renameBox; case "colour" -> colourBox; case "delete" -> deleteBox; default -> addBox; };
		return r == null ? null : new float[] {r.x() + r.w() / 2, r.y() + r.h() / 2};
	}
	public float[] rowPoint(int i) { Ui.Rect r = i < rows.size() ? rows.get(i) : null; return r == null ? null : new float[] {r.x() + 40, r.y() + ROW / 2}; }

	@Override
	protected void backdrop(GuiGraphicsExtractor g) { Ui.veil(g, W, H, Ui.veilAlpha()); }

	@Override
	protected boolean ownEntrance() { return true; }

	@Override
	protected boolean popoverOpen() { return colouring >= 0; }

	/** This world's waypoints (store indices) in the chosen order; re-sorted when it can have changed. */
	private List<Integer> list() {
		List<Integer> idx = Waypoints.store().inWorld(Waypoints.world());
		if (sort != orderSort || idx.size() != orderSize || Fx.millis() - orderAt > 500) {
			orderSort = sort;
			orderSize = idx.size();
			orderAt = Fx.millis();
			order.clear();
			order.addAll(idx);
			var p = Minecraft.getInstance().player;
			String here = p == null ? null : Waypoints.dimension(Minecraft.getInstance().level);
			switch (sort) {
				case 0 -> order.sort((a, b) -> {
					Waypoint wa = Waypoints.store().get(a), wb = Waypoints.store().get(b);
					boolean ha = wa.dimension().equals(here), hb = wb.dimension().equals(here);
					if (ha != hb) return ha ? -1 : 1;
					if (ha && p != null) return Double.compare(wa.distance(p.getX(), p.getY(), p.getZ()), wb.distance(p.getX(), p.getY(), p.getZ()));
					int d = wa.dimension().compareTo(wb.dimension());
					return d != 0 ? d : wa.name().compareToIgnoreCase(wb.name());
				});
				case 1 -> order.sort((a, b) -> Waypoints.store().get(a).name().compareToIgnoreCase(Waypoints.store().get(b).name()));
				default -> java.util.Collections.reverse(order); // the store keeps them in the order they were made
			}
		}
		return order;
	}

	private float actionsWidth() {
		return Ui.width("Hide", Ui.STRONG, Ui.CAPTION) + Ui.width("Rename", Ui.STRONG, Ui.CAPTION) + Ui.width("Delete", Ui.STRONG, Ui.CAPTION) + 10 + 4 * 10;
	}

	@Override
	protected void paint(GuiGraphicsExtractor g) {
		if (!backdropDrawn) backdrop(g);
		backdropDrawn = false;
		var c = Ui.colors();
		Minecraft mc = Minecraft.getInstance();
		List<Integer> idx = list();
		selected = Math.clamp(selected, 0, Math.max(0, idx.size() - 1));
		float contentH = idx.isEmpty() ? 40 : (idx.size() - 1) * ROW + OPEN;
		sheet.layout(W, H, margin(), 460, Math.max(84, contentH + 6), true);
		float hp = enterGroup(g, GROUP_HEADER);
		float te = sheet.draw(g, "Waypoints");
		sortBoxes = idx.size() > 1 ? Ui.choices(g, sheet.right, Ui.capTop(sheet.titleCy, Ui.CAPTION), SORTS, sort, Ui.CAPTION, colouring < 0 ? mx : -1, my,
			anim("sort", sort, MenuMotion_UNDERLINE, true)) : new Ui.Rect[0];
		sheet.headerRule(g);
		leave(g, hp);
		float cp = enterGroup(g, GROUP_CONTENT);
		float left = sheet.left, right = sheet.right, top = sheet.bodyTop, h = sheet.bodyHeight() - 2;
		rows.clear();
		showBox = renameBox = colourBox = deleteBox = null;
		actionRow = -1;
		boolean world = mc.player != null;
		if (idx.isEmpty()) empty(g, left, right, top, world);
		Scroll sc = scrollArea("waypoints");
		if (keyboard) sc.reveal(selected * ROW, selected * ROW + OPEN);
		float off = sc.begin(this, g, left - 4, top, right - left + 8, h, contentH, ROW);
		float aw = actionsWidth(), distEnd = right - aw - 6;
		var p = mc.player;
		String here = p == null ? null : Waypoints.dimension(mc.level);
		for (int i = 0; i < idx.size(); i++) {
			int at = idx.get(i);
			Waypoint w = Waypoints.store().get(at);
			boolean on = i == selected;
			float y = top + i * ROW + (i > selected ? OPEN - ROW : 0) - off, rh = on ? OPEN : ROW, cy = y + ROW / 2;
			Ui.Rect r = new Ui.Rect(left - 4, y + 1, right - left + 8, rh - 2);
			rows.add(r);
			if (y + rh < top - 4 || y > top + h + 4) continue;
			boolean hot = r.hit(mx, my) && sc.visible(mx, my) && colouring < 0;
			Ui.hoverFill(g, r.x(), r.y(), r.w(), r.h(), hot || on && keyboard ? 1 : 0);
			if (on) Ui.selectBar(g, left - 3, cy, 1);
			float a = w.visible() ? 1 : 0.5f;
			int rgb = Minimap.colour(w, c);
			Ui.diamond(g, left + 5, cy, 7.4f, Ui.alpha(a, rgb));
			if (!w.visible()) Ui.diamondRing(g, left + 5, cy, 7.4f, Ui.alpha(0xB0, Ui.fg()));
			boolean sameDim = w.dimension().equals(here);
			String dist = p == null || !sameDim ? "" : MapMath.distance(w.distance(p.getX(), p.getY(), p.getZ()));
			float nx = left + 16;
			// the dimension only where it tells something: another dimension than the one you are in
			String dim = sameDim ? (w.visible() ? "" : "Hidden")
				: Waypoints.dimensionName(w.dimension()) + (w.visible() ? "" : " · hidden");
			if (renaming == at) {
				float fw = Math.min(170, distEnd - nx - 10);
				Ui.glassShape(g, nx - 3, cy - 7, fw, 14, Ui.alpha(Ui.highContrast() ? 255 : 0xB0, Ui.glassFill()), Ui.focusColor());
				float ty = Ui.capTop(cy, Ui.TEXT_BODY);
				if (renameAll && !draft.isEmpty()) Ui.rect(g, nx, cy - 5.5f, Ui.width(draft, Ui.TITLE, Ui.TEXT_BODY) + 2, 11, Ui.alpha(0x70, Ui.accent()));
				Ui.text(g, draft, nx + 1, ty, Ui.TEXT_BODY, Ui.ink(), Ui.TITLE);
				if (!renameAll && (System.currentTimeMillis() / 530) % 2 == 0)
					Ui.rect(g, nx + 1 + Ui.width(draft.substring(0, Math.clamp(caret, 0, draft.length())), Ui.TITLE, Ui.TEXT_BODY) + 0.3f, cy - 5, 0.8f, 10, Ui.solid(Ui.accent()));
			} else {
				float dw = Ui.width(dim, Ui.STRONG, Ui.CAPTION), room = distEnd - nx - Ui.width(dist, Ui.STRONG, Ui.TEXT_BODY) - dw - 20;
				float nw = Ui.text(g, Ui.fitLabel(w.name(), Ui.TITLE, Ui.TEXT_BODY, room), nx, Ui.capTop(cy, Ui.TEXT_BODY), Ui.TEXT_BODY, on ? Ui.ink() : w.visible() ? Ui.ink() : Ui.dim(), Ui.TITLE);
				Ui.text(g, dim, nx + nw + 7, Ui.capTop(cy, Ui.CAPTION), Ui.CAPTION, Ui.dim(), Ui.STRONG);
			}
			if (!dist.isEmpty()) Ui.textRight(g, dist, distEnd, Ui.capTop(cy, Ui.TEXT_BODY), Ui.TEXT_BODY, w.visible() ? Ui.ink() : Ui.dim(), Ui.STRONG);
			if ((hot || on) && renaming < 0) actions(g, w, i, right, cy, sc);
			if (on) { // the unfolded line: where it is, and the other side of a portal
				float dy = y + ROW + 4;
				String coords = "X " + w.x() + "   Y " + w.y() + "   Z " + w.z();
				float cw = Ui.text(g, coords, nx, Ui.capTop(dy, Ui.CAPTION), Ui.CAPTION, Ui.dim(), Ui.STRONG);
				String other = other(w);
				if (other != null) Ui.text(g, other, nx + cw + 14, Ui.capTop(dy, Ui.CAPTION), Ui.CAPTION, Ui.dim(), Ui.STRONG);
			}
		}
		sc.end(g, Ui.surface());
		sheet.footerRule(g);
		backBox = sheet.back(g, mx, my);
		float end = right;
		addBox = world ? sheet.button(g, "Add here", end, true, false, mx, my, addBox != null && pressed(addBox)) : null;
		if (addBox != null) end = addBox.x() - 10;
		if (!idx.isEmpty()) sheet.footerNote(g, idx.size() + (idx.size() == 1 ? " waypoint" : " waypoints"), end);
		leave(g, cp);
		if (Waypoints.error() != null) {
			Ui.protect(g, left, sheet.y + sheet.h + 4, Ui.width(Waypoints.error(), Ui.STRONG, Ui.CAPTION), 7);
			Ui.text(g, Waypoints.error(), left, sheet.y + sheet.h + 4, Ui.CAPTION, Ui.dangerText(), Ui.STRONG);
		}
		if (colouring >= 0) colourPopover(g, c);
		if (!idx.isEmpty()) {
			Waypoint w = Waypoints.store().get(idx.get(selected));
			narrateFocus(w.name() + ", " + Waypoints.dimensionName(w.dimension()) + (w.visible() ? "" : ", hidden"));
		}
	}

	private static final int MenuMotion_UNDERLINE = dev.caspel.nocten.core.MenuMotion.UNDERLINE;

	/** "In the Nether: -26, 5" between the Overworld and the Nether only (spec 6.7). */
	private static String other(Waypoint w) {
		if ("minecraft:overworld".equals(w.dimension())) return "In the Nether: " + MapMath.toNether(w.x()) + ", " + MapMath.toNether(w.z());
		if ("minecraft:the_nether".equals(w.dimension())) return "In the Overworld: " + MapMath.toOverworld(w.x()) + ", " + MapMath.toOverworld(w.z());
		return null;
	}

	/** The hovered or focused row's actions, in the column every row keeps free for them. */
	private void actions(GuiGraphicsExtractor g, Waypoint w, int i, float right, float cy, Scroll sc) {
		actionRow = i;
		float x = right;
		deleteBox = action(g, "Delete", x, cy, true, sc);
		x = deleteBox.x() - 4;
		colourBox = new Ui.Rect(x - 12, cy - 6, 12, 12);
		boolean ch = colourBox.hit(mx, my) && sc.visible(mx, my) && colouring < 0;
		Ui.quietFill(g, colourBox, ch, pressed(colourBox));
		Ui.diamond(g, x - 6, cy, 6, Ui.solid(Minimap.colour(w, Ui.colors())));
		Ui.diamondRing(g, x - 6, cy, 6, Ui.alpha(0xA0, Ui.fg()));
		x = colourBox.x() - 4;
		renameBox = action(g, "Rename", x, cy, false, sc);
		x = renameBox.x() - 4;
		showBox = action(g, w.visible() ? "Hide" : "Show", x, cy, false, sc);
	}

	private Ui.Rect action(GuiGraphicsExtractor g, String label, float end, float cy, boolean danger, Scroll sc) {
		float w = Ui.width(label, Ui.STRONG, Ui.CAPTION);
		Ui.Rect b = new Ui.Rect(end - w - 6, cy - 6, w + 6, 12);
		boolean hot = b.hit(mx, my) && sc.visible(mx, my) && colouring < 0;
		Ui.quietFill(g, b, hot, pressed(b));
		Ui.text(g, label, end - w - 3, Ui.capTop(cy, Ui.CAPTION), Ui.CAPTION, danger ? Ui.dangerText() : hot ? Ui.ink() : Ui.link(), Ui.STRONG);
		return b;
	}

	/** No waypoints yet: how to make one, with the player's own key. */
	private void empty(GuiGraphicsExtractor g, float left, float right, float top, boolean world) {
		if (!world) {
			Ui.text(g, "Waypoints belong to a world.", left, Ui.capTop(top + 10, Ui.TEXT_BODY), Ui.TEXT_BODY, Ui.ink(), Ui.STRONG);
			Ui.text(g, "Open a world to see and edit its waypoints.", left, Ui.capTop(top + 24, Ui.CAPTION), Ui.CAPTION, Ui.dim(), Ui.STRONG);
			return;
		}
		Ui.text(g, "No waypoints in this world yet.", left, Ui.capTop(top + 10, Ui.TEXT_BODY), Ui.TEXT_BODY, Ui.ink(), Ui.STRONG);
		var k = NoctenClient.addWaypoint;
		float x = left, y = Ui.capTop(top + 25, Ui.CAPTION);
		if (k != null && !k.isUnbound()) {
			x += Ui.text(g, "Press", x, y, Ui.CAPTION, Ui.dim(), Ui.STRONG) + 4;
			String key = NexusController.keyName(k);
			Ui.keycap(g, x, y, key, null);
			x += Ui.keycapWidth(key) + 4;
			Ui.text(g, "in the world to mark where you stand.", x, y, Ui.CAPTION, Ui.dim(), Ui.STRONG);
		} else Ui.text(g, "Bind Add waypoint in Settings › Keys to mark where you stand.", x, y, Ui.CAPTION, Ui.dim(), Ui.STRONG);
		Ui.text(g, "Your last death is added here too.", left, Ui.capTop(top + 38, Ui.CAPTION), Ui.CAPTION, Ui.dim(), Ui.STRONG);
	}

	/** Six colour diamonds under the row's colour action; the current one ringed. */
	private void colourPopover(GuiGraphicsExtractor g, dev.caspel.nocten.core.Themes.Colors c) {
		if (colouring >= Waypoints.store().size()) { colouring = -1; return; }
		Waypoint w = Waypoints.store().get(colouring);
		int n = Waypoint.COLOURS;
		float pw = n * 16 + 8, ph = 30, x = Math.min(popX - pw / 2, sheet.right - pw), y = popY;
		float a = anim("colours", 1, Ui.DROPDOWN_MS, false);
		float prev = Fx.fade(a);
		Ui.popover(g, x, y - (1 - a) * (Fx.travel() ? 4 : 0), pw, ph);
		for (int i = 0; i < n; i++) {
			float cx = x + 12 + i * 16, cy = y + 11;
			swatches[i] = new Ui.Rect(cx - 7, cy - 7, 14, 14);
			boolean hot = swatches[i].hit(mx, my);
			if (hot) Ui.hoverFill(g, swatches[i].x(), swatches[i].y(), 14, 14, 1);
			Ui.diamond(g, cx, cy, 8, Ui.solid(Minimap.colour(w.withColour(i), c)));
			if (i == w.colour()) Ui.diamondRing(g, cx, cy, 12, Ui.solid(Ui.focusColor()));
		}
		String name = MapShade.COLOUR_NAMES[w.colour()];
		for (int i = 0; i < n; i++) if (swatches[i].hit(mx, my)) name = MapShade.COLOUR_NAMES[i];
		Ui.textCenter(g, name, x + pw / 2, y + 20, Ui.CAPTION, Ui.dim(), Ui.STRONG);
		Fx.restore(prev);
	}

	private void change(int i, Waypoint w) {
		Waypoints.store().set(i, w);
		Waypoints.save();
	}

	private void delete(int at) {
		Waypoint w = Waypoints.store().remove(at);
		Waypoints.save();
		orderSize = -1;
		Fx.sound(Fx.Sound.OFF);
		toast("Deleted " + w.name(), () -> { if (Waypoints.store().insert(at, w)) { Waypoints.save(); orderSize = -1; } });
	}

	private void startRename(int at) {
		renaming = at;
		draft = Waypoints.store().get(at).name();
		caret = draft.length();
		renameAll = true;
		Fx.sound(Fx.Sound.CLICK);
	}

	/** "Add here": a waypoint where you stand, named like the B key names it, then renamed in place. */
	private void addHere() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null) return;
		String world = Waypoints.world();
		var pos = mc.player.blockPosition();
		Waypoint w = new Waypoint(world, Waypoints.dimension(mc.level), pos.getX(), pos.getY(), pos.getZ(), Waypoints.store().nextColour(world), true, false,
			Waypoints.store().nextName(world));
		if (!Waypoints.add(w)) { toast("The waypoint list is full", null); return; }
		orderSize = -1;
		List<Integer> idx = list();
		int at = Waypoints.store().size() - 1;
		selected = Math.max(0, idx.indexOf(at));
		startRename(at);
	}

	@Override
	protected boolean key(int key, int mods) {
		if (renaming >= 0) return renameKey(key, mods);
		if (colouring >= 0) {
			if (key == 256) { colouring = -1; return true; }
			if (key == 263 || key == 262) { change(colouring, Waypoints.store().get(colouring).withColour(Waypoints.store().get(colouring).colour() + (key == 262 ? 1 : -1))); return true; }
			if (activate(key)) { colouring = -1; return true; }
			return true;
		}
		List<Integer> idx = list();
		if (ctrl(mods) && key == 'Z') { undoToast(); return true; }
		if (idx.isEmpty()) return false;
		if (key >= 266 && key <= 267) { // a page of rows, the focus following
			int page = Math.max(1, (int) (scrollArea("waypoints").view().h() / ROW) - 1);
			scrollArea("waypoints").key(key, Fx.millis());
			selected = Math.clamp(selected + (key == 267 ? page : -page), 0, idx.size() - 1);
			return true;
		}
		int at = idx.get(selected);
		Waypoint w = Waypoints.store().get(at);
		switch (key) {
			case 265 -> selected = Math.floorMod(selected - 1, idx.size());
			case 264 -> selected = Math.floorMod(selected + 1, idx.size());
			case 268 -> selected = 0;
			case 269 -> selected = idx.size() - 1;
			case 257, 335, 32 -> { change(at, w.withVisible(!w.visible())); Fx.sound(w.visible() ? Fx.Sound.OFF : Fx.Sound.ON); }
			case 263, 262 -> { change(at, w.withColour(w.colour() + (key == 262 ? 1 : -1))); Fx.sound(Fx.Sound.TICK); }
			case 'R' -> { startRename(at); swallowR = true; }
			case 261 -> delete(at);
			default -> { return false; }
		}
		keyboard = true;
		return true;
	}

	private boolean renameKey(int key, int mods) {
		swallowR = false;
		if (renameAll && (key == 259 || key == 261)) { draft = ""; caret = 0; renameAll = false; return true; }
		if (key == 263 || key == 262 || key == 268 || key == 269) renameAll = false;
		switch (key) {
			case 257, 335 -> commitRename();
			case 256 -> renaming = -1;
			case 263 -> caret = Math.max(0, caret - 1);
			case 262 -> caret = Math.min(draft.length(), caret + 1);
			case 268 -> caret = 0;
			case 269 -> caret = draft.length();
			case 259 -> { if (caret > 0) { draft = draft.substring(0, caret - 1) + draft.substring(caret); caret--; } }
			case 261 -> { if (caret < draft.length()) draft = draft.substring(0, caret) + draft.substring(caret + 1); }
			default -> {
				if (ctrl(mods) && key == 'A') { renameAll = true; return true; }
				return true; // letters arrive as typed characters
			}
		}
		return true;
	}

	private void commitRename() {
		if (renaming >= 0 && renaming < Waypoints.store().size() && !draft.isBlank()) change(renaming, Waypoints.store().get(renaming).withName(draft));
		renaming = -1;
		orderSize = -1;
		Fx.sound(Fx.Sound.APPLY);
	}

	@Override
	protected boolean typed(String s) {
		if (renaming < 0) return false;
		if (swallowR && s.equalsIgnoreCase("r")) { swallowR = false; return true; }
		swallowR = false;
		s = s.replaceAll("\\p{Cntrl}", "");
		if (renameAll) { draft = ""; caret = 0; renameAll = false; }
		String next = draft.substring(0, caret) + s + draft.substring(caret);
		if (next.codePointCount(0, next.length()) > Waypoint.NAME_MAX) return true;
		draft = next;
		caret += s.length();
		return true;
	}

	@Override
	protected boolean click(double x, double y, int button) {
		if (button != LEFT) return false;
		if (colouring >= 0) {
			for (int i = 0; i < swatches.length; i++) if (swatches[i] != null && swatches[i].hit(x, y)) { change(colouring, Waypoints.store().get(colouring).withColour(i)); Fx.sound(Fx.Sound.TICK); break; }
			colouring = -1;
			return true;
		}
		if (renaming >= 0) commitRename();
		if (backBox != null && backBox.hit(x, y)) { onClose(); return true; }
		if (addBox != null && addBox.hit(x, y)) { addHere(); return true; }
		for (int i = 0; i < sortBoxes.length; i++) if (sortBoxes[i].hit(x, y)) { sort = i; orderSort = -1; Fx.sound(Fx.Sound.CLICK); return true; }
		List<Integer> idx = list();
		Scroll sc = scrollArea("waypoints");
		if (actionRow >= 0 && actionRow < idx.size() && sc.visible(x, y)) {
			int at = idx.get(actionRow);
			Waypoint w = Waypoints.store().get(at);
			if (showBox != null && showBox.hit(x, y)) { selected = actionRow; change(at, w.withVisible(!w.visible())); Fx.sound(w.visible() ? Fx.Sound.OFF : Fx.Sound.ON); return true; }
			if (renameBox != null && renameBox.hit(x, y)) { selected = actionRow; startRename(at); return true; }
			if (colourBox != null && colourBox.hit(x, y)) { selected = actionRow; colouring = at; popX = colourBox.x() + 6; popY = colourBox.y() + 15; return true; }
			if (deleteBox != null && deleteBox.hit(x, y)) { delete(at); return true; }
		}
		for (int i = 0; i < rows.size(); i++) {
			if (!rows.get(i).hit(x, y) || !sc.visible(x, y)) continue;
			if (doubleClicked && i == selected) startRename(idx.get(i));
			selected = i;
			return true;
		}
		return false;
	}

	@Override
	public void onClose() {
		if (colouring >= 0) { colouring = -1; return; }
		if (renaming >= 0) { renaming = -1; return; }
		super.onClose();
	}
}
