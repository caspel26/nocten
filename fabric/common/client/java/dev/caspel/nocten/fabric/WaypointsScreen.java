package dev.caspel.nocten.fabric;

import dev.caspel.nocten.core.MapMath;
import dev.caspel.nocten.core.MapShade;
import dev.caspel.nocten.core.Waypoint;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

/**
 * Waypoints (from the Hub): the waypoints of this world as a short list in the Settings language: a colour diamond,
 * the name, the dimension and the distance. Up / Down move, Enter shows or hides, R renames in place, Left / Right
 * change the colour, Delete removes with an Undo toast (Ctrl+Z). The focused waypoint's coordinates and the other
 * side of a Nether portal (x8) are written under the list. Kept on this computer only.
 */
public final class WaypointsScreen extends Canvas {
	private static final float COL = 300, ROW_H = 20, TOP = 64;
	private int selected;
	private int renaming = -1, caret;
	private String draft = "";
	/** Renaming starts with the whole name selected (typing replaces it); the R that started it is not typed. */
	private boolean renameAll, swallowR;
	private final java.util.List<Ui.Rect> rows = new java.util.ArrayList<>();
	private Ui.Rect backBox;

	public WaypointsScreen(Screen parent) { super("Nocten Waypoints", parent); }

	@Override
	boolean hudChrome() { return false; }

	/** Store indices of this world's waypoints, in the order they were made. */
	private static List<Integer> list() { return Waypoints.store().inWorld(Waypoints.world()); }

	/** Test hooks. */
	public int selected() { return selected; }
	public boolean renaming() { return renaming >= 0; }
	public int size() { return list().size(); }

	@Override
	protected void backdrop(GuiGraphicsExtractor g) { Ui.veil(g, W, H, Ui.veilAlpha()); }

