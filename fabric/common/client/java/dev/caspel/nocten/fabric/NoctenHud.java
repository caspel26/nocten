package dev.caspel.nocten.fabric;

import com.mojang.blaze3d.platform.InputConstants;
import dev.caspel.nocten.core.HotbarLayout;
import dev.caspel.nocten.core.LoreModel;
import dev.caspel.nocten.core.Settings;
import dev.caspel.nocten.core.SlotSwitchController;
import dev.caspel.nocten.core.ThemeStyle;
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

	/**
	 * GUI units per gu. Automatic: the screen is 360 gu tall. Settings > HUD > Size fixes it at 2, 3 or 4 physical pixels
	 * per gu instead (never larger than the screen allows); the bottom group then stays anchored to the bottom edge.
	 */
	static double unit(GuiGraphicsExtractor g) {
		int size = NoctenState.settings().active().features().size();
		double auto = g.guiHeight() / 360.0;
		if (size == 0) return auto;
		return Math.min(size / (double) Minecraft.getInstance().getWindow().getGuiScale(), g.guiHeight() / 320.0);
	}

	/** Vertical shift (GUI units) that keeps bottom-anchored HUD parts on the bottom edge when the size is fixed. */
	static float bottomShift(GuiGraphicsExtractor g, double u) { return (float) (g.guiHeight() - 360 * u); }

	static void extract(GuiGraphicsExtractor g) {
		Minecraft mc = Minecraft.getInstance();
		Player p = mc.player;
		if (p == null) return;
		Settings.Profile prof = NoctenState.settings().active();
		Ui.sync();
		PrismRuntime.tick();
		ThemeStyle style = NoctenState.style();
		Themes.Colors c = style.colors();
		float wt = (float) style.shape().weightScale();
		int w = g.guiWidth(), h = g.guiHeight(), cx = w / 2, sel = p.getInventory().getSelectedSlot();
		long now = Util.getMillis();
		if (p.hurtTime > 0) combatUntil = now + 5000;
		boolean combat = now < combatUntil || Settings.COMBAT.equals(NoctenState.settings().activeProfile());
		SlotSwitchController ctl = NoctenState.controller(sel);
		double dt = lastFrame == 0 ? 0 : Math.min(0.1, (now - lastFrame) / 1000.0);
		lastFrame = now;

		HotbarLayout lay = new HotbarLayout(h, prof.curvature());
		double u = unit(g);
		float dy = bottomShift(g, u);
		sync(mc, p, ctl, sel, now);
		ctl.step(dt * style.motion().scale()); // critically damped: a stiffer spring is the same curve, faster

		g.pose().pushMatrix();
		g.pose().translate(0, dy);
		boolean crit = HudExtras.critical(p);
		boolean strong = prof.features().strongSelection();
		// Thread (DESIGN_SPEC): dark under-stroke 3.4 gu, white 1 gu at 62%, experience 2 gu in the structure colour,
		// and the node: a diamond of half-diagonal 15 gu sitting on the thread, deep inside, ring in the selection colour.
		double nodeX = NexusController.open() ? HotbarLayout.slotX(NexusController.cursor() + 1) : ctl.nodeX();
		boolean redLeft = crit && prof.features().criticalBorders();
		float xp = p.experienceProgress, xpEnd = -106 + 212 * xp;
		g.pose().pushMatrix();
		g.pose().scale((float) u, (float) u);
		float cxg = (float) (cx / u), step = (float) (1 / u);
		for (float gx = -HotbarLayout.THREAD_EXTENT; gx <= HotbarLayout.THREAD_EXTENT; gx += step) {
			float y = (float) lay.base(gx);
			float fade = (float) Math.min(1, (HotbarLayout.THREAD_EXTENT - Math.abs(gx)) / 40);
			Ui.rect(g, cxg + gx, y + 0.5f - 1.7f * wt, step, 3.4f * wt, alpha(Ui.shade(0.42f) * fade, c.shadow()));
			boolean red = redLeft && gx < -18;
			if (gx >= -106 && gx <= xpEnd && xp > 0 && !red) Ui.rect(g, cxg + gx, y + 0.5f - wt, step, 2 * wt, alpha(fade, c.structure()));
			else Ui.rect(g, cxg + gx, y + 0.5f - 0.5f * wt, step, wt, alpha((red ? 1f : 0.62f) * fade, red ? c.danger() : 0xFFFFFF));
		}
		if (xp > 0 && Math.abs(xpEnd - nodeX) > 13) Ui.diamond(g, cxg + xpEnd, (float) lay.base(xpEnd), 3.2f, Ui.WHITE);
		float nx = cxg + (float) nodeX, ny = (float) (lay.base(nodeX) - 14.5);
		// Shape > Slot: the diamond of the design, or the same node turned into a square.
		boolean square = style.shape().slot() == ThemeStyle.Node.SQUARE;
		if (square) {
			g.pose().pushMatrix();
			g.pose().translate(nx, ny);
			g.pose().rotate((float) (Math.PI / 4));
			g.pose().scale(0.9f, 0.9f);
			g.pose().translate(-nx, -ny);
		}
		Ui.diamond(g, nx, ny, strong ? 35 : 33.4f, alpha(Ui.shade(0.45f), c.shadow()));
		Ui.diamond(g, nx, ny, 30, alpha(Math.min(1f, 0.84f * (float) style.material().tintScale()), c.deep()));
		if (strong) {
			Ui.diamond(g, nx, ny, 30, alpha(0.22f, c.selection()));
			Ui.diamondRing(g, nx, ny, 32, Ui.solid(c.selection()));
		}
		Ui.diamondRing(g, nx, ny, 30, Ui.solid(c.selection()));
		if (square) g.pose().popMatrix();
		g.pose().popMatrix();

		boolean nexus = NexusController.open();
		for (int s = 1; s <= 9; s++) {
			ItemStack st = p.getInventory().getItem(s - 1);
			if (nexus) { NexusController.slotIcon(g, s, cx + HotbarLayout.slotX(s) * u, lay.slotY(s) * u, u, c); continue; }
			int ix = cx + (int) Math.round((HotbarLayout.slotX(s) - 8) * u);
			int iy = (int) Math.round((lay.slotY(s) - 8) * u);
			item(g, mc, st, ix, iy, u);
		}
		if (mc.gameMode != null && mc.gameMode.canHurtPlayer()) StatusRows.draw(g, p, lay, c, cx, u, now, prof.reducedMotion());
		if (p.experienceLevel > 0) {
			String lv = Integer.toString(p.experienceLevel);
			int col = c.structure() == 0xB9A0E7 ? 0xD9C6FF : c.highlight();
			text(g, lv, cx / u - Ui.width(lv, Ui.STRONG, 1.02f) / 2, lay.levelY() - 3.4, 1.02f, Ui.solid(col), u);
		}
		g.pose().popMatrix();
		HudExtras.draw(g, mc, p, prof, lay, c, cx, u, dy, combat, now);
		g.pose().pushMatrix();
		g.pose().translate(0, dy);
		NexusController.draw(g, mc, lay, c, cx, u);
		if (!(mc.gui.screen() instanceof ThemeScreen) && !nexus) pennant(g, mc, ctl, lay, c, prof, sel + 1, cx, u, combat, now);
		g.pose().popMatrix();
	}

	/** Item at 16 gu with Nocten's count (Plex, bottom right) and vanilla's durability bar and cooldown. */
	static void item(GuiGraphicsExtractor g, Minecraft mc, ItemStack st, int x, int y, double u) {
		if (st.isEmpty()) return;
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale((float) u, (float) u);
		g.item(st, 0, 0);
		g.itemDecorations(mc.font, st, 0, 0, "");
		g.pose().popMatrix();
		if (st.getCount() > 1) {
			String n = Integer.toString(st.getCount());
			text(g, n, x / u + 17.5 - Ui.width(n, Ui.STRONG, 0.86f), y / u + 9.4, 0.86f, Ui.WHITE, u);
		}
	}

	/** HUD text in gu with a soft shadow, in the Nocten data face (IBM Plex Sans Condensed). */
	static void text(GuiGraphicsExtractor g, String s, double xGu, double yGu, float k, int argb, double u) {
		text(g, s, xGu, yGu, k, argb, u, Ui.STRONG);
	}

	static void text(GuiGraphicsExtractor g, String s, double xGu, double yGu, float k, int argb, double u, Style st) {
		g.pose().pushMatrix();
		g.pose().scale((float) u, (float) u);
		Ui.text(g, s, (float) xGu, (float) yGu, k, argb, st, true);
		g.pose().popMatrix();
	}

	/** Pushes inventory changes into the controller as events, not every frame. */
	private static SlotSwitchController synced;

	private static void sync(Minecraft mc, Player p, SlotSwitchController ctl, int sel, long now) {
		if (ctl != synced) { // a new controller (settings or profile changed) starts empty: refill it
			java.util.Arrays.fill(shown, null);
			lastSelected = sel;
			synced = ctl;
		}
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
		boolean alt = NoctenClient.expandLore != null && NoctenClient.expandLore.isDown();
		LoreModel.View v = item.view(slot, prof.loreMode(), combat, alt, ctl.nameOnly(), 0);
		if (!v.visible()) return;
		double base = lay.pennantBase(slot, mc.player.getAbsorptionAmount() > 0, alt, false);
		LoreModel.Line changed = ctl.changedLine(now);
		boolean lines = ctl.linesReady(now);
		List<LoreModel.Row> rows = changed != null ? List.of(new LoreModel.Row(changed, false)) : (lines ? v.rows() : List.of());
		boolean expanded = alt || prof.loreMode() != LoreModel.Mode.COMPACT;
		int hidden = v.hiddenLines() + (expanded ? 0 : Math.max(0, rows.size() - 1));
		g.pose().pushMatrix();
		g.pose().scale((float) u, (float) u);
		drawPennant(g, v.name(), rows, expanded, hidden, v.originalFont(), (float) (cx / u + HotbarLayout.slotX(slot)), (float) (base - 5), (float) (g.guiWidth() / u), c);
		g.pose().popMatrix();
	}

	/** The Theme screen's sample: the held item's full lore (or a sample) in the browsed theme, above the hotbar. */
	static void previewPennant(GuiGraphicsExtractor g, float cxGu, float screenW) {
		Minecraft mc = Minecraft.getInstance();
		LoreModel m = null;
		if (mc.player != null && !mc.player.getMainHandItem().isEmpty()) m = model(mc, mc.player, mc.player.getMainHandItem());
		if (m == null) m = LoreModel.parse(new LoreModel.Segment("Haunted Scythe", 0xFF9AA8, false, false), List.of(
			List.of(new LoreModel.Segment("+20% Extra Damage to Monsters", 0xFF9AA8, false, false)),
			List.of(new LoreModel.Segment("Gain Speed V for 10s on Kill", 0xFF9AA8, false, false)),
			List.of(new LoreModel.Segment("Cooldown: ", 0xFFFFFF, false, false), new LoreModel.Segment("None", 0x55FFFF, false, false))));
		LoreModel.View v = m.view(5, LoreModel.Mode.EXPANDED, false, true, false, 0);
		if (!v.visible()) return;
		drawPennant(g, v.name(), v.rows(), true, v.hiddenLines(), false, cxGu, 296, screenW, NoctenState.colors());
	}

	/**
	 * Pennant as drawn in ui/01, ui/04 and ui/09: a rounded glass bar centred over the slot, the name in its server colour
	 * with a diamond, and a short stem in the name colour on the bottom edge. Compact: name, divider, first line, "+n".
	 * Expanded: a block with every line. Fight: the name only. Coordinates in gu. Never wider than the screen less 4 gu
	 * on each side: the name and lines that would not fit end with "…" (core TextFit).
	 */
	static void drawPennant(GuiGraphicsExtractor g, LoreModel.Segment name, List<LoreModel.Row> rows, boolean expanded, int hidden,
			boolean original, float slotCx, float bottom, float screenW, Themes.Colors c) {
		Style face = original ? Style.EMPTY : Ui.STRONG;
		Style nameFace = original ? Style.EMPTY : Ui.ITEM;
		String title = original || Ui.ITEM == Ui.NAMES ? name.text() : name.text().toUpperCase(java.util.Locale.ROOT);
		int nameRgb = Ui.solid(lift(name.color(), c));
		float nk = original ? 1f : 1.05f, lk = original ? 1f : 0.92f;
		float maxW = Math.max(40, screenW - 8);
		String more = hidden > 0 ? "+" + hidden : null;
		float moreW = more == null ? 0 : Ui.width(more, face, lk);
		int glass = Ui.alpha(Ui.tinted(0xD4), Ui.mix(c.background(), c.deep(), 0.4f));
		int ring = Ui.alpha(Ui.edge(0x18), 0xFFFFFF);
		if (!expanded || rows.isEmpty()) {
			LoreModel.Line first = rows.isEmpty() ? null : rows.get(0).line();
			float budget = maxW - 22 - (more != null ? 8 + moreW : 0); // room for the name, the divider and the line
			float nameW = Ui.width(title, nameFace, nk);
			if (first != null) {
				float lineW = lineWidth(first, face, lk);
				if (nameW + 13 + lineW > budget) {
					// the name keeps at least half the room; the line gets the rest
					float nameMax = Math.max(budget / 2, budget - 13 - lineW);
					if (nameW > nameMax) { title = clip(title, nameFace, nk, nameMax); nameW = Ui.width(title, nameFace, nk); }
					first = clip(first, face, lk, budget - nameW - 13);
				}
			} else if (nameW > budget) { title = clip(title, nameFace, nk, budget); nameW = Ui.width(title, nameFace, nk); }
			float w = 8 + 6 + nameW + 8;
			if (first != null) w += 13 + lineWidth(first, face, lk);
			if (more != null) w += 8 + moreW;
			float h = 15, x = (float) HotbarLayout.clampSpan(slotCx, w, screenW, 4), y = bottom - h;
			Ui.glassShape(g, x, y, w, h, glass, ring);
			Ui.diamond(g, x + 9, y + h / 2, 4.2f, nameRgb);
			float tx = x + 15;
			tx += Ui.text(g, title, tx, y + 3.4f, nk, nameRgb, nameFace);
			if (first != null) {
				Ui.rect(g, tx + 6, y + 3.5f, 0.7f, 8, Ui.alpha(0x50, 0xFFFFFF));
				tx += 13;
				tx += drawLine(g, first, tx, y + 4.2f, lk, face, c);
			}
			if (more != null) Ui.text(g, more, tx + 8, y + 4.2f, lk, Ui.alpha(0xC0, 0xFFFFFF), face);
			stem(g, slotCx, x, w, bottom, nameRgb);
			return;
		}
		float lead = 9.6f, content = maxW - 16;
		float titleMax = content - 15 - (more != null ? 10 + moreW : 0);
		if (Ui.width(title, nameFace, nk * 1.08f) > titleMax) title = clip(title, nameFace, nk * 1.08f, titleMax);
		float w = Ui.width(title, nameFace, nk) + 15 + (more != null ? 10 + moreW : 0);
		float bodyH = 0;
		List<LoreModel.Line> lines = new ArrayList<>(rows.size());
		for (var r : rows) {
			LoreModel.Line l = r.line().blank() ? r.line() : clip(r.line(), face, lk, content);
			lines.add(l);
			if (l != null) w = Math.max(w, lineWidth(l, face, lk));
			bodyH += r.line().blank() ? lead / 2 : lead;
		}
		w = Math.min(w + 16, maxW);
		float h = 8 + 11 + 2 + bodyH + 5, x = (float) HotbarLayout.clampSpan(slotCx, w, screenW, 4), y = bottom - h;
		Ui.glassShape(g, x, y, w, h, glass, ring);
		Ui.diamond(g, x + 10, y + 12, 4.4f, nameRgb);
		Ui.text(g, title, x + 16, y + 7, nk * 1.08f, nameRgb, nameFace);
		if (more != null) Ui.textRight(g, more, x + w - 8, y + 8, lk, Ui.alpha(0xC0, 0xFFFFFF), face);
		float ty = y + 21;
		for (int i = 0; i < rows.size(); i++) {
			LoreModel.Line l = lines.get(i);
			boolean blank = rows.get(i).line().blank();
			if (!blank && l != null) drawLine(g, l, x + 8, ty, lk, face, c);
			ty += blank ? lead / 2 : lead;
		}
		stem(g, slotCx, x, w, bottom, nameRgb);
	}

	/** The short stem under the slot, kept on the pennant's bottom edge. */
	private static void stem(GuiGraphicsExtractor g, float slotCx, float x, float w, float bottom, int rgb) {
		float sx = w > 16 ? Math.max(x + 8, Math.min(x + w - 8, slotCx)) : x + w / 2;
		Ui.rect(g, sx - 6.5f, bottom - 1.3f, 13, 1.3f, rgb);
	}

	/** The style a lore segment is drawn in (see {@link #drawLine}). */
	private static Style segStyle(Style face, LoreModel.Segment s) {
		return face.withBold(s.bold() && face == Style.EMPTY).withItalic(s.italic());
	}

	private static String clip(String s, Style st, float k, float maxW) {
		return dev.caspel.nocten.core.TextFit.clip(s, maxW, t -> Ui.width(t, st, k));
	}

	private static LoreModel.Line clip(LoreModel.Line line, Style face, float k, float maxW) {
		return dev.caspel.nocten.core.TextFit.clip(line, maxW, (seg, t) -> Ui.width(t, segStyle(face, seg), k));
	}

	private static float lineWidth(LoreModel.Line line, Style face, float k) {
		float w = 0;
		for (var s : line.segments()) w += Ui.width(s.text(), segStyle(face, s), k);
		return w;
	}

	/** One lore line, segment by segment in the server's colours (lifted for contrast). Returns its width. */
	private static float drawLine(GuiGraphicsExtractor g, LoreModel.Line line, float x, float y, float k, Style face, Themes.Colors c) {
		float x0 = x;
		for (var s : line.segments()) {
			x += Ui.text(g, s.text(), x, y, k, Ui.solid(lift(s.color(), c)), segStyle(face, s));
		}
		return x - x0;
	}

	/** Lifts unreadable server colours toward white (core, contrast 5.2:1 on the pennant tint). */
	private static int lift(int rgb, Themes.Colors c) { return LoreModel.lift(rgb, c.deep()); }

	private static int alpha(float a, int rgb) { return (Math.max(0, Math.min(255, (int) (a * 255))) << 24) | (rgb & 0xFFFFFF); }
}
