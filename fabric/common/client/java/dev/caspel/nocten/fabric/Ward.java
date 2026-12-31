package dev.caspel.nocten.fabric;

import dev.caspel.nocten.core.Durability;
import dev.caspel.nocten.core.HotbarLayout;
import dev.caspel.nocten.core.HotbarLayout.Gear;
import dev.caspel.nocten.core.Settings;
import dev.caspel.nocten.core.Themes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * The Ward, the default equipment layout: the armour as one glass diamond strung on the thread 1.5 pitches outside
 * slot 1, whose four edges are the four pieces' durability gauges in reading order (helmet top left, chestplate top
 * right, leggings bottom left, boots bottom right), the armour score inside it. Each gauge retracts toward its edge's
 * midpoint, like the knot's own ring: the remaining durability is a solid lit stroke and the worn part a faint track,
 * so a full set reads as four bright edges; a piece at 15% turns amber and breathes, at 5% red with a faster calm
 * pulse. Small icon and percentage tags appear only for a warning or a piece that just changed. The offhand is a
 * round glass medallion mirrored outside slot 9 (both swap sides with Main Hand = Left).
 *
 * <p>Calm by default: the Ward is always there while armour is worn and only its intensity rises (4 s after a change,
 * in a fight, with a warning, with Full equipment set). Each object fades out (200 ms) when nothing is worn or held.
 * High contrast: opaque glass, solid strokes, no light. Reduced motion: fades only, no scale, slide or drain.
 */
final class Ward {
	private Ward() {}

	static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
	/** Ward half-diagonal, gauge inset, gauge stroke, and the trim at each vertex that keeps the four gauges apart. */
	static final float R = (float) Gear.WARD_R, INSET = 9.8f, GAUGE = 1.5f, TRIM = 1.6f;
	static final float M = (float) Gear.MEDALLION_R;
	/** Tags: 12 gu tall, 14 apart, 5 gu outside the Ward; the icon at 10 gu with 2.5 gu before the number. */
	static final float TAG_H = 12, TAG_STEP = 14, TAG_GAP = 5, TAG_ICON = 10, TAG_TEXT_GAP = 2.5f, TAG_K = 0.8f;
	private static final int APPEAR_MS = 200, CALM_MS = 250, TAG_MS = 2000, BROKE_MS = 3000;

	private static final class Piece {
		Item item;
		ItemStack icon = ItemStack.EMPTY;
		boolean worn;
		long changedAt = Long.MIN_VALUE / 2, brokeAt = Long.MIN_VALUE / 2, levelAt = Long.MIN_VALUE / 2, lossAt = Long.MIN_VALUE / 2;
		double left = 1, from = 1;
		int level, points;

		/** Durability drawn now: a fresh loss holds for 150 ms, then drains over 350 ms (the lost span shows in white). */
		double shown(long now) {
			if (!Fx.travel()) return left;
			long t = now - lossAt;
			if (t < 150) return from;
			if (t >= 500) return left;
			return from + (left - from) * Ui.ease((t - 150) / 350f);
		}

		/** 0..1 while a gauge grows from its midpoint after an equip (240 ms) or collapses after a removal (160 ms). */
		float grown(long now) {
			if (!Fx.travel()) return worn ? 1 : 0;
			float t = worn ? (now - changedAt) / 240f : (now - changedAt) / 160f;
			t = Ui.ease(t);
			return worn ? t : 1 - t;
		}
	}

	private static final Piece[] pieces = {new Piece(), new Piece(), new Piece(), new Piece()};

	/** Appears and fades: 200 ms, 120 ms with Reduced motion. */
	private static final class Presence {
		boolean visible;
		long at = Long.MIN_VALUE / 2;

		void set(boolean v, long now) { if (v != visible) { visible = v; at = now; } }

		float amount(long now) {
			float t = Math.clamp((now - at) / (float) (Fx.travel() ? APPEAR_MS : 120), 0f, 1f);
			return visible ? Ui.ease(t) : 1 - Ui.ease(t);
		}
	}

	private static final Presence armour = new Presence(), hand = new Presence();
	private static Item handItem;
	private static long handAt = Long.MIN_VALUE / 2, contextUntil, scoreAt = Long.MIN_VALUE / 2, lastFrame;
	private static int score = -1;
	private static float intensity;
	private static boolean creative;
	/** The HUD's width in gu at the last frame (Studio sizes its boxes with it). */
	static double lastWidth = 640;

