package dev.caspel.nocten.fabric;

import dev.caspel.nocten.core.ContainerLayout;
import dev.caspel.nocten.core.ContainerLayout.Kind;
import dev.caspel.nocten.core.InventoryPalette;
import java.util.HashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.BeaconMenu;
import net.minecraft.world.inventory.CrafterMenu;

/**
 * The work stations' part of the container skin (docs/design/inventory.md, "Work stations"): anvil, smithing table,
 * enchanting table, stonecutter, loom, cartography table, villager trades, beacon and crafter. Their interactive parts
 * (the anvil's name field, the enchanting options, the recipe and pattern grids and their scroll bars, the trade
 * buttons, the beacon's power buttons, the crafter's slot toggles) stay vanilla widgets and vanilla logic: vanilla
 * still decides what to draw and where, and only the sprite it would blit is drawn in the Nocten language instead
 * ({@link #sprite}, called from a hook on GuiGraphicsExtractor.blitSprite). A sprite this class does not know (a
 * resource pack's extra, a mod's) is left to vanilla. The texture art around the slots (arrows, plus signs, list
 * panels, the beacon's tier pyramids) is redrawn by {@link #chrome} on the card.
 */
public final class StationSkin {
	private StationSkin() {}

	// ---- sprite codes ----
	private static final int FIELD = 1, FIELD_OFF = 2, ERROR = 3, ROW = 4, ROW_HOT = 5, ROW_OFF = 6, LAPIS = 7, LAPIS_OFF = 10,
		TILE = 13, TILE_HOT = 14, TILE_SEL = 15, SCROLL = 16, SCROLL_OFF = 17, RING_ERROR = 18, MAP = 19, MAP_SCALED = 20,
		MAP_DUP = 21, XP_BG = 22, XP_NOW = 23, XP_NEXT = 24, TRADE_ARROW = 25, TRADE_ARROW_OUT = 26, DISCOUNT = 27,
		BEACON = 28, BEACON_HOT = 29, BEACON_SEL = 30, BEACON_OFF = 31, CONFIRM = 32, CANCEL = 33, CRAFTER_OFF = 34,
		POWERED = 35, UNPOWERED = 36, TRADE = 37, TRADE_HOT = 38, TRADE_OFF = 39;

	private static final HashMap<Identifier, Integer> CODES = new HashMap<>();

	private static void put(String path, int code) { CODES.put(Identifier.withDefaultNamespace(path), code); }

	static {
		put("container/anvil/text_field", FIELD);
		put("container/anvil/text_field_disabled", FIELD_OFF);
		put("container/anvil/error", ERROR);
		put("container/smithing/error", ERROR);
		put("container/cartography_table/error", ERROR);
		put("container/villager/out_of_stock", ERROR);
		put("container/enchanting_table/enchantment_slot", ROW);
		put("container/enchanting_table/enchantment_slot_highlighted", ROW_HOT);
		put("container/enchanting_table/enchantment_slot_disabled", ROW_OFF);
		for (int i = 0; i < 3; i++) {
			put("container/enchanting_table/level_" + (i + 1), LAPIS + i);
			put("container/enchanting_table/level_" + (i + 1) + "_disabled", LAPIS_OFF + i);
		}
		for (String s : new String[] {"stonecutter/recipe", "loom/pattern"}) {
			put("container/" + s, TILE);
			put("container/" + s + "_highlighted", TILE_HOT);
			put("container/" + s + "_selected", TILE_SEL);
		}
		for (String s : new String[] {"stonecutter", "loom", "villager"}) {
			put("container/" + s + "/scroller", SCROLL);
			put("container/" + s + "/scroller_disabled", SCROLL_OFF);
		}
		put("container/loom/error", RING_ERROR);
		put("container/cartography_table/map", MAP);
		put("container/cartography_table/scaled_map", MAP_SCALED);
		put("container/cartography_table/duplicated_map", MAP_DUP);
		put("container/villager/experience_bar_background", XP_BG);
		put("container/villager/experience_bar_current", XP_NOW);
		put("container/villager/experience_bar_result", XP_NEXT);
		put("container/villager/trade_arrow", TRADE_ARROW);
		put("container/villager/trade_arrow_out_of_stock", TRADE_ARROW_OUT);
		put("container/villager/discount_strikethrough", DISCOUNT);
		put("container/beacon/button", BEACON);
		put("container/beacon/button_highlighted", BEACON_HOT);
		put("container/beacon/button_selected", BEACON_SEL);
		put("container/beacon/button_disabled", BEACON_OFF);
		put("container/beacon/confirm", CONFIRM);
		put("container/beacon/cancel", CANCEL);
		put("container/crafter/disabled_slot", CRAFTER_OFF);
		put("container/crafter/powered_redstone", POWERED);
		put("container/crafter/unpowered_redstone", UNPOWERED);
		// the trade offers are plain vanilla buttons: only while one of them draws (tradeButton) are these swapped
		put("widget/button", TRADE);
		put("widget/button_highlighted", TRADE_HOT);
		put("widget/button_disabled", TRADE_OFF);
	}

