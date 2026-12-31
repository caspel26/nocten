package dev.caspel.nocten.fabric;

import dev.caspel.nocten.core.Durability;
import dev.caspel.nocten.core.InventoryPalette;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemCooldowns;
import net.minecraft.world.item.ItemStack;

/**
 * Item decorations Nocten draws itself: the durability bar where no gauge shows it, and the item cooldown.
 *
 * <p>The cooldown speaks the thread's language. What is left of the wait is a veil swept clockwise from 12 o'clock and
 * clipped to the slot's own shape: the node's diamond for the selected item, a soft rounded tile for every other slot
 * (hotbar, offhand, inventory wells, armour). On a tile a thin lit arc runs along its edge over the part still to come
 * and unwinds with it, led by a small diamond; the selected item has no arc of its own (the knot around it is already
 * a diamond outline, and a second one inside it read as a double selector): its veil's edge shows the sweep. Waits
 * longer than 2 s show the seconds left in the item's bottom-left corner, inside the shape and clear of the arc (the
 * count keeps the bottom right). When the wait ends, the slot gives a short bloom of light in the theme's
 * selection colour (none with Reduced motion). High contrast: an opaque veil, a hard white edge, no glow.
 *
 * <p>Per frame a cooled item costs at most two sprites for the veil, a handful of strokes and one short text; the
 * veil's shapes are pre-cut masks (tools/gen_cooldown_sprites.py), no per-pixel work.
 *
 * <p>Both callers have already transformed the pose into the icon's 16 by 16 space.
 */
final class ItemOverlay {
	private ItemOverlay() {}

	enum Shape {
		CORE, DIAMOND, SQUARE, WELL, CREST;

		static Shape hotbar(boolean selected, boolean square) {
			return !selected ? CORE : square ? SQUARE : DIAMOND;
		}

		/** The veil's half size in icon units: the diamond sits inside the node's knot, the tiles inside their slot. */
		float radius() {
			return switch (this) {
				case DIAMOND -> 13.6f;
				case SQUARE -> 9.4f;
				case WELL -> 9.6f;
				case CORE -> 8.6f;
				case CREST -> 7.8f;
			};
		}

		boolean diamond() { return this == DIAMOND; }
	}

	/** Wedge frames per quarter turn (see tools/gen_cooldown_sprites.py). */
	private static final int FRAMES = 40;
	private static final String[] D_WEDGE = new String[FRAMES], T_WEDGE = new String[FRAMES];
	private static final String[] D_BLOCK = new String[4], T_BLOCK = new String[4];
	static {
		for (int k = 0; k < FRAMES; k++) {
			D_WEDGE[k] = String.format("cooldown/d_w%02d", k);
			T_WEDGE[k] = String.format("cooldown/t_w%02d", k);
		}
		for (int b = 0; b < 4; b++) {
			D_BLOCK[b] = "cooldown/d_b" + b;
			T_BLOCK[b] = "cooldown/t_b" + b;
		}
	}

	/** The tile's edge: a superellipse of exponent 4, sampled every 7.5 degrees (clockwise from 12 o'clock). */
	private static final int EDGE_STEPS = 48;
	private static final float[] TILE_X = new float[EDGE_STEPS + 1], TILE_Y = new float[EDGE_STEPS + 1];
	static {
		for (int i = 0; i <= EDGE_STEPS; i++) {
			double a = 2 * Math.PI * i / EDGE_STEPS;
			double r = tileRadius(a);
			TILE_X[i] = (float) (Math.sin(a) * r);
			TILE_Y[i] = (float) (-Math.cos(a) * r);
		}
	}

	private static double tileRadius(double a) {
		double s = Math.abs(Math.sin(a)), c = Math.abs(Math.cos(a));
		return Math.pow(s * s * s * s + c * c * c * c, -0.25);
	}

	private static double diamondRadius(double a) {
		return 1 / (Math.abs(Math.sin(a)) + Math.abs(Math.cos(a)));
	}

	private static final int BLOOM_MS = 460;
	private static final Map<Identifier, Track> tracks = new HashMap<>();
	private static ItemCooldowns owner;
	private static final String[] SECONDS = new String[100];

	/** One cooldown group, followed across duplicate stacks and surfaces (hotbar, offhand, inventory). */
	private static final class Track {
		/** Game ticks (player tick count plus the partial tick) and share left when the measure started. */
		float t0, left0, last;
		/** The whole wait in ticks, once it can be told from the speed of the sweep; negative until then. */
		float total = -1;
		long seen;
		long finished = -1;
	}