	/** Tags this frame, top to bottom: piece index, or -1. */
	private static final int[] tags = new int[4];
	private static int tagCount;
	private static final long[] tagSince = new long[4];
	private static final boolean[] tagged = new boolean[4];

	/** Reads the player's gear once per frame: changes, losses, warnings and which pieces carry a tag. */
	static void update(Player p, Settings.Features f, boolean combat, long now) {
		creative = p.getAbilities().instabuild;
		boolean any = false, warn = false;
		for (int i = 0; i < 4; i++) {
			Piece pc = pieces[i];
			ItemStack st = p.getItemBySlot(ARMOR[i]);
			boolean worn = !st.isEmpty();
			Item item = worn ? st.getItem() : null;
			if (item != pc.item) {
				// the last point gone and the piece with it: it broke
				if (!worn && pc.item != null && pc.points <= 1 && pc.icon.isDamageableItem()) pc.brokeAt = now;
				if (worn || pc.item != null) contextUntil = now + 4000;
				pc.changedAt = now;
				pc.item = item;
				pc.icon = worn ? st.copyWithCount(1) : pc.icon;
				pc.left = pc.from = HudExtras.remaining(st);
				pc.lossAt = Long.MIN_VALUE / 2;
				pc.level = Durability.level(pc.left);
			}
			pc.worn = worn;
			if (worn) {
				any = true;
				double left = HudExtras.remaining(st);
				if (left < pc.left - 1e-9) { pc.from = pc.shown(now); pc.lossAt = now; }
				pc.left = left;
				pc.points = st.isDamageableItem() ? st.getMaxDamage() - st.getDamageValue() : Integer.MAX_VALUE;
				int level = creative ? Durability.OK : Durability.level(left);
				if (level > pc.level) pc.levelAt = now;
				pc.level = level;
				warn |= level != Durability.OK;
			}
		}
		int armor = p.getArmorValue();
		if (score >= 0 && armor != score) scoreAt = now;
		score = armor;
		boolean broke = false;
		for (Piece pc : pieces) broke |= now - pc.brokeAt < BROKE_MS;
		armour.set(f.equipment() && (any || broke), now);
		ItemStack off = p.getOffhandItem();
		Item held = off.isEmpty() ? null : off.getItem();
		if (held != handItem) { handItem = held; handAt = now; }
		hand.set(f.offhand() && held != null, now);
		boolean context = now < contextUntil || combat || warn || f.fullEquipmentSet();
		double dt = lastFrame == 0 ? 0 : Math.clamp((now - lastFrame) / 1000.0, 0, 0.1);
		lastFrame = now;
		intensity = Ui.approach(intensity, context ? 1 : 0, dt, CALM_MS, false);
		// tags: a warning (until repaired or removed), a piece that just changed (2 s), a piece that broke (3 s)
		tagCount = 0;
		for (int i = 0; i < 4; i++) {
			Piece pc = pieces[i];
			boolean show = pc.worn ? pc.level != Durability.OK || now - pc.changedAt < TAG_MS : now - pc.brokeAt < BROKE_MS;
			if (show && !tagged[i]) tagSince[i] = now;
			tagged[i] = show;
			if (show) tags[tagCount++] = i;
		}
	}

	static boolean armourShown(long now) { return armour.visible || armour.amount(now) > 0; }
	static boolean handShown(long now) { return hand.visible || hand.amount(now) > 0; }
	static int tagCount() { return tagCount; }

	/** Tag width in gu: padding, icon, gap, the percentage, padding. */
	private static float tagWidth(String label) { return 3 + TAG_ICON + TAG_TEXT_GAP + Ui.width(label, Ui.STRONG, TAG_K) + 3.5f; }

	private static String label(int i) {
		Piece pc = pieces[i];
		if (!pc.worn) return "0%";
		return Ui.percent((int) Math.max(pc.left > 0 ? 1 : 0, Math.round(pc.left * 100)));
	}

