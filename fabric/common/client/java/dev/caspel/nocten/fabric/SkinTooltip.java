package dev.caspel.nocten.fabric;

import dev.caspel.nocten.core.Contrast;
import dev.caspel.nocten.core.InventoryPalette;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/**
 * The Nocten item tooltip (docs/design/inventory.md, "Tooltip"), shared by the inventory and the container skins: the
 * vanilla lines of a stack, in their order, colours and formatting, re-set in Nocten's faces (the name in Grenze Bold
 * or the theme's name face, the rest in Plex) on a glass card. Built once per stack and palette, drawn every frame
 * without allocating. Positioning belongs to the caller; this class works in the caller's gu pose.
 */
final class SkinTooltip {
	static final float NAME_K = 10.5f / 9f, LINE_K = 0.86f, LEAD = 10;

	private ItemStack stack = ItemStack.EMPTY;
	private int hash;
	private final List<FormattedCharSequence> lines = new ArrayList<>();
	private final List<Float> gaps = new ArrayList<>();
	private FormattedCharSequence name;
	private float w, h;
	private InventoryPalette pal;
	/** The stack has no tooltip at all (a server's hide_tooltip item): nothing is drawn, as in vanilla. */
	private boolean blank;

	/** True when the last built stack shows no tooltip (see {@link #blank}); callers then draw nothing. */
	boolean blank() { return blank; }

	/** Everything the built lines depend on besides the stack's identity. */
	private static int hash(ItemStack st, InventoryPalette pal) {
		return System.identityHashCode(st) * 31 + st.getCount() + (Minecraft.getInstance().options.advancedItemTooltips ? 7 : 0)
			+ (pal.light() ? 13 : 0) + (Ui.highContrast() ? 17 : 0) + pal.card() * 3;
	}

	/** True when {@link #build} must run for this stack before drawing. */
	boolean stale(ItemStack st, InventoryPalette pal) {
		return st != stack || name == null || hash != hash(st, pal);
	}

	float width() { return w; }
	float height() { return h; }

	/** Rebuilds the lines from the stack's vanilla tooltip {@code src} (the first line is the name). */
	void build(ItemStack st, List<Component> src, InventoryPalette pal) {
		this.pal = pal;
		stack = st;
		hash = hash(st, pal);
		lines.clear();
		gaps.clear();
		blank = src == null || src.isEmpty();
		if (blank) { name = FormattedCharSequence.EMPTY; w = h = 0; return; } // vanilla shows no tooltip for it either
		int card = pal.cardOver(pal.veil());
		// the name: Grenze Bold (or the theme's name face), rarity colour kept, plain white names in the link tone
		MutableComponent nm = restyle(src.get(0), Ui.NAMES, card, true, false);
		name = nm.getVisualOrderText();
		float nameW = Ui.f().width(nm) * NAME_K + 19 + 12;
		ItemLore lore = st.get(DataComponents.LORE);
		String firstLore = lore == null || lore.lines().isEmpty() ? null : lore.lines().get(0).getString();
		boolean inLore = false, gapDone = false;
		float maxW = 220, widest = 0;
		for (int j = 1; j < src.size(); j++) {
			Component line = src.get(j);
			String text = line.getString();
			if (!inLore && firstLore != null && text.equals(firstLore)) inLore = true;
			MutableComponent styled = restyle(line, Ui.STRONG, card, false, inLore);
			List<FormattedCharSequence> wrapped = Ui.f().split(styled, Math.round((maxW - 20) / LINE_K));
			if (wrapped.isEmpty()) wrapped = List.of(FormattedCharSequence.EMPTY);
			for (int k = 0; k < wrapped.size(); k++) {
				float gap = 0;
				if (inLore && !gapDone && k == 0) { gap = 4; gapDone = true; }
				lines.add(wrapped.get(k));
				gaps.add(gap);
				widest = Math.max(widest, Ui.f().width(wrapped.get(k)) * LINE_K);
			}
		}
		w = Math.max(110, Math.min(maxW, Math.max(nameW, widest + 22)));
		float hh = 14 + 8 + 2;
		for (int j = 0; j < lines.size(); j++) hh += LEAD + gaps.get(j);
		h = lines.isEmpty() ? 26 : hh;
	}

	/** Draws the built tooltip with its top-left corner at (x, y), gu. */
	void draw(GuiGraphicsExtractor g, float x, float y) {
		if (name == null || pal == null) return;
		Ui.spriteN(g, "soft", x - 10, y - 6, w + 20, h + 20, Ui.alpha(Math.round(pal.shadowA() * 0.8f), pal.shadow()));
		InventorySkin.card(g, x, y, w, h, Ui.alpha(Math.max(pal.cardA(), 0xF0), pal.card()), Ui.alpha(Ui.highContrast() ? 0xFF : 0xC8, pal.edge()));
		Ui.diamond(g, x + 12, y + 15, 5, Ui.solid(pal.light() ? Ui.colors().secondary() : Ui.link()));
		seq(g, name, x + 19, y + 14 - 4.9f * NAME_K, NAME_K);
		float ty = y + 28;
		for (int j = 0; j < lines.size(); j++) {
			ty += gaps.get(j);
			seq(g, lines.get(j), x + 10, ty - 4.6f * LINE_K, LINE_K);
			ty += LEAD;
		}
	}

	private void seq(GuiGraphicsExtractor g, FormattedCharSequence s, float x, float y, float k) {
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(k, k);
		g.text(Ui.f(), s, 0, 0, Fx.apply(Ui.solid(pal.ink())), false);
		g.pose().popMatrix();
	}

	/** One line in a Nocten face: each styled run keeps its colour and formatting; colours are kept readable on the card. */
	private MutableComponent restyle(Component line, Style face, int card, boolean isName, boolean lore) {
		MutableComponent out = Component.empty();
		boolean[] lead = {true}; // vanilla indents attribute lines with a space: every line starts on the same edge here
		HudBridge.visitStyled(line, (style, raw) -> {
			String text = raw;
			if (lead[0]) {
				text = text.stripLeading();
				if (text.isEmpty()) return java.util.Optional.empty();
				lead[0] = false;
			}
			TextColor tc = style.getColor();
			int rgb;
			if (tc == null || tc.getValue() == 0xFFFFFF) rgb = isName ? (pal.light() ? pal.ink() : Ui.mix(Ui.colors().structure(), 0xFFFFFF, 0.25f)) : pal.ink();
			else if (tc.getValue() == 0xAAAAAA) rgb = lore ? pal.ink2() : pal.ink();
			else if (tc.getValue() == 0x555555) rgb = pal.ink2();
			else rgb = readable(tc.getValue(), card);
			out.append(Component.literal(text).withStyle(style.withColor(TextColor.fromRgb(rgb)).withFont(face.getFont())));
			return java.util.Optional.empty();
		});
		return out;
	}

	/** Moves a colour toward the ink until it reads at 4.5:1 on the card. */
	private int readable(int rgb, int card) {
		int c = rgb;
		for (int k = 0; k < 10 && Contrast.ratio(c, card) < 4.5; k++) c = Ui.mix(c, pal.ink(), 0.2f);
		return c;
	}
}
