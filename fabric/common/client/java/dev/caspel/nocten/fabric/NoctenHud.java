package dev.caspel.nocten.fabric;

import com.mojang.blaze3d.platform.InputConstants;
import dev.caspel.nocten.core.HotbarLayout;
import dev.caspel.nocten.core.LoreModel;
import dev.caspel.nocten.core.Settings;
import dev.caspel.nocten.core.SlotSwitchController;
import dev.caspel.nocten.core.Themes;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/**
 * Version-independent HUD drawing. Layout comes from core on the 360 gu design grid; one gu is
 * guiHeight/360 GUI units. Anything that differs between Minecraft releases goes through HudBridge.
 */
final class NoctenHud {
	private static final ItemStack[] shown = new ItemStack[9];
	private static final long[] hashes = new long[9];
	private static long lastFrame, combatUntil;
	private static int lastSelected = -1;

	/** GUI-unit lift for vanilla status rows so they sit 35.5 gu above the thread, like the design. */
	static float statusLift(int guiHeight) {
		return -(float) (44.5 * guiHeight / 360.0 - 34.5);
	}

	static void extract(GuiGraphicsExtractor g) {
		Minecraft mc = Minecraft.getInstance();
		Player p = mc.player;
		if (p == null) return;
		Settings.Profile prof = NoctenState.settings().active();
		Themes.Colors c = prof.theme().colors();
		int w = g.guiWidth(), h = g.guiHeight(), cx = w / 2, sel = p.getInventory().getSelectedSlot();
		long now = Util.getMillis();
		if (p.hurtTime > 0) combatUntil = now + 5000;
		boolean combat = now < combatUntil;
		SlotSwitchController ctl = NoctenState.controller(sel);
		double dt = lastFrame == 0 ? 0 : Math.min(0.1, (now - lastFrame) / 1000.0);
		lastFrame = now;

		HotbarLayout lay = new HotbarLayout(h, prof.curvature());
		double u = h / 360.0;
		sync(mc, p, ctl, sel, now);
		ctl.step(dt);

		boolean crit = HudExtras.critical(p);
		// Thread: dark stroke, light stroke, diamond bump under the node.
		double nodeX = ctl.nodeX();
		for (int sx = (int) (-HotbarLayout.THREAD_EXTENT * u); sx <= HotbarLayout.THREAD_EXTENT * u; sx++) {
			double gx = sx / u, d = Math.abs(gx - nodeX), bump = d < 15 ? 15 - d : 0;
			int y = (int) Math.round((lay.base(gx) - bump) * u);
			float fade = (float) Math.min(1, (HotbarLayout.THREAD_EXTENT - Math.abs(gx)) / 40);
			g.fill(cx + sx, y - 1, cx + sx + 1, y + 2, alpha(0.45f * fade, c.shadow()));
			boolean red = crit && gx < -18 && prof.features().criticalBorders();
			g.fill(cx + sx, y, cx + sx + 1, y + 1, alpha((d < 15 ? 1f : 0.62f) * fade, red ? c.danger() : d < 15 ? c.selection() : 0xFFFFFF));
		}
		// Experience stroke (structure colour), from x = -106 to the progress point.
		float xp = p.experienceProgress;
		int xpEnd = (int) Math.round((-106 + 212 * xp) * u);
		for (int sx = (int) Math.round(-106 * u); sx <= xpEnd; sx++) {
			double gx = sx / u, d = Math.abs(gx - nodeX);
			if (d < 15) continue;
			int y = (int) Math.round(lay.base(gx) * u);
			g.fill(cx + sx, y, cx + sx + 1, y + 1, 0xFF000000 | c.structure());
		}
		double ny = (lay.base(nodeX) - 15) * u;
		int ncx = cx + (int) Math.round(nodeX * u), nyi = (int) Math.round(ny - 14.5 * u + 15 * u);
		int r = (int) Math.round(15 * u);
		for (int dy = -r; dy <= r; dy++) {
			int dx = r - Math.abs(dy);
			g.fill(ncx - dx, nyi + dy, ncx - dx + 1, nyi + dy + 1, 0xFF000000 | c.selection());
			g.fill(ncx + dx, nyi + dy, ncx + dx + 1, nyi + dy + 1, 0xFF000000 | c.selection());
		}

		for (int s = 1; s <= 9; s++) {
			ItemStack st = p.getInventory().getItem(s - 1);
			int ix = cx + (int) Math.round((HotbarLayout.slotX(s) - 8) * u);
			int iy = (int) Math.round((lay.slotY(s) - 8) * u);
			// An item is 16 GUI units; the design wants 16 gu. Scale when the GUI scale is not the ideal one.
			float k = (float) u;
			g.pose().pushMatrix();
			g.pose().translate(ix, iy);
			g.pose().scale(k, k);
			g.item(st, 0, 0);
			g.itemDecorations(mc.font, st, 0, 0);
			g.pose().popMatrix();
		}
		if (p.experienceLevel > 0) {
			String lv = Integer.toString(p.experienceLevel);
			g.text(mc.font, lv, cx - mc.font.width(lv) / 2, (int) Math.round(lay.levelY() * u) - 4, 0xFF000000 | c.selection(), true);
		}
		HudExtras.draw(g, mc, p, prof, lay, c, cx, u, combat, now);
		pennant(g, mc, ctl, lay, c, prof, sel + 1, cx, u, combat, now);
	}