	/** Which way the tags go: outward from the Ward (the side away from the hotbar), or stacked above it. */
	private static boolean tagsAbove(double wardX, double widthGu) {
		float widest = 0;
		for (int k = 0; k < tagCount; k++) widest = Math.max(widest, tagWidth(label(tags[k])));
		return Math.abs(wardX) + R + TAG_GAP + widest > widthGu / 2 - 4;
	}

	/** Bounds (bottom-anchored gu, x from the centre) of the Ward with its tags, or of the medallion. */
	static HudExtras.GearBox box(Gear row, boolean medallion, boolean withTags, double widthGu) {
		if (medallion) {
			var h = row.at(Gear.HAND);
			return new HudExtras.GearBox(h.x() - M - 1, h.y() - M - 1, 2 * M + 2, 2 * M + 4);
		}
		var w = row.at(Gear.SCORE);
		double l = w.x() - R - 1, r = w.x() + R + 1, t = w.y() - R - 1, b = w.y() + R + 3;
		if (withTags && tagCount > 0) {
			float widest = 0;
			for (int k = 0; k < tagCount; k++) widest = Math.max(widest, tagWidth(label(tags[k])));
			if (tagsAbove(w.x(), widthGu)) {
				l = Math.min(l, w.x() - widest / 2);
				r = Math.max(r, w.x() + widest / 2);
				t = Math.min(t, w.y() - R - 4 - TAG_H - TAG_STEP * (tagCount - 1));
			} else {
				if (w.x() < 0) l = Math.min(l, w.x() - R - TAG_GAP - widest);
				else r = Math.max(r, w.x() + R + TAG_GAP + widest);
				t = Math.min(t, w.y() - TAG_H / 2 - TAG_STEP * (tagCount - 1));
			}
		}
		return new HudExtras.GearBox(l, t, r - l, b - t);
	}

	// ---- drawing (inside a pose scaled to gu; x relative to the screen centre cxg) ----

	/** The Ward with its tags. {@code onThread}: the clasp joins it to the thread (not when moved or on a narrow screen). */
	static void drawWard(GuiGraphicsExtractor g, Minecraft mc, HotbarLayout lay, Gear row, Themes.Colors c, float cxg,
			boolean onThread, double widthGu, boolean reduced, long now) {
		float a = armour.amount(now);
		if (a <= 0) return;
		var w = row.at(Gear.SCORE);
		float x = cxg + (float) w.x(), y = (float) w.y();
		boolean hc = Ui.highContrast(), lights = Fx.lights();
		int fill = Ui.alpha(hc ? 255 : 218, Ui.mix(c.background(), c.deep(), 0.4f));
		boolean crit = false, anyWorn = false;
		for (Piece pc : pieces) {
			if (!pc.worn) continue;
			anyWorn = true;
			crit |= pc.level == Durability.CRIT;
		}
		float calm = hc ? 1 : 0.55f + 0.45f * intensity;
		float prev = Fx.fade(a);
		// the clasp first, then the diamond rises out of the thread around its bottom vertex
		if (onThread) Ui.diamond(g, x, (float) lay.base(w.x()) + 0.5f, 3, Ui.alpha(Math.min(1f, a * 3), Ui.link()));
		float grow = Fx.travel() ? 0.6f + 0.4f * a : 1;
		g.pose().pushMatrix();
		g.pose().translate(x, y + R);
		g.pose().scale(grow, grow);
		g.pose().translate(-x, -(y + R));
		if (anyWorn) {
			// a warning crossed: one soft halo around the Ward (300 ms), then the steady breathing on that edge
			for (Piece pc : pieces) {
				long since = now - pc.levelAt;
				if (lights && pc.worn && since >= 0 && since < 300 && pc.level != Durability.OK)
					Fx.glowDiamond(g, x, y, 2 * R + 16, Ui.alpha(0.35f * (1 - since / 300f), wear(c, pc.level)));
			}
		}
		if (!hc) Ui.diamond(g, x, y, 2 * R + 4, Ui.alpha(Ui.shade(0.45f), c.shadow()));
		Ui.diamond(g, x, y, 2 * R, fill);
		int rim = HudExtras.threadInk(Ui.link());
		if (crit) rim = (rim & 0xFF000000) | Ui.mix(rim, c.danger(), 0.35f);
		float rimTh = Ui.hair(g, 1f);
		// a warning tints its own rim edge too, so the piece reads even where the gauge is a pixel or two wide
		int[] rims = RIMS;
		for (int i = 0; i < 4; i++) {
			Piece pc = pieces[i];
			rims[i] = pc.worn && pc.level != Durability.OK && !creative ? (rim & 0xFF000000) | Ui.mix(rim, wear(c, pc.level), 0.55f) : rim;
		}
		diamondEdges(g, x, y, R - rimTh / 2, rimTh, rims);
		for (int i = 0; i < 4; i++) gauge(g, x, y, i, calm, c, reduced, now);
		// the score inside, clear of every gauge (|x| + |y| stays under the inset)
		if (score >= 0) {
			String v = Ui.num(score);
			float k = Math.min(0.82f, 10.5f / Math.max(1, Ui.width(v, Ui.STRONG)));
			long since = now - scoreAt;
			boolean fresh = since >= 0 && since < 1500;
			float rise = fresh && Fx.travel() ? 1.5f * (1 - Ui.ease(since / 1500f)) : 0;
			boolean broke = false;
			for (Piece pc : pieces) broke |= now - pc.brokeAt < 600;
			int ink = broke ? Ui.solid(c.dangerText()) : Ui.alpha(hc || fresh ? 1f : 0.55f + 0.45f * calm, Ui.WHITE);
			Ui.textCenter(g, v, x, y - 4.5f * k - rise, k, ink, Ui.STRONG);
		}
		g.pose().popMatrix();
		Fx.restore(prev);
		tags(g, mc, c, x, y, w.x(), widthGu, a, now);
	}