	/** True while a work station is the skinned screen (a cheap gate before the sprite lookup; owning() still decides). */
	static boolean active;
	/** Set by the trade-offer button hook while one draws: only then are the generic button sprites swapped. */
	private static boolean tradeButton;

	/** Hook around MerchantScreen.TradeOfferButton's drawing (true before, false after). */
	public static void tradeButton(boolean on) { tradeButton = on; }

	/**
	 * Hook at the head of GuiGraphicsExtractor.blitSprite(pipeline, id, x, y, w, h, color): draws the Nocten version of a
	 * known work-station sprite in the same rectangle of the current pose and returns true (vanilla's blit is then
	 * skipped); false for everything else, which vanilla draws as usual.
	 */
	public static boolean sprite(GuiGraphicsExtractor g, Identifier id, int x, int y, int w, int h) {
		if (!active) return false;
		Integer code = CODES.get(id);
		if (code == null) return false;
		int c = code;
		if (c >= TRADE && !tradeButton) return false;
		if (!ContainerSkin.owning()) return false;
		ContainerSkin k = ContainerSkin.skin();
		if (k.pal() == null) return false;
		float s = k.gu();
		g.pose().pushMatrix();
		g.pose().scale(s, s);
		try {
			draw(g, k, c, x / s, y / s, w / s, h / s);
		} catch (RuntimeException | LinkageError e) {
			Guard.fail(Guard.CONTAINER, e); // the game's sprite instead, this time
			return false;
		} finally {
			g.pose().popMatrix();
		}
		return true;
	}

	/**
	 * The sub-region form (the villager's experience bar fills): vanilla draws the part of a {@code sw} wide sprite from
	 * {@code u}; Nocten draws the fill of that part.
	 */
	public static boolean spriteRegion(GuiGraphicsExtractor g, Identifier id, int sw, int sh, int u, int v, int x, int y, int w, int h) {
		return sprite(g, id, x, y, w, h);
	}

	// =====================================================================================================
	// sprites, in gu (the pose is scaled by the skin's gu)
	// =====================================================================================================

