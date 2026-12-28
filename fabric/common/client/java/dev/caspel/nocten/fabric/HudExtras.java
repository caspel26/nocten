package dev.caspel.nocten.fabric;

import dev.caspel.nocten.core.HotbarLayout;
import dev.caspel.nocten.core.Settings;
import dev.caspel.nocten.core.Themes;
import java.util.Collection;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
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

	static boolean critical(Player p) { return p.getHealth() + p.getAbsorptionAmount() <= 6; }

	static void draw(GuiGraphicsExtractor g, Minecraft mc, Player p, Settings.Profile prof, HotbarLayout lay, Themes.Colors c,
			int cx, double u, boolean combat, long now) {
		Settings.Features f = prof.features();
		Font font = mc.font;
		if (f.offhand()) offhand(g, p, lay, cx, u);
		if (f.equipment()) equipment(g, mc, p, f, lay, c, cx, u, now);
		if (f.effects()) effects(g, mc, p, lay, c, cx, u);
		if (f.compass() && !combat) compass(g, mc, p, c, cx, u);
		if (f.biomeTitle()) biome(g, mc, p, c, cx, u, now);
		if (critical(p)) criticalHealth(g, mc, p, f, prof, lay, c, cx, u, now);
	}

	private static void item(GuiGraphicsExtractor g, Minecraft mc, ItemStack st, int x, int y, double u) {
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale((float) u, (float) u);
		g.item(st, 0, 0);
		g.itemDecorations(mc.font, st, 0, 0);
		g.pose().popMatrix();
	}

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
				g.text(mc.font, t, x + (int) Math.round(17 * u), y + (int) Math.round(4 * u), 0xFF000000 | (crit ? c.dangerText() : c.structure()), true);
			}
		}
	}

	private static void effects(GuiGraphicsExtractor g, Minecraft mc, Player p, HotbarLayout lay, Themes.Colors c, int cx, double u) {
		Collection<MobEffectInstance> list = p.getActiveEffects();
		int w = g.guiWidth(), longRow = 0, shortRow = 0;
		for (MobEffectInstance e : list) {
			if (!e.isVisible()) continue;
			String path = e.getEffect().getRegisteredName();
			Identifier id = Identifier.parse(path);
			Identifier sprite = Identifier.fromNamespaceAndPath(id.getNamespace(), "mob_effect/" + id.getPath());
			boolean shortLeft = !e.isInfiniteDuration() && e.getDuration() <= 200;
			String t = e.isInfiniteDuration() ? "∞" : time(e.getDuration());
			int size = (int) Math.round(12 * u);
			if (shortLeft) {
				double gx = 112 + shortRow * 24;
				int x = cx + (int) Math.round(gx * u), y = (int) Math.round(lay.rowY(gx) * u) - 2;
				HudBridge.blit(g, sprite, x, y, size, size);
				g.text(mc.font, t, x + size + 2, y + 2, 0xFF000000 | c.dangerText(), true);
				shortRow++;
			} else {
				int y = (int) Math.round((10 + longRow * 16) * u), x = w - (int) Math.round(10 * u) - size;
				HudBridge.blit(g, sprite, x, y, size, size);
				g.text(mc.font, t, x - mc.font.width(t) - 3, y + 2, 0xFFFFFFFF, true);
				longRow++;
			}
		}
	}

	private static String time(int ticks) {
		int s = ticks / 20;
		return s >= 3600 ? (s / 3600) + "h" : (s / 60) + ":" + String.format("%02d", s % 60);
	}

	private static final String[] DIR = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};

	private static void compass(GuiGraphicsExtractor g, Minecraft mc, Player p, Themes.Colors c, int cx, double u) {
		double yaw = ((p.getYRot() % 360) + 540) % 360; // 0 = north (-Z), clockwise
		int y = (int) Math.round(10 * u), half = (int) Math.round(120 * u);
		for (int a = 0; a < 360; a += 15) {
			double d = ((a - yaw + 540) % 360) - 180;
			if (Math.abs(d) > 75) continue;
			int x = cx + (int) Math.round(d / 75 * half);
			float fade = (float) (1 - Math.pow(Math.abs(d) / 75, 2));
			if (a % 45 == 0) {
				String t = DIR[a / 45];
				int col = ((int) (255 * fade) << 24) | (a % 90 == 0 ? 0xFFFFFF : c.structure());
				g.text(mc.font, t, x - mc.font.width(t) / 2, y, col, true);
			} else {
				g.fill(x, y + 2, x + 1, y + 5, ((int) (150 * fade) << 24) | c.structure());
			}
		}
		g.fill(cx, y - 4, cx + 1, y - 1, 0xFF000000 | c.selection());
		String xyz = p.blockPosition().getX() + "  " + p.blockPosition().getY() + "  " + p.blockPosition().getZ();
		g.text(mc.font, xyz, cx - mc.font.width(xyz) / 2, y + (int) Math.round(14 * u), 0xFFFFFFFF, true);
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
		float s = Math.max(1f, (float) (24 * u / mc.font.lineHeight));
		g.pose().pushMatrix();
		g.pose().translate(cx, (float) (64 * u));
		g.pose().scale(s, s);
		g.text(mc.font, biomeName, -mc.font.width(biomeName) / 2, 0, ((int) (255 * a) << 24) | c.selection(), true);
		g.pose().popMatrix();
	}

	private static void criticalHealth(GuiGraphicsExtractor g, Minecraft mc, Player p, Settings.Features f, Settings.Profile prof,
			HotbarLayout lay, Themes.Colors c, int cx, double u, long now) {
		int hp = (int) Math.ceil(p.getHealth());
		float s = (float) Math.max(1, 2 * u);
		g.pose().pushMatrix();
		g.pose().translate(cx + (float) (-136 * u), (float) ((lay.base(-136) - 44) * u));
		g.pose().scale(s, s);
		g.text(mc.font, Integer.toString(hp), 0, 0, 0xFF000000 | c.dangerText(), true);
		g.pose().popMatrix();
		if (!f.criticalBorders()) return;
		double pulse = prof.reducedMotion() ? 0.5 : 0.5 + 0.5 * Math.sin(now / 1000.0 * Math.PI * 2);
		int a = (int) (60 + 70 * pulse);
		int col = (a << 24) | c.danger();
		int w = g.guiWidth(), h = g.guiHeight(), t = Math.max(2, (int) Math.round(3 * u));
		g.fill(0, 0, w, t, col);
		g.fill(0, h - t, w, h, col);
		g.fill(0, t, t, h - t, col);
		g.fill(w - t, t, w, h - t, col);
	}
}
