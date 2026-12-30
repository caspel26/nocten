package dev.caspel.nocten.fabric;

import dev.caspel.nocten.core.Durability;
import dev.caspel.nocten.core.EffectPills;
import dev.caspel.nocten.core.HitFeedback;
import dev.caspel.nocten.core.LabelLayout;
import dev.caspel.nocten.core.HotbarLayout;
import dev.caspel.nocten.core.MapMath;
import dev.caspel.nocten.core.MapOptions;
import dev.caspel.nocten.core.Settings;
import dev.caspel.nocten.core.Themes;
import dev.caspel.nocten.core.Waypoint;
import dev.caspel.nocten.core.WorldMarker;
import java.util.Collection;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Side modules of the HUD: offhand, equipment, effect pills, compass (with the death marker), biome title, the
 * low-health vignette, the damage direction arc and the death marker in the world.
 */
final class HudExtras {
	private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
	private static final int[] armorHash = new int[4];
	private static long equipUntil;
	private static String lastBiome;
	private static long biomeUntil;
	private static String biomeName = "";

	private HudExtras() {}

	/** Draws one widget shifted by its Studio offset. */
	static void at(GuiGraphicsExtractor g, String id, double u, Runnable draw) {
		var o = NoctenState.offsets().get(id);
		g.pose().pushMatrix();
		g.pose().translate((float) (o.dx() * u), (float) (o.dy() * u));
		draw.run();
		g.pose().popMatrix();
	}

	static boolean critical(Player p) { return p.getHealth() + p.getAbsorptionAmount() <= 6; }

	/** {@code dy} shifts the bottom-anchored parts (see NoctenHud.bottomShift); top-anchored parts stay put. */
	static void draw(GuiGraphicsExtractor g, Minecraft mc, Player p, Settings.Profile prof, HotbarLayout lay, Themes.Colors c,
			int cx, double u, float dy, boolean combat, long now) {
		Settings.Features f = prof.features();
		boolean chrome = !(mc.gui.screen() instanceof Canvas cv) || cv.hudChrome();
		g.pose().pushMatrix();
		g.pose().translate(0, dy);
		if (f.offhand()) at(g, "offhand", u, () -> offhand(g, p, lay, cx, u));
		if (f.equipment()) at(g, "equipment", u, () -> equipment(g, mc, p, f, lay, c, cx, u, now));
		if (f.effects()) at(g, "effects", u, () -> effects(g, mc, p, lay, c, cx, u, true));
		if (critical(p)) criticalNumber(g, p, lay, c, cx, u);
		g.pose().popMatrix();
		Minimap.topPills = 0;
		if (f.effects() && chrome) at(g, "effects", u, () -> effects(g, mc, p, lay, c, cx, u, false));
		MapOptions map = f.map();
		if (mc.level != null) Waypoints.gather(p, mc.level, NoctenHud.frame);
		if (map.shown() && !combat && chrome) {
			MapTerrain.scan(mc, p, now);
			at(g, "minimap", u, () -> Minimap.draw(g, mc, p, map, c, u, now, NoctenHud.frameDt));
		}
		if (f.compass() && !combat && chrome) at(g, "compass", u, () -> compass(g, mc, p, c, cx, u));
		if (f.biomeTitle()) at(g, "biome", u, () -> biome(g, mc, p, c, cx, u, now));
		if (f.performance() && chrome) performance(g, mc, p, u);
		if (chrome && map.worldMarkers()) waypointMarkers(g, mc, p, c, u, now);
		if (chrome && !Waypoints.deathHere) deathMarker(g, mc, p, prof, c, u, now);
		if (critical(p)) criticalBorders(g, f, prof, c, u, now);
		if (f.damageDirection()) damageArc(g, p, prof, c, u, now);
	}

	/** FPS and ping, top left, off by default (DESIGN_SPEC "Laterali"). Ping only on a server. */
	private static void performance(GuiGraphicsExtractor g, Minecraft mc, Player p, double u) {
		String t = mc.getFps() + " fps";
		var conn = mc.getConnection();
		if (conn != null && !mc.isLocalServer()) {
			var info = conn.getPlayerInfo(p.getUUID());
			if (info != null) t += "   " + info.getLatency() + " ms";
		}
		NoctenHud.text(g, t, 12, 10.6, 0.86f, Ui.WHITE, u);
	}

	private static void item(GuiGraphicsExtractor g, Minecraft mc, ItemStack st, int x, int y, double u) { NoctenHud.item(g, mc, st, x, y, u); }

	private static void offhand(GuiGraphicsExtractor g, Player p, HotbarLayout lay, int cx, double u) {
		ItemStack st = p.getOffhandItem();
		if (st.isEmpty()) return;
		double ox = lay.offhandX();
		int x = cx + (int) Math.round((ox - 8) * u), y = (int) Math.round((lay.base(ox) - 14.5 - 8) * u); // the dock's baseline: equipment() uses this same y
		slot(g, x / u - 2, y / u - 2, u, NoctenState.colors(), false, true);
		item(g, Minecraft.getInstance(), st, x, y, u);
	}

