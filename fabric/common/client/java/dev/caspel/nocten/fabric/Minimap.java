package dev.caspel.nocten.fabric;

import dev.caspel.nocten.core.EffectPills;
import dev.caspel.nocten.core.MapMath;
import dev.caspel.nocten.core.MapOptions;
import dev.caspel.nocten.core.MapShade;
import dev.caspel.nocten.core.Themes;
import dev.caspel.nocten.core.Waypoint;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;

/**
 * The minimap (Settings > Map > Minimap): a 68-gu circle or rounded square in the top right, under the effect pills,
 * movable in HUD Studio. Soft glass with a thin ring in the theme's structure colour, the ground the client has
 * loaded ({@link MapTerrain}), a diamond for north on the ring, the player as a small arrow in the centre, waypoint
 * diamonds (held on the ring with a tick when they are further away), and, only when the player opts in, dots for
 * mobs and players. Reduced motion: the map does not glide when the effect pills above it change. High contrast:
 * opaque glass, a white double ring, no glow.
 */
final class Minimap {
	private Minimap() {}

	static final float D = (float) MapMath.SIZE;
	/** Top pills drawn this frame (HudExtras.effects), so the map sits under them. */
	static int topPills;
	private static float top = -1;
	/** Where the map was drawn last (gu, before the Studio offset): Studio's box and the waypoint prompt use it. */
	static float lastX = -1, lastY = 8;
	private static int shownZoom = -1;
	private static long zoomAt = Long.MIN_VALUE / 2;
	private static final double[] P = new double[2], Q = new double[2];

	/** The zoom key: 1x, 2x, 4x and round again, for every profile (a small label on the map says which). */
	public static void zoomKey() {
		NoctenState.update(null, p -> p.withFeatures(p.features().withMap(p.features().map().nextZoom())));
		Fx.sound(Fx.Sound.TICK);
	}

	/** Default top edge in gu: under the stack of effect pills. */
	static float defaultTop() { return topPills == 0 ? 8 : (float) EffectPills.stackY(topPills, 8) + 2; }

	static void draw(GuiGraphicsExtractor g, Minecraft mc, Player p, MapOptions m, Themes.Colors c, double u, long now, double dt) {
		if (mc.level == null) return;
		long frame = NoctenHud.frame;
		boolean hc = Ui.highContrast(), sq = m.square();
		float W = (float) (g.guiWidth() / u);
		float target = defaultTop();
		top = top < 0 || Ui.reducedMotion() ? target : top + (target - top) * (float) Math.min(1, dt * 14); // glides when pills come and go
		float x = W - 8 - D, y = top, cx = x + D / 2, cy = y + D / 2, R = D / 2;
		lastX = x;
		lastY = y;
		var cam = mc.gameRenderer.mainCamera();
		double px = cam.position().x, pz = cam.position().z, yaw = cam.yRot();
		if (mc.options.getCameraType() != net.minecraft.client.CameraType.FIRST_PERSON) { px = p.getX(); pz = p.getZ(); yaw = p.getYRot(); }
		boolean north = m.northUp();
		double bpg = MapMath.blocksPerGu(m.zoom());
		if (shownZoom != m.zoom()) { if (shownZoom >= 0) zoomAt = now; shownZoom = m.zoom(); }

		g.pose().pushMatrix();
		g.pose().scale((float) u, (float) u);
		// depth: a soft shadow, a faint light in the theme colour, then the glass
		Ui.spriteF(g, sq ? "map_square_shadow" : "map_shadow", x - 9, y - 8, D + 18, D + 18, Ui.alpha(Ui.shade(0.62f), c.shadow())); // round when the map is round
		if (Fx.lights()) Fx.glow(g, cx, cy, D * 1.45f, D * 1.45f, Ui.alpha(0.09f, c.structure()));
		int fill = Ui.alpha(hc ? 0xF2 : Math.max(0x90, Ui.tinted(0xCC)), Ui.mix(c.background(), c.deep(), 0.5f));
		Ui.spriteF(g, sq ? "map_square" : "map_disc", x, y, D, D, fill);
		// the ground, tinted a touch toward the theme so it belongs to the glass
		int tint = hc ? Ui.WHITE : Ui.solid(Ui.mix(0xFFFFFF, c.selection(), 0.18f));
		double ppg = u * mc.getWindow().getGuiScale();
		MapTerrain.draw(g, x + 1.4f, y + 1.4f, D - 2.8f, ppg, px, pz, yaw, north, sq, bpg, tint, frame);
		// the ring: thin, in the theme's structure colour (white and doubled with High contrast)
		int ring = hc ? Ui.WHITE : Ui.alpha(0.92f, c.structure());
		Ui.spriteF(g, sq ? "map_square_ring" : "map_ring", x, y, D, D, ring);
		if (hc) Ui.spriteF(g, sq ? "map_square_ring" : "map_ring", x + 0.7f, y + 0.7f, D - 1.4f, D - 1.4f, ring);
		else Ui.spriteF(g, sq ? "map_square_ring" : "map_ring", x - 0.8f, y - 0.8f, D + 1.6f, D + 1.6f, Ui.alpha(Ui.shade(0.35f), c.shadow()));

		if (m.radar()) radar(g, mc, p, c, cx, cy, R, px, pz, yaw, north, bpg, sq);
		waypoints(g, p, mc, c, cx, cy, R, px, pz, yaw, north, bpg, sq, frame);
		northMarker(g, c, cx, cy, R, yaw, north, sq);
		player(g, c, cx, cy, yaw, north);
		boolean label = zoomLabel(g, c, cx, y + D + 3, now);
		netherHint(g, mc, p, cx, y + D + (label ? 15 : 4));
		g.pose().popMatrix();
	}