	private static void draw(GuiGraphicsExtractor g, ContainerSkin k, int c, float x, float y, float w, float h) {
		InventoryPalette p = k.pal();
		boolean hc = k.hc();
		switch (c) {
			case FIELD, FIELD_OFF -> field(g, k, x, y, w, h, c == FIELD);
			case ERROR -> {
				// over vanilla's arrow (anvil, smithing, cartography) or the trade arrow (out of stock): the arrow turns
				// danger red and gets the slash
				float cy = y + h / 2, cx = x + w / 2;
				Ui.bar(g, x + 1, cy, x + w - 4, cy, k.fillTh(), Ui.solid(p.danger()));
				Ui.spriteF(g, "inventory_invalid", cx - 5, cy - 5, 10, 10, Ui.solid(p.danger()));
			}
			case ROW, ROW_HOT, ROW_OFF -> tile(g, k, x, y, w, h - 1 / k.gu(), c == ROW_HOT ? 1 : c == ROW_OFF ? 3 : 0);
			case LAPIS, LAPIS + 1, LAPIS + 2 -> lapis(g, k, x, y, w, h, c - LAPIS + 1, true);
			case LAPIS_OFF, LAPIS_OFF + 1, LAPIS_OFF + 2 -> lapis(g, k, x, y, w, h, c - LAPIS_OFF + 1, false);
			case TILE, TILE_HOT, TILE_SEL -> tile(g, k, x + 0.3f, y + 0.3f, w - 0.6f, h - 0.6f, c == TILE_HOT ? 1 : c == TILE_SEL ? 2 : 0);
			case SCROLL, SCROLL_OFF -> thumb(g, k, x + w / 2, y, h, c == SCROLL);
			case RING_ERROR -> {
				float cx = x + w / 2, cy = y + h / 2, sz = ContainerLayout.RESULT_WELL / k.gu();
				Ui.spriteN(g, "inventory_well_ring", cx - sz / 2, cy - sz / 2, sz, sz, Ui.solid(p.danger()));
				Ui.spriteF(g, "inventory_invalid", cx - 5, cy - 5, 10, 10, Ui.solid(p.danger()));
			}
			case MAP, MAP_SCALED, MAP_DUP -> {
				float in = 2.2f;
				panel(g, k, x + in, y + in, w - 2 * in, h - 2 * in, true);
				if (c == MAP_SCALED) { // vanilla's zoomed-out frame: four corner ticks around the smaller map
					int col = Ui.solid(p.link());
					float m = 6, l = 5;
					for (int i = 0; i < 4; i++) {
						float cx = i % 2 == 0 ? x + m : x + w - m, cy = i < 2 ? y + m : y + h - m;
						float dx = i % 2 == 0 ? l : -l, dy = i < 2 ? l : -l;
						Ui.bar(g, cx, cy, cx + dx, cy, k.th(), col);
						Ui.bar(g, cx, cy, cx, cy + dy, k.th(), col);
					}
				}
			}
			case XP_BG -> {
				float cy = y + h / 2;
				Ui.bar(g, x, cy, x + w, cy, Math.max(k.th(), 1.2f), k.track());
				Ui.diamondRing(g, x + w + 3, cy, 3.4f, Ui.solid(p.rim()));
			}
			case XP_NOW, XP_NEXT -> {
				float cy = y + h / 2;
				int col = c == XP_NOW ? Ui.solid(p.link()) : Ui.alpha(hc ? 0xFF : 0x90, p.focus());
				if (w > 0) Ui.bar(g, x, cy, x + w, cy, k.fillTh() + 0.4f, col);
				if (c == XP_NOW && w > 0) Ui.diamond(g, x + w, cy, 3.6f, Ui.solid(p.focus()));
			}
			case TRADE_ARROW, TRADE_ARROW_OUT -> {
				boolean out = c == TRADE_ARROW_OUT;
				int col = Ui.solid(out ? p.danger() : p.link());
				float cy = y + h / 2, x1 = x + w - 0.5f;
				Ui.bar(g, x, cy, x1, cy, k.fillTh(), col);
				Ui.line(g, x1 - 2.6f, cy - 2.6f, x1 + 0.3f, cy + 0.3f, k.fillTh(), col);
				Ui.line(g, x1 - 2.6f, cy + 2.6f, x1 + 0.3f, cy - 0.3f, k.fillTh(), col);
				if (out) Ui.line(g, x + 1, y + h, x + w - 2, y, k.fillTh(), col);
			}
			case DISCOUNT -> Ui.line(g, x, y + h, x + w, y, Math.max(1f, k.fillTh()), Ui.solid(p.danger()));
			case BEACON, BEACON_HOT, BEACON_SEL, BEACON_OFF -> tile(g, k, x + 0.5f, y + 0.5f, w - 1, h - 1,
				c == BEACON_HOT ? 1 : c == BEACON_SEL ? 2 : c == BEACON_OFF ? 3 : 0);
			case CONFIRM -> Ui.icon2(g, "check", x + w / 2 - 5, y + h / 2 - 5, 10, Ui.solid(p.focus()));
			case CANCEL -> Ui.icon2(g, "close", x + w / 2 - 4.5f, y + h / 2 - 4.5f, 9, Ui.solid(p.danger()));
			case CRAFTER_OFF -> {
				// a disabled crafter slot: the well darkens and takes a hatch line (vanilla's toggle state)
				float sz = ContainerLayout.WELL / k.gu(), cx = x + w / 2, cy = y + h / 2;
				Ui.spriteN(g, "inventory_well", cx - sz / 2, cy - sz / 2, sz, sz, Ui.alpha(hc ? 0xFF : 0xC0, p.shadow()));
				Ui.spriteN(g, "inventory_well_ring", cx - sz / 2, cy - sz / 2, sz, sz, Ui.solid(hc ? p.focus() : p.rim()));
				Ui.line(g, cx - sz / 2 + 3, cy + sz / 2 - 3, cx + sz / 2 - 3, cy - sz / 2 + 3, k.th() + 0.3f, Ui.solid(hc ? p.focus() : p.rim()));
			}
			case POWERED, UNPOWERED -> {
				float cx = x + w / 2, cy = y + h / 2;
				if (c == POWERED) {
					if (Fx.lights()) Fx.glow(g, cx, cy, 16, 16, Ui.alpha(0x70, p.glow()));
					Ui.diamond(g, cx, cy, 7, Ui.solid(p.focus()));
				} else Ui.diamondRing(g, cx, cy, 7, Ui.solid(p.rim()));
			}
			case TRADE, TRADE_HOT, TRADE_OFF -> tile(g, k, x + 0.4f, y + 0.4f, w - 0.8f, h - 0.8f, c == TRADE_HOT ? 1 : c == TRADE_OFF ? 3 : 0);
			default -> { }
		}
	}

