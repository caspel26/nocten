package dev.caspel.nocten.fabric;

import dev.caspel.nocten.core.ContainerLayout;
import dev.caspel.nocten.core.ContainerLayout.Kind;
import dev.caspel.nocten.core.InventoryPalette;
import dev.caspel.nocten.core.Themes;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.BlastFurnaceScreen;
import net.minecraft.client.gui.screens.inventory.BrewingStandScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.client.gui.screens.inventory.DispenserScreen;
import net.minecraft.client.gui.screens.inventory.FurnaceScreen;
import net.minecraft.client.gui.screens.inventory.GrindstoneScreen;
import net.minecraft.client.gui.screens.inventory.HopperScreen;
import net.minecraft.client.gui.screens.inventory.ShulkerBoxScreen;
import net.minecraft.client.gui.screens.inventory.SmokerScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AbstractFurnaceMenu;
import net.minecraft.world.inventory.BrewingStandMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * The Nocten skin of the common vanilla container screens (docs/design/inventory.md, "Containers"): crafting table,
 * chests, barrels, ender chest and shulker boxes, the furnace family, dispenser, dropper and hopper, grindstone and
 * brewing stand. Unlike the inventory it is skinned in place: the vanilla screen stays open with its own geometry,
 * slots, menu, click handling, recipe book and widgets. Version mixins (ContainerBackgroundMixin, ContainerChromeMixin,
 * ContainerSlotMixin, RecipeBookTintMixin) only swap what vanilla paints:
 *
 * <ul>
 * <li>the background texture becomes the inventory's veil, glass card, title and slot wells, drawn around vanilla's
 *     slot positions, plus the screen's own chrome (the crafting arrow, the furnace flame and progress as thread
 *     gauges, the brewing stand's fuel, bubbles and progress, the grindstone's error);</li>
 * <li>vanilla's labels give way to the Nocten title and section label, its slot highlight to the Nocten hover and
 *     focus language, its item tooltip to the inventory's restyled one (bundle and mod tooltip images stay native);</li>
 * <li>the native recipe book is tinted to the card, as in the inventory.</li>
 * </ul>
 *
 * Items, counts, ghost recipes and the carried stack are vanilla's own drawing. Only the exact vanilla classes are
 * skinned; a modded subclass keeps its own look. Pointer coordinates are never translated because nothing moves.
 */
public final class ContainerSkin {
	private ContainerSkin() {}

	// =====================================================================================================
	// which screens
	// =====================================================================================================

	/** The kind of an exact vanilla container screen, or null (anything else, modded subclasses included). */
	static Kind kind(Object screen) {
		if (screen == null) return null;
		Class<?> c = screen.getClass();
		if (c == CraftingScreen.class) return Kind.CRAFTING;
		if (c == ContainerScreen.class) return Kind.CHEST; // chests, barrels, the ender chest, double chests, 9xN menus
		if (c == ShulkerBoxScreen.class) return Kind.SHULKER;
		if (c == FurnaceScreen.class || c == BlastFurnaceScreen.class || c == SmokerScreen.class) return Kind.FURNACE;
		if (c == DispenserScreen.class) return Kind.DISPENSER; // the dropper too
		if (c == HopperScreen.class) return Kind.HOPPER;
		if (c == GrindstoneScreen.class) return Kind.GRINDSTONE;
		if (c == BrewingStandScreen.class) return Kind.BREWING;
		return null;
	}

	/** True when {@code screen} is drawn by this skin: Settings > HUD > Nocten inventory is on and it is a skinned class. */
	public static boolean owns(Object screen) { return kind(screen) != null && InventorySkin.enabled(); }

	/** True while the open screen is a skinned container (hooks that do not know their screen: slot widgets, the HUD). */
	public static boolean owning() { return owns(Minecraft.getInstance().gui.screen()); }

	// =====================================================================================================
	// state of the open container (one at a time)
	// =====================================================================================================

