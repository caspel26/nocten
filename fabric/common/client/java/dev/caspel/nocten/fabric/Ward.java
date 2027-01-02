package dev.caspel.nocten.fabric;

import dev.caspel.nocten.core.Durability;
import dev.caspel.nocten.core.HotbarLayout;
import dev.caspel.nocten.core.HotbarLayout.Gear;
import dev.caspel.nocten.core.Settings;
import dev.caspel.nocten.core.Themes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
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
 *
 * <p>The detail card: the diamond alone cannot say which piece is worn, so when a piece is under 60% (core
 * {@link Durability#DETAIL}), while the pointer is on the Ward, or while an inventory or HUD Studio is open, a glass
 * card opens beside it (core {@link HotbarLayout#wardDetail}): on its outer side, away from the hotbar, on the hotbar's
 * own row with its bottom on the thread, so it never covers the view above the hearts. A clasp on the card's inner
 * edge faces the Ward's outer vertex; there is no link. On a window too narrow for the full card its bars get shorter
 * first; if even that does not fit, the card stands above the Ward (core {@link HotbarLayout.DetailPlace}). Full equipment set does not open it: at rest, with every piece above 60%, the HUD shows only
 * the diamond. One row per worn piece, head to feet: the item's own icon, a thin bar whose length is what is left
 * (solid, the worn part a faint track), the percentage, and for a warning a diamond after it (an outline at 15%,
 * solid at 5%). Empty slots get a row (the vanilla silhouette, dim) only while a menu is open, never on the HUD in
 * play. The most worn piece gets a soft band and a knot. While the card is open the small tags are not drawn.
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

	private static final Presence armour = new Presence(), hand = new Presence(), detail = new Presence();
	private static Item handItem;
	private static long handAt = Long.MIN_VALUE / 2, contextUntil, scoreAt = Long.MIN_VALUE / 2, lastFrame;
	private static int score = -1;
	private static float intensity;
	private static boolean creative, worn60, inspecting;
	/** Rows the card shows: the worn pieces, or all four while a menu is open (set by {@link #reveal}). */
	private static int cardRows = 4;
	/** The most worn damageable piece (lowest share left, under 100%), or -1. */
	private static int weakest = -1;
	/** The offhand's wear: its level and percentage when it is damageable and damaged (else OK). */
	private static int handLevel = Durability.OK, handPct = 100;

	/** Detail card geometry (gu): row pitch, icon, bar length (and the shortest it is fitted down to) and thickness, the percentage's size. */
	static final float ROW = 11, ICON = 10, BAR = 26, MIN_BAR = 12, BAR_TH = 2, PCT_K = 0.72f;
	/** The bar length this frame: {@link #BAR}, shortened when the room beside the Ward is narrower than the full card. */
	private static float bar = BAR;
	/** The layout of the last frame (Studio sizes its boxes with it). */
	static HotbarLayout lastLay;

	/** Card height for the rows it shows (at least one, so a closing card keeps its shape). */
	static float cardH() { return 3 + Math.max(1, cardRows) * ROW + 3; }

	/** Whether the card has a row for piece {@code i}: a worn piece always, an empty slot only while a menu is open. */
	private static boolean hasRow(int i) { return pieces[i].worn || inspecting; }
	private static final Identifier[] EMPTY = {Identifier.withDefaultNamespace("container/slot/helmet"),
			Identifier.withDefaultNamespace("container/slot/chestplate"), Identifier.withDefaultNamespace("container/slot/leggings"),
			Identifier.withDefaultNamespace("container/slot/boots")};

	/** The percentage column: as wide as "100%" (a cached text run, no allocation). */
	private static float pctW() { return Ui.width(Ui.percent(100), Ui.STRONG, PCT_K); }

	/** Card width: knot column, icon, gap, bar, gap, percentage, warning mark, padding. */
	static float cardW() { return cardW(bar); }

	private static float cardW(float bar) { return 6 + ICON + 3 + bar + 4 + pctW() + 2 + 5 + 3; }

	/**
	 * Fits the card to the room beside the Ward: the full card when it fits, else bars as short as {@link #MIN_BAR};
	 * if even that is too wide, the full card, which {@link HotbarLayout#wardDetailPlace} then puts elsewhere.
	 */
	static void fit(HotbarLayout lay, Gear row, double widthGu) {
		double room = lay.wardDetailRoom(row, widthGu), over = cardW(BAR) - room;
		bar = over <= 0 || BAR - over < MIN_BAR ? BAR : (float) (BAR - over);
	}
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
		// which piece is the most worn, and whether any is far enough down for the detail card to open by itself
		weakest = -1;
		worn60 = false;
		double min = 1;
		for (int i = 0; i < 4; i++) {
			Piece pc = pieces[i];
			if (!pc.worn || creative || !pc.icon.isDamageableItem()) continue;
			worn60 |= Durability.detail(pc.left);
			if (pc.left < min - 1e-9) { min = pc.left; weakest = i; }
		}
		ItemStack off = p.getOffhandItem();
		Item held = off.isEmpty() ? null : off.getItem();
		if (held != handItem) { handItem = held; handAt = now; }
		hand.set(f.offhand() && held != null, now);
		handLevel = Durability.OK;
		handPct = 100;
		if (!off.isEmpty() && Durability.shown(off.isDamageableItem(), off.getDamageValue(), off.getMaxDamage())) {
			double left = Durability.left(off.getDamageValue(), off.getMaxDamage());
			handLevel = creative ? Durability.OK : Durability.level(left);
			handPct = (int) Math.max(left > 0 ? 1 : 0, Math.round(left * 100));
		}
		boolean context = now < contextUntil || combat || warn || f.fullEquipmentSet() || detail.visible;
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

	/**
	 * Opens or closes the detail card: a piece under 60%, the pointer on the Ward ({@code hover}), or an inventory,
	 * a Nocten menu or HUD Studio open ({@code inspect}). Full equipment set is deliberately not a trigger: it would
	 * keep the card on screen for the whole session. Called once per frame after {@link #update}.
	 */
	static void reveal(boolean inspect, boolean hover, long now) {
		inspecting = inspect;
		int rows = 0;
		for (int i = 0; i < 4; i++) if (hasRow(i)) rows++;
		if (rows > 0) cardRows = rows; // a card closing after the last piece came off keeps its rows
		boolean anyWorn = false;
		for (Piece pc : pieces) anyWorn |= pc.worn;
		detail.set(armour.visible && (anyWorn || inspect) && (worn60 || hover || inspect), now);
	}

	private static boolean detailShown(long now) { return detail.visible || detail.amount(now) > 0; }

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
	static HudExtras.GearBox box(HotbarLayout lay, Gear row, boolean medallion, boolean withTags, double widthGu) {
		if (medallion) {
			var h = row.at(Gear.HAND);
			double l = h.x() - M - 1, r = h.x() + M + 1, t = h.y() - M - 1, b = h.y() + M + 3;
			if (handLevel != Durability.OK) {
				float tw = handTagW();
				if (handTagAbove(h.x(), widthGu, tw)) {
					l = Math.min(l, h.x() - tw / 2);
					r = Math.max(r, h.x() + tw / 2);
					t = h.y() - M - 3 - TAG_H;
				} else if (h.x() < 0) l = h.x() - M - TAG_GAP - tw;
				else r = h.x() + M + TAG_GAP + tw;
			}
			return new HudExtras.GearBox(l, t, r - l, b - t);
		}
		var w = row.at(Gear.SCORE);
		double l = w.x() - R - 1, r = w.x() + R + 1, t = w.y() - R - 1, b = w.y() + R + 3;
		if (lay != null && detailShown(Fx.millis())) { // the card, whole (not as it animates), so a Studio offset does not shift while it opens
			float cw = cardW(), ch = cardH();
			double sx = lay.wardDetailX(row, cw, widthGu), sy = lay.wardDetailY(row, cw, ch, widthGu);
			l = Math.min(l, sx);
			r = Math.max(r, sx + cw);
			t = Math.min(t, sy);
			b = Math.max(b, sy + ch);
			withTags = false;
		}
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
		float d = detail.amount(now);
		if (d > 0) card(g, mc, lay, row, c, cxg, widthGu, x, y, a, d, reduced, now);
		if (d < 1) tags(g, mc, c, x, y, w.x(), widthGu, a * (1 - d), now);
	}

	/**
	 * The detail card ({@code d} 0..1 open): the glass card with one row per piece, beside the Ward with a clasp on its
	 * inner edge facing the Ward's outer vertex (above it, the clasp on its lower edge, on a narrow window). Opening,
	 * it slides 4 gu out from the Ward, grows from 90% and its bars fill (none of it with Reduced motion: a plain fade).
	 */
	private static void card(GuiGraphicsExtractor g, Minecraft mc, HotbarLayout lay, Gear row, Themes.Colors c, float cxg,
			double widthGu, float wx, float wy, float a, float d, boolean reduced, long now) {
		boolean hc = Ui.highContrast(), travel = Fx.travel();
		float w = cardW(), h = cardH(), pw = pctW();
		var place = lay.wardDetailPlace(row, w, widthGu);
		float x0 = cxg + (float) lay.wardDetailX(row, w, widthGu), y0 = (float) lay.wardDetailY(row, w, h, widthGu), bottom = y0 + h;
		boolean above = place == HotbarLayout.DetailPlace.ABOVE;
		// the clasp: on the edge that faces the Ward, level with its side vertex (or over its top vertex when above)
		boolean wardLeft = wx < x0 + w / 2;
		float ax = above ? Math.clamp(wx, x0 + 4, x0 + w - 4) : wardLeft ? x0 : x0 + w;
		float ay = above ? bottom : Math.clamp(wy, y0 + 4, bottom - 4);
		float prev = Fx.fade(a * d);
		int link = HudExtras.threadInk(Ui.link());
		g.pose().pushMatrix();
		if (travel && d < 1) {
			float k = 0.9f + 0.1f * d, slide = 4 * (1 - d);
			g.pose().translate(ax + (above ? 0 : wardLeft ? -slide : slide), ay + (above ? slide : 0)); // from the Ward outward
			g.pose().scale(k, k);
			g.pose().translate(-ax, -ay);
		}
		int fill = Ui.alpha(hc ? 255 : 218, Ui.mix(c.background(), c.deep(), 0.4f));
		if (!hc) Ui.glassShape(g, x0 - 1, y0 + 1, w + 2, h + 2, Ui.alpha(Ui.shade(0.35f), c.shadow()), 0);
		Ui.glassShape(g, x0, y0, w, h, fill, link);
		Ui.diamond(g, ax, ay, 3.6f, Ui.solid(link));
		// bars fill once as the card opens
		float grow = travel && detail.visible ? Ui.ease((now - detail.at) / 320f) : 1;
		float th = Ui.hair(g, BAR_TH);
		for (int i = 0, r = 0; i < 4; i++) {
			if (!hasRow(i)) continue;
			Piece pc = pieces[i];
			float ry = y0 + 3 + r++ * ROW, cy = ry + ROW / 2;
			float ix = x0 + 6, bx = ix + ICON + 3, px = bx + bar + 4 + pw, mx = px + 2 + 2.5f;
			boolean wears = pc.worn && pc.icon.isDamageableItem();
			int level = pc.worn && !creative ? pc.level : Durability.OK;
			int rgb = wear(c, level);
			if (i == weakest) { // the most worn: a soft band and a knot on the card's edge
				Ui.rect(g, x0 + 1.5f, ry + 0.5f, w - 3, ROW - 1, Ui.alpha(hc ? 0.28f : 0.13f, rgb));
				Ui.diamond(g, x0 + 3.2f, cy, 3.4f, Ui.solid(level == Durability.OK ? Ui.mix(c.selection(), Ui.WHITE, 0.25f) : rgb));
			}
			if (pc.worn) {
				if (a * d > 0.5f && !pc.icon.isEmpty()) NoctenHud.item(g, mc, pc.icon, ix, cy - ICON / 2, ICON / 16f, ItemOverlay.Shape.CREST);
			} else empty(g, i, ix, cy - ICON / 2, ICON, Ui.alpha(hc ? 0.6f : 0.34f, Ui.WHITE));
			// the worn part: a faint track the whole length
			int track = hc ? Ui.solid(Ui.mix(Ui.mix(c.background(), c.deep(), 0.4f), Ui.link(), pc.worn ? 0.34f : 0.22f))
					: Ui.alpha(pc.worn ? 0.3f : 0.16f, Ui.link());
			Ui.rect(g, bx, cy - th / 2, bar, th, track);
			if (!pc.worn) continue;
			if (!wears) { // does not wear: a full bar in the structure colour, a small diamond at its end, no number
				Ui.rect(g, bx, cy - th / 2, bar * grow, th, Ui.alpha(hc ? 1f : 0.7f, c.structure()));
				Ui.diamond(g, bx + bar, cy, 3.4f, Ui.solid(c.structure()));
				continue;
			}
			double pulse = Durability.pulse(level, now / 1000.0, reduced);
			int ink = level != Durability.OK ? Ui.alpha(hc ? 1f : (float) (0.85 + 0.15 * pulse), rgb)
					: Ui.solid(Ui.mix(c.selection(), Ui.WHITE, hc ? 0.4f : 0.25f));
			float len = (float) (bar * pc.left) * grow, lost = (float) (bar * pc.shown(now)) * grow;
			if (pc.left > 0) len = Math.max(len, 1); // a sliver stays visible down to 1%
			if (level != Durability.OK && Fx.lights()) Fx.glowLine(g, bx, cy, bx + Math.max(len, 2), cy, 6, Ui.alpha((float) (0.16 + 0.24 * pulse), rgb));
			if (lost > len + 0.05f) Ui.rect(g, bx + len, cy - th / 2, lost - len, th, Ui.alpha(0.8f, Ui.WHITE)); // the lost span, before it drains
			Ui.rect(g, bx, cy - th / 2, len, th, ink);
			int text = level == Durability.OK ? (hc ? Ui.WHITE : Ui.alpha(0.78f, Ui.WHITE))
					: Ui.solid(level == Durability.LOW ? c.durabilityLow() : c.dangerText());
			Ui.textRight(g, label(i), px, cy - 4.5f * PCT_K + 0.3f, PCT_K, text, Ui.STRONG);
			// never colour alone: a warning also gets a diamond after its number, an outline when low, solid when critical
			if (level == Durability.LOW) Ui.diamondRing(g, mx, cy, 5.4f, Ui.solid(c.durabilityLow()));
			else if (level == Durability.CRIT) Ui.diamond(g, mx, cy, 5f, Ui.solid(c.danger()));
		}
		g.pose().popMatrix();
		Fx.restore(prev);
	}

	/** An empty armour slot: the game's own silhouette for it (container/slot/helmet...), tinted and faint. */
	private static void empty(GuiGraphicsExtractor g, int i, float x, float y, float size, int argb) {
		int col = Fx.apply(argb);
		if ((col >>> 24) == 0) return;
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(size / 16f, size / 16f);
		HudBridge.blit(g, EMPTY[i], 0, 0, 16, 16, col);
		g.pose().popMatrix();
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

	/** The medallion's warning tag: the percentage and the level's diamond (the item is already in the medallion). */
	private static float handTagW() { return 3 + Ui.width(Ui.percent(handPct), Ui.STRONG, TAG_K) + 2.5f + 5 + 3; }

	/** The tag goes outward beside the medallion, or above it where the screen's edge is too near (the narrow fallback). */
	private static boolean handTagAbove(double handX, double widthGu, float tw) { return Math.abs(handX) + M + TAG_GAP + tw > widthGu / 2 - 4; }

	/**
	 * The offhand medallion: round glass with the held item inside (its count and cooldown veil drawn by
	 * {@link NoctenHud#item}), a durability arc on its lower rim, and for a warning a percentage tag beside it with the
	 * same diamond mark as the Ward's card (outline when low, solid when critical).
	 */
	static void drawMedallion(GuiGraphicsExtractor g, Minecraft mc, Player p, HotbarLayout lay, Gear row, Themes.Colors c, float cxg,
			boolean onThread, double widthGu, boolean reduced, long now) {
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
			int level = handLevel;
			double pulse = Durability.pulse(level, now / 1000.0, reduced);
			int rgb = wear(c, level);
			float r = M - 2.3f, th = Ui.hair(g, level == Durability.OK ? 1.2f : 1.6f);
			double half = 0.42 * Math.PI; // the lower rim, retracting toward the bottom
			// the worn part a faint track, what is left solid (the same rule as the Ward's card)
			HudExtras.arc(g, x, y, r, Math.PI - half, Math.PI + half, th, hc ? Ui.solid(Ui.mix(Ui.mix(c.background(), c.deep(), 0.4f), Ui.link(), 0.34f)) : Ui.alpha(0.3f, Ui.link()));
			if (level != Durability.OK && Fx.lights()) Fx.glowDiamond(g, x, y + r, 10 + 6 * (float) pulse, Ui.alpha((float) (0.35 * pulse), rgb));
			int ink = level == Durability.OK ? Ui.solid(Ui.mix(c.selection(), Ui.WHITE, hc ? 0.4f : 0.25f)) : Ui.alpha(hc ? 1f : (float) (0.8 + 0.2 * pulse), rgb);
			HudExtras.arc(g, x, y, r, Math.PI - half * left, Math.PI + half * left, th, ink);
		}
		g.pose().popMatrix();
		if (handLevel != Durability.OK && !st.isEmpty()) {
			float tw = handTagW(), tx, ty;
			if (handTagAbove(h.x(), widthGu, tw)) { tx = x - tw / 2; ty = y - M - 3 - TAG_H; }
			else { tx = h.x() < 0 ? x - M - TAG_GAP - tw : x + M + TAG_GAP; ty = y - TAG_H / 2; }
			int fill = Ui.alpha(hc ? 255 : 218, Ui.mix(c.background(), c.deep(), 0.4f));
			Ui.glassShape(g, tx, ty, tw, TAG_H, fill, HudExtras.threadInk(Ui.link()));
			boolean low = handLevel == Durability.LOW;
			int ink = Ui.solid(low ? c.durabilityLow() : c.dangerText());
			float lw = Ui.text(g, Ui.percent(handPct), tx + 3, ty + TAG_H / 2 - 4.5f * TAG_K + 0.3f, TAG_K, ink, Ui.STRONG);
			float mx = tx + 3 + lw + 2.5f + 2.5f, my = ty + TAG_H / 2;
			if (low) Ui.diamondRing(g, mx, my, 5.4f, Ui.solid(c.durabilityLow()));
			else Ui.diamond(g, mx, my, 5f, Ui.solid(c.danger()));
		}
		Fx.restore(prev);
	}
}