	/** Pushes inventory changes into the controller as events, not every frame. */
	private static void sync(Minecraft mc, Player p, SlotSwitchController ctl, int sel, long now) {
		for (int i = 0; i < 9; i++) {
			ItemStack st = p.getInventory().getItem(i);
			LoreModel m = st.isEmpty() ? null : model(mc, p, st);
			long hash = m == null ? 0 : m.contentHash();
			if (shown[i] == null) {
				ctl.setItem(i + 1, m, now - 100000); // initial fill, no preview
				shown[i] = st.copy();
				hashes[i] = hash;
			} else if (hashes[i] != hash) {
				boolean sameItem = m != null && !shown[i].isEmpty() && ItemStack.isSameItem(shown[i], st);
				if (sameItem) ctl.updateItem(i + 1, m, now); else ctl.setItem(i + 1, m, now);
				shown[i] = st.copy();
				hashes[i] = hash;
			}
		}
		if (sel != lastSelected) {
			if (lastSelected >= 0) ctl.select(sel + 1, now);
			lastSelected = sel;
		}
	}

	static LoreModel model(Minecraft mc, Player p, ItemStack st) {
		List<Component> tip = st.getTooltipLines(Item.TooltipContext.of(mc.level), p, TooltipFlag.NORMAL);
		LoreModel.Segment name = segments(tip.get(0)).stream().findFirst().orElse(new LoreModel.Segment("", 0xFFFFFF, false, false));
		List<List<LoreModel.Segment>> lines = new ArrayList<>();
		for (int i = 1; i < tip.size(); i++) lines.add(segments(tip.get(i)));
		List<LoreModel.Segment> nm = segments(tip.get(0));
		return LoreModel.parse(merge(nm), lines);
	}

	private static LoreModel.Segment merge(List<LoreModel.Segment> segs) {
		if (segs.isEmpty()) return new LoreModel.Segment("", 0xFFFFFF, false, false);
		StringBuilder sb = new StringBuilder();
		for (var s : segs) sb.append(s.text());
		var f = segs.get(0);
		return new LoreModel.Segment(sb.toString(), f.color(), f.bold(), f.italic());
	}

	static List<LoreModel.Segment> segments(Component comp) {
		List<LoreModel.Segment> out = new ArrayList<>();
		net.minecraft.network.chat.FormattedText.StyledContentConsumer<net.minecraft.util.Unit> sink = (style, text) -> {
			if (!text.isEmpty()) {
				var col = style.getColor();
				out.add(new LoreModel.Segment(text, col == null ? 0xFFFFFF : col.getValue() & 0xFFFFFF, style.isBold(), style.isItalic()));
			}
			return java.util.Optional.empty();
		};
		HudBridge.visitStyled(comp, sink);
		return out;
	}