	/** The glass plate under an offhand or armour piece: the same pill as the effects, so the left side reads as one family. */
	private static void plate(GuiGraphicsExtractor g, double x, double y, double w, double h, double u, Themes.Colors c, boolean warn) {
		boolean hc = Ui.highContrast();
		int fill = Ui.alpha(hc ? 0xF0 : Ui.tinted(0xB0), Ui.mix(c.background(), c.deep(), 0.4f));
		int edge = warn ? Ui.alpha(0.7f, c.dangerText()) : Ui.alpha(hc ? 0x90 : Ui.edge(0x1C), 0xFFFFFF);
		g.pose().pushMatrix();
		g.pose().scale((float) u, (float) u);
		Ui.spriteN(g, "pill", (float) x, (float) y, (float) w, (float) h, fill);
		Ui.spriteN(g, "pill_ring", (float) x, (float) y, (float) w, (float) h, edge);
		g.pose().popMatrix();
	}

	private static void equipment(GuiGraphicsExtractor g, Minecraft mc, Player p, Settings.Features f, HotbarLayout lay, Themes.Colors c,
			int cx, double u, long now) {
		boolean changed = false;
		for (int i = 0; i < 4; i++) {
			ItemStack st = p.getItemBySlot(ARMOR[i]);
			int h = st.isEmpty() ? 0 : st.getItem().hashCode() * 31 + (st.getMaxDamage() > 0 ? 1 : 0);
			if (h != armorHash[i]) { armorHash[i] = h; changed = true; }
		}
		if (changed) equipUntil = now + 4000;
		boolean timed = now < equipUntil;
		// The equipment dock, in the style of an RPG equipment bar: four framed slots (helmet, chest, legs, boots) side by side
		// on the offhand slot's baseline, each with a gauge under it; the percentage only for a piece that is nearly gone.
		boolean any = false, anyCrit = false;
		int[] lv = new int[4];
		double[] left = new double[4];
		for (int i = 0; i < 4; i++) {
			ItemStack st = p.getItemBySlot(ARMOR[i]);
			if (st.isEmpty()) continue;
			any = true;
			left[i] = Durability.left(st.getDamageValue(), st.getMaxDamage());
			lv[i] = st.isDamageableItem() ? Durability.level(left[i]) : Durability.OK;
			anyCrit |= lv[i] != Durability.OK;
		}
		if (!any || !(anyCrit || timed || f.fullEquipmentSet())) return;
		double right = lay.offhandX() - 10 - 9, rowW = 4 * 20 + 3 * 4;
		double x0 = Math.max(right - rowW, -cx / u + 6), by = lay.base(lay.offhandX());
		int y = (int) Math.round((by - 14.5 - 8) * u);
		for (int i = 0; i < 4; i++) {
			ItemStack st = p.getItemBySlot(ARMOR[i]);
			double sx = x0 + i * 24;
			boolean crit = lv[i] != Durability.OK && !st.isEmpty();
			slot(g, cx / u + sx, y / u - 2, u, c, crit, !st.isEmpty());
			if (st.isEmpty()) continue;
			item(g, mc, st, cx + (int) Math.round((sx + 2) * u), y, u);
			if (st.isDamageableItem()) gauge(g, cx / u + sx + 2, y / u + 18.2, 16, left[i], lv[i], u, c);
			if (crit) {
				String t = Math.round(left[i] * 100) + "%";
				float a = (float) (0.72 + 0.28 * Durability.pulse(lv[i], now / 1000.0, NoctenState.settings().active().reducedMotion()));
				int rgb = lv[i] == Durability.CRIT ? c.dangerText() : c.durabilityLow();
				NoctenHud.text(g, t, cx / u + sx + 10 - Ui.width(t, Ui.STRONG, 0.85f) / 2, y / u - 10.5, 0.85f, Ui.alpha(a, rgb), u);
			}
		}
	}

	/** One framed slot: a dark square, thin edge, corner brackets in the theme's thread colour and a small diamond on the top edge. */
	private static void slot(GuiGraphicsExtractor g, double x, double y, double u, Themes.Colors c, boolean warn, boolean filled) {
		boolean hc = Ui.highContrast();
		int accent = warn ? c.dangerText() : c.structure();
		g.pose().pushMatrix();
		g.pose().scale((float) u, (float) u);
		float fx = (float) x, fy = (float) y;
		Ui.rect(g, fx, fy, 20, 20, Ui.alpha(hc ? 0xF0 : Ui.tinted(filled ? 0xC8 : 0x88), Ui.mix(c.deep(), c.background(), 0.25f)));
		int edge = Ui.alpha(hc ? 0xA0 : Ui.edge(filled ? 0x34 : 0x1C), 0xFFFFFF);
		Ui.rect(g, fx, fy, 20, 0.7f, edge); Ui.rect(g, fx, fy + 19.3f, 20, 0.7f, edge);
		Ui.rect(g, fx, fy, 0.7f, 20, edge); Ui.rect(g, fx + 19.3f, fy, 0.7f, 20, edge);
		int br = Ui.alpha(filled ? 0.95f : 0.45f, accent);
		for (int k = 0; k < 4; k++) { // corner brackets, 4 gu arms
			float bx = (k & 1) == 0 ? fx - 0.6f : fx + 20.6f - 4, by = (k & 2) == 0 ? fy - 0.6f : fy + 20.6f - 1;
			float cx2 = (k & 1) == 0 ? fx - 0.6f : fx + 20.6f - 1, cy2 = (k & 2) == 0 ? fy - 0.6f : fy + 20.6f - 4;
			Ui.rect(g, bx, by, 4, 1, br);
			Ui.rect(g, cx2, cy2, 1, 4, br);
		}
		Ui.diamond(g, fx + 10, fy - 0.6f, 2.6f, Ui.alpha(filled ? 1f : 0.5f, warn ? c.dangerText() : c.selection()));
		g.pose().popMatrix();
	}