	@Override
	protected void paint(GuiGraphicsExtractor g) {
		if (!backdropDrawn) backdrop(g);
		backdropDrawn = false;
		var c = Ui.colors();
		Minecraft mc = Minecraft.getInstance();
		List<Integer> idx = list();
		selected = Math.clamp(selected, 0, Math.max(0, idx.size() - 1));
		float left = Math.max(24, (W - COL) / 2), right = left + COL;
		// the list takes what the window leaves between the header and the details, keys and Back under it
		float space = Math.max(ROW_H * 2, Math.min(H - 8, 376) - TOP - 90);
		float listH = Math.min(Math.max(1, idx.size()) * ROW_H, space - space % ROW_H);
		float bottom = TOP - ROW_H / 2 + listH + 80;
		float hp = enterGroup(g, GROUP_HEADER);
		Ui.page(g, "Waypoints", left, right, bottom);
		String sub = idx.isEmpty() ? "None in this world yet" : idx.size() + (idx.size() == 1 ? " waypoint in this world" : " waypoints in this world");
		Ui.text(g, sub, left, 39, Ui.BODY, Ui.dim(), Ui.STRONG);
		Ui.textRight(g, "Kept on this computer only", right, 39, Ui.BODY, Ui.dim(), Ui.STRONG);
		leave(g, hp);
		float cp = enterGroup(g, GROUP_CONTENT);
		rows.clear();
		if (idx.isEmpty()) {
			String key = NoctenClient.addWaypoint == null || NoctenClient.addWaypoint.isUnbound() ? "the Add a waypoint key"
				: NoctenClient.addWaypoint.getTranslatedKeyMessage().getString();
			Ui.paragraph(g, "Press " + key + " in the world to mark where you stand. Your last death is kept here too.",
				left + 8, TOP - 4, Ui.BODY, COL - 16, 10.5f, Ui.dim(), Ui.STRONG);
		}
		Scroll sc = scrollArea("waypoints");
		if (keyboard) sc.reveal(selected * ROW_H, (selected + 1) * ROW_H);
		float off = sc.begin(this, g, left, TOP - ROW_H / 2, COL, listH, idx.size() * ROW_H, ROW_H);
		var p = mc.player;
		for (int i = 0; i < idx.size(); i++) {
			Waypoint w = Waypoints.store().get(idx.get(i));
			float cy = TOP + i * ROW_H - off;
			boolean on = i == selected;
			Ui.Rect r = new Ui.Rect(left, cy - ROW_H / 2 + 1, COL, ROW_H - 2);
			rows.add(r);
			if (cy < TOP - ROW_H * 1.5f || cy > TOP + listH + ROW_H) continue;
			boolean hot = r.hit(mx, my) && sc.visible(mx, my);
			Ui.hoverFill(g, r.x(), r.y(), r.w(), r.h(), on && keyboard || hot ? 1 : 0);
			if (on) Ui.selectBar(g, left + 1, cy, 1);
			float a = w.visible() ? 1 : 0.5f;
			int rgb = Minimap.colour(w, c);
			Ui.diamond(g, left + 10, cy, 9.4f, Ui.alpha(Ui.shade(0.7f) * a, c.shadow()));
			Ui.diamond(g, left + 10, cy, 7.4f, Ui.alpha(a, rgb));
			if (!w.visible()) Ui.diamond(g, left + 10, cy, 4, Ui.alpha(0.9f, c.shadow()));
			String dist = p == null ? "" : !w.dimension().equals(Waypoints.dimension(mc.level)) ? "other dimension" : MapMath.distance(w.distance(p.getX(), p.getY(), p.getZ()));
			float nx = left + 20;
			if (i == renaming) {
				float fw = 150;
				Ui.glassShape(g, nx - 3, cy - 7, fw, 14, Ui.alpha(Ui.highContrast() ? 255 : 0x90, Ui.glassFill()), Ui.focusColor());
				if (renameAll && !draft.isEmpty()) Ui.rect(g, nx, cy - 5.8f, Ui.width(draft, Ui.STRONG, 1f) + 2, 11.5f, Ui.alpha(0x70, Ui.thread()));
				Ui.text(g, draft, nx + 1, cy - 4.6f, 1f, Ui.WHITE, Ui.STRONG);
				if (!renameAll && (System.currentTimeMillis() / 530) % 2 == 0)
					Ui.rect(g, nx + 1 + Ui.width(draft.substring(0, Math.clamp(caret, 0, draft.length())), Ui.STRONG, 1f) + 0.3f, cy - 5.6f, 0.8f, 10.5f, Ui.solid(Ui.thread()));
			} else {
				String tag = Waypoints.dimensionName(w.dimension()) + (w.visible() ? "" : " · hidden");
				float room = right - nx - 2 * Ui.PAD - Ui.width(dist, Ui.STRONG) - Ui.width(tag, Ui.STRONG, Ui.SMALL) - 7;
				String name = Ui.fitLabel(w.name(), Ui.STRONG, 1f, room);
				float nw = Ui.text(g, name, nx, cy - 4.6f, 1f, w.visible() ? Ui.WHITE : Ui.dim(), Ui.STRONG);
				Ui.text(g, tag, nx + nw + 7, cy - 3.4f, Ui.SMALL, Ui.faint(), Ui.STRONG);
			}
			Ui.textRight(g, dist, right - 8, cy - 4.4f, 1f, on ? Ui.link() : w.visible() ? Ui.ink() : Ui.dim(), Ui.STRONG);
		}
		sc.end(g, Ui.surface());
		// the focused waypoint: where it is, and the other side of a portal
		float dy = TOP - ROW_H / 2 + listH + 4;
		Ui.hairline(g, left, dy, COL);
		if (!idx.isEmpty()) {
			Waypoint w = Waypoints.store().get(idx.get(selected));
			float x = left + Ui.text(g, w.x() + "  " + w.y() + "  " + w.z(), left, dy + 8, 1f, Ui.WHITE, Ui.STRONG) + 10;
			String other = Waypoints.otherSide(w.dimension(), w.x(), w.z());
			if (other != null) Ui.text(g, other + " (×8)", x, dy + 8, Ui.BODY, Ui.dim(), Ui.STRONG);
			// "Colour · Sky", after a swatch of it: a bare colour name read as a stray word
			String cl = "Colour · " + MapShade.COLOUR_NAMES[w.colour()];
			float cw = Ui.width(cl, Ui.STRONG, Ui.BODY);
			Ui.textRight(g, cl, right - 8, dy + 8, Ui.BODY, Ui.dim(), Ui.STRONG);
			Ui.diamond(g, right - 8 - cw - 6, dy + 11.6f, 5, Ui.solid(Minimap.colour(w, c)));
		}
		// keys, under the list (clear of the HUD's hotbar), then Back
		float ky = dy + 30;
		if (renaming >= 0) {
			float kx = Ui.keycap(g, left, ky, "Enter", "save name");
			Ui.keycap(g, kx, ky, "Esc", "keep the old name");
		} else {
			float kx = Ui.keycap(g, left, ky, "Enter", "show / hide");
			kx = Ui.keycap(g, kx, ky, "R", "rename");
			kx = Ui.keycap(g, kx, ky, "← →", "colour");
			Ui.keycap(g, kx, ky, "Del", "delete");
		}
		float by = ky + 18;
		backBox = Ui.backLink(g, left, by, mx, my);
		leave(g, cp);
		if (Waypoints.error() != null) {
			Ui.protect(g, left, by + 16, Ui.width(Waypoints.error(), Ui.STRONG, Ui.SMALL), 7);
			Ui.text(g, Waypoints.error(), left, by + 16, Ui.SMALL, Ui.solid(c.dangerText()), Ui.STRONG);
		}
		if (!idx.isEmpty()) {
			Waypoint w = Waypoints.store().get(idx.get(selected));
			narrateFocus(w.name() + ", " + Waypoints.dimensionName(w.dimension()) + (w.visible() ? "" : ", hidden"));
		}
	}

