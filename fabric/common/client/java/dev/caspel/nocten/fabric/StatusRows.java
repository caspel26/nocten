package dev.caspel.nocten.fabric;

import dev.caspel.nocten.core.HotbarLayout;
import dev.caspel.nocten.core.Themes;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/**
 * Hearts, absorption and food drawn by Nocten (DESIGN_SPEC "Vita, livello, fame", prototype hud.js): 9x9 sprites from
 * the approved prototype on the row 35.5 gu above the thread, hearts from x = -92 and food from x = 20 with a step of 8,
 * a 1 gu dark drop shadow, lost hearts held solid white for 140 ms then drained as a translucent ghost over 380 ms
 * (audit #16/#17, core HitFeedback), absorption one row (8 gu) higher,
 * more than 20 HP compacted to ten hearts with "hp / max" above the hearts, and a shake at 4 HP or less. Poison, wither and
 * frost swap or tint the heart sprite; the Hunger effect uses the pale food sprite. The armour points row is not drawn:
 * the prototype shows armour only as the critical piece on the left (HudExtras), see docs/status.md.
 */
final class StatusRows {
	private static float ghost = -1, ghostFrom, lastHp = -1, shownHp = -1;
	private static long hitAt = Long.MIN_VALUE / 2, lastNanos, healAt = Long.MIN_VALUE / 2;
	private static float healFrom, healTo;

	private StatusRows() {}

	static void draw(GuiGraphicsExtractor g, Player p, HotbarLayout lay, Themes.Colors c, int cx, double u, long now, boolean reduced) {
		float hp = Math.max(0, p.getHealth()), max = Math.max(1, p.getMaxHealth()), abs = p.getAbsorptionAmount();
		long nanos = Fx.nanos();
		double dt = lastNanos == 0 ? 0 : Math.min(0.1, (nanos - lastNanos) / 1e9);
		lastNanos = nanos;
		// Damage: the lost part stays solid white for 140 ms, then drains as a translucent ghost over 380 ms.
		if (lastHp < 0 || ghost < 0) ghost = hp;
		if (hp < lastHp) { ghostFrom = Math.max(ghost, lastHp); hitAt = now; }
		if (lastHp >= 0 && hp > lastHp + 0.01f) { healFrom = lastHp; healTo = hp; healAt = now; } // the healed hearts pop once
		shownHp = shownHp < 0 || reduced ? hp : (float) dev.caspel.nocten.core.Ease.approach(shownHp, hp, 10, dt, 0.05);
		long since = now - hitAt;
		ghost = reduced || hp >= ghostFrom ? hp : (float) Math.max(hp, dev.caspel.nocten.core.HitFeedback.ghost(ghostFrom, hp, since));
		int ghostA = Math.round(255 * (float) dev.caspel.nocten.core.HitFeedback.ghostAlpha(since));
		lastHp = hp;

		boolean compact = max > 20;
		int hearts = compact ? 10 : (int) Math.ceil(max / 2);
		float unit = compact ? max / 10f : 2f;
		String kind = p.hasEffect(MobEffects.WITHER) ? "wither" : p.hasEffect(MobEffects.POISON) ? "poison" : "red";
		int tint = p.isFullyFrozen() ? 0xFFA9DCFF : Ui.WHITE;
		double t = now / 1000.0;
		boolean shake = hp <= 4 && !reduced;
		// Low health: a soft red glow beats behind the hearts at 1 Hz (steady with Reduced motion), with "Red edges".
		if (HudExtras.critical(p) && p.isAlive() && Fx.lights() && NoctenState.settings().active().features().criticalBorders()) {
			double beat = reduced ? 0.5 : dev.caspel.nocten.core.Ease.heartbeat(now / 1000.0, 1);
			float gx = (float) (lay.heartX(0) + lay.heartX(hearts - 1)) / 2f, gy = (float) lay.rowY(gx);
			g.pose().pushMatrix();
			g.pose().translate(cx, 0);
			g.pose().scale((float) u, (float) u);
			Fx.glow(g, gx, gy, 8f * hearts + 34, 30, Ui.alpha((float) (0.16 + 0.26 * beat), c.danger()));
			g.pose().popMatrix();
		}
		int healed0 = (int) Math.floor(healFrom / unit), healed1 = (int) Math.ceil(healTo / unit) - 1;
		for (int i = 0; i < hearts; i++) {
			double x = lay.heartX(i), y = lay.rowY(x);
			if (shake) y += Math.round(Math.sin(i * 7 + t * 18)) * 0.7;
			double v = hp / unit - i, gv = ghost / unit - i;
			String s = v >= 1 ? ids(kind)[0] : v >= 0.5 ? ids(kind)[1] : "heart_empty";
			double pop = i >= healed0 && i <= healed1 ? dev.caspel.nocten.core.Ease.swell(dev.caspel.nocten.core.Ease.stagger(now - healAt, i - healed0, 0, 35, 260)) : 0;
			if (pop > 0 && !reduced) sprite(g, s, cx, x, y, u, 1 + 0.3 * pop, tint, true);
			else sprite(g, s, cx, x, y, u, tint, true);
			if (pop > 0 && reduced) sprite(g, "heart_flash", cx, x, y, u, Ui.alpha((float) (0.5 * pop), 0xFFFFFF), false);
			if (ghostA > 0 && v < 0.99 && gv > v + 0.01 && gv >= 0.5) sprite(g, "heart_flash", cx, x, y, u, Ui.alpha(ghostA, 0xFFFFFF), false);
		}
		if (abs > 0) {
			float aUnit = abs > 20 ? abs / 10f : 2f;
			for (int i = 0; i < 10; i++) {
				double a = abs / aUnit - i;
				if (a < 0.5) break;
				double x = lay.heartX(i);
				sprite(g, a >= 1 ? "heart_gold" : "heart_gold_half", cx, x, lay.rowY(x) - 8, u, Ui.WHITE, true);
			}
		}
		// Food, emptied from the left like vanilla. A ridden animal shows its own health instead (vanilla row, lifted).
		if (!(p.getVehicle() instanceof LivingEntity)) {
			int food = p.getFoodData().getFoodLevel();
			String[] f = p.hasEffect(MobEffects.HUNGER) ? FOOD_LOW : FOOD_FULL;
			for (int i = 0; i < 10; i++) {
				double x = lay.foodX(i), v = food / 2.0 - (9 - i);
				sprite(g, v >= 1 ? f[0] : v >= 0.5 ? f[1] : "food_empty", cx, x, lay.rowY(x), u, Ui.WHITE, true);
			}
		}
	}