	/** The gauge under an armour piece: a dark track and a fill in the colour of its wear level. */
	private static void gauge(GuiGraphicsExtractor g, double x, double y, double w, double left, int level, double u, Themes.Colors c) {
		g.pose().pushMatrix();
		g.pose().scale((float) u, (float) u);
		Ui.rect(g, (float) x, (float) y, (float) w, 1.6f, Ui.alpha(0xB0, 0x000000));
		int rgb = level == Durability.CRIT ? c.dangerText() : level != Durability.OK ? c.durabilityLow() : c.structure();
		Ui.rect(g, (float) x, (float) y, (float) (w * Math.max(0.04, Math.min(1, left))), 1.6f, Ui.solid(rgb));
		g.pose().popMatrix();
	}

	/** The longest duration seen for each active effect, so a pill's ring can show how much is left. */
	private static final java.util.Map<net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect>, Integer> longest = new java.util.HashMap<>();
	private static final String[] TIMES = new String[3600], SECONDS = new String[11];

	/**
	 * Status effects as glass pills (icon, time, the level as a small numeral, a thin ring around the icon that
	 * empties): a tidy stack in the top right, 4 gu apart. Under 10 s a pill moves beside the food row and breathes.
	 * {@code bottom} picks which of the two groups this call draws (they sit in different anchors).
	 */
	private static void effects(GuiGraphicsExtractor g, Minecraft mc, Player p, HotbarLayout lay, Themes.Colors c, int cx, double u, boolean bottom) {
		Collection<MobEffectInstance> list = p.getActiveEffects();
		if (bottom) trackLongest(list);
		double W = g.guiWidth() / u, row = 0, gx = lay.foodRight();
		long now = Fx.millis();
		boolean reduced = NoctenState.settings().active().reducedMotion();
		g.pose().pushMatrix();
		g.pose().scale((float) u, (float) u);
		for (MobEffectInstance e : list) {
			if (!e.isVisible()) continue;
			boolean inf = e.isInfiniteDuration(), shortLeft = EffectPills.runningOut(e.getDuration(), inf);
			if (shortLeft != bottom) continue;
			String t = inf ? "\u221E" : shortLeft ? seconds(e.getDuration()) : time(e.getDuration());
			String num = EffectPills.roman(e.getAmplifier());
			float tw = Ui.width(t, Ui.STRONG, 0.86f), nw = num.isEmpty() ? 0 : Ui.width(num, Ui.STRONG, 0.62f);
			float pw = (float) EffectPills.width(tw, nw), ph = (float) EffectPills.HEIGHT;
			Integer max = longest.get(e.getEffect());
			double ring = EffectPills.ring(e.getDuration(), max == null ? 0 : max, inf);
			float x, y;
			// level with the end of the food row, continuing it to the right
			if (shortLeft) { x = (float) (cx / u + gx); y = (float) (lay.rowY(lay.foodX(9)) - ph / 2); gx += pw + EffectPills.GAP; }
			else { x = (float) (W - 8 - pw); y = (float) EffectPills.stackY((int) row++, 8); Minimap.topPills = (int) row; }
			pill(g, e, x, y, pw, ph, t, tw, num, ring, shortLeft, c, EffectPills.breath(now / 1000.0, reduced));
		}
		g.pose().popMatrix();
	}

	private static void trackLongest(Collection<MobEffectInstance> list) {
		int seen = 0;
		for (MobEffectInstance e : list) {
			seen++;
			Integer was = longest.get(e.getEffect());
			if (was == null || e.getDuration() > was) longest.put(e.getEffect(), e.getDuration());
		}
		if (longest.size() > seen) longest.keySet().removeIf(k -> list.stream().noneMatch(e -> e.getEffect().equals(k)));
	}

	private static final java.util.Map<net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect>, Identifier> sprites = new java.util.HashMap<>();

	private static Identifier sprite(MobEffectInstance e) {
		Identifier s = sprites.get(e.getEffect());
		if (s == null) {
			Identifier id = Identifier.parse(e.getEffect().getRegisteredName());
			sprites.put(e.getEffect(), s = Identifier.fromNamespaceAndPath(id.getNamespace(), "mob_effect/" + id.getPath()));
		}
		return s;
	}