	/**
	 * A button or list tile in the well language: 0 at rest, 1 hovered (the wash and a link edge), 2 selected (a link
	 * fill and the focus ring), 3 disabled (flat and faint). Corners follow the well's radius.
	 */
	static void tile(GuiGraphicsExtractor g, ContainerSkin k, float x, float y, float w, float h, int state) {
		InventoryPalette p = k.pal();
		boolean hc = k.hc();
		int base = p.well(), edge = p.wellRim();
		int a = 0xFF;
		switch (state) {
			case 1 -> { base = Ui.mix(base, p.link(), hc ? 0 : 0.24f); edge = hc ? p.focus() : Ui.mix(edge, p.link(), 0.85f); }
			case 2 -> { base = Ui.mix(base, p.link(), hc ? 0 : 0.42f); edge = p.focus(); }
			case 3 -> { a = hc ? 0xFF : 0xA0; edge = hc ? p.rim() : Ui.mix(edge, p.card(), 0.25f); }
			default -> { }
		}
		if (state == 1 && Fx.lights()) Fx.glow(g, x + w / 2, y + h / 2, w + 3, h + 3, Ui.alpha(0x40, p.glow()));
		if (!hc && state != 3) Ui.spriteN(g, "inventory_well", x, y + 0.55f, w, h, Ui.alpha(0x43, p.sheen()));
		Ui.spriteN(g, "inventory_well", x, y, w, h, Ui.alpha(a, base));
		Ui.spriteN(g, "inventory_well_ring", x, y, w, h, Ui.alpha(state == 3 && !hc ? 0xB0 : 0xFF, edge));
		if (state == 2 || (hc && state == 1)) Ui.spriteN(g, "inventory_well_ring", x + 0.35f, y + 0.35f, w - 0.7f, h - 0.7f, Ui.solid(edge));
		if (hc && state != 3) Ui.spriteN(g, "inventory_well_ring", x - 0.6f, y - 0.6f, w + 1.2f, h + 1.2f, Ui.solid(p.light() ? 0xFFFFFF : 0x000000));
	}