	private static int wear(Themes.Colors c, int level) {
		return level == Durability.CRIT ? c.danger() : level == Durability.LOW ? c.durabilityLow() : c.selection();
	}

	/** The diamond outline as four straight strokes (helmet, chestplate, boots, leggings edge), each at least one physical pixel. */
	private static final int[] RIMS = new int[4];

	private static void diamondEdges(GuiGraphicsExtractor g, float x, float y, float r, float th, int[] argb) {
		Ui.line(g, x - r, y, x, y - r, th, argb[0]);
		Ui.line(g, x, y - r, x + r, y, th, argb[1]);
		Ui.line(g, x + r, y, x, y + r, th, argb[3]);
		Ui.line(g, x, y + r, x - r, y, th, argb[2]);
	}

	// edge i from (ax, ay) to (bx, by) on the inset diamond: helmet L-T, chestplate T-R, leggings L-B, boots B-R
	private static final float[] AX = {-1, 0, -1, 0}, AY = {0, -1, 0, 1}, BX = {0, 1, 0, 1}, BY = {-1, 0, 1, 0};

	private static void span(GuiGraphicsExtractor g, float x, float y, int i, double f0, double f1, float th, int argb, boolean glow) {
		if (f1 - f0 < 1e-3) return;
		float len = INSET * (float) Math.sqrt(2), t0 = TRIM / len, t1 = 1 - TRIM / len;
		float s0 = t0 + (t1 - t0) * (float) f0, s1 = t0 + (t1 - t0) * (float) f1;
		float ax = x + AX[i] * INSET, ay = y + AY[i] * INSET, bx = x + BX[i] * INSET, by = y + BY[i] * INSET;
		float x0 = ax + (bx - ax) * s0, y0 = ay + (by - ay) * s0, x1 = ax + (bx - ax) * s1, y1 = ay + (by - ay) * s1;
		if (glow) Fx.glowLine(g, x0, y0, x1, y1, 7, argb);
		else Ui.line(g, x0, y0, x1, y1, th, argb);
	}