	private static final ContainerSkin S = new ContainerSkin();
	private final Minecraft mc = Minecraft.getInstance();
	private Object screen;
	private Kind kind;
	private long openedAt;
	private long lastNanos;
	private double dt;
	private float s = 1, W = 640;
	private float[] hover = new float[0];
	private int hovered = -1, inspected = -1;
	private boolean veilDone;
	private final SkinTooltip tip = new SkinTooltip();

	private InventoryPalette pal;
	private Themes.Colors palColors;
	private boolean palPaper, palHc, palBlur;

	/** Titles, built when the screen or its components change (no strings per frame). */
	private Component titleSrc, invSrc;
	private String title = "", invTitle = "";
	private int titleVanillaW;

	private void begin(AbstractContainerScreen<?> sc, GuiGraphicsExtractor g) {
		if (sc != screen) {
			screen = sc;
			kind = kind(sc);
			openedAt = Fx.millis();
			lastNanos = 0;
			hovered = inspected = -1;
			java.util.Arrays.fill(hover, 0);
		}
		long now = Fx.nanos();
		dt = lastNanos == 0 ? 0 : Math.clamp((now - lastNanos) / 1e9, 0, 0.1);
		lastNanos = now;
		Ui.sync();
		s = g.guiHeight() / 360f;
		W = g.guiWidth() / s;
		Themes.Colors c = Ui.colors();
		boolean paper = NoctenState.settings().active().theme() == Themes.PAPER;
		boolean hc = Ui.highContrast(), blur = mc.options.getMenuBackgroundBlurriness() >= 1;
		if (pal == null || !c.equals(palColors) || paper != palPaper || hc != palHc || blur != palBlur) { // only when an input changed
			pal = InventoryPalette.of(c, paper, hc, blur);
			palColors = c; palPaper = paper; palHc = hc; palBlur = blur;
		}
		int n = sc.getMenu().slots.size();
		if (hover.length != n) hover = new float[n];
		InventoryAccess.Frame f = (InventoryAccess.Frame) sc;
		if (sc.getTitle() != titleSrc) { titleSrc = sc.getTitle(); title = titleSrc.getString(); titleVanillaW = Ui.f().width(titleSrc); }
		if (f.nocten$inventoryTitle() != invSrc) { invSrc = f.nocten$inventoryTitle(); invTitle = invSrc == null ? "" : invSrc.getString(); }
	}

	// =====================================================================================================
	// hooks (called by the version mixins)
	// =====================================================================================================

	/** The HUD backdrop layer: the world is blurred once under the crisp HUD, then this veil (as for the inventory). */
	static void backdrop(GuiGraphicsExtractor g) {
		if (S.pal == null) return; // the first frame: the screen draws its own veil
		S.veil(g);
	}

	/** Replaces the screen's background texture. {@code focused} is the keyboard-focused slot (26.4), or null. */
	public static void background(AbstractContainerScreen<?> sc, GuiGraphicsExtractor g, int mx, int my, Slot focused) {
		S.begin(sc, g);
		S.drawBackground(sc, g, mx, my, focused);
	}

	/**
	 * After the carried stack (26.4) or in place of vanilla's tooltip (26.3): the Nocten item tooltip. Returns true when
	 * it drew one (vanilla's own then stays off); bundles and mod tooltip images keep the native tooltip.
	 */
	public static boolean foreground(AbstractContainerScreen<?> sc, GuiGraphicsExtractor g, int mx, int my, Slot focused) {
		S.veilDone = false;
		if (sc != S.screen || S.pal == null) return false;
		return S.drawTooltip(sc, g, mx, my, focused);
	}

	/** True when the Nocten tooltip stands in for vanilla's on {@code slot} (26.4's slot widgets ask). */
	public static boolean ownTooltip(Slot slot) {
		if (slot == null || !owning()) return false;
		ItemStack st = slot.getItem();
		return !st.isEmpty() && st.getTooltipImage().isEmpty();
	}

	/** Brackets the native recipe book: its grey panels take the card colour, as in the inventory. */
	public static void tintBook(Object sc, boolean on) {
		if (!on) { NoctenTint.clear(); return; }
		if (owns(sc) && S.pal != null) NoctenTint.set(Ui.highContrast() ? 0xFFFFFF : S.pal.card());
	}

