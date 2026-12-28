package dev.caspel.nocten.fabric;

import dev.caspel.nocten.core.Spring;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/**
 * Version-independent HUD drawing in GUI units (not the 360 gu design grid yet, see docs/status.md).
 * Anything that differs between Minecraft releases goes through HudBridge.
 */
final class NoctenHud {
	private static final int SLOT = 20, STRUCTURE = 0xB9A0E7, SELECTION = 0xB9A0E7, DEEP = 0x2A1F45;
	private static final float CURVATURE = 1.0f;
	private static final Spring NODE = new Spring(0, 30);
	private static int lastSlot = -1;
	private static long lastSwitch = 0, lastFrame = 0;
	private static ItemStack lastStack = ItemStack.EMPTY;
	private static long loreMillis = 1800;

	private static double base(double x, int h) {
		return h - 5 - 4 * CURVATURE * (Math.sqrt(1 + (x / 70) * (x / 70)) - 1);
	}

	static void extract(GuiGraphicsExtractor g) {
		Minecraft mc = Minecraft.getInstance();
		Player p = mc.player;
		if (p == null) return;
		int w = g.guiWidth(), h = g.guiHeight(), cx = w / 2;
		int sel = p.getInventory().getSelectedSlot();
		long now = Util.getMillis();
		double dt = lastFrame == 0 ? 0 : Math.min(0.1, (now - lastFrame) / 1000.0);
		lastFrame = now;
		ItemStack held = p.getInventory().getItem(sel);
		if (sel != lastSlot || !ItemStack.matches(held, lastStack)) {
			if (lastSlot < 0) NODE.x = (sel - 4) * SLOT;
			lastSlot = sel;
			lastStack = held.copy();
			lastSwitch = now;
		}
		NODE.to = (sel - 4) * SLOT;
		NODE.step(dt);

		thread(g, cx, h, sel);
		for (int i = 0; i < 9; i++) {
			double x = (i - 4) * SLOT;
			int ix = cx + (int) Math.round(x) - 8, iy = (int) Math.round(base(x, h)) - 22;
			ItemStack s = p.getInventory().getItem(i);
			g.item(s, ix, iy);
			g.itemDecorations(mc.font, s, ix, iy);
		}
		lore(g, mc, p, held, cx, h, sel, now);
	}

	/** Thread with a diamond bump under the node, drawn as 1 px columns (the GUI API has rectangles only). */
	private static void thread(GuiGraphicsExtractor g, int cx, int h, int sel) {
		double nx = NODE.x;
		for (int x = -90; x <= 90; x++) {
			double d = Math.abs(x - nx);
			double bump = d < 11 ? (11 - d) : 0;
			int y = (int) Math.round(base(x, h) - bump);
			float fade = Math.min(1f, (90 - Math.abs(x)) / 24f);
			int a = (int) (0xB0 * fade);
			g.fill(cx + x, y, cx + x + 1, y + 1, a << 24 | 0x1B1B1F);
			int c = d < 11 ? SELECTION : STRUCTURE;
			g.fill(cx + x, y, cx + x + 1, y + 1, (int) (a * (d < 11 ? 1.2f : 0.7f)) % 256 << 24 | c);
		}
		int ny = (int) Math.round(base(nx, h)) - 20, ncx = cx + (int) Math.round(nx);
		for (int dy = -11; dy <= 11; dy++) {
			int dx = 11 - Math.abs(dy);
			g.fill(ncx - dx, ny + dy + 1, ncx - dx + 1, ny + dy + 2, 0xFF000000 | SELECTION);
			g.fill(ncx + dx, ny + dy + 1, ncx + dx + 1, ny + dy + 2, 0xFF000000 | SELECTION);
		}
	}

	private static void lore(GuiGraphicsExtractor g, Minecraft mc, Player p, ItemStack s, int cx, int h, int sel, long now) {
		if (s.isEmpty()) return;
		long age = now - lastSwitch;
		if (age > loreMillis) return;
		float alpha = age < loreMillis - 300 ? 1f : (loreMillis - age) / 300f;
		List<Component> lines = s.getTooltipLines(Item.TooltipContext.of(mc.level), p, TooltipFlag.NORMAL);
		Font f = mc.font;
		int n = Math.min(lines.size(), 4), width = 0;
		for (int i = 0; i < n; i++) width = Math.max(width, f.width(lines.get(i)));
		boolean left = sel < 4;
		int slotX = cx + (sel - 4) * SLOT;
		int x = left ? slotX : slotX - width + 0; // pennant grows away from the slot's side
		if (!left && sel >= 4) x = Math.max(2, Math.min(slotX, g.guiWidth() - width - 6));
		if (left) x = Math.max(2, slotX - 4);
		int lineH = 10, top = h - 52 - (n - 1) * lineH;
		int a = (int) (0x99 * alpha);
		g.fill(x - 3, top - 3, x + width + 4, top + n * lineH + 1, a << 24 | DEEP);
		g.fill(slotX, top - 3, slotX + 1, h - 30, (int) (0xFF * alpha) << 24 | STRUCTURE);
		int ta = Math.max(4, (int) (0xFF * alpha));
		for (int i = 0; i < n; i++) g.text(f, lines.get(i), x, top + i * lineH, ta << 24 | 0xFFFFFF);
	}
}
