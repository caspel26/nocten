package dev.caspel.nocten.fabric;

import dev.caspel.nocten.core.HotbarLayout;
import dev.caspel.nocten.core.Settings;
import dev.caspel.nocten.core.Themes;
import java.util.Collection;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** Side modules of the HUD: offhand, equipment, effects, compass, biome title, critical health. */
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
		if (f.effects() && chrome) at(g, "effects", u, () -> effects(g, mc, p, lay, c, cx, u, false));
		if (f.compass() && !combat && chrome) at(g, "compass", u, () -> compass(g, mc, p, c, cx, u));
		if (f.biomeTitle()) at(g, "biome", u, () -> biome(g, mc, p, c, cx, u, now));
		if (f.performance() && chrome) performance(g, mc, p, u);
		if (critical(p)) criticalBorders(g, f, prof, c, now);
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
		item(g, Minecraft.getInstance(), st, cx + (int) Math.round((-166 - 8) * u), (int) Math.round((lay.base(-166) - 14.5 - 8) * u), u);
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
		int slot = 0;
		for (int i = 0; i < 4; i++) {
			ItemStack st = p.getItemBySlot(ARMOR[i]);
			if (st.isEmpty()) continue;
			double left = st.getMaxDamage() > 0 ? 1 - st.getDamageValue() / (double) st.getMaxDamage() : 1;
			boolean crit = left <= 0.2;
			if (!(crit || timed || f.fullEquipmentSet())) continue;
			double gx = (f.fullEquipmentSet() ? -252 : -214) - slot * 34;
			slot++;
			int x = cx + (int) Math.round((gx - 8) * u), y = (int) Math.round((lay.base(gx) - 14.5 - 8) * u);
			item(g, mc, st, x, y, u);
			if (crit || f.fullEquipmentSet()) {
				String t = Math.round(left * 100) + "%";
				NoctenHud.text(g, t, x / u + 18, y / u + 4.4, 0.95f, 0xFF000000 | (crit ? c.dangerText() : c.structure()), u);
			}
		}
	}

	private static void effects(GuiGraphicsExtractor g, Minecraft mc, Player p, HotbarLayout lay, Themes.Colors c, int cx, double u, boolean bottom) {
		Collection<MobEffectInstance> list = p.getActiveEffects();
		int w = g.guiWidth(), longRow = 0, shortRow = 0;
		for (MobEffectInstance e : list) {
			if (!e.isVisible()) continue;
			String path = e.getEffect().getRegisteredName();
			Identifier id = Identifier.parse(path);
			Identifier sprite = Identifier.fromNamespaceAndPath(id.getNamespace(), "mob_effect/" + id.getPath());
			boolean shortLeft = !e.isInfiniteDuration() && e.getDuration() <= 200;
			String t = e.isInfiniteDuration() ? "∞" : time(e.getDuration());
			int size = (int) Math.round(11 * u);
			if (shortLeft != bottom) continue;
			if (shortLeft) {
				double gx = 112 + shortRow * 30;
				int x = cx + (int) Math.round(gx * u), y = (int) Math.round((lay.rowY(gx) - 5.5) * u);
				HudBridge.blit(g, sprite, x, y, size, size);
				NoctenHud.text(g, (e.getDuration() / 20) + "s", x / u + 12.5, y / u + 1.6, 0.95f, 0xFF000000 | c.dangerText(), u);
				shortRow++;
			} else {
				int y = (int) Math.round((8 + longRow * 13) * u), x = w - (int) Math.round(9 * u) - size;
				HudBridge.blit(g, sprite, x, y, size, size);
				NoctenHud.text(g, t, x / u - 3 - Ui.width(t, Ui.STRONG, 0.95f), y / u + 1.6, 0.95f, 0xFFFFFFFF, u);
				longRow++;
			}
		}
	}

	private static String time(int ticks) {
		int s = ticks / 20;
		return s >= 3600 ? (s / 3600) + "h" : (s / 60) + ":" + String.format("%02d", s % 60);
	}

	private static final String[] DIR = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};

	/** Compass as in ui/01: N in the highlight colour, intercardinals smaller, white ticks every 15 degrees, a marker on top. */
	private static void compass(GuiGraphicsExtractor g, Minecraft mc, Player p, Themes.Colors c, int cx, double u) {
		double yaw = ((p.getYRot() % 360) + 540) % 360; // 0 = north (-Z), clockwise
		double cxg = cx / u, span = 62, px = 1.35;
		for (int a = 0; a < 360; a += 15) {
			double d = ((a - yaw + 540) % 360) - 180;
			if (Math.abs(d) > span) continue;
			double x = cxg + d * px;
			float fade = (float) Math.min(1, (1 - Math.abs(d) / span) * 1.8);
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
		NoctenHud.text(g, hpText, cx / u - 101 - Ui.width(hpText, Ui.NAMES, 1.7f), lay.rowY(-96) - 7, 1.7f, 0xFF000000 | c.dangerText(), u, Ui.NAMES);
	}

	private static void criticalBorders(GuiGraphicsExtractor g, Settings.Features f, Settings.Profile prof, Themes.Colors c, long now) {
		if (!f.criticalBorders()) return;
		double pulse = prof.reducedMotion() ? 0.5 : 0.5 + 0.5 * Math.sin(now / 1000.0 * Math.PI * 2);
		int a = (int) (60 + 70 * pulse);
		int col = (a << 24) | c.danger();
		int w = g.guiWidth(), h = g.guiHeight(), t = Math.max(2, (int) Math.round(3 * h / 360.0));
		g.fill(0, 0, w, t, col);
		g.fill(0, h - t, w, h, col);
		g.fill(0, t, t, h - t, col);
		g.fill(w - t, t, w, h - t, col);
	}
}