	// =====================================================================================================
	// drawing
	// =====================================================================================================

	private float entrance() {
		return Fx.travel() && !palHc ? ContainerLayout.entrance(Fx.millis() - openedAt, false) : 1;
	}

	private void veil(GuiGraphicsExtractor g) {
		veilDone = true;
		Ui.rect(g, 0, 0, g.guiWidth(), g.guiHeight(), Ui.alpha(Math.round(pal.veilA() * entrance()), pal.veil()));
	}

	/** Image-relative vanilla units to gu. */
	private float gx(int left, float rel) { return (left + rel) / s; }

	private void drawBackground(AbstractContainerScreen<?> sc, GuiGraphicsExtractor g, int mx, int my, Slot focused) {
		// the HUD layer already laid the veil over the blurred world this frame; without the HUD (F1) the screen does
		if (!Backdrop.consume() && !veilDone) veil(g);
		veilDone = true;
		InventoryAccess.Frame f = (InventoryAccess.Frame) sc;
		int L = f.nocten$left(), T = f.nocten$top(), iw = f.nocten$imageWidth(), ih = f.nocten$imageHeight();
		List<Slot> slots = sc.getMenu().slots;
		hovered = bookCovers(sc) ? -1 : slotAt(slots, mx - L, my - T);
		int fi = focused == null ? -1 : slots.indexOf(focused);
		inspected = hovered >= 0 ? hovered : fi;

		g.pose().pushMatrix();
		g.pose().scale(s, s);
		float x = L / s, y = T / s, w = iw / s, h = ih / s;
		// ---- the glass card over vanilla's image rectangle ----
		float prev = Fx.fade(entrance());
		try {
			Ui.spriteN(g, "soft", x - 12, y - 8 + 4, w + 24, h + 24, Ui.alpha(Math.round(pal.shadowA() * (float) Ui.material().shadowScale()), pal.shadow()));
			InventorySkin.card(g, x, y, w, h, Ui.alpha(pal.cardA(), pal.card()), Ui.alpha(palHc ? 0xFF : 0xC8, pal.edge()));
			if (Fx.lights()) {
				Fx.glow(g, x + w * 0.32f, y + 30, w * 0.64f, 60, Ui.alpha(pal.light() ? 0x85 : 0x32, pal.sheen()));
				Fx.streak(g, x + 10, y + 0.7f, x + w - 10, y + 0.7f, 3, Ui.alpha(0xB0, pal.sheen()));
				Fx.streak(g, x + w * 0.04f, y + 1, x + w * 0.96f, y + 1, 13, Ui.alpha(0x45, pal.sheen()));
			}
		} finally {
			Fx.restore(prev);
		}
		// ---- title and the player inventory's section label (vanilla's anchors) ----
		float tk = 12 / 9f * Math.min(1f, 0.75f / s); // the inventory's 12-gu title at 1080p; never larger than vanilla's band
		float room = (iw - f.nocten$titleX() - 6) / s;
		float tx = gx(L, f.nocten$titleX()), ty = (T + f.nocten$titleY() + 4) / s;
		float tw = Ui.width(title, Ui.TITLE, tk);
		if (ContainerLayout.centredTitle(f.nocten$titleX(), iw, titleVanillaW)) tx = x + (w - tw) / 2;
		if (tw > room) tk *= room / tw;
		Ui.text(g, title, tx, ty - 4.65f * tk, tk, Ui.solid(pal.ink()), Ui.TITLE);
		if (!invTitle.isEmpty()) section(g, gx(L, f.nocten$inventoryLabelX()), (T + f.nocten$inventoryLabelY() + 4) / s, x + w - 8 / s - 2);
		// ---- the screen's own chrome ----
		chrome(sc, g, L, T);
		// ---- wells ----
		ItemStack carried = sc.getMenu().getCarried();
		InventoryAccess.Container drag = (InventoryAccess.Container) sc;
		java.util.Set<?> dragSet = drag.nocten$quickCrafting() && !carried.isEmpty() ? drag.nocten$quickCraftSlots() : null;
		for (int i = 0; i < slots.size(); i++) {
			Slot sl = slots.get(i);
			if (!sl.isActive()) continue;
			float target = i == inspected && (hovered < 0 || sl.isHighlightable()) ? 1 : 0;
			hover[i] = Ui.reducedMotion() ? target : approach(hover[i], target);
			well(g, sl, i, gx(L, sl.x + 8), (T + sl.y + 8) / s, ContainerLayout.well(kind, i) / s, carried, dragSet);
		}
		// the inspected well's ring and lower diamond go over its neighbours (the diamond sits in the gap below)
		if (inspected >= 0 && inspected < slots.size() && slots.get(inspected).isActive()) {
			Slot sl = slots.get(inspected);
			focus(g, sl, inspected, gx(L, sl.x + 8), (T + sl.y + 8) / s, ContainerLayout.well(kind, inspected) / s, carried, inspected == fi && hovered < 0);
		}
		g.pose().popMatrix();
	}

