package dev.caspel.nocten.fabric;

import dev.caspel.nocten.core.MapShade;
import dev.caspel.nocten.core.Waypoint;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * The tiny prompt the waypoint key opens: a name field with the suggested name already selected (type to replace it),
 * the six colours under it, the position, and the three keys that matter. Enter saves, Esc cancels, Tab or Up / Down
 * changes the colour. It sits next to the minimap, the world stays sharp and the game keeps running behind it.
 */
public final class WaypointPrompt extends Canvas {
	/** The prompt sits beside the minimap, so the HUD's top widgets stay. */
	@Override
	boolean hudChrome() { return true; }

	private final int x, y, z;
	private final String dimension, world;
	private String name;
	private int colour, caret;
	private boolean all = true;
	private final Ui.Rect[] swatches = new Ui.Rect[Waypoint.COLOURS];
	private Ui.Rect saveBox;

	WaypointPrompt(int x, int y, int z, String dimension, String world, String suggested, int colour) {
		super("New waypoint", null);
		this.x = x; this.y = y; this.z = z;
		this.dimension = dimension;
		this.world = world;
		this.name = suggested;
		this.colour = colour;
		this.caret = suggested.length();
	}

	@Override
	protected boolean blurWorld() { return false; }

	@Override
	protected boolean crispHud() { return false; }

	/** Test hooks: the name being typed, and the colour chosen. */
	public String name() { return name; }
	public int colour() { return colour; }

	private static final float CW = 168, CH = 62;

	@Override
	protected void paint(GuiGraphicsExtractor g) {
		var c = Ui.colors();
		boolean full = Waypoints.store().full();
		// under the minimap, right-aligned with it, when it is there (beside it, the panel cut the compass's SW label);
		// else in the top right, under the compass's height
		boolean map = Minimap.lastX > 0 && NoctenState.settings().active().features().map().shown();
		var o = NoctenState.offsets().get("minimap");
		float px = map ? Minimap.lastX + (float) Minimap.D - CW + (float) o.dx() : W - CW - 12;
		px = Math.clamp(px, 8, W - CW - 8);
		float py = map ? Minimap.lastY + (float) o.dy() + (float) Minimap.D + 12 : 44;
		py = Math.clamp(py, 8, H - CH - 8);
		Ui.panel(g, px, py, CW, CH);
		int rgb = MapShade.waypointColour(colour, c);
		// the waypoint as it will look: its diamond, then the name field
		if (Fx.lights()) Fx.glowDiamond(g, px + 12, py + 14, 26, Ui.alpha(0.35f, rgb));
		Ui.diamond(g, px + 12, py + 14, 11, Ui.alpha(Ui.shade(0.8f), c.shadow()));
		Ui.diamond(g, px + 12, py + 14, 9, Ui.solid(rgb));
		float fx = px + 22, fw = CW - 30, fy = py + 7;
		Ui.glassShape(g, fx, fy, fw, 14, Ui.light() ? Ui.alpha(Ui.highContrast() ? 0xFF : 0xF0, Ui.ground()) : Ui.alpha(Ui.highContrast() ? 0xF0 : 0x90, Ui.mix(c.background(), c.deep(), 0.4f)), Ui.alpha(0xB0, c.selection()));
		float tx = fx + 5, ty = fy + 3.2f, tw = Ui.width(name, Ui.STRONG, Ui.BODY);
		if (all && !name.isEmpty()) Ui.rect(g, tx - 1, ty - 1.4f, tw + 2, 10.5f, Ui.alpha(0x70, c.structure()));
		Ui.text(g, name, tx, ty, Ui.BODY, Ui.WHITE, Ui.STRONG);
		if (!all && (System.currentTimeMillis() / 530) % 2 == 0)
			Ui.rect(g, tx + Ui.width(name.substring(0, Math.clamp(caret, 0, name.length())), Ui.STRONG, Ui.BODY) + 0.3f, ty - 1, 0.8f, 9.6f, Ui.solid(c.structure()));
		// the six colours
		float sy = py + 30;
		for (int i = 0; i < Waypoint.COLOURS; i++) {
			float sx = px + 12 + i * 13;
			int sc = MapShade.waypointColour(i, c);
			boolean on = i == colour;
			float s = anim("sw" + i, on ? 1 : 0, Ui.TOGGLE_MS, true);
			Ui.diamond(g, sx, sy, 9 + 2 * s, Ui.alpha(Ui.shade(0.7f), c.shadow()));
			Ui.diamond(g, sx, sy, 7 + 2 * s, Ui.solid(sc));
			if (on) Ui.diamondRing(g, sx, sy, 13, Ui.WHITE);
			swatches[i] = new Ui.Rect(sx - 6, sy - 6, 12, 12);
		}
		String where = x + "  " + y + "  " + z;
		Ui.textRight(g, where, px + CW - 8, sy - 3.6f, Ui.SMALL, Ui.dim(), Ui.STRONG);
		// keys, or why it cannot be saved
		float ky = py + CH - 14;
		if (full) Ui.text(g, "200 waypoints is the limit. Delete one in Waypoints.", px + 8, ky, Ui.SMALL, Ui.solid(c.dangerText()), Ui.STRONG);
		else {
			float kx = Ui.keycap(g, px + 8, ky, "Enter", "save");
			kx = Ui.keycap(g, kx, ky, "Tab", "colour");
			Ui.keycap(g, kx, ky, "Esc", "cancel");
		}
		saveBox = new Ui.Rect(px + 6, ky - 3, 40, 12);
		narrateFocus("New waypoint, " + name + ", " + MapShade.COLOUR_NAMES[colour]);
	}