	/** A recessed panel (list areas, the map preview): the well recess at panel size, a faint or full rim. */
	static void panel(GuiGraphicsExtractor g, ContainerSkin k, float x, float y, float w, float h, boolean rim) {
		InventoryPalette p = k.pal();
		boolean hc = k.hc();
		if (!hc) Ui.spriteN(g, "inventory_well", x, y + 0.6f, w, h, Ui.alpha(0x38, p.sheen()));
		Ui.spriteN(g, "inventory_well", x, y, w, h, Ui.alpha(hc ? 0xFF : 0xB8, p.well()));
		Ui.spriteN(g, "inventory_well_ring", x, y, w, h, Ui.alpha(hc ? 0xFF : rim ? 0xC0 : 0x70, hc ? p.focus() : p.wellRim()));
	}

	/** The anvil's name field: a recessed field, the focus ring while vanilla's edit box has focus. */
	private static void field(GuiGraphicsExtractor g, ContainerSkin k, float x, float y, float w, float h, boolean on) {
		InventoryPalette p = k.pal();
		boolean hc = k.hc();
		Screen sc = Minecraft.getInstance().gui.screen();
		boolean focused = on && sc != null && sc.getFocused() instanceof EditBox e && e.isFocused();
		float in = 0.5f;
		x += in; y += in; w -= 2 * in; h -= 2 * in;
		if (!hc) Ui.spriteN(g, "inventory_well", x, y + 0.55f, w, h, Ui.alpha(0x43, p.sheen()));
		Ui.spriteN(g, "inventory_well", x, y, w, h, Ui.alpha(on ? 0xFF : hc ? 0xFF : 0x80, p.well()));
		int ring = focused ? p.focus() : on ? Ui.mix(p.wellRim(), p.link(), 0.35f) : p.wellRim();
		Ui.spriteN(g, "inventory_well_ring", x, y, w, h, Ui.alpha(on || hc ? 0xFF : 0x80, ring));
		if (focused || hc) Ui.spriteN(g, "inventory_well_ring", x + 0.35f, y + 0.35f, w - 0.7f, h - 0.7f, Ui.solid(ring));
	}

	/** The enchanting option's lapis cost (vanilla's level_1..3 sprite): one to three diamonds, dim when unaffordable. */
	private static void lapis(GuiGraphicsExtractor g, ContainerSkin k, float x, float y, float w, float h, int n, boolean on) {
		InventoryPalette p = k.pal();
		float cx = x + w / 2, cy = y + h / 2, d = 3.6f, gap = 3.4f;
		int col = Ui.solid(on ? p.focus() : p.rim());
		for (int i = 0; i < n; i++) {
			float dx = n == 1 ? 0 : n == 2 ? (i == 0 ? -gap / 2 : gap / 2) : (i == 0 ? 0 : i == 1 ? -gap / 2 : gap / 2);
			float dy = n == 3 ? (i == 0 ? -gap / 2 : gap / 2) : 0;
			if (on) Ui.diamond(g, cx + dx, cy + dy, d, col);
			else Ui.diamondRing(g, cx + dx, cy + dy, d, col);
		}
	}

	/** A list's scroll thumb: a short capsule on the track with the 6-gu diamond; just the outlined diamond when it cannot scroll. */
	private static void thumb(GuiGraphicsExtractor g, ContainerSkin k, float cx, float y, float h, boolean on) {
		InventoryPalette p = k.pal();
		float cy = y + h / 2;
		if (!on) { Ui.diamondRing(g, cx, y + 3.5f, 6, Ui.alpha(k.hc() ? 0xFF : 0xA0, p.ink2())); return; }
		Ui.bar(g, cx, y + 1, cx, y + h - 1, k.fillTh() + 0.6f, Ui.solid(p.link()));
		if (Fx.lights()) Fx.glow(g, cx, cy, 10, h + 4, Ui.alpha(0x50, p.glow()));
		Ui.diamond(g, cx, cy, 6, Ui.solid(p.focus()));
	}

	// =====================================================================================================
	// enchanting texts (hooks in the option drawing)
	// =====================================================================================================