	/** One pill in gu: glass body, icon with its ring on the left cap, time, numeral. */
	private static void pill(GuiGraphicsExtractor g, MobEffectInstance e, float x, float y, float w, float h, String t, float tw, String num,
			double ring, boolean shortLeft, Themes.Colors c, double breath) {
		boolean hc = Ui.highContrast();
		int fill = Ui.alpha(hc ? 0xF0 : Ui.tinted(0xC4), Ui.mix(c.background(), c.deep(), 0.4f));
		int edge = Ui.alpha(hc ? 0x90 : Ui.edge(0x1C), 0xFFFFFF);
		if (shortLeft && Fx.lights() && breath > 0) Fx.glow(g, x + w / 2, y + h / 2, w + 18, h + 14, Ui.alpha((float) (0.28 * breath), c.danger()));
		Ui.spriteN(g, "pill", x, y, w, h, fill);
		Ui.spriteN(g, "pill_ring", x, y, w, h, shortLeft ? Ui.alpha(0.35f + 0.35f * (float) breath, c.dangerText()) : edge);
		float icx = x + 4 + 6.5f, icy = y + h / 2;
		g.pose().pushMatrix();
		g.pose().translate(icx - 4.5f, icy - 4.5f);
		g.pose().scale(9 / 18f, 9 / 18f);
		int tint = Fx.apply(0xFFFFFFFF); // fades with the HUD (recording mode)
		if ((tint >>> 24) != 0) HudBridge.blit(g, sprite(e), 0, 0, 18, 18, tint);
		g.pose().popMatrix();
		int ringRgb = shortLeft ? c.dangerText() : Ui.mix(c.selection(), 0xFFFFFF, 0.5f);
		circle(g, icx, icy, 6.2f, 1, 0.9f, Ui.alpha(hc ? 0.45f : 0.18f, 0xFFFFFF));
		circle(g, icx, icy, 6.2f, ring, 1.1f, Ui.alpha(0.95f, ringRgb));
		float tx = x + 4 + 13 + 3;
		Ui.text(g, t, tx, y + 4.1f, 0.86f, Ui.solid(shortLeft ? c.dangerText() : 0xFFFFFF), Ui.STRONG, true);
		if (!num.isEmpty()) Ui.text(g, num, tx + tw + 3, y + 5.4f, 0.62f, hc ? Ui.WHITE : Ui.alpha(0xD0, Ui.mix(c.structure(), 0xFFFFFF, 0.5f)), Ui.STRONG, true);
	}

	private static final int CIRCLE = 20;
	private static final float[] CX = new float[CIRCLE + 1], CY = new float[CIRCLE + 1];
	static {
		for (int i = 0; i <= CIRCLE; i++) { double a = 2 * Math.PI * i / CIRCLE; CX[i] = (float) Math.sin(a); CY[i] = (float) -Math.cos(a); }
	}

	/** A ring from the top, clockwise, for {@code share} of the way round. */
	private static void circle(GuiGraphicsExtractor g, float cx, float cy, float r, double share, float th, int argb) {
		double end = Math.clamp(share, 0, 1) * CIRCLE;
		int whole = (int) end;
		for (int i = 0; i < whole; i++) Ui.line(g, cx + CX[i] * r, cy + CY[i] * r, cx + CX[i + 1] * r, cy + CY[i + 1] * r, th, argb);
		double rest = end - whole;
		if (rest > 0.02 && whole < CIRCLE) {
			double a = 2 * Math.PI * end / CIRCLE;
			Ui.line(g, cx + CX[whole] * r, cy + CY[whole] * r, cx + (float) Math.sin(a) * r, cy - (float) Math.cos(a) * r, th, argb);
		}
	}

	private static String seconds(int ticks) {
		int s = Math.clamp((ticks + 19) / 20, 0, 10);
		String v = SECONDS[s];
		return v != null ? v : (SECONDS[s] = s + "s");
	}

	private static String time(int ticks) {
		int s = ticks / 20;
		if (s >= 3600) return (s / 3600) + "h";
		String v = TIMES[s];
		return v != null ? v : (TIMES[s] = (s / 60) + ":" + String.format("%02d", s % 60));
	}