	static void draw(GuiGraphicsExtractor g, Minecraft mc, ItemStack stack, Shape shape, InventoryPalette palette) {
		if (mc.player != null) {
			var cooldowns = mc.player.getCooldowns();
			if (owner != cooldowns) {
				tracks.clear();
				owner = cooldowns;
			}
			float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
			float left = cooldowns.getCooldownPercent(stack, partial);
			if (left > 0 || !tracks.isEmpty()) cooldown(g, cooldowns, stack, Math.clamp(left, 0f, 1f), mc.player.tickCount + partial, shape, palette);
		}
		// Vanilla itemDecorations would also draw its white cooldown rectangle.
		boolean gauged = shape == Shape.CREST && stack.isDamageableItem()
				|| (shape == Shape.DIAMOND || shape == Shape.SQUARE)
				&& Durability.shown(stack.isDamageableItem(), stack.getDamageValue(), stack.getMaxDamage());
		if (!gauged && stack.isBarVisible()) {
			g.fill(2, 13, 15, 15, 0xFF000000);
			g.fill(2, 13, 2 + stack.getBarWidth(), 14, Ui.solid(stack.getBarColor()));
		}
	}

	private static void cooldown(GuiGraphicsExtractor g, ItemCooldowns cooldowns, ItemStack stack, float left, float ticks,
			Shape shape, InventoryPalette palette) {
		var group = cooldowns.getCooldownGroup(stack);
		Track track = tracks.get(group);
		long now = Fx.millis();
		boolean paper = palette != null && palette.light() && shape == Shape.WELL;
		int accent = paper ? Ui.solid(palette.focus()) : Ui.focusColor();
		if (left > 0) {
			if (track == null || left > track.last + 0.02f) { // new, or started again
				if (track == null) {
					if (tracks.size() >= 128) tracks.clear();
					tracks.put(group, track = new Track());
				}
				track.t0 = ticks;
				track.left0 = left;
				track.total = -1;
			} else if (track.left0 - left > 0.03f && ticks > track.t0) {
				track.total = (ticks - track.t0) / (track.left0 - left);
			}
			track.last = left;
			track.seen = now;
			track.finished = -1;
			veil(g, shape, left, paper, palette, accent);
			if (shape != Shape.CREST && track.total > 40) seconds(g, shape, left * track.total / 20f, paper, palette);
		} else if (track != null) {
			// a wait seen ending now blooms; one that ended out of view is just forgotten
			if (track.finished < 0) track.finished = now - track.seen <= 250 ? now : track.seen - BLOOM_MS;
			float t = (now - track.finished) / (float) BLOOM_MS;
			if (t >= 1 || t < 0) tracks.remove(group);
			else if (Fx.travel() && Fx.lights()) bloom(g, shape, t, accent);
		}
	}

	/** The veil over what is left (a clockwise sector from 12 o'clock, clipped to the shape) and the lit arc on its edge. */
	private static void veil(GuiGraphicsExtractor g, Shape shape, float left, boolean paper, InventoryPalette palette, int accent) {
		boolean hc = Ui.highContrast();
		var c = Ui.colors();
		int shade = hc ? 0xFF000000 : paper ? Ui.alpha(0.42f, palette.ink())
				: Ui.alpha(0.6f, Ui.mix(Ui.mix(c.shadow(), c.deep(), 0.45f), c.selection(), 0.12f));
		float r = shape.radius(), deg = (1 - left) * 360;
		int q = Math.min(3, (int) (deg / 90));
		int k = Math.round((deg - 90 * q) / 90 * FRAMES);
		String[] wedge = shape.diamond() ? D_WEDGE : T_WEDGE, block = shape.diamond() ? D_BLOCK : T_BLOCK;
		if (k < FRAMES) {
			g.pose().pushMatrix();
			g.pose().translate(8, 8);
			if (q > 0) g.pose().rotate((float) (q * Math.PI / 2));
			Ui.spriteF(g, wedge[k], -r, -r, 2 * r, 2 * r, shade);
			g.pose().popMatrix();
		}
		if (q < 3) Ui.spriteF(g, block[q + 1], 8 - r, 8 - r, 2 * r, 2 * r, shade);
		if (!shape.diamond()) arc(g, shape, Math.toRadians(deg), hc, paper, accent);
	}