	/** The glyph line's colour in place of vanilla's: ink2 at rest, the focus colour hovered, faint when unaffordable. */
	public static int glyphColor(int vanilla) {
		ContainerSkin k = ContainerSkin.skin();
		InventoryPalette p = k.pal();
		if (p == null) return vanilla;
		if (vanilla == 0xFFFFFF80) return Ui.solid(p.focus()); // hovered
		if (vanilla == 0xFF685E4A) return Ui.solid(p.ink2()); // affordable
		return Ui.alpha(k.hc() ? 0xFF : 0x88, k.hc() ? p.ink2() : p.rim()); // unaffordable
	}

	/**
	 * The option's level cost in Nocten numerals, right-aligned where vanilla's ends ({@code right}, image GUI units of
	 * the current pose); the link colour when affordable (vanilla's green), faint when not.
	 */
	public static void cost(GuiGraphicsExtractor g, String text, int right, int y, int vanilla) {
		ContainerSkin k = ContainerSkin.skin();
		InventoryPalette p = k.pal();
		if (p == null) return;
		float s = k.gu();
		boolean on = vanilla == 0xFF80FF20;
		float kk = Math.clamp(0.95f / s, 0.6f, 1.1f); // about vanilla's text height on every window size
		g.pose().pushMatrix();
		g.pose().scale(s, s);
		try {
			Ui.textRight(g, text, right / s, (y + 4) / s - 4.4f * Ui.legible(kk), kk, on ? Ui.solid(p.link()) : Ui.alpha(k.hc() ? 0xFF : 0x99, k.hc() ? p.ink2() : p.rim()), Ui.STRONG);
		} catch (RuntimeException | LinkageError e) {
			Guard.fail(Guard.CONTAINER, e);
		} finally {
			g.pose().popMatrix();
		}
	}

	// =====================================================================================================
	// chrome on the card (the texture art around the slots), vanilla image units
	// =====================================================================================================

	/** Labels built when the language or the screen changes (no strings per frame). */
	private static Object labelsFor;
	private static String trades = "", primary = "", secondary = "";
	private static int costFor = Integer.MIN_VALUE;
	private static ContainerLayout.AnvilCost costState;
	private static String costText = "";

	static void chrome(ContainerSkin k, AbstractContainerScreen<?> sc, GuiGraphicsExtractor g, Kind kind, int L, int T) {
		AbstractContainerMenu menu = sc.getMenu();
		if (labelsFor != sc) {
			labelsFor = sc;
			trades = Component.translatable("merchant.trades").getString();
			primary = Component.translatable("block.minecraft.beacon.primary").getString();
			secondary = Component.translatable("block.minecraft.beacon.secondary").getString();
			costFor = Integer.MIN_VALUE;
		}
		float s = k.gu();
		InventoryPalette p = k.pal();
		switch (kind) {
			case ANVIL -> {
				plus(g, k, L, T, 60, 55);
				k.arrow(g, L, T, 102, 124, 55, menu.getSlot(2).hasItem() ? 1 : 0, false);
				anvilCost(g, k, sc, menu, L, T);
			}
			case SMITHING -> {
				k.arrow(g, L, T, 68, 90, 56, menu.getSlot(3).hasItem() ? 1 : 0, false);
				// the armour stand's stage
				panel(g, k, (L + 121) / s, (T + 20) / s, 40 / s, 60 / s, false);
			}
			case STONECUTTER -> {
				panel(g, k, (L + 51) / s, (T + 14) / s, 66 / s, 56 / s, false);
				track(g, k, L, T, 125, 15, 69);
			}
			case LOOM -> {
				panel(g, k, (L + 59) / s, (T + 12) / s, 58 / s, 58 / s, false);
				track(g, k, L, T, 125, 13, 69);
				panel(g, k, (L + 139) / s, (T + 6) / s, 24 / s, 44 / s, false); // the banner preview
			}
			case CARTOGRAPHY -> {
				plus(g, k, L, T, 23, 41.5f);
				k.arrow(g, L, T, 38, 60, 41.5f, menu.getSlot(2).hasItem() ? 1 : 0, false);
			}
			case MERCHANT -> {
				panel(g, k, (L + 4) / s, (T + 16) / s, 97 / s, 143 / s, false);
				track(g, k, L, T, 97, 18, 157);
				k.arrow(g, L, T, 185, 208, 45, menu.getSlot(2).hasItem() ? 1 : 0, false);
				float kk = Math.min(1f, 0.95f * 0.75f / s);
				Ui.text(g, trades, (L + 7) / s, (T + 10) / s - 4.7f * kk, kk, Ui.solid(p.ink2()), Ui.TITLE);
			}
			case BEACON -> beacon(g, k, menu, L, T);
			case CRAFTER -> {
				boolean powered = menu instanceof CrafterMenu cm && cm.isPowered();
				float t = powered ? 1 : 0;
				k.seg(g, (L + 82) / s, (T + 43) / s, (L + 99) / s, (T + 43) / s, t);
				k.arrow(g, L, T, 111, 128, 43, menu.getSlot(45).hasItem() ? 1 : 0, false);
			}
			default -> { }
		}
	}

