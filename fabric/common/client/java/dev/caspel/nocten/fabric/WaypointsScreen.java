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
	private int selected, scroll;
	private int renaming = -1, caret;
	private String draft = "";
	/** Renaming starts with the whole name selected (typing replaces it); the R that started it is not typed. */
	private boolean renameAll, swallowR;
	private double bandY = -1, bandV;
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
		float left = Math.max(16, W / 2 - COL / 2 - 40), right = left + COL;
		float tw = Ui.text(g, "Waypoints", left, 30, Ui.H1, Ui.WHITE, Ui.TITLE);
		String sub = idx.isEmpty() ? "None in this world yet" : idx.size() + (idx.size() == 1 ? " waypoint in this world" : " waypoints in this world");
		Ui.text(g, sub, left + tw + 10, 32.4f, Ui.BODY, Ui.dim(), Ui.STRONG);
		Ui.textRight(g, "Kept on this computer only", right, 32.4f, Ui.BODY, Ui.dim(), Ui.STRONG);
		Ui.hairline(g, left, 48, COL);
		rows.clear();
		if (idx.isEmpty()) {
			String key = NoctenClient.addWaypoint == null || NoctenClient.addWaypoint.isUnbound() ? "the Add a waypoint key"
				: NoctenClient.addWaypoint.getTranslatedKeyMessage().getString();
			Ui.paragraph(g, "Press " + key + " in the world to mark where you stand. Your last death is kept here too.",
				left + 8, TOP, Ui.BODY, COL - 16, 10.5f, Ui.dim(), Ui.STRONG);
		}
		int visible = Math.min(9, (int) ((H - TOP - 150) / ROW_H)); // the list, its details and keys stay above the hotbar
		if (selected < scroll) scroll = selected;
		if (selected >= scroll + visible) scroll = selected - visible + 1;
		scroll = Math.clamp(scroll, 0, Math.max(0, idx.size() - visible));
		if (!idx.isEmpty()) {
			float target = TOP + (selected - scroll) * ROW_H;
			if (bandY < 0) bandY = target;
			double[] sp = spring(bandY, bandV, target, 34, dt);
			bandY = sp[0];
			bandV = sp[1];
			if (Fx.lights()) Fx.glow(g, left + 30, (float) bandY, 120, 32, Ui.alpha(0.16f, c.structure()));
			Ui.glassShape(g, left, (float) bandY - ROW_H / 2 + 1, COL, ROW_H - 2, Ui.alpha(Ui.highContrast() ? 0.3f : 0.12f, c.selection()),
				Ui.alpha(Ui.highContrast() ? 0x90 : 0x22, 0xFFFFFF));
			Ui.rect(g, left, (float) bandY - ROW_H / 2 + 5, 1.6f, ROW_H - 10, Ui.solid(c.structure()));
		}
		var p = mc.player;
		for (int i = scroll; i < Math.min(idx.size(), scroll + visible); i++) {
			Waypoint w = Waypoints.store().get(idx.get(i));
			float cy = TOP + (i - scroll) * ROW_H;
			boolean on = i == selected;
			float a = w.visible() ? 1 : 0.5f;
			int rgb = Minimap.colour(w, c);
			Ui.diamond(g, left + 10, cy, 9.4f, Ui.alpha(Ui.shade(0.7f) * a, c.shadow()));
			Ui.diamond(g, left + 10, cy, 7.4f, Ui.alpha(a, rgb));
			if (!w.visible()) Ui.diamond(g, left + 10, cy, 4, Ui.alpha(0.9f, c.shadow()));
			float nx = left + 20;
			if (i == renaming) {
				float fw = 150;
				Ui.glassShape(g, nx - 3, cy - 7, fw, 14, Ui.alpha(0x90, Ui.mix(c.background(), c.deep(), 0.4f)), Ui.alpha(0xB0, c.selection()));
				if (renameAll && !draft.isEmpty()) Ui.rect(g, nx, cy - 5.8f, Ui.width(draft, Ui.STRONG, 1f) + 2, 11.5f, Ui.alpha(0x70, c.structure()));
				Ui.text(g, draft, nx + 1, cy - 4.6f, 1f, Ui.WHITE, Ui.STRONG);
				if (!renameAll && (System.currentTimeMillis() / 530) % 2 == 0)
					Ui.rect(g, nx + 1 + Ui.width(draft.substring(0, Math.clamp(caret, 0, draft.length())), Ui.STRONG, 1f) + 0.3f, cy - 5.6f, 0.8f, 10.5f, Ui.solid(c.structure()));
			} else {
				float nw = Ui.text(g, w.name(), nx, cy - 4.6f, 1f, Ui.alpha(a, 0xFFFFFF), Ui.STRONG);
				String tag = Waypoints.dimensionName(w.dimension()) + (w.visible() ? "" : " · hidden");
				Ui.text(g, tag, nx + nw + 7, cy - 3.4f, Ui.SMALL, Ui.faint(), Ui.STRONG);
			}
			String dist = p == null ? "" : !w.dimension().equals(Waypoints.dimension(mc.level)) ? "other dimension" : MapMath.distance(w.distance(p.getX(), p.getY(), p.getZ()));
			Ui.textRight(g, dist, right - 8, cy - 4.4f, 1f, on ? Ui.link() : Ui.alpha(a, 0xFFFFFF), Ui.STRONG);
			Ui.Rect r = new Ui.Rect(left, cy - ROW_H / 2 + 1, COL, ROW_H - 2);
			rows.add(r);
			ring(g, "row" + i, r, on && keyboard);
		}
		if (scroll > 0) Ui.textCenter(g, "↑ " + scroll + " more", left + COL / 2, TOP - 16, Ui.SMALL, Ui.faint(), Ui.STRONG);
		int below = idx.size() - scroll - visible;
		if (below > 0) Ui.textCenter(g, "↓ " + below + " more", left + COL / 2, TOP + visible * ROW_H - 6, Ui.SMALL, Ui.faint(), Ui.STRONG);
		// the focused waypoint: where it is, and the other side of a portal
		float dy = TOP + Math.min(Math.max(1, idx.size()), visible) * ROW_H + 4;
		Ui.hairline(g, left, dy, COL);
		if (!idx.isEmpty()) {
			Waypoint w = Waypoints.store().get(idx.get(selected));
			float x = left + Ui.text(g, w.x() + "  " + w.y() + "  " + w.z(), left, dy + 8, 1f, Ui.WHITE, Ui.STRONG) + 10;
			String other = Waypoints.otherSide(w.dimension(), w.x(), w.z());
			if (other != null) Ui.text(g, other + " (×8)", x, dy + 8, Ui.BODY, Ui.dim(), Ui.STRONG);
			Ui.textRight(g, MapShade.COLOUR_NAMES[w.colour()], right - 8, dy + 8, Ui.BODY, Ui.dim(), Ui.STRONG);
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
		float bw = Ui.text(g, "Back", left, by, Ui.BODY, Ui.dim(), Ui.STRONG);
		Ui.text(g, "Esc", left + bw + 5, by, Ui.BODY, Ui.link(), Ui.STRONG);
		backBox = new Ui.Rect(left - 2, by - 3, 40, 14);
		if (Waypoints.error() != null) {
			Ui.protect(g, left, by + 16, Ui.width(Waypoints.error(), Ui.STRONG, Ui.SMALL), 7);
			Ui.text(g, Waypoints.error(), left, by + 16, Ui.SMALL, Ui.solid(c.dangerText()), Ui.STRONG);
		}
		if (!idx.isEmpty()) {
			Waypoint w = Waypoints.store().get(idx.get(selected));
			narrateFocus(w.name() + ", " + Waypoints.dimensionName(w.dimension()) + (w.visible() ? "" : ", hidden"));
		}
	}

	@Override
	protected float[] toastAnchor() { return new float[] {W / 2, 232}; }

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
		for (int i = 0; i < rows.size(); i++) {
			if (!rows.get(i).hit(x, y)) continue;
			int was = selected;
			selected = scroll + i;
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