	private float approach(float cur, float target) {
		float step = (float) (dt * 1000 / (target > cur ? 80.0 : 100.0));
		return target > cur ? Math.min(target, cur + step) : Math.max(target, cur - step);
	}

	/** The section label: Space Grotesk, a hairline to the card's content edge, a diamond at its end (as the inventory). */
	private void section(GuiGraphicsExtractor g, float x, float cy, float right) {
		float k = Math.min(1f, 0.95f * 0.75f / s);
		float end = x + Ui.text(g, invTitle, x, cy - 4.7f * k, k, Ui.solid(pal.ink2()), Ui.TITLE) + 5;
		if (right > end + 6) {
			float th = Ui.hair(g, 0.6f);
			Ui.rect(g, end, cy - th / 2, right - 3 - end, th, Ui.solid(palHc ? pal.focus() : pal.rim()));
			Ui.diamond(g, right, cy, 3, Ui.solid(pal.link()));
		}
	}

	private int slotAt(List<Slot> slots, double rx, double ry) {
		for (int i = 0; i < slots.size(); i++) {
			Slot sl = slots.get(i);
			if (sl.isActive() && ContainerLayout.hit(sl.x, sl.y, rx, ry)) return i;
		}
		return -1;
	}

	/** The narrow recipe book covers the container: vanilla then blocks the slots. */
	private static boolean bookCovers(AbstractContainerScreen<?> sc) {
		if (!(sc instanceof InventoryAccess.Book a)) return false;
		RecipeBookComponent<?> b = a.nocten$recipeBook();
		return b != null && b.isVisible() && sc.width < 379; // vanilla's rule (AbstractRecipeBookScreen)
	}

	// ---- wells: the inventory's recess, hover wash, focus ring and lower diamond ----
	private void well(GuiGraphicsExtractor g, Slot sl, int i, float cx, float cy, float size, ItemStack carried, java.util.Set<?> dragSet) {
		float x = cx - size / 2, y = cy - size / 2;
		float hot = Ui.ease(hover[i]);
		boolean eligible = i == inspected && !carried.isEmpty() && sl.mayPlace(carried);
		int base = pal.well(), edge = pal.wellRim();
		// a soft halo that stays inside the gap around the well (vanilla's slots sit 18 units apart)
		if (hot > 0.01f && Fx.lights()) Fx.glow(g, cx, cy, size + 2.5f / s, size + 2.5f / s, Ui.alpha(0.4f * hot, pal.glow()));
		if (!palHc) {
			float tint = kind != null && i == kind.result() ? 0.13f : sl.hasItem() ? 0.045f : 0;
			base = Ui.mix(base, pal.link(), tint + hot * (eligible ? 0.32f : 0.22f));
			edge = Ui.mix(edge, pal.link(), tint + hot * 0.8f);
			Ui.spriteN(g, "inventory_well", x, y + 0.55f, size, size, Ui.alpha(0x43, pal.sheen()));
		}
		Ui.spriteN(g, "inventory_well", x, y, size, size, Ui.solid(base));
		Ui.spriteN(g, "inventory_well_ring", x, y, size, size, Ui.solid(edge));
		if (palHc) Ui.spriteN(g, "inventory_well_ring", x + 0.35f, y + 0.35f, size - 0.7f, size - 0.7f, Ui.solid(edge));
		if (dragSet != null && contains(dragSet, sl))
			Ui.spriteN(g, "inventory_well_ring", x + 1.5f, y + 1.5f, size - 3, size - 3, Ui.solid(Ui.colors().structure()));
		if (!carried.isEmpty() && i == hovered && !eligible && !sl.hasItem()) {
			Ui.spriteN(g, "inventory_well_ring", x, y, size, size, Ui.solid(pal.danger()));
			Ui.spriteF(g, "inventory_invalid", cx - 4, cy - 4, 8, 8, Ui.solid(pal.danger()));
		}
	}