	/** The beacon: the effect panel split in two, the tier pyramids lit with the beacon's levels, the payment row. */
	private static void beacon(GuiGraphicsExtractor g, ContainerSkin k, AbstractContainerMenu menu, int L, int T) {
		float s = k.gu();
		InventoryPalette p = k.pal();
		int levels = menu instanceof BeaconMenu bm ? bm.getLevels() : 0;
		panel(g, k, (L + 7) / s, (T + 4) / s, 215 / s, 97 / s, false);
		float th = Ui.hair(g, 0.6f);
		Ui.rect(g, (L + 115.5f) / s - th / 2, (T + 10) / s, th, 86 / s, Ui.solid(k.hc() ? p.focus() : p.rim()));
		for (int t = 0; t < 3; t++) pyramid(g, k, (L + 27.5f) / s, (T + 33 + 25 * t) / s, t, ContainerLayout.beaconTier(levels, t));
		pyramid(g, k, (L + 167.5f) / s, (T + 33) / s, 3, ContainerLayout.beaconTier(levels, 3));
		float kk = Math.min(1f, 0.95f * 0.75f / s);
		int ink = Ui.solid(p.ink2());
		Ui.textCenter(g, primary, (L + 62) / s, (T + 14) / s - 4.7f * kk, kk, ink, Ui.TITLE);
		Ui.textCenter(g, secondary, (L + 169) / s, (T + 14) / s - 4.7f * kk, kk, ink, Ui.TITLE);
		// the payment row: small diamonds between the five accepted items, then a thread to the payment slot
		for (float gx : BEACON_GAPS) Ui.diamond(g, (L + gx) / s, (T + 117) / s, 2.6f, Ui.solid(p.rim()));
		k.arrow(g, L, T, 126, 133, 117, menu.getSlot(0).hasItem() ? 1 : 0, false);
	}

	private static final float[] BEACON_GAPS = {38.5f, 60, 82.5f, 105};

	/** A tier marker: a small pyramid of diamonds, one row per tier (lit once the beacon reaches it). */
	private static void pyramid(GuiGraphicsExtractor g, ContainerSkin k, float cx, float cy, int tier, boolean lit) {
		InventoryPalette p = k.pal();
		float d = 2.6f, step = 2.8f;
		int rows = tier + 1;
		float top = cy - (rows - 1) * step / 2;
		int col = lit ? Ui.solid(p.focus()) : Ui.alpha(k.hc() ? 0xFF : 0x90, p.ink2());
		if (lit && Fx.lights()) Fx.glow(g, cx, cy, 10 + 6 * rows, 8 + 5 * rows, Ui.alpha(0x30, p.glow()));
		for (int r = 0; r < rows; r++) {
			for (int i = 0; i <= r; i++) {
				float x = cx + (i - r / 2f) * step, y = top + r * step;
				if (lit) Ui.diamond(g, x, y, d, col);
				else Ui.diamondRing(g, x, y, d, col);
			}
		}
	}