	private static final String[] DIR = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};

	/** Compass as in ui/01: N in the highlight colour, intercardinals smaller, white ticks every 15 degrees, a marker on top. */
	private static void compass(GuiGraphicsExtractor g, Minecraft mc, Player p, Themes.Colors c, int cx, double u) {
		double yaw = ((p.getYRot() % 360) + 540) % 360; // 0 = north (-Z), clockwise
		double cxg = cx / u, span = 62, px = 1.35;
		compassMarks(mc, p, c, cxg, yaw, span, px);
		for (int a = 0; a < 360; a += 15) {
			double d = ((a - yaw + 540) % 360) - 180;
			if (Math.abs(d) > span) continue;
			double x = cxg + d * px;
			float fade = (float) Math.min(1, (1 - Math.abs(d) / span) * 1.8);
			for (int m = 0; m < marks; m++) fade *= (float) Math.clamp((Math.abs(x - markX[m]) - 3.5) / 4, 0, 1); // make room for the markers
			if (a % 45 == 0) {
				String t = DIR[a / 45];
				float k = t.length() > 1 ? 0.78f : 0.98f;
				int col = Ui.alpha(fade, a == 0 ? c.highlight() : 0xFFFFFF);
				NoctenHud.text(g, t, x - Ui.width(t, Ui.STRONG, k) / 2, t.length() > 1 ? 11.4 : 10.4, k, col, u);
			} else {
				g.pose().pushMatrix();
				g.pose().scale((float) u, (float) u);
				Ui.rect(g, (float) x - 0.9f, 11, 1.8f, 5, Ui.alpha(0.6f * fade, c.shadow()));
				Ui.rect(g, (float) x - 0.4f, 11.4f, 0.8f, 4.2f, Ui.alpha(fade, 0xFFFFFF));
				g.pose().popMatrix();
			}
		}
		g.pose().pushMatrix();
		g.pose().scale((float) u, (float) u);
		Ui.spriteF(g, "caret", (float) cxg - 3.6f, 2.2f, 7.2f, 7.2f, Ui.alpha(0x99, c.shadow()));
		Ui.spriteF(g, "caret", (float) cxg - 2.8f, 2.8f, 5.6f, 5.6f, Ui.solid(c.highlight()));
		g.pose().popMatrix();
		if (marks > 0) compassMarkers(g, cxg, u);
		String xyz = p.blockPosition().getX() + "   " + p.blockPosition().getY() + "   " + p.blockPosition().getZ();
		NoctenHud.text(g, xyz, cxg - Ui.width(xyz, Ui.STRONG, 0.9f) / 2, 22.6, 0.9f, 0xFFFFFFFF, u);
	}

	private static void biome(GuiGraphicsExtractor g, Minecraft mc, Player p, Themes.Colors c, int cx, double u, long now) {
		if (mc.level == null) return;
		String key = mc.level.getBiome(p.blockPosition()).getRegisteredName();
		if (!key.equals(lastBiome)) {
			if (lastBiome != null) {
				Identifier id = Identifier.parse(key);
				biomeName = Component.translatable("biome." + id.getNamespace() + "." + id.getPath()).getString();
				biomeUntil = now + 4000;
			}
			lastBiome = key;
		}
		if (now >= biomeUntil) return;
		long age = biomeUntil - now;
		float a = Math.min(1f, Math.min((4000 - age) / 300f, age / 600f));
		float k = 2.2f;
		NoctenHud.text(g, biomeName, cx / u - Ui.width(biomeName, Ui.NAMES, k) / 2, 46, k, Ui.alpha(a, 0xFFFFFF), u, Ui.NAMES);
	}

	private static void criticalNumber(GuiGraphicsExtractor g, Player p, HotbarLayout lay, Themes.Colors c, int cx, double u) {
		String hpText = Integer.toString((int) Math.ceil(p.getHealth()));
		NoctenHud.text(g, hpText, cx / u + lay.heartsLeft() - 1 - Ui.width(hpText, Ui.NAMES, 1.7f), lay.rowY(lay.slotX(1)) - 7, 1.7f, 0xFF000000 | c.dangerText(), u, Ui.NAMES);
	}

	/**
	 * Low health ("Red edges at low health"): a soft red vignette reaching 28 gu in from every edge, 12..18% at the
	 * middle of the edges and up to 32% in the corners, breathing slowly (steady with Reduced motion). High contrast
	 * draws no soft light: thin crisp borders instead, as before.
	 */
	private static void criticalBorders(GuiGraphicsExtractor g, Settings.Features f, Settings.Profile prof, Themes.Colors c, double u, long now) {
		if (!f.criticalBorders()) return;
		int w = g.guiWidth(), h = g.guiHeight();
		if (!Fx.lights()) {
			double pulse = prof.reducedMotion() ? 0.5 : 0.5 + 0.5 * Math.sin(now / 1000.0 * Math.PI * 2);
			int col = Ui.alpha((int) (60 + 70 * pulse), c.danger()), t = Math.max(2, (int) Math.round(3 * h / 360.0));
			g.fill(0, 0, w, t, col);
			g.fill(0, h - t, w, h, col);
			g.fill(0, t, t, h - t, col);
			g.fill(w - t, t, w, h - t, col);
			return;
		}
		double s = now / 1000.0;
		float edge = (float) HitFeedback.vignetteEdge(s, prof.reducedMotion());
		float corner = (float) HitFeedback.cornerExtra(edge, HitFeedback.vignetteCorner(s, prof.reducedMotion()));
		// the glow_line profile has faded to about 5% at 0.62 of its half width: the band is wide enough to reach depth d
		float d = (float) (HitFeedback.VIGNETTE_DEPTH * u), band = 3.2f * d;
		int col = Ui.alpha(edge, c.danger());
		Fx.glowLine(g, 0, 0, w, 0, band, col);
		Fx.glowLine(g, 0, h, w, h, band, col);
		Fx.glowLine(g, 0, 0, 0, h, band, col);
		Fx.glowLine(g, w, 0, w, h, band, col);
		if (corner > 0) {
			int cc = Ui.alpha(corner, c.danger());
			float k = 3.2f * d;
			Fx.glow(g, 0, 0, k, k, cc);
			Fx.glow(g, w, 0, k, k, cc);
			Fx.glow(g, 0, h, k, k, cc);
			Fx.glow(g, w, h, k, k, cc);
		}
	}

	// ---- damage direction ----
	private static final double[] AP = new double[2], AQ = new double[2];

	/**
	 * A short thin arc on the screen edge toward the last thing that hurt the player, fading over 250 ms. It follows the
	 * view while it fades (turning toward the attacker moves it to the top). Reduced motion: a brief soft tint on that
	 * side of the screen instead. High contrast: the crisp arc without its glow.
	 */
	private static void damageArc(GuiGraphicsExtractor g, Player p, Settings.Profile prof, Themes.Colors c, double u, long now) {
		if (!HudSignals.hasSource() || !HudSignals.hit.active(now)) return;
		double ms = HudSignals.hit.progress(now) * HitFeedback.ARC_MS;
		float a = (float) HitFeedback.arcAlpha(ms);
		if (a <= 0.01f) return;
		double ang = HitFeedback.relativeAngle(HudSignals.sourceX() - p.getX(), HudSignals.sourceZ() - p.getZ(), p.getYRot());
		float W = (float) (g.guiWidth() / u), H = (float) (g.guiHeight() / u), mx = W / 2, my = H / 2;
		int rgb = Ui.mix(c.danger(), 0xFFFFFF, 0.2f);
		g.pose().pushMatrix();
		g.pose().scale((float) u, (float) u);
		if (prof.reducedMotion()) {
			// the side it came from, softly tinted: top for ahead, bottom (above the hotbar) for behind
			float k = (float) (0.22 * (1 - ms / HitFeedback.ARC_MS));
			double abs = Math.abs(ang);
			if (abs <= 45) Fx.glowLine(g, 0, 0, W, 0, 70, Ui.alpha(k, c.danger()));
			else if (abs >= 135) Fx.glowLine(g, 0, H, W, H, 70, Ui.alpha(k, c.danger()));
			else if (ang > 0) Fx.glowLine(g, W, 0, W, H, 70, Ui.alpha(k, c.danger()));
			else Fx.glowLine(g, 0, 0, 0, H, 70, Ui.alpha(k, c.danger()));
			g.pose().popMatrix();
			return;
		}
		double rx = mx - 26, top = my - 26, bottom = Math.min(my - 26, 92);
		int n = 8;
		double span = 13;
		for (int i = 0; i < n; i++) {
			HitFeedback.arcPoint(ang - span + 2 * span * i / n, rx, top, bottom, AP);
			HitFeedback.arcPoint(ang - span + 2 * span * (i + 1) / n, rx, top, bottom, AQ);
			float win = (float) Math.sin(Math.PI * (i + 0.5) / n);
			float x0 = mx + (float) AP[0], y0 = my + (float) AP[1], x1 = mx + (float) AQ[0], y1 = my + (float) AQ[1];
			if (Fx.lights()) Fx.glowLine(g, x0, y0, x1, y1, 10, Ui.alpha(0.45f * a * win, c.danger()));
			Ui.line(g, x0, y0, x1, y1, 1.6f + 0.8f * win, Ui.alpha(a * (0.35f + 0.65f * win), rgb));
		}
		g.pose().popMatrix();
	}

	// ---- death marker ----
	private static final double[] MP = new double[3];
	private static int lastMetres = -1;
	private static String metres = "";

	private static String metres(double d) {
		int m = (int) Math.round(d);
		if (m != lastMetres) { lastMetres = m; metres = m + " m"; }
		return metres;
	}

	/**
	 * After a respawn, where the player died: a faint diamond floating over the spot (clamped to the screen edges,
	 * above the hotbar, when it is off screen or behind), with the distance under it. It fades out within 6 blocks.
	 */
	private static void deathMarker(GuiGraphicsExtractor g, Minecraft mc, Player p, Settings.Profile prof, Themes.Colors c, double u, long now) {
		WorldMarker m = HudSignals.death;
		if (mc.level == null || !m.active(p.getX(), p.getY(), p.getZ(), HudSignals.dimension(mc.level), now)) return;
		double dist = m.distance(p.getX(), p.getY(), p.getZ());
		float fade = (float) WorldMarker.fade(dist);
		if (fade <= 0.01f) return;
		var cam = mc.gameRenderer.mainCamera();
		var at = cam.position();
		float fov = cam.getFov();
		if (!(fov > 1)) fov = mc.options.fov().get();
		double bob = Fx.travel() ? 0.12 * Math.sin(now / 1000.0 * 1.6) : 0;
		float W = (float) (g.guiWidth() / u), H = (float) (g.guiHeight() / u);
		WorldMarker.project(m.x() - at.x, m.y() + 1.3 + bob - at.y, m.z() - at.z, cam.yRot(), cam.xRot(), fov, W, H, 18, 44, 112, MP);
		boolean onScreen = MP[2] > 0;
		float x = (float) MP[0], y = (float) MP[1], a = fade * (onScreen ? 0.85f : 0.7f);
		int rgb = Ui.mix(c.dangerText(), 0xFFFFFF, 0.35f);
		g.pose().pushMatrix();
		g.pose().scale((float) u, (float) u);
		float size = onScreen ? 12 : 9;
		if (Fx.lights()) Fx.glowDiamond(g, x, y, size * 2.6f, Ui.alpha(0.30f * a, c.danger()));
		Ui.diamond(g, x, y, size + 2.4f, Ui.alpha(Ui.shade(0.55f) * a, c.shadow()));
		Ui.diamondRing(g, x, y, size, Ui.alpha(a, rgb));
		Ui.diamond(g, x, y, size * 0.36f, Ui.alpha(a, rgb));
		String t = metres(dist);
		float tw = Ui.width(t, Ui.STRONG, 0.78f);
		float tx = Math.clamp(x - tw / 2, 4, W - 4 - tw);
		Ui.text(g, t, tx, y + size / 2 + 3.5f, 0.78f, Ui.alpha(a, 0xFFFFFF), Ui.STRONG, true);
		g.pose().popMatrix();
	}

	// ---- markers on the compass strip: waypoints of this dimension, and the session death marker ----
	private static final int MARKS = Waypoints.MAX + 1;
	private static final double[] markX = new double[MARKS], markDist = new double[MARKS];
	private static final int[] markRgb = new int[MARKS];
	private static final float[] markAlpha = new float[MARKS];
	private static final String[] markName = new String[MARKS];
	private static final boolean[] markIn = new boolean[MARKS];
	private static int marks;

	/**
	 * Where each marker sits on the compass strip, in gu (held at the strip's edge when outside it): the visible
	 * waypoints of this world and dimension (nearest first), and the death marker when no Death waypoint took its place.
	 */
	private static void compassMarks(Minecraft mc, Player p, Themes.Colors c, double cxg, double yaw, double span, double px) {
		marks = 0;
		if (mc.level == null) return;
		for (int i = 0; i < Waypoints.nearCount && marks < MARKS; i++) {
			Waypoint w = Waypoints.near[i];
			double dist = Waypoints.nearDist[i];
			float fade = (float) WorldMarker.fade(dist);
			if (fade <= 0.01f) continue;
			mark(cxg, yaw, span, px, WorldMarker.compassBearing(w.x() + 0.5 - p.getX(), w.z() + 0.5 - p.getZ()), dist, fade, Minimap.colour(w, c), w.name());
		}
		WorldMarker m = HudSignals.death;
		if (!Waypoints.deathHere && marks < MARKS && m.active(p.getX(), p.getY(), p.getZ(), HudSignals.dimension(mc.level), Fx.millis())) {
			double dist = m.distance(p.getX(), p.getY(), p.getZ());
			if (WorldMarker.fade(dist) > 0.01)
				mark(cxg, yaw, span, px, WorldMarker.compassBearing(m.x() - p.getX(), m.z() - p.getZ()), dist, (float) WorldMarker.fade(dist),
					Ui.mix(c.dangerText(), 0xFFFFFF, 0.35f), null);
		}
	}

	private static void mark(double cxg, double yaw, double span, double px, double bearing, double dist, float fade, int rgb, String name) {
		double d = HitFeedback.wrap(bearing - yaw);
		markX[marks] = cxg + Math.clamp(d, -(span - 4), span - 4) * px;
		markIn[marks] = Math.abs(d) < span - 4;
		markDist[marks] = dist;
		markRgb[marks] = rgb;
		markAlpha[marks] = fade * (markIn[marks] ? 1f : 0.6f);
		markName[marks] = name;
		marks++;
	}

	/**
	 * The markers on the compass strip: small diamonds in their colours; the one nearest the centre of the strip (the
	 * way you face) also gets its name and distance under the coordinates.
	 */
	private static void compassMarkers(GuiGraphicsExtractor g, double cxg, double u) {
		Themes.Colors c = NoctenState.shownColors();
		int focus = -1;
		for (int m = 0; m < marks; m++) if (markIn[m] && (focus < 0 || Math.abs(markX[m] - cxg) < Math.abs(markX[focus] - cxg))) focus = m;
		g.pose().pushMatrix();
		g.pose().scale((float) u, (float) u);
		for (int m = marks - 1; m >= 0; m--) {
			float a = markAlpha[m];
			Ui.diamond(g, (float) markX[m], 13.5f, 8.4f, Ui.alpha(Ui.shade(0.6f) * a, c.shadow()));
			Ui.diamond(g, (float) markX[m], 13.5f, m == focus ? 6.8f : 6.2f, Ui.alpha(a, markRgb[m]));
		}
		g.pose().popMatrix();
		if (focus < 0 || Math.abs(markX[focus] - cxg) > 30) return;
		String t = metres(markDist[focus]);
		float k = 0.74f, a = 0.9f * markAlpha[focus];
		if (markName[focus] == null) { NoctenHud.text(g, t, cxg - Ui.width(t, Ui.STRONG, k) / 2, 32.2, k, Ui.alpha(a, markRgb[focus]), u); return; }
		float nw = Ui.width(markName[focus], Ui.STRONG, k), tw = Ui.width(t, Ui.STRONG, k), x0 = (float) (cxg - (nw + 5 + tw) / 2);
		NoctenHud.text(g, markName[focus], x0, 32.2, k, Ui.alpha(a, markRgb[focus]), u);
		NoctenHud.text(g, t, x0 + nw + 5, 32.2, k, Ui.alpha(a, 0xFFFFFF), u);
	}

	// ---- waypoints floating in the world ----
	private static final int[] wpMetres = new int[Waypoints.MAX];
	private static final String[] wpLabel = new String[Waypoints.MAX];
	private static final float[] wpX = new float[Waypoints.MAX], wpY = new float[Waypoints.MAX], wpSize = new float[Waypoints.MAX], wpA = new float[Waypoints.MAX],
		wpNw = new float[Waypoints.MAX], wpDw = new float[Waypoints.MAX], wpLx = new float[Waypoints.MAX], wpLy = new float[Waypoints.MAX], wpLw = new float[Waypoints.MAX];
	private static final boolean[] wpOn = new boolean[Waypoints.MAX], wpShow = new boolean[Waypoints.MAX], wpDraw = new boolean[Waypoints.MAX];

	private static String wpDistance(int slot, double d) {
		int m = (int) Math.round(d);
		if (wpLabel[slot] == null || wpMetres[slot] != m) { wpMetres[slot] = m; wpLabel[slot] = MapMath.distance(d); }
		return wpLabel[slot];
	}

	/**
	 * Settings > Map > Waypoints in the world: a diamond floating 1.2 blocks over each visible waypoint, with its name
	 * and distance, smaller when far (core MapMath.markerScale), held at the screen's sides when it is off to the side,
	 * hidden when it is behind you, fading out within 6 blocks. Reduced motion: no bob. High contrast: no halo.
	 */
	private static void waypointMarkers(GuiGraphicsExtractor g, Minecraft mc, Player p, Themes.Colors c, double u, long now) {
		if (mc.level == null || Waypoints.nearCount == 0) return;
		var cam = mc.gameRenderer.mainCamera();
		var at = cam.position();
		float fov = cam.getFov();
		if (!(fov > 1)) fov = mc.options.fov().get();
		float W = (float) (g.guiWidth() / u), H = (float) (g.guiHeight() / u);
		double bob = Fx.travel() ? 0.1 * Math.sin(now / 1000.0 * 1.4) : 0;
		g.pose().pushMatrix();
		g.pose().scale((float) u, (float) u);
		float k = 0.78f;
		int n = Waypoints.nearCount;
		for (int i = 0; i < n; i++) { // first pass, nearest first: project and size each label so crowded ones can be spread out
			Waypoint w = Waypoints.near[i];
			double dist = Waypoints.nearDist[i];
			float fade = (float) WorldMarker.fade(dist);
			wpShow[i] = wpDraw[i] = false;
			if (fade <= 0.01f) continue;
			double dx = w.x() + 0.5 - at.x, dy = w.y() + 1.2 + bob - at.y, dz = w.z() + 0.5 - at.z;
			if (WorldMarker.depth(dx, dy, dz, cam.yRot(), cam.xRot()) <= 0.2) continue; // behind: hidden
			WorldMarker.project(dx, dy, dz, cam.yRot(), cam.xRot(), fov, W, H, 18, 44, 112, MP);
			boolean onScreen = MP[2] > 0;
			float x = (float) MP[0], y = (float) MP[1];
			float size = (float) ((onScreen ? 11 : 8.5) * MapMath.markerScale(dist));
			String d = wpDistance(i, dist);
			float dw = Ui.width(d, Ui.STRONG, 0.7f), nw = onScreen ? Ui.width(w.name(), Ui.STRONG, k) : 0;
			float total = onScreen ? nw + 4 + dw : dw;
			wpX[i] = x; wpY[i] = y; wpSize[i] = size; wpA[i] = fade * (onScreen ? 0.95f : 0.75f); wpOn[i] = onScreen; wpNw[i] = nw; wpDw[i] = dw;
			wpLx[i] = Math.clamp(x - total / 2, 4, W - 4 - total);
			wpLy[i] = y + size / 2 + 3.2f;
			wpLw[i] = total;
			wpShow[i] = wpDraw[i] = true;
		}
		LabelLayout.place(wpLx, wpLy, wpLw, 8f, n, wpShow); // labels never overlap; a crowded one is left off (its diamond stays)
		for (int i = n - 1; i >= 0; i--) {
			if (!wpDraw[i]) continue;
			Waypoint w = Waypoints.near[i];
			float x = wpX[i], y = wpY[i], size = wpSize[i], a = wpA[i];
			int rgb = Minimap.colour(w, c);
			if (Fx.lights()) Fx.glowDiamond(g, x, y, size * 2.6f, Ui.alpha(0.26f * a, rgb));
			Ui.diamond(g, x, y, size + 2.4f, Ui.alpha(Ui.shade(0.55f) * a, c.shadow()));
			Ui.diamondRing(g, x, y, size, Ui.alpha(a, rgb));
			Ui.diamond(g, x, y, size * 0.42f, Ui.alpha(a, rgb));
			if (!wpShow[i]) continue;
			String d = wpDistance(i, Waypoints.nearDist[i]);
			float tx = wpLx[i], ty = wpLy[i];
			if (wpOn[i]) {
				Ui.text(g, w.name(), tx, ty, k, Ui.alpha(a, 0xFFFFFF), Ui.STRONG, true);
				Ui.text(g, d, tx + wpNw[i] + 4, ty + 0.6f, 0.7f, Ui.alpha(a, Ui.mix(rgb, 0xFFFFFF, 0.45f)), Ui.STRONG, true);
			} else Ui.text(g, d, tx, ty, 0.7f, Ui.alpha(a, 0xFFFFFF), Ui.STRONG, true);
		}
		g.pose().popMatrix();
	}
}
