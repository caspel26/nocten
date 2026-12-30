package dev.caspel.nocten.fabric;

import dev.caspel.nocten.core.Durability;
import dev.caspel.nocten.core.InventoryPalette;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemCooldowns;
import net.minecraft.world.item.ItemStack;

/** Both callers have already transformed the pose into the icon's 16 by 16 space. */
final class ItemOverlay {
	private ItemOverlay() {}

	enum Shape {
		CORE, DIAMOND, SQUARE, WELL, CREST;

		static Shape hotbar(boolean selected, boolean square) {
			return !selected ? CORE : square ? SQUARE : DIAMOND;
		}
	}

	private static final int SHINE_MS = 180;
	private static final Map<Identifier, Shine> shines = new HashMap<>();
	private static ItemCooldowns owner;

	private static final class Shine {
		long seen;
		long finished = -1;
	}

	static void draw(GuiGraphicsExtractor g, Minecraft mc, ItemStack stack, Shape shape, InventoryPalette palette) {
		if (mc.player != null) {
			var cooldowns = mc.player.getCooldowns();
			if (owner != cooldowns) {
				shines.clear();
				owner = cooldowns;
			}
			float left = cooldowns.getCooldownPercent(stack, mc.getDeltaTracker().getGameTimeDeltaPartialTick(true));
			if (left > 0) veil(g, mc, left, shape, palette);
			if (left > 0 || !shines.isEmpty()) shine(g, cooldowns, stack, left, shape, palette);
		}
		// Vanilla itemDecorations would also draw its white cooldown rectangle.
		boolean gauged = shape == Shape.CREST && stack.isDamageableItem()
				|| (shape == Shape.DIAMOND || shape == Shape.SQUARE)
				&& Durability.shown(stack.isDamageableItem(), stack.getDamageValue(), stack.getMaxDamage());
		if (!gauged && stack.isBarVisible()) {
			g.fill(2, 13, 15, 15, 0xFF000000);
			g.fill(2, 13, 2 + stack.getBarWidth(), 14, Ui.solid(stack.getBarColor()));
		}
	}

	// The pose includes HUD fit, inventory zoom and GUI scaling. Keep the rim one device pixel.
	private static void veil(GuiGraphicsExtractor g, Minecraft mc, float left, Shape shape,
			InventoryPalette palette) {
		boolean paper = palette != null && palette.light() && shape == Shape.WELL;
		int shade = Ui.highContrast() ? 0xFF000000 : paper ? Ui.alpha(102, palette.ink())
				: Ui.alpha(148, Ui.mix(Ui.glassFill(), Ui.colors().shadow(), 0.6f));
		int rim = Ui.highContrast() ? Ui.WHITE : Ui.alpha(204, paper ? palette.focus() : Ui.focusColor());
		float radius = shape == Shape.CORE || shape == Shape.CREST ? 7 : 8;
		float top = 8 - radius, edge = top + 2 * radius * Math.clamp(left, 0f, 1f);
		float pixel = 1f / Math.max(1f, Math.abs(g.pose().m00()) * mc.getWindow().getGuiScale());
		float line = Math.max(top, edge - pixel);
		for (float y = top; y < line; ) {
			float next = Math.min(line, y + (shape == Shape.DIAMOND || shape == Shape.CORE ? 0.5f : 1));
			band(g, shape, radius, y, next, shade);
			y = next;
		}
		band(g, shape, radius, line, edge, rim);
	}

	private static void band(GuiGraphicsExtractor g, Shape shape, float r, float y, float end, int color) {
		float d = Math.abs((y + end) / 2 - 8);
		float half = switch (shape) {
			// Intersect the icon with the inside of the 15-gu knot, leaving room for its keyline.
			case DIAMOND -> Math.min(r, 12 - d);
			case WELL, SQUARE -> d > 7 ? 6 : d > 6 ? 7 : 8;
			// the hotbar's other items: the veil is cut to the slot's diamond (corners at 45 degrees), not a hard square
			case CORE -> Math.max(0, Math.min(7, 11.5f - d));
			case CREST -> d > 6 ? 6 : 7;
		};
		Ui.rect(g, 8 - half, y, 2 * half, end - y, color);
	}

	// Track groups across duplicate stacks and surfaces. Ignore finishes while an item was out of view.
	private static void shine(GuiGraphicsExtractor g, ItemCooldowns cooldowns, ItemStack stack, float left, Shape shape, InventoryPalette palette) {
		if (!Fx.travel() || !Fx.lights()) {
			shines.clear();
			return;
		}
		var group = cooldowns.getCooldownGroup(stack);
		Shine state = shines.get(group);
		long now = Fx.millis();
		if (left > 0) {
			if (state == null) {
				if (shines.size() >= 128) shines.clear();
				state = new Shine();
				shines.put(group, state);
			}
			state.seen = now;
			state.finished = -1;
		} else if (state != null) {
			if (state.finished < 0) state.finished = now - state.seen <= 250 ? now : state.seen;
			float fade = 1 - (now - state.finished) / (float) SHINE_MS;
			if (fade <= 0 || fade > 1) shines.remove(group);
			else Ui.diamond(g, 8, shape == Shape.CORE || shape == Shape.CREST ? 1 : 0, 2, Ui.alpha(fade, palette != null && palette.light() && shape == Shape.WELL ? palette.focus() : Ui.focusColor()));
		}
	}
}