	/** The lit arc along the shape's edge from {@code from} (radians, clockwise from 12 o'clock) to the top, led by a diamond. */
	private static void arc(GuiGraphicsExtractor g, Shape shape, double from, boolean hc, boolean paper, int accent) {
		if (from >= 2 * Math.PI - 1e-3) return;
		float r = shape.radius() * (shape.diamond() ? 0.93f : 0.95f);
		float th = Math.max(shape == Shape.CREST ? 0.7f : 0.85f, Ui.pixel(g) * 1.2f);
		int ink = hc ? Ui.WHITE : Ui.alpha(0.95f, accent);
		int under = hc ? 0 : Ui.alpha(paper ? 0.35f : 0.55f, paper ? Ui.lightPalette().ink() : Ui.colors().shadow());
		double hr = shape.diamond() ? diamondRadius(from) : tileRadius(from);
		float hx = 8 + (float) (Math.sin(from) * hr) * r, hy = 8 - (float) (Math.cos(from) * hr) * r;
		for (int pass = under == 0 ? 1 : 0; pass < 2; pass++) {
			float w = pass == 0 ? th + 0.9f : th;
			int col = pass == 0 ? under : ink;
			float px = hx, py = hy;
			if (shape.diamond()) {
				// straight edges: from the head to each vertex still ahead, ending at the top vertex
				for (int v = (int) Math.floor(from / (Math.PI / 2)) + 1; v <= 4; v++) {
					double a = v * Math.PI / 2;
					float x = 8 + (float) Math.sin(a) * r, y = 8 - (float) Math.cos(a) * r;
					Ui.line(g, px, py, x, y, w, col);
					px = x;
					py = y;
				}
			} else {
				for (int i = (int) Math.floor(from / (2 * Math.PI) * EDGE_STEPS) + 1; i <= EDGE_STEPS; i++) {
					float x = 8 + TILE_X[i] * r, y = 8 + TILE_Y[i] * r;
					Ui.line(g, px, py, x, y, w, col);
					px = x;
					py = y;
				}
			}
		}
		if (shape != Shape.CREST) {
			if (!hc) Ui.diamond(g, hx, hy, 3.6f, under);
			Ui.diamond(g, hx, hy, 2.6f, hc ? Ui.WHITE : Ui.solid(Ui.mix(accent, 0xFFFFFF, 0.55f)));
		}
	}

	/** The seconds left in the icon's bottom-left corner, in the data face on a dark keyline (readable on any item). */
	private static void seconds(GuiGraphicsExtractor g, Shape shape, float s, boolean paper, InventoryPalette palette) {
		int whole = Math.clamp((int) Math.ceil(s - 0.05f), 1, SECONDS.length - 1);
		String t = SECONDS[whole];
		if (t == null) t = SECONDS[whole] = whole + "s";
		// inside the tile's rounded corner (the arc passes about 1 gu outside the glyphs), level with the count's baseline zone
		float k = 0.74f, x = 1.4f, y = 8.7f; // 0.62 was about 6 px tall at 1080p, unreadable (review)
		boolean hc = Ui.highContrast();
		int key = hc ? 0xFF000000 : Ui.alpha(0xD8, paper ? palette.ink() : 0x0B0910);
		for (int d = 0; d < 4; d++) Ui.text(g, t, x + KEY_X[d], y + KEY_Y[d], k, key, Ui.STRONG);
		int ink = hc ? Ui.WHITE : Ui.solid(Ui.mix(paper ? palette.focus() : Ui.colors().selection(), 0xFFFFFF, 0.7f));
		Ui.text(g, t, x, y, k, ink, Ui.STRONG);
	}

	private static final float[] KEY_X = {-0.45f, 0.45f, 0, 0}, KEY_Y = {0, 0, -0.45f, 0.5f};

	/** The wait is over: a soft light swells out of the slot's shape and fades, a small diamond rises from its top. */
	private static void bloom(GuiGraphicsExtractor g, Shape shape, float t, int accent) {
		float e = Ui.ease(t), fade = (1 - t) * (1 - t), r = shape.radius();
		if (shape.diamond()) {
			Fx.glowDiamond(g, 8, 8, 2 * r * (1.25f + 0.55f * e), Ui.alpha(0.55f * fade, accent));
			Ui.diamondRing(g, 8, 8, 2 * r * (0.96f + 0.16f * e), Ui.alpha(0.85f * fade, Ui.mix(accent, 0xFFFFFF, 0.4f)));
		} else {
			Fx.glow(g, 8, 8, 2 * r * (1.5f + 0.7f * e), 2 * r * (1.5f + 0.7f * e), Ui.alpha(0.5f * fade, accent));
		}
		if (shape != Shape.CREST)
			Ui.diamond(g, 8, 8 - r * 0.95f - 3 * e, 2.8f * (1 - 0.4f * e), Ui.alpha(fade, Ui.mix(accent, 0xFFFFFF, 0.5f)));
	}
}