	/** A plus between two inputs (anvil): two short strokes in the track colour. */
	private static void plus(GuiGraphicsExtractor g, ContainerSkin k, int L, int T, float x, float y) {
		float s = k.gu(), cx = (L + x) / s, cy = (T + y) / s, r = 3.2f;
		Ui.bar(g, cx - r, cy, cx + r, cy, Math.max(k.th(), 0.9f), Ui.solid(k.pal().rim()));
		Ui.bar(g, cx, cy - r, cx, cy + r, Math.max(k.th(), 0.9f), Ui.solid(k.pal().rim()));
	}

	/** A list's scroll track: a hairline down the scroller's centre (the thumb is vanilla's scroller sprite, redrawn). */
	private static void track(GuiGraphicsExtractor g, ContainerSkin k, int L, int T, float x, float y0, float y1) {
		float s = k.gu();
		Ui.bar(g, (L + x) / s, (T + y0) / s, (L + x) / s, (T + y1) / s, k.th(), k.track());
	}

	/** The anvil's cost line state for this frame (vanilla's rule, ContainerLayout.anvilCost); the text is rebuilt only on a change. */
	private static ContainerLayout.AnvilCost costNow(AbstractContainerMenu menu) {
		if (!(menu instanceof AnvilMenu am)) return ContainerLayout.AnvilCost.NONE;
		Minecraft mc = Minecraft.getInstance();
		int cost = am.getCost();
		boolean infinite = mc.player != null && mc.player.hasInfiniteMaterials();
		ContainerLayout.AnvilCost st = ContainerLayout.anvilCost(cost, infinite, menu.getSlot(2).hasItem(),
			mc.player != null && menu.getSlot(2).mayPickup(mc.player));
		if (st != ContainerLayout.AnvilCost.NONE && (cost != costFor || st != costState)) {
			costFor = cost;
			costState = st;
			costText = (st == ContainerLayout.AnvilCost.TOO_EXPENSIVE ? Component.translatable("container.repair.expensive")
				: Component.translatable("container.repair.cost", cost)).getString();
		}
		return st;
	}

	private static float costK(ContainerSkin k) { return Math.min(1f, 0.9f * 0.75f / k.gu()); }

	/** The cost pill's left edge in gu (the inventory section's hairline stops before it), or NaN without a cost line. */
	static float anvilCostLeft(ContainerSkin k, AbstractContainerScreen<?> sc) {
		if (costNow(sc.getMenu()) == ContainerLayout.AnvilCost.NONE) return Float.NaN;
		InventoryAccess.Frame f = (InventoryAccess.Frame) sc;
		float right = (f.nocten$left() + f.nocten$imageWidth() - 8) / k.gu();
		return right - Ui.width(costText, Ui.STRONG, costK(k)) - 10;
	}

	/** The anvil's cost line: a pill at the right edge of the card, on vanilla's row (danger when it cannot be paid). */
	private static void anvilCost(GuiGraphicsExtractor g, ContainerSkin k, AbstractContainerScreen<?> sc, AbstractContainerMenu menu, int L, int T) {
		ContainerLayout.AnvilCost st = costNow(menu);
		if (st == ContainerLayout.AnvilCost.NONE) return;
		InventoryPalette p = k.pal();
		float s = k.gu(), kk = costK(k);
		float px = anvilCostLeft(k, sc), cy = (T + 73) / s;
		float tw = Ui.width(costText, Ui.STRONG, kk), ph = 11;
		boolean bad = st != ContainerLayout.AnvilCost.COST;
		Ui.spriteN(g, "inventory_well", px, cy - ph / 2, tw + 10, ph, Ui.alpha(k.hc() ? 0xFF : 0xD0, p.well()));
		Ui.spriteN(g, "inventory_well_ring", px, cy - ph / 2, tw + 10, ph, Ui.solid(bad ? p.danger() : k.hc() ? p.focus() : p.wellRim()));
		Ui.diamond(g, px + 4, cy, 3, Ui.solid(bad ? p.danger() : p.link()));
		Ui.text(g, costText, px + 7, cy - 4.4f * Ui.legible(kk), kk, Ui.solid(bad ? p.danger() : p.ink()), Ui.STRONG);
	}

}