	private static void pennant(GuiGraphicsExtractor g, Minecraft mc, SlotSwitchController ctl, HotbarLayout lay, Themes.Colors c,
			Settings.Profile prof, int slot, int cx, double u, boolean combat, long now) {
		LoreModel item = ctl.visibleItem(now);
		if (item == null) return;
		boolean alt = InputConstants.isKeyDown(342) || InputConstants.isKeyDown(346);
		LoreModel.View v = item.view(slot, prof.loreMode(), combat, alt, ctl.nameOnly(), 0);
		if (!v.visible()) return;
		boolean action = false;
		double base = lay.pennantBase(slot, mc.player.getAbsorptionAmount() > 0, alt, action);
		Font f = mc.font;
		int slotX = cx + (int) Math.round(HotbarLayout.slotX(slot) * u);
		LoreModel.Line changed = ctl.changedLine(now);
		boolean lines = ctl.linesReady(now);
		List<LoreModel.Row> rows = changed != null ? List.of(new LoreModel.Row(changed, false)) : (lines ? v.rows() : List.of());
		int rowH = f.lineHeight + 1;
		int width = f.width(Component.literal(v.name().text()));
		for (var row : rows) width = Math.max(width, lineWidth(f, row.line()));
		boolean left = v.direction() == LoreModel.Direction.RIGHT; // stem on the left, text grows right
		int footerH = v.footer().isEmpty() || !lines ? 0 : rowH;
		int bodyH = rowH + 2 + rows.size() * rowH + footerH;
		int bottom = (int) Math.round((base - 6) * u), top = bottom - bodyH;
		int x0 = left ? slotX : slotX - width - 10;
		x0 = Math.max(4, Math.min(x0, g.guiWidth() - width - 14));
		long life = ctl.visibleItem(now) == null ? 0 : 1;
		int pw = width + 10, notch = Math.min(bodyH / 2 - 2, (int) Math.round(11 * u));
		int mid = top + bodyH / 2;
		// glass panel: opacity fades from the stem (100%) to the tip (42%); tip is a swallowtail
		for (int px = 0; px < pw; px++) {
			float t = left ? px / (float) pw : 1 - px / (float) pw;
			float a = 0.52f * (1f - 0.58f * t) + 0.10f;
			int tipD = left ? pw - 1 - px : px;
			int gap = Math.max(0, Math.min(notch, (int) Math.round(11 * u) - tipD));
			int col = alpha(Math.min(0.9f, a * 1.5f), c.deep());
			if (gap > 0 && tipD < 11 * u) {
				g.fill(x0 + px, top, x0 + px + 1, mid - gap, col);
				g.fill(x0 + px, mid + gap, x0 + px + 1, bottom, col);
			} else g.fill(x0 + px, top, x0 + px + 1, bottom, col);
		}
		int stemX = left ? x0 : x0 + pw - 1;
		g.fill(stemX, top, stemX + 1, bottom + (int) Math.round(8 * u), 0xFF000000 | v.name().color());
		int tx = x0 + 5, ty = top + 2;
		g.text(f, Component.literal(v.name().text()).withStyle(s -> s.withBold(v.name().bold()).withItalic(v.name().italic())), tx, ty, 0xFF000000 | lift(v.name().color(), c));
		ty += rowH + 2;
		for (var row : rows) {
			drawLine(g, f, row.line(), tx, ty, c);
			ty += row.line().blank() ? rowH / 2 : rowH;
		}
		if (footerH > 0) g.text(f, v.footer(), tx, ty, 0xFF000000 | c.structure());
	}

	private static int lineWidth(Font f, LoreModel.Line line) {
		int w = 0;
		for (var s : line.segments()) w += f.width(Component.literal(s.text()));
		return w;
	}

	private static void drawLine(GuiGraphicsExtractor g, Font f, LoreModel.Line line, int x, int y, Themes.Colors c) {
		for (var s : line.segments()) {
			Component t = Component.literal(s.text()).withStyle(st -> st.withBold(s.bold()).withItalic(s.italic()));
			g.text(f, t, x, y, 0xFF000000 | lift(s.color(), c));
			x += f.width(t);
		}
	}

	/** Lifts unreadable server colours toward white (core, contrast 5.2:1 on the pennant tint). */
	private static int lift(int rgb, Themes.Colors c) { return LoreModel.lift(rgb, c.deep()); }

	private static int alpha(float a, int rgb) { return (Math.max(0, Math.min(255, (int) (a * 255))) << 24) | (rgb & 0xFFFFFF); }
}