	private void change(int i, Waypoint w) {
		Waypoints.store().set(i, w);
		Waypoints.save();
	}

	private void delete() {
		List<Integer> idx = list();
		if (idx.isEmpty()) return;
		int at = idx.get(selected);
		Waypoint w = Waypoints.store().remove(at);
		Waypoints.save();
		Fx.sound(Fx.Sound.OFF);
		toast("Deleted " + w.name(), () -> { if (Waypoints.store().insert(at, w)) Waypoints.save(); });
	}

	@Override
	protected boolean key(int key, int mods) {
		List<Integer> idx = list();
		if (renaming >= 0) return renameKey(key, mods);
		if (ctrl(mods) && key == 'Z') { undoToast(); return true; }
		if (idx.isEmpty()) return false;
		if (key >= 266 && key <= 267) { // a page of rows, the focus following
			int page = Math.max(1, (int) (scrollArea("waypoints").view().h() / ROW_H) - 1);
			scrollArea("waypoints").key(key, Fx.millis());
			selected = Math.clamp(selected + (key == 267 ? page : -page), 0, idx.size() - 1);
			return true;
		}
		int at = idx.get(selected);
		Waypoint w = Waypoints.store().get(at);
		switch (key) {
			case 265 -> { selected = Math.floorMod(selected - 1, idx.size()); Fx.sound(Fx.Sound.HOVER); }
			case 264 -> { selected = Math.floorMod(selected + 1, idx.size()); Fx.sound(Fx.Sound.HOVER); }
			case 268 -> selected = 0;
			case 269 -> selected = idx.size() - 1;
			case 257, 335, 32 -> { change(at, w.withVisible(!w.visible())); Fx.sound(w.visible() ? Fx.Sound.OFF : Fx.Sound.ON); }
			case 263, 262 -> { change(at, w.withColour(w.colour() + (key == 262 ? 1 : -1))); Fx.sound(Fx.Sound.TICK); }
			case 'R' -> { renaming = at; draft = w.name(); caret = draft.length(); renameAll = true; swallowR = true; Fx.sound(Fx.Sound.CLICK); }
			case 261 -> delete();
			default -> { return false; }
		}
		return true;
	}

	private boolean renameKey(int key, int mods) {
		swallowR = false;
		if (renameAll && (key == 259 || key == 261)) { draft = ""; caret = 0; renameAll = false; return true; }
		if (key == 263 || key == 262 || key == 268 || key == 269) renameAll = false;
		switch (key) {
			case 257, 335 -> {
				if (renaming < Waypoints.store().size()) change(renaming, Waypoints.store().get(renaming).withName(draft));
				renaming = -1;
				Fx.sound(Fx.Sound.APPLY);
			}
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
		if (backBox != null && backBox.hit(x, y)) { onClose(); return true; }
		Scroll sc = scrollArea("waypoints");
		for (int i = 0; i < rows.size(); i++) {
			if (!rows.get(i).hit(x, y) || !sc.visible(x, y)) continue;
			int was = selected;
			selected = i;
			if (was == selected && renaming < 0) { // a second click on the focused row shows or hides it
				int at = list().get(selected);
				Waypoint w = Waypoints.store().get(at);
				change(at, w.withVisible(!w.visible()));
			}
			return true;
		}
		return false;
	}

	@Override
	public void onClose() {
		if (renaming >= 0) { renaming = -1; return; }
		super.onClose();
	}
}