	/** North: a diamond in the theme's highlight on the ring, with a small N just inside. */
	private static void northMarker(GuiGraphicsExtractor g, Themes.Colors c, float cx, float cy, float R, double yaw, boolean north, boolean sq) {
		MapMath.toMap(0, -1000, yaw, north, 1, P);
		MapMath.clampToEdge(P[0], P[1], R - 0.6, sq, Q);
		float nx = cx + (float) Q[0], ny = cy + (float) Q[1];
		Ui.diamond(g, nx, ny, 9.2f, Ui.alpha(Ui.shade(0.8f), c.shadow()));
		Ui.diamond(g, nx, ny, 7f, Ui.solid(c.highlight()));
		Ui.diamond(g, nx, ny, 2.4f, Ui.solid(Ui.mix(c.highlight(), 0xFFFFFF, 0.7f)));
		MapMath.clampToEdge(P[0], P[1], R - 8.6, sq, Q);
		float k = 0.66f, w = Ui.width("N", Ui.STRONG, k);
		Ui.text(g, "N", cx + (float) Q[0] - w / 2, cy + (float) Q[1] - 3.2f, k, Ui.alpha(0.92f, 0xFFFFFF), Ui.STRONG, true);
	}

	/** The player: a small white arrowhead with a dark keyline, pointing the way the player looks. */
	private static void player(GuiGraphicsExtractor g, Themes.Colors c, float cx, float cy, double yaw, boolean north) {
		float angle = north ? (float) Math.toRadians(yaw + 180) : 0;
		if (Fx.lights()) Fx.glow(g, cx, cy, 20, 20, Ui.alpha(0.35f, c.selection()));
		g.pose().pushMatrix();
		g.pose().translate(cx, cy);
		g.pose().rotate(angle);
		Ui.spriteF(g, "map_arrow", -5.4f, -5.6f, 10.8f, 10.8f, Ui.alpha(Ui.shade(0.85f), c.shadow()));
		Ui.spriteF(g, "map_arrow", -4.2f, -4.4f, 8.4f, 8.4f, Ui.WHITE);
		g.pose().popMatrix();
	}

	private static void waypoints(GuiGraphicsExtractor g, Player p, Minecraft mc, Themes.Colors c, float cx, float cy, float R,
			double px, double pz, double yaw, boolean north, double bpg, boolean sq, long frame) {
		Waypoints.gather(p, mc.level, frame);
		for (int i = Waypoints.nearCount - 1; i >= 0; i--) { // nearest drawn last, on top
			Waypoint w = Waypoints.near[i];
			MapMath.toMap(w.x() + 0.5 - px, w.z() + 0.5 - pz, yaw, north, bpg, P);
			boolean out = MapMath.clampToEdge(P[0], P[1], R - 4.2, sq, Q);
			int rgb = colour(w, c);
			float wx = cx + (float) Q[0], wy = cy + (float) Q[1];
			if (out) {
				// a short tick across the ring, pointing the way to the waypoint, and the diamond held just inside
				double len = Math.max(1e-6, Math.hypot(P[0], P[1]));
				float ux = (float) (P[0] / len), uy = (float) (P[1] / len);
				MapMath.clampToEdge(P[0], P[1], R - 0.6, sq, Q);
				float ex = cx + (float) Q[0], ey = cy + (float) Q[1];
				Ui.line(g, ex - ux * 2.6f, ey - uy * 2.6f, ex + ux * 2.2f, ey + uy * 2.2f, 1.3f, Ui.alpha(0.95f, rgb));
				Ui.diamond(g, wx, wy, 6.6f, Ui.alpha(Ui.shade(0.75f), c.shadow()));
				Ui.diamond(g, wx, wy, 4.6f, Ui.alpha(0.9f, rgb));
			} else {
				Ui.diamond(g, wx, wy, 8.2f, Ui.alpha(Ui.shade(0.8f), c.shadow()));
				Ui.diamond(g, wx, wy, 6.2f, Ui.solid(rgb));
				if (w.death()) Ui.diamond(g, wx, wy, 2.2f, Ui.alpha(0.9f, c.shadow()));
			}
		}
	}