	private void save() {
		Minecraft mc = Minecraft.getInstance();
		if (Waypoints.add(new Waypoint(world, dimension, x, y, z, colour, true, false, name))) {
			Fx.sound(Fx.Sound.APPLY);
			HudBridge.show(mc, null);
		}
	}

	private void edit(String next, int at) {
		if (next.codePointCount(0, next.length()) > Waypoint.NAME_MAX) return;
		name = next;
		caret = Math.clamp(at, 0, name.length());
		all = false;
	}

	@Override
	protected boolean key(int key, int mods) {
		switch (key) {
			case 257, 335 -> save();
			case 258 -> { colour = Math.floorMod(colour + (shift(mods) ? -1 : 1), Waypoint.COLOURS); Fx.sound(Fx.Sound.TICK); }
			case 265 -> { colour = Math.floorMod(colour - 1, Waypoint.COLOURS); Fx.sound(Fx.Sound.TICK); }
			case 264 -> { colour = Math.floorMod(colour + 1, Waypoint.COLOURS); Fx.sound(Fx.Sound.TICK); }
			case 263 -> { caret = all ? 0 : Math.max(0, caret - 1); all = false; }
			case 262 -> { caret = all ? name.length() : Math.min(name.length(), caret + 1); all = false; }
			case 268 -> { caret = 0; all = false; }
			case 269 -> { caret = name.length(); all = false; }
			case 259 -> {
				if (all) edit("", 0);
				else if (caret > 0) edit(name.substring(0, caret - 1) + name.substring(caret), caret - 1);
			}
			case 261 -> {
				if (all) edit("", 0);
				else if (caret < name.length()) edit(name.substring(0, caret) + name.substring(caret + 1), caret);
			}
			case 256 -> onClose();
			default -> {
				if (ctrl(mods) && key == 'A') { all = true; return true; }
				if (ctrl(mods) && key == 'V') { typed(Minecraft.getInstance().keyboardHandler.getClipboard()); return true; }
				return false;
			}
		}
		return true;
	}

	@Override
	protected boolean typed(String s) {
		s = s.replaceAll("\\p{Cntrl}", "");
		if (s.isEmpty()) return true;
		if (all) edit(s, s.length());
		else edit(name.substring(0, caret) + s + name.substring(caret), caret + s.length());
		return true;
	}

	@Override
	protected boolean click(double mx, double my, int button) {
		for (int i = 0; i < swatches.length; i++) if (swatches[i] != null && swatches[i].hit(mx, my)) { colour = i; Fx.sound(Fx.Sound.CLICK); return true; }
		if (saveBox != null && saveBox.hit(mx, my)) { save(); return true; }
		return false;
	}
}