	/** The inspected well: a 1-gu selection ring, a second inset line with the keyboard, the small diamond below. */
	private void focus(GuiGraphicsExtractor g, Slot sl, int i, float cx, float cy, float size, ItemStack carried, boolean keyFocus) {
		boolean eligible = !carried.isEmpty() && sl.mayPlace(carried);
		if (!(carried.isEmpty() || eligible) || (hovered >= 0 && !sl.isHighlightable())) return;
		float x = cx - size / 2, y = cy - size / 2, hot = Ui.ease(hover[i]);
		float pad = 0.45f + 0.55f * hot;
		ring(g, x - pad, y - pad, size + 2 * pad, size + 2 * pad);
		if (keyFocus) Ui.spriteN(g, "inventory_well_ring", x + 1.4f, y + 1.4f, size - 2.8f, size - 2.8f, Ui.solid(pal.focus()));
		Ui.diamond(g, cx, y + size + 0.5f, 3 + 1.5f * hot, Ui.solid(pal.focus()));
	}

	private void ring(GuiGraphicsExtractor g, float x, float y, float w, float h) {
		int col = Ui.solid(pal.focus());
		Ui.spriteN(g, "inventory_well_ring", x, y, w, h, col);
		Ui.spriteN(g, "inventory_well_ring", x + 0.3f, y + 0.3f, w - 0.6f, h - 0.6f, col);
		if (palHc) Ui.spriteN(g, "inventory_well_ring", x - 1, y - 1, w + 2, h + 2, Ui.solid(pal.light() ? 0xFFFFFF : 0x000000));
	}

	private static boolean contains(java.util.Set<?> set, Slot slot) {
		for (Object o : set) if (HudBridge.slotOf(o) == slot) return true;
		return false;
	}