	static int colour(Waypoint w, Themes.Colors c) {
		return w.death() ? Ui.mix(c.dangerText(), 0xFFFFFF, 0.2f) : MapShade.waypointColour(w.colour(), c);
	}

	/** Opt-in (Settings > Map > Show mobs and players): hostile mobs coral, other creatures muted, players in the selection colour. */
	private static void radar(GuiGraphicsExtractor g, Minecraft mc, Player p, Themes.Colors c, float cx, float cy, float R,
			double px, double pz, double yaw, boolean north, double bpg, boolean sq) {
		double reach = (R - 3) * bpg;
		for (Entity e : mc.level.entitiesForRendering()) {
			if (e == p || !(e instanceof LivingEntity) || e.isInvisible()) continue;
			double dx = e.getX() - px, dz = e.getZ() - pz;
			if (Math.abs(dx) > reach || Math.abs(dz) > reach) continue;
			MapMath.toMap(dx, dz, yaw, north, bpg, P);
			if (MapMath.clampToEdge(P[0], P[1], R - 3, sq, Q)) continue;
			int rgb = e instanceof Player ? c.selection() : e instanceof Enemy ? MapShade.CORAL : 0xD8D4E2;
			float a = Math.abs(e.getY() - p.getY()) > 12 ? 0.5f : 1f, s = e instanceof Player ? 3.6f : 3f;
			float ex = cx + (float) P[0], ey = cy + (float) P[1];
			Ui.spriteF(g, "map_disc", ex - (s + 1.4f) / 2, ey - (s + 1.4f) / 2, s + 1.4f, s + 1.4f, Ui.alpha(Ui.shade(0.7f) * a, c.shadow()));
			Ui.spriteF(g, "map_disc", ex - s / 2, ey - s / 2, s, s, Ui.alpha((e instanceof Enemy || e instanceof Player ? 1f : 0.75f) * a, rgb));
		}
	}

	/** After a zoom change: "2×" in a small pill just under the map for a moment. Returns true while it shows. */
	private static boolean zoomLabel(GuiGraphicsExtractor g, Themes.Colors c, float cx, float y, long now) {
		long age = now - zoomAt;
		if (age < 0 || age > 1400) return false;
		float a = (float) Math.min(1, Math.min(age / 120.0, (1400 - age) / 300.0));
		String t = shownZoom + "×";
		float k = 0.8f, w = Ui.width(t, Ui.STRONG, k) + 8;
		float prev = Fx.fade(a);
		Ui.spriteN(g, "pill", cx - w / 2, y - 1, w, 9.4f, Ui.alpha(0xE0, Ui.mix(c.background(), c.deep(), 0.4f)));
		Ui.text(g, t, cx - w / 2 + 4, y + 0.9f, k, Ui.WHITE, Ui.STRONG);
		Fx.restore(prev);
		return true;
	}

	/** In the Nether: where this spot is in the Overworld (x8), one quiet line under the map. */
	private static void netherHint(GuiGraphicsExtractor g, Minecraft mc, Player p, float cx, float y) {
		if (MapTerrain.cave()) {
			float k = 0.72f;
			Ui.text(g, "Underground", cx - Ui.width("Underground", Ui.STRONG, k) / 2, y, k, Ui.alpha(0.9f, 0xFFFFFF), Ui.STRONG, true);
			return;
		}
		if (!"minecraft:the_nether".equals(Waypoints.dimension(mc.level))) return;
		String t = hint(p.getBlockX(), p.getBlockZ());
		float k = 0.72f;
		Ui.text(g, t, cx - Ui.width(t, Ui.STRONG, k) / 2, y, k, Ui.alpha(0.9f, 0xFFFFFF), Ui.STRONG, true);
	}

	private static int hintX = Integer.MIN_VALUE, hintZ;
	private static String hint = "";

	private static String hint(int x, int z) {
		if (x != hintX || z != hintZ) { hintX = x; hintZ = z; hint = Waypoints.otherSide("minecraft:the_nether", x, z); }
		return hint;
	}
}