	private static void gauge(GuiGraphicsExtractor g, float x, float y, int i, float calm, Themes.Colors c, boolean reduced, long now) {
		Piece pc = pieces[i];
		boolean hc = Ui.highContrast();
		float px = Ui.pixel(g);
		boolean small = px > 1 / 3f; // under 3 physical pixels per gu (854x480 at GUI scale 2): no glow, a solid 1.5-px stroke
		float th = Math.max(GAUGE, 1.5f * px);
		float grown = pc.grown(now);
		// the track is the worn part: faint but visible, fainter still where the socket is empty (a missing piece)
		int track = hc ? Ui.solid(Ui.mix(Ui.mix(c.background(), c.deep(), 0.4f), Ui.link(), pc.worn ? 0.34f : 0.22f))
				: Ui.alpha(pc.worn ? 0.34f : 0.2f, Ui.link());
		span(g, x, y, i, 0, 1, th, track, false);
		if (grown <= 0.001f) return;
		boolean damageable = pc.icon.isDamageableItem();
		if (!damageable || creative) {
			int ink = Ui.alpha(hc ? 1f : 0.75f + 0.25f * calm, damageable ? c.selection() : c.structure());
			span(g, x, y, i, 0.5 - grown / 2.0, 0.5 + grown / 2.0, th, ink, false);
			if (!damageable) { // "does not wear": a small diamond on the edge's midpoint
				float mx = x + (AX[i] + BX[i]) / 2 * INSET, my = y + (AY[i] + BY[i]) / 2 * INSET;
				Ui.diamond(g, mx, my, 2.6f, Ui.alpha(grown * (hc ? 1f : calm), c.structure()));
			}
			return;
		}
		int level = pc.level;
		double pulse = Durability.pulse(level, now / 1000.0, reduced);
		double left = pc.left * grown, shown = Math.max(left, pc.shown(now) * grown);
		int rgb = wear(c, level);
		// what is left is a solid lit stroke (bright = healthy); a warning takes its level's colour and breathes
		int ink;
		if (level != Durability.OK) ink = Ui.alpha(hc ? 1f : (float) (0.85 + 0.15 * pulse), rgb);
		else ink = hc ? Ui.solid(Ui.mix(c.selection(), Ui.WHITE, 0.4f)) : Ui.alpha(0.78f + 0.22f * calm, Ui.mix(c.selection(), Ui.WHITE, 0.25f));
		if (level != Durability.OK && Fx.lights() && !small) span(g, x, y, i, 0, 1, 7, Ui.alpha((float) (0.18 + 0.3 * pulse), rgb), true);
		if (shown > left + 1e-3) { // the lost span, white, before it drains
			int chip = Ui.alpha(0.8f, Ui.WHITE);
			span(g, x, y, i, 0.5 - shown / 2, 0.5 - left / 2, th, chip, false);
			span(g, x, y, i, 0.5 + left / 2, 0.5 + shown / 2, th, chip, false);
		}
		span(g, x, y, i, 0.5 - left / 2, 0.5 + left / 2, th, ink, false);
	}

	private static void tags(GuiGraphicsExtractor g, Minecraft mc, Themes.Colors c, float x, float y, double wardX, double widthGu, float a, long now) {
		if (tagCount == 0) return;
		boolean above = tagsAbove(wardX, widthGu), outLeft = wardX < 0;
		int fill = Ui.alpha(Ui.highContrast() ? 255 : 218, Ui.mix(c.background(), c.deep(), 0.4f));
		int ring = HudExtras.threadInk(Ui.link());
		// every tag in the stack is as wide as the widest, so their edges line up
		float tw = 0;
		for (int k = 0; k < tagCount; k++) tw = Math.max(tw, tagWidth(label(tags[k])));
		for (int k = 0; k < tagCount; k++) {
			int i = tags[k];
			Piece pc = pieces[i];
			String label = label(i);
			float in = Ui.ease((now - tagSince[i]) / 180f);
			float slide = Fx.travel() ? 6 * (1 - in) : 0;
			float tx, ty;
			if (above) {
				tx = x - tw / 2;
				ty = y - R - 4 - TAG_H - TAG_STEP * (tagCount - 1 - k) + slide;
			} else {
				tx = outLeft ? x - R - TAG_GAP - tw + slide : x + R + TAG_GAP - slide;
				ty = y - TAG_H / 2 - TAG_STEP * (tagCount - 1 - k);
			}
			int level = pc.worn ? pc.level : Durability.CRIT;
			float prev = Fx.fade(a * in);
			Ui.glassShape(g, tx, ty, tw, TAG_H, fill, ring);
			if (a * in > 0.5f && !pc.icon.isEmpty())
				NoctenHud.item(g, mc, pc.icon, tx + 3, ty + (TAG_H - TAG_ICON) / 2, TAG_ICON / 16f, ItemOverlay.Shape.CREST);
			int ink = Ui.alpha(Ui.highContrast() || level == Durability.CRIT ? 255 : 230,
					level == Durability.OK ? (Ui.highContrast() ? Ui.WHITE : Ui.mix(c.selection(), Ui.WHITE, 0.35f)) : level == Durability.LOW ? c.durabilityLow() : c.dangerText());
			Ui.text(g, label, tx + 3 + TAG_ICON + TAG_TEXT_GAP, ty + TAG_H / 2 - 4.5f * TAG_K + 0.3f, TAG_K, ink, Ui.STRONG);
			Fx.restore(prev);
		}
	}