	// ---- chrome: the vanilla texture's arrows and gauges, as threads (vanilla texture coordinates) ----
	private void chrome(AbstractContainerScreen<?> sc, GuiGraphicsExtractor g, int L, int T) {
		if (kind == null) return;
		AbstractContainerMenu menu = sc.getMenu();
		switch (kind) {
			case CRAFTING -> arrow(g, L, T, 89, 113, 43, menu.slots.size() > 0 && menu.slots.get(0).hasItem() ? 1 : 0, false);
			case FURNACE -> {
				if (!(menu instanceof AbstractFurnaceMenu fm)) return;
				boolean lit = fm.isLit();
				vertical(g, L, T, 63, 50, 36, lit ? fm.getLitProgress() : 0, lit);
				arrow(g, L, T, 80, 108, 43, fm.getBurnProgress(), true);
			}
			case GRINDSTONE -> {
				boolean err = ContainerLayout.grindError(menu.getSlot(0).hasItem(), menu.getSlot(1).hasItem(), menu.getSlot(2).hasItem());
				int col = err ? Ui.solid(pal.danger()) : Ui.alpha(palHc ? 0xFF : 0xB0, pal.rim());
				float th = palHc ? 1 : 0.7f;
				// both inputs join, then the thread runs to the output
				for (int r = 0; r < 2; r++) {
					float yy = r == 0 ? 27 : 48;
					Ui.bar(g, gx(L, 66), (T + yy) / s, gx(L, 78), (T + yy) / s, th, col);
					Ui.bar(g, gx(L, 78), (T + yy) / s, gx(L, 89), (T + 42) / s, th, col);
				}
				arrow(g, L, T, 89, 121, 42, menu.getSlot(2).hasItem() ? 1 : 0, false);
				if (err) Ui.spriteF(g, "inventory_invalid", gx(L, 105) - 5, (T + 42) / s - 5, 10, 10, Ui.solid(pal.danger()));
			}
			case BREWING -> {
				if (!(menu instanceof BrewingStandMenu bm)) return;
				float th = palHc ? 1 : 0.7f;
				int rim = Ui.alpha(palHc ? 0xFF : 0xB0, pal.rim());
				// the blaze powder feeds the fuel gauge
				Ui.bar(g, gx(L, 25), (T + 34) / s, gx(L, 25), (T + 46) / s, th, rim);
				Ui.bar(g, gx(L, 25), (T + 46) / s, gx(L, 60), (T + 46) / s, th, rim);
				horizontal(g, L, T, 60, 78, 46, ContainerLayout.brewFuel(bm.getFuel(), bm.getTotalFuel()));
				// the ingredient feeds the bottles; vanilla's progress arrow and rising bubbles as two threads
				int ticks = bm.getBrewingTicks();
				Ui.bar(g, gx(L, 87), (T + 35) / s, gx(L, 87), (T + 56) / s, th, rim);
				vertical(g, L, T, 101, 16, 44, ContainerLayout.brewProgress(ticks, bm.getTotalBrewingTicks()), ticks > 0);
				vertical(g, L, T, 69, 43, 15, Ui.reducedMotion() ? (ticks > 0 ? 1 : 0) : ContainerLayout.bubbles(ticks), ticks > 0);
			}
			default -> { }
		}
	}

	/** A horizontal thread gauge with a chevron at its end: rim track, link fill up to {@code t}, a diamond head. */
	private void arrow(GuiGraphicsExtractor g, int L, int T, float from, float to, float yy, float t, boolean gauge) {
		float y = (T + yy) / s, x0 = gx(L, from), x1 = gx(L, to);
		t = ContainerLayout.unit(t);
		float th = palHc ? 1 : 0.7f;
		Ui.bar(g, x0, y, x1 - 3, y, th, Ui.alpha(palHc ? 0xFF : 0xB0, pal.rim()));
		float hx = ContainerLayout.head(x0, x1 - 3, t);
		if (t > 0) {
			Ui.bar(g, x0, y, hx, y, palHc ? 1.4f : 1.1f, Ui.solid(pal.link()));
			if (Fx.lights() && gauge) Fx.glow(g, hx, y, 14, 9, Ui.alpha(0x60, pal.glow()));
		}
		Ui.spriteF(g, "inventory_chevron", x1 - 5, y - 4, 8, 8, Ui.solid(t >= 1 ? pal.focus() : t > 0 ? pal.link() : pal.rim()));
		if (gauge && t > 0 && t < 1) Ui.diamond(g, hx, y, 4.5f, Ui.solid(pal.focus()));
		else Ui.diamond(g, x0, y, 3.5f, Ui.solid(t > 0 ? pal.link() : pal.rim()));
	}

	/** A plain horizontal thread gauge (the brewing fuel). */
	private void horizontal(GuiGraphicsExtractor g, int L, int T, float from, float to, float yy, float t) {
		float y = (T + yy) / s, x0 = gx(L, from), x1 = gx(L, to);
		Ui.bar(g, x0, y, x1, y, palHc ? 1 : 0.7f, Ui.alpha(palHc ? 0xFF : 0xB0, pal.rim()));
		t = ContainerLayout.unit(t);
		if (t <= 0) { Ui.diamondRing(g, x1, y, 4.5f, Ui.solid(pal.rim())); return; }
		float hx = ContainerLayout.head(x0, x1, t);
		Ui.bar(g, x0, y, hx, y, palHc ? 1.6f : 1.4f, Ui.solid(pal.link()));
		Ui.diamond(g, hx, y, 4.5f, Ui.solid(pal.focus()));
	}