	/** Above the hearts, composed after gear even if a Studio offset puts a crest here. */
	static void readout(GuiGraphicsExtractor g, Player p, HotbarLayout lay, int cx, double u) {
		float abs = p.getAbsorptionAmount();
		String hp = p.getMaxHealth() > 20 && !HudExtras.critical(p) ? hpText(shownHp, p.getMaxHealth()) : "";
		String gold = abs > 20 ? goldText(abs) : "";
		if (hp.isEmpty() && gold.isEmpty()) return;
		float k = Math.min(0.86f, 76 / Math.max(1, Ui.width(hp, Ui.STRONG) + Ui.width(gold, Ui.STRONG)));
		double y = lay.heartY(0) - (abs > 0 ? 22 : 14);
		if (!hp.isEmpty()) NoctenHud.text(g, hp, cx / u + lay.heartX(0) - 4, y, k, Ui.WHITE, u);
		if (!gold.isEmpty()) NoctenHud.text(g, gold, cx / u + lay.heartX(9) + 4 - Ui.width(gold, Ui.STRONG, k), y, k, Ui.solid(0xFFD86B), u);
	}

	private static float hpA = Float.NaN, hpB = Float.NaN, goldV = Float.NaN;
	private static String hpS = "", goldS = "";

	/** "hp / max", rebuilt only when either number changes (the readout used to build it every frame). */
	private static String hpText(float hp, float max) {
		if (hp != hpA || max != hpB) { hpA = hp; hpB = max; hpS = fmt(hp) + " / " + fmt(max); }
		return hpS;
	}

	private static String goldText(float abs) {
		if (abs != goldV) { goldV = abs; goldS = "+" + fmt(abs); }
		return goldS;
	}

	private static String fmt(float v) {
		return Math.abs(v - Math.round(v)) < 0.05 ? Integer.toString(Math.round(v)) : String.format(Locale.ROOT, "%.1f", v);
	}

	private static final java.util.Map<String, String> HUD_SPRITES = new java.util.HashMap<>();
	private static final String[] FOOD_FULL = {"food_full", "food_full_half"}, FOOD_LOW = {"food_low", "food_low_half"};
	private static final java.util.Map<String, String[]> HEART_IDS = new java.util.HashMap<>();
	/** {full, half} sprite names for a heart kind, built once per kind. */
	private static String[] ids(String kind) {
		return HEART_IDS.computeIfAbsent(kind, k -> new String[] {"heart_" + k, "heart_" + k + "_half"});
	}

	/** A 9x9 gu sprite centred on (x, y) gu, snapped to whole pixels, with the prototype's 1 gu dark shadow. */
	static void sprite(GuiGraphicsExtractor g, String name, int cx, double xGu, double yGu, double u, int argb, boolean shadow) {
		sprite(g, name, cx, xGu, yGu, u, 1, argb, shadow);
	}

	/** The same sprite grown by {@code scale} around its centre (a healed heart's pop). */
	static void sprite(GuiGraphicsExtractor g, String name, int cx, double xGu, double yGu, double u, double scale, int argb, boolean shadow) {
		double us = u * scale, px = pixel(cx + xGu * u - 4.5 * us), py = pixel(yGu * u - 4.5 * us);
		if (shadow) blit(g, name, px, pixel(py + u), us, 0x8C08040F);
		blit(g, name, px, py, us, argb);
	}

	private static double pixel(double gui) {
		double s = net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScale();
		return Math.round(gui * s) / s;
	}

	private static void blit(GuiGraphicsExtractor g, String name, double x, double y, double u, int argb) {
		g.pose().pushMatrix();
		g.pose().translate((float) x, (float) y);
		g.pose().scale((float) u, (float) u);
		Ui.sprite(g, HUD_SPRITES.computeIfAbsent(name, n -> "hud/" + n), 0, 0, 9, 9, argb); // no string built per heart per frame
		g.pose().popMatrix();
	}
}