	/** The offhand medallion: round glass with the held item inside, a durability arc on its lower rim. */
	static void drawMedallion(GuiGraphicsExtractor g, Minecraft mc, Player p, HotbarLayout lay, Gear row, Themes.Colors c, float cxg,
			boolean onThread, boolean reduced, long now) {
		float a = hand.amount(now);
		if (a <= 0) return;
		var h = row.at(Gear.HAND);
		float x = cxg + (float) h.x(), y = (float) h.y();
		boolean hc = Ui.highContrast();
		float prev = Fx.fade(a);
		if (onThread) Ui.diamond(g, x, (float) lay.base(h.x()) + 0.5f, 3, Ui.alpha(Math.min(1f, a * 3), Ui.link()));
		float grow = Fx.travel() ? 0.6f + 0.4f * a : 1;
		// a swap tugs the bead on its string: a 1.5-gu dip that settles (240 ms)
		long swap = now - handAt;
		float dip = Fx.travel() && swap >= 0 && swap < 240 ? 1.5f * (float) Math.sin(Math.PI * swap / 240.0) : 0;
		g.pose().pushMatrix();
		g.pose().translate(x, y + M);
		g.pose().scale(grow, grow);
		g.pose().translate(-x, -(y + M));
		g.pose().translate(0, dip);
		if (!hc) Ui.spriteF(g, "map_disc", x - M - 2, y - M - 1.5f, 2 * M + 4, 2 * M + 4, Ui.alpha(Ui.shade(0.45f), c.shadow()));
		Ui.spriteF(g, "map_disc", x - M, y - M, 2 * M, 2 * M, Ui.alpha(hc ? 255 : 218, Ui.mix(c.background(), c.deep(), 0.4f)));
		float rimTh = Ui.hair(g, 1f);
		HudExtras.arc(g, x, y, M - rimTh / 2, 0, 2 * Math.PI, rimTh, HudExtras.threadInk(Ui.link()));
		ItemStack st = p.getOffhandItem();
		if (a > 0.5f && !st.isEmpty()) {
			float fresh = Fx.travel() ? Math.clamp(swap / 120f, 0f, 1f) : 1;
			if (fresh > 0.5f) NoctenHud.item(g, mc, st, x - 6.4f, y - 6.4f, 0.8, ItemOverlay.Shape.CREST);
		}
		if (!st.isEmpty() && Durability.shown(st.isDamageableItem(), st.getDamageValue(), st.getMaxDamage())) {
			double left = Durability.left(st.getDamageValue(), st.getMaxDamage());
			int level = Durability.level(left);
			double pulse = Durability.pulse(level, now / 1000.0, reduced);
			int rgb = wear(c, level);
			float r = M - 2.3f, th = Ui.hair(g, 1.2f);
			double half = 0.42 * Math.PI; // the lower rim, retracting toward the bottom
			HudExtras.arc(g, x, y, r, Math.PI - half, Math.PI + half, th, hc ? Ui.solid(Ui.mix(c.deep(), Ui.link(), 0.44f)) : Ui.alpha(0.6f, c.deep()));
			if (level != Durability.OK && Fx.lights()) Fx.glowDiamond(g, x, y + r, 10 + 6 * (float) pulse, Ui.alpha((float) (0.35 * pulse), rgb));
			int ink = level == Durability.OK ? Ui.alpha(hc ? 1f : 0.9f, hc ? Ui.WHITE : c.selection()) : Ui.alpha(hc ? 1f : (float) (0.8 + 0.2 * pulse), rgb);
			HudExtras.arc(g, x, y, r, Math.PI - half * left, Math.PI + half * left, th, ink);
		}
		g.pose().popMatrix();
		Fx.restore(prev);
	}
}