	/** A vertical thread gauge from {@code from} towards {@code to} (up for the flame and bubbles, down for brewing). */
	private void vertical(GuiGraphicsExtractor g, int L, int T, float xx, float from, float to, float t, boolean on) {
		float x = gx(L, xx), y0 = (T + from) / s, y1 = (T + to) / s;
		Ui.bar(g, x, y0, x, y1, palHc ? 1 : 0.7f, Ui.alpha(palHc ? 0xFF : 0xB0, pal.rim()));
		t = ContainerLayout.unit(t);
		if (!on || t <= 0) { Ui.diamondRing(g, x, y0, 4.5f, Ui.solid(pal.rim())); return; }
		float hy = ContainerLayout.head(y0, y1, t);
		Ui.bar(g, x, y0, x, hy, palHc ? 1.6f : 1.4f, Ui.solid(pal.link()));
		if (Fx.lights()) Fx.glow(g, x, hy, 12, 12, Ui.alpha(0x70, pal.glow()));
		Ui.diamond(g, x, hy, 5, Ui.solid(pal.focus()));
	}

	// ---- the tooltip ----
	private boolean drawTooltip(AbstractContainerScreen<?> sc, GuiGraphicsExtractor g, int mx, int my, Slot focused) {
		if (!sc.getMenu().getCarried().isEmpty()) return false;
		List<Slot> slots = sc.getMenu().slots;
		int i = hovered >= 0 ? hovered : focused == null ? -1 : slots.indexOf(focused);
		if (i < 0 || i >= slots.size()) return false;
		Slot sl = slots.get(i);
		ItemStack st = sl.getItem();
		if (!sl.isActive() || st.isEmpty() || st.getTooltipImage().isPresent()) return false;
		if (tip.stale(st, pal)) tip.build(st, Screen.getTooltipFromItem(mc, st), pal);
		InventoryAccess.Frame f = (InventoryAccess.Frame) sc;
		float w = tip.width(), h = tip.height();
		// at the pointer as vanilla places it (12 right, 12 up), flipped left at the window edge; with the keyboard,
		// beside the focused well
		float ax, ay;
		if (hovered >= 0 && mx >= 0) { ax = mx / s; ay = my / s; }
		else { ax = (f.nocten$left() + sl.x + 16) / s; ay = (f.nocten$top() + sl.y) / s; }
		float x = ax + 12, y = ay - 12;
		if (x + w > W - 6) x = Math.max(6, ax - 12 - w);
		y = Math.clamp(y, 6, Math.max(6, 354 - h));
		g.nextStratum();
		g.pose().pushMatrix();
		g.pose().scale(s, s);
		tip.draw(g, x, y);
		g.pose().popMatrix();
		return true;
	}

	// =====================================================================================================
	// test hooks
	// =====================================================================================================

	/** The skinned kind of the open screen ("CRAFTING", "CHEST", ...), or "none". */
	public static String openKind() {
		Screen sc = Minecraft.getInstance().gui.screen();
		Kind k = owns(sc) ? kind(sc) : null;
		return k == null ? "none" : k.name();
	}

	/** GUI-unit centre of menu slot {@code index} of the open container (vanilla's position: nothing moves). */
	public static float[] slotPoint(int index) {
		if (!(Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?> sc)) return null;
		if (index < 0 || index >= sc.getMenu().slots.size()) return null;
		Slot sl = sc.getMenu().slots.get(index);
		InventoryAccess.Frame f = (InventoryAccess.Frame) sc;
		return new float[] {f.nocten$left() + sl.x + 8, f.nocten$top() + sl.y + 8};
	}

	/** The slot the skin draws as hovered this frame (menu index), or -1. */
	public static int hoveredIndex() { return S.screen == Minecraft.getInstance().gui.screen() ? S.hovered : -1; }
}
