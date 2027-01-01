package dev.caspel.nocten.fabric;

import dev.caspel.nocten.core.ContainerLayout;
import dev.caspel.nocten.core.ContainerLayout.Kind;
import dev.caspel.nocten.core.InventoryPalette;
import dev.caspel.nocten.core.Themes;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.AnvilScreen;
import net.minecraft.client.gui.screens.inventory.BeaconScreen;
import net.minecraft.client.gui.screens.inventory.CartographyTableScreen;
import net.minecraft.client.gui.screens.inventory.CrafterScreen;
import net.minecraft.client.gui.screens.inventory.EnchantmentScreen;
import net.minecraft.client.gui.screens.inventory.LoomScreen;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.client.gui.screens.inventory.SmithingScreen;
import net.minecraft.client.gui.screens.inventory.StonecutterScreen;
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
import net.minecraft.world.inventory.MerchantMenu;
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
 * The work stations (anvil, smithing, enchanting, stonecutter, loom, cartography, merchant, beacon, crafter) are skinned
 * the same way; their interactive parts stay vanilla widgets and only their sprites are redrawn ({@link StationSkin}).
 *
 * <p>Items, ghost recipes and the carried stack are vanilla's own drawing; slot counts use the inventory's Nocten
 * numerals ({@link #count}). Only the exact vanilla classes are skinned; a modded subclass keeps its own look. Pointer
 * coordinates are never translated because nothing moves.
 *
 * <p>Robustness (why the hooks look the way they do): no vanilla method is cancelled as a whole. The card replaces
 * only Screen's in-game dim call (ContainerVeilMixin); inside each screen's extractBackground only the texture and
 * gauge blits are skipped, and inside extractLabels only vanilla's two label texts (MixinExtras WrapWithCondition), so
 * other mods' injections into those methods keep running. The tooltip falls back to vanilla's: 26.3 cancels vanilla's
 * only after the Nocten one drew; 26.4 hands it over per frame, only from the widget vanilla would show it for
 * ({@link #claimTooltip}), and returns it to vanilla for the rest of the screen when the Nocten one throws or several
 * claimed frames in a row show no Nocten tooltip.
 *
 * <p>While a skinned container is open the HUD gets out of its way: the thread, its items and vitals fade out (the
 * card's hotbar wells show them), the item-lore pill is not drawn, and the compass fades.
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
		if (c == AnvilScreen.class) return Kind.ANVIL;
		if (c == SmithingScreen.class) return Kind.SMITHING;
		if (c == EnchantmentScreen.class) return Kind.ENCHANTING;
		if (c == StonecutterScreen.class) return Kind.STONECUTTER;
		if (c == LoomScreen.class) return Kind.LOOM;
		if (c == CartographyTableScreen.class) return Kind.CARTOGRAPHY;
		if (c == MerchantScreen.class) return Kind.MERCHANT; // villagers and wandering traders
		if (c == BeaconScreen.class) return Kind.BEACON;
		if (c == CrafterScreen.class) return Kind.CRAFTER;
		return null;
	}

	/**
	 * Markers the version mixins add to their targets (ContainerBackgroundMixin to each skinned screen class,
	 * ContainerVeilMixin to Screen, ContainerChromeMixin to AbstractContainerScreen). Their injections are required, so a
	 * marker is only there when that mixin applied as a whole; a loader that skips a failed mixin instead of crashing
	 * (LabyMod) leaves the class without it. {@link #owns} asks for all three, so a screen is either fully skinned or
	 * fully vanilla: never the Nocten card under vanilla's texture, nor vanilla's background with its labels or slot
	 * highlights hidden.
	 */
	public interface BackgroundHooked {}
	public interface VeilHooked {}
	public interface ChromeHooked {}
	/**
	 * The work stations' extra markers. SpriteHooked: StationSpriteMixin on GuiGraphicsExtractor (the sprite swap,
	 * StationSkin.sprite). StationHooked: the screen's own text hooks (the anvil's cost line, the enchanting options'
	 * texts, the merchant's labels and trade buttons, the beacon's labels), on the class whose code draws them.
	 */
	public interface SpriteHooked {}
	public interface StationHooked {}

	private static final boolean SPRITES_HOOKED = SpriteHooked.class.isAssignableFrom(GuiGraphicsExtractor.class);
	/** 26.4 draws the enchanting options in their own button class, 26.3 inside the screen; both are merchant buttons. */
	private static final String OPTION_BUTTON = "net.minecraft.client.gui.components.inventory.EnchantmentOptionButton";
	private static final String TRADE_BUTTON = "net.minecraft.client.gui.screens.inventory.MerchantScreen$TradeOfferButton";
	private static int optionHooked = -1, tradeHooked = -1;

	/** 1 when the named vanilla class exists and carries StationHooked, 0 otherwise (looked up once). */
	private static int classHooked(String name) {
		try {
			return StationHooked.class.isAssignableFrom(Class.forName(name, false, Screen.class.getClassLoader())) ? 1 : 0;
		} catch (ClassNotFoundException | LinkageError e) {
			return 0;
		}
	}

	/** A work station's own hooks are all in place (see {@link StationHooked}); other kinds need none. */
	private static boolean stationHooked(Object screen, Kind k) {
		if (!SPRITES_HOOKED) return false;
		return switch (k) {
			case ANVIL, BEACON -> screen instanceof StationHooked;
			case ENCHANTING -> {
				if (screen instanceof StationHooked) yield true; // 26.3
				if (optionHooked < 0) optionHooked = classHooked(OPTION_BUTTON);
				yield optionHooked == 1; // 26.4
			}
			case MERCHANT -> {
				if (tradeHooked < 0) tradeHooked = classHooked(TRADE_BUTTON);
				yield screen instanceof StationHooked && tradeHooked == 1;
			}
			default -> true;
		};
	}

	/**
	 * True when {@code screen} is drawn by this skin: Settings > HUD > Nocten inventory is on, it is a skinned class and
	 * every hook it needs is in place (see {@link BackgroundHooked}).
	 */
	public static boolean owns(Object screen) {
		Kind k = kind(screen);
		return k != null && screen instanceof BackgroundHooked && screen instanceof VeilHooked && screen instanceof ChromeHooked
			&& (!k.station() || stationHooked(screen, k)) && InventorySkin.allowed() && Guard.on(Guard.CONTAINER);
	}

	/** A failure in a container hook: logged and counted (Guard), the pose put back; repeated, containers turn vanilla. */
	private static void failed(GuiGraphicsExtractor g, int depth, Throwable e) {
		Guard.unwind(g, depth);
		Guard.fail(Guard.CONTAINER, e);
	}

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
	/** The card was drawn this frame (by {@link #background}); cleared with veilDone at the tooltip pass. */
	private boolean cardDone;
	private final SkinTooltip tip = new SkinTooltip();
	/**
	 * Tooltip fallback (26.4): the frame (counted by {@link #begin}) in which a slot widget last handed its tooltip to
	 * Nocten, and the frame in which the Nocten tooltip last drew. A widget claims only when vanilla would show its
	 * tooltip this frame (hovered or keyboard-focused, nothing carried), and the Nocten pass then draws that very slot.
	 * Only {@link #TIP_MISSES} claimed frames in a row without a drawn Nocten tooltip (another mod cancelled the
	 * carried-item pass), or an exception while drawing it, turn the Nocten tooltip off for this screen; vanilla's then
	 * shows again from the next frame.
	 */
	private long frame, tipClaimed, tipDrawn;
	private int tipMisses;
	private boolean tipBroken;
	/** The slot claimed this frame, and whether by the pointer (else by keyboard focus). */
	private Slot claimSlot;
	private boolean claimMouse;
	/** Nocten item tooltips drawn so far (test hook). */
	private long tipDraws;
	private static final int TIP_MISSES = 3;

	private InventoryPalette pal;
	private Themes.Colors palColors;
	private boolean palPaper, palHc, palBlur;

	/** Titles, built when the screen or its components change (no strings per frame). */
	private Component titleSrc, invSrc;
	private String title = "", invTitle = "";

	private void begin(AbstractContainerScreen<?> sc, GuiGraphicsExtractor g) {
		if (sc != screen) {
			screen = sc;
			kind = kind(sc);
			openedAt = Fx.millis();
			lastNanos = 0;
			hovered = inspected = -1;
			java.util.Arrays.fill(hover, 0);
			tipBroken = false;
			tipClaimed = tipDrawn = 0;
			tipMisses = 0;
			claimSlot = null;
		}
		frame++;
		// the previous frame: a claim the Nocten pass did not answer counts as a miss; a drawn one, or a frame without a
		// claim (nothing hovered), starts the count again
		if (tipClaimed != 0 && tipClaimed == frame - 1 && tipDrawn != tipClaimed) {
			if (++tipMisses >= TIP_MISSES) tipBroken = true;
		} else tipMisses = 0;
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
		if (sc.getTitle() != titleSrc) { titleSrc = sc.getTitle(); title = titleSrc.getString(); }
		if (f.nocten$inventoryTitle() != invSrc) { invSrc = f.nocten$inventoryTitle(); invTitle = invSrc == null ? "" : invSrc.getString(); }
		StationSkin.active = kind != null && kind.station();
		if (kind == Kind.MERCHANT && sc.getMenu() instanceof MerchantMenu mm) merchantTitle(sc, mm);
		if (kind == Kind.ANVIL) nameField(sc);
	}

	/** The merchant's title with the trader's level, as vanilla's (merchant.title), rebuilt when the level changes. */
	private int titleLevel = -1;
	private Component titleLevelSrc;

	private void merchantTitle(AbstractContainerScreen<?> sc, MerchantMenu mm) {
		int lvl = mm.getTraderLevel();
		int key = lvl > 0 && lvl <= 5 && mm.showProgressBar() ? lvl : 0;
		if (key == titleLevel && titleLevelSrc == titleSrc) return;
		titleLevel = key;
		titleLevelSrc = titleSrc;
		title = key == 0 ? titleSrc.getString()
			: Component.translatable("merchant.title", titleSrc, Component.translatable("merchant.level." + key)).getString();
	}

	/**
	 * The anvil's name field is vanilla's EditBox (typing, selection, IME and the rename packet stay vanilla's): only its
	 * text colour follows the card's ink (white on dark glass, ink on Paper), without the shadow on light themes. Set
	 * again whenever vanilla rebuilds the box (a resize) or the palette changes.
	 */
	private EditBox field;
	private InventoryPalette fieldPal;

	private void nameField(AbstractContainerScreen<?> sc) {
		var cs = sc.children();
		for (int i = 0; i < cs.size(); i++) {
			if (cs.get(i) instanceof EditBox e) {
				if (e != field || fieldPal != pal) {
					field = e;
					fieldPal = pal;
					e.setTextColor(Ui.solid(pal.ink()));
					e.setTextColorUneditable(Ui.alpha(0xB0, pal.ink2()));
					e.setTextShadow(!pal.light());
				}
				return;
			}
		}
	}

	// =====================================================================================================
	// hooks (called by the version mixins)
	// =====================================================================================================

	/** The HUD backdrop layer: the world is blurred once under the crisp HUD, then this veil (as for the inventory). */
	static void backdrop(GuiGraphicsExtractor g) {
		// the first frame of a new container (S.screen is still the last one, or none): the screen draws its own veil,
		// with its own entrance, instead of a full-strength flash from the previous screen's timing
		if (S.pal == null || S.screen != S.mc.gui.screen() || !Guard.on(Guard.CONTAINER)) return;
		int depth = Guard.depth(g);
		try { S.veil(g); } catch (RuntimeException | LinkageError e) { failed(g, depth, e); }
	}

	/**
	 * Called by the HUD every frame: once no skinned container is open, the last one is let go (its menu, player and
	 * level would otherwise stay referenced across a world change).
	 */
	static void release() {
		if (S.screen != null && S.screen != S.mc.gui.screen()) {
			S.screen = null;
			S.titleSrc = S.invSrc = null;
			S.claimSlot = null;
			S.field = null;
			S.titleLevelSrc = null;
			StationSkin.active = false;
		}
	}

	/** Replaces the screen's background texture. {@code focused} is the keyboard-focused slot (26.4), or null. */
	public static void background(AbstractContainerScreen<?> sc, GuiGraphicsExtractor g, int mx, int my, Slot focused) {
		S.cardDone = true;
		int depth = Guard.depth(g);
		float op = Fx.opacity;
		try {
			Guard.probe(Guard.CONTAINER);
			S.begin(sc, g);
			S.drawBackground(sc, g, mx, my, focused);
		} catch (RuntimeException | LinkageError e) { Fx.restore(op); failed(g, depth, e); } // vanilla's screen from the next frames on, once it keeps failing
	}

	/**
	 * 26.3, in place of vanilla's skipped background texture: draws the card only when Screen's dim hook
	 * (ContainerVeilMixin) did not draw it this frame. LabyMod's theme returns from Screen.extractBackground in game
	 * before vanilla's dim, so there the card comes from here, still under the slots and items; without this the
	 * texture would be skipped with nothing in its place.
	 */
	public static void backgroundIfMissing(AbstractContainerScreen<?> sc, GuiGraphicsExtractor g, int mx, int my) {
		if (!S.cardDone) background(sc, g, mx, my, null);
	}

	/**
	 * 26.3, in place of vanilla's tooltip: the Nocten item tooltip of the hovered (or focused) slot. Returns true when it
	 * drew one, and only then is vanilla's cancelled, so any frame it cannot draw (bundles, mod tooltip images, an
	 * error) shows vanilla's; an exception also hands the tooltip to vanilla for the rest of the screen.
	 */
	public static boolean foreground(AbstractContainerScreen<?> sc, GuiGraphicsExtractor g, int mx, int my, Slot focused) {
		S.veilDone = S.cardDone = false;
		if (sc != S.screen || S.pal == null || S.tipBroken) return false;
		try {
			return S.drew(S.drawTooltip(sc, g, mx, my, focused));
		} catch (RuntimeException | LinkageError e) {
			S.tipBroken = true; // vanilla's tooltip from now on, for this screen
			Guard.fail(Guard.CONTAINER, e);
			return false;
		}
	}

	/**
	 * 26.4, after the carried stack: the Nocten tooltip of the slot whose widget handed its tooltip over this frame
	 * ({@link #claimTooltip}). A claim this pass does not answer counts towards the fallback (see {@link #begin}).
	 */
	public static void claimedTooltip(AbstractContainerScreen<?> sc, GuiGraphicsExtractor g, int mx, int my) {
		S.veilDone = S.cardDone = false;
		Slot sl = S.claimSlot;
		S.claimSlot = null;
		if (sl == null || S.tipClaimed != S.frame || sc != S.screen || S.pal == null || S.tipBroken) return;
		try {
			S.drew(S.drawFor(sc, g, sl, S.claimMouse, mx, my));
		} catch (RuntimeException | LinkageError e) {
			S.tipBroken = true; // vanilla's tooltip from the next frame on, for this screen
			Guard.fail(Guard.CONTAINER, e);
		}
	}

	private boolean drew(boolean drew) {
		if (drew) { tipDrawn = frame; tipDraws++; }
		return drew;
	}

	/** True when the Nocten tooltip stands in for vanilla's on {@code slot}. */
	public static boolean ownTooltip(Slot slot) {
		if (slot == null || S.tipBroken || !owning()) return false;
		ItemStack st = slot.getItem();
		return !st.isEmpty() && st.getTooltipImage().isEmpty() && !hiddenTooltip(st);
	}

	/**
	 * A stack whose tooltip the server hid ({@code tooltip_display={hide_tooltip:true}}: filler panes and menu icons of
	 * server GUIs). It is left to vanilla, which shows nothing for it (or, in creative, what the game shows).
	 */
	static boolean hiddenTooltip(ItemStack st) {
		var d = st.get(net.minecraft.core.component.DataComponents.TOOLTIP_DISPLAY);
		return d != null && d.hideTooltip();
	}

	/**
	 * 26.4's slot widgets ask before queueing vanilla's tooltip (every widget, every frame): {@code hovered} and
	 * {@code focused} say whether vanilla would show this widget's tooltip now (pointer over it, or keyboard focus).
	 * True hands it to Nocten (vanilla's is skipped), and the Nocten pass draws that slot this frame. Nothing is claimed
	 * while a stack is carried (vanilla shows no plain item tooltip then) or once the Nocten tooltip is broken.
	 */
	public static boolean claimTooltip(Slot slot, boolean hovered, boolean focused) {
		if (!hovered && !focused) return false;
		if (!slot.isActive() || !ownTooltip(slot) || S.pal == null || S.screen != S.mc.gui.screen()) return false;
		if (!(S.screen instanceof AbstractContainerScreen<?> sc) || !sc.getMenu().getCarried().isEmpty()) return false;
		S.tipClaimed = S.frame;
		S.claimSlot = slot;
		S.claimMouse = hovered;
		return true;
	}

	/**
	 * A stack count in the Nocten numerals (as the inventory's wells: Plex, bottom right, on a dark keyline), for the
	 * 16-unit icon at ({@code x}, {@code y}) of the current pose. The slot mixins call it in place of vanilla's count.
	 */
	public static void count(GuiGraphicsExtractor g, ItemStack st, int x, int y) {
		if (S.pal == null) return;
		String n = Ui.num(st.getCount());
		float sc = S.s, z = 1 / sc, k = 0.88f * z;
		float cx = (x + 8) / sc, cy = (y + 8) / sc;
		float tx = cx + 9 * z - Ui.width(n, Ui.STRONG, k), ty = cy + 6.5f * z - 4.2f * Ui.legible(k);
		int depth = Guard.depth(g);
		try {
			g.pose().pushMatrix();
			g.pose().scale(sc, sc);
			int key = Ui.alpha(0xE0, S.pal.light() ? S.pal.ink() : 0x0B0910);
			for (int d = 0; d < 4; d++) Ui.text(g, n, tx + KEY_X[d] * z, ty + KEY_Y[d] * z, k, key, Ui.STRONG);
			Ui.text(g, n, tx, ty, k, Ui.WHITE, Ui.STRONG);
			g.pose().popMatrix();
		} catch (RuntimeException | LinkageError e) { failed(g, depth, e); }
	}

	private static final float[] KEY_X = {-0.5f, 0.5f, 0, 0}, KEY_Y = {0, 0, -0.5f, 0.6f};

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
		// always left-aligned at the card's padding (vanilla centres some titles: furnaces, dispensers, brewing), so
		// every container reads like the inventory; vanilla's title row is kept
		if (kind == null || kind.title()) {
			int tl = kind == null ? 8 : kind.titleX();
			float room = (iw - tl - 6) / s;
			float tx = gx(L, tl), ty = (T + (kind == null ? f.nocten$titleY() : kind.titleY(f.nocten$titleY())) + 4) / s;
			float tw = Ui.width(title, Ui.TITLE, tk);
			if (tw > room) tk *= room / tw;
			Ui.text(g, title, tx, ty - 4.65f * tk, tk, Ui.solid(pal.ink()), Ui.TITLE);
		}
		if (!invTitle.isEmpty() && (kind == null || kind.inventoryLabel())) {
			float right = x + w - 8 / s - 2;
			if (kind != null && kind.sectionEnd() > 0) right = Math.min(right, gx(L, kind.sectionEnd()));
			if (kind == Kind.ANVIL) { float cost = StationSkin.anvilCostLeft(this, sc); if (!Float.isNaN(cost)) right = Math.min(right, cost - 5); }
			section(g, gx(L, f.nocten$inventoryLabelX()), (T + f.nocten$inventoryLabelY() + 4) / s, right);
		}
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
	float th() { return palHc ? 1 : 0.7f; }
	float fillTh() { return palHc ? 1.6f : 1.3f; }
	int track() { return Ui.alpha(palHc ? 0xFF : 0xB0, pal.rim()); }

	private void chrome(AbstractContainerScreen<?> sc, GuiGraphicsExtractor g, int L, int T) {
		if (kind == null) return;
		AbstractContainerMenu menu = sc.getMenu();
		switch (kind) {
			case CRAFTING -> arrow(g, L, T, 90, 112, 43, menu.slots.size() > 0 && menu.slots.get(0).hasItem() ? 1 : 0, false);
			case FURNACE -> {
				if (!(menu instanceof AbstractFurnaceMenu fm)) return;
				boolean lit = fm.isLit();
				flame(g, gx(L, 64), (T + 44) / s, lit ? fm.getLitProgress() : 0, lit);
				arrow(g, L, T, 81, 109, 43, fm.getBurnProgress(), true);
			}
			case GRINDSTONE -> {
				boolean err = ContainerLayout.grindError(menu.getSlot(0).hasItem(), menu.getSlot(1).hasItem(), menu.getSlot(2).hasItem());
				int col = err ? Ui.solid(pal.danger()) : track();
				// both inputs join, then the thread runs to the output
				for (int r = 0; r < 2; r++) {
					float yy = r == 0 ? 27 : 48;
					Ui.bar(g, gx(L, 66), (T + yy) / s, gx(L, 78), (T + yy) / s, th(), col);
					Ui.bar(g, gx(L, 78), (T + yy) / s, gx(L, 89), (T + 42) / s, th(), col);
				}
				arrow(g, L, T, 89, 121, 42, menu.getSlot(2).hasItem() ? 1 : 0, false);
				if (err) Ui.spriteF(g, "inventory_invalid", gx(L, 105) - 5, (T + 42) / s - 5, 10, 10, Ui.solid(pal.danger()));
			}
			case BREWING -> {
				if (!(menu instanceof BrewingStandMenu bm)) return;
				// the fuel: one gauge right under the blaze powder's well
				gauge(g, gx(L, 17), gx(L, 33), (T + 38) / s, ContainerLayout.brewFuel(bm.getFuel(), bm.getTotalFuel()));
				// the ingredient feeds all three bottles: one line down from it that forks, filling as the brew runs
				int ticks = bm.getBrewingTicks();
				float t = ContainerLayout.brewProgress(ticks, bm.getTotalBrewingTicks());
				float trunk = Math.min(1, t / 0.35f), branch = Math.max(0, (t - 0.35f) / 0.65f);
				float cx = gx(L, 87), top = (T + 35) / s, fork = (T + 44) / s;
				float lx = gx(L, 64), rx = gx(L, 110), side = (T + 50) / s, mid = (T + 57) / s;
				seg(g, cx, top, cx, fork, trunk);
				seg(g, cx, fork, lx, fork, branch * 2);
				seg(g, cx, fork, rx, fork, branch * 2);
				seg(g, lx, fork, lx, side, branch * 2 - 1);
				seg(g, rx, fork, rx, side, branch * 2 - 1);
				seg(g, cx, fork, cx, mid, branch);
				Ui.diamond(g, cx, fork, 3.4f, Ui.solid(t > 0 ? pal.link() : pal.rim()));
				// the bubbles: three dots beside the line, rising while it brews (all lit with Reduced motion)
				float b = ticks <= 0 ? 0 : Ui.reducedMotion() ? 1 : ContainerLayout.bubbles(ticks);
				int lit = Math.round(b * 3);
				for (int i = 0; i < 3; i++) {
					float by = (T + 42 - i * 3.5f) / s;
					if (i < lit) Ui.diamond(g, gx(L, 95), by, 2.6f, Ui.solid(pal.focus()));
					else Ui.diamondRing(g, gx(L, 95), by, 2.4f, track());
				}
			}
			default -> { if (kind.station()) StationSkin.chrome(this, sc, g, kind, L, T); }
		}
	}

	// ---- what StationSkin reads (the open container's state, valid once begin ran this frame) ----
	static ContainerSkin skin() { return S; }
	InventoryPalette pal() { return pal; }
	float gu() { return s; }
	boolean hc() { return palHc; }

	/** A straight thread: the track, and the fill from its start to {@code t} (0..1, clamped). */
	void seg(GuiGraphicsExtractor g, float x0, float y0, float x1, float y1, float t) {
		Ui.bar(g, x0, y0, x1, y1, th(), track());
		t = ContainerLayout.unit(t);
		if (t > 0) Ui.bar(g, x0, y0, x0 + (x1 - x0) * t, y0 + (y1 - y0) * t, fillTh(), Ui.solid(pal.link()));
	}

	/**
	 * One arrow: a thread from {@code from} to {@code to} whose arrowhead (two short strokes) is joined to its end, the
	 * fill running along it up to {@code t}; the head lights up when it is done.
	 */
	void arrow(GuiGraphicsExtractor g, int L, int T, float from, float to, float yy, float t, boolean gauge) {
		float y = (T + yy) / s, x0 = gx(L, from), x1 = gx(L, to);
		t = ContainerLayout.unit(t);
		seg(g, x0, y, x1, y, t);
		float hx = ContainerLayout.head(x0, x1, t);
		if (gauge && t > 0 && t < 1 && Fx.lights()) Fx.glow(g, hx, y, 14, 9, Ui.alpha(0x60, pal.glow()));
		float hs = 3.2f;
		int head = Ui.solid(t >= 1 ? pal.focus() : t > 0 ? pal.link() : pal.rim());
		float hth = t > 0 ? fillTh() : Math.max(th(), 0.9f);
		Ui.line(g, x1 - hs, y - hs, x1 + 0.3f, y + 0.3f, hth, head);
		Ui.line(g, x1 - hs, y + hs, x1 + 0.3f, y - 0.3f, hth, head);
	}

	/** A horizontal gauge: the track, the fill to {@code t}, a diamond at its head (an outline while empty). */
	private void gauge(GuiGraphicsExtractor g, float x0, float x1, float y, float t) {
		Ui.bar(g, x0, y, x1, y, th(), track());
		t = ContainerLayout.unit(t);
		if (t <= 0) { Ui.diamondRing(g, x0, y, 4, Ui.solid(pal.rim())); return; }
		float hx = ContainerLayout.head(x0, x1, t);
		Ui.bar(g, x0, y, hx, y, fillTh(), Ui.solid(pal.link()));
		Ui.diamond(g, hx, y, 4, Ui.solid(pal.focus()));
	}

	/**
	 * The furnace flame: a tall diamond outline, filled from the bottom up to the burn time left ({@code t}); just the
	 * outline while the furnace is out.
	 */
	private void flame(GuiGraphicsExtractor g, float cx, float cy, float t, boolean on) {
		float w = 7, h = 11, x = cx - w / 2, y = cy - h / 2;
		t = ContainerLayout.unit(t);
		if (on && t > 0) {
			if (Fx.lights()) Fx.glow(g, cx, cy, 16, 18, Ui.alpha(0x60, pal.glow()));
			Fx.clip(g, x - 1, y + h * (1 - t), x + w + 1, y + h + 1);
			Ui.spriteF(g, "diamond", x, y, w, h, Ui.solid(pal.link()));
			Fx.unclip(g);
		}
		Ui.spriteF(g, "diamond_ring", x - 0.4f, y - 0.4f, w + 0.8f, h + 0.8f, on ? Ui.solid(pal.focus()) : track());
	}

	// ---- the tooltip ----
	/** 26.3: the tooltip of the slot the skin sees hovered, else of the keyboard-focused one. */
	private boolean drawTooltip(AbstractContainerScreen<?> sc, GuiGraphicsExtractor g, int mx, int my, Slot focused) {
		List<Slot> slots = sc.getMenu().slots;
		int i = hovered >= 0 ? hovered : focused == null ? -1 : slots.indexOf(focused);
		if (i < 0 || i >= slots.size()) return false;
		return drawFor(sc, g, slots.get(i), hovered >= 0, mx, my);
	}

	/** The Nocten tooltip of {@code sl}: at the pointer ({@code pointer}) or beside the slot. False when it has none. */
	private boolean drawFor(AbstractContainerScreen<?> sc, GuiGraphicsExtractor g, Slot sl, boolean pointer, int mx, int my) {
		if (!sc.getMenu().getCarried().isEmpty()) return false;
		ItemStack st = sl.getItem();
		if (!sl.isActive() || st.isEmpty() || st.getTooltipImage().isPresent() || hiddenTooltip(st)) return false;
		if (tip.stale(st, pal)) tip.build(st, Screen.getTooltipFromItem(mc, st), pal);
		if (tip.blank()) { tipDrawn = frame; return false; } // no tooltip lines: vanilla draws nothing, and neither does Nocten (answered, not a miss)
		InventoryAccess.Frame f = (InventoryAccess.Frame) sc;
		float w = tip.width(), h = tip.height();
		// at the pointer as vanilla places it (12 right, 12 up), flipped left at the window edge; with the keyboard,
		// beside the focused well
		float ax, ay;
		if (pointer && mx >= 0) { ax = mx / s; ay = my / s; }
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

	/** GUI-unit point at ({@code rx}, {@code ry}) of the open container's image (vanilla's own coordinates: buttons, lists). */
	public static float[] imagePoint(float rx, float ry) {
		if (!(Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?> sc)) return null;
		InventoryAccess.Frame f = (InventoryAccess.Frame) sc;
		return new float[] {f.nocten$left() + rx, f.nocten$top() + ry};
	}

	/** The slot the skin draws as hovered this frame (menu index), or -1. */
	public static int hoveredIndex() { return S.screen == Minecraft.getInstance().gui.screen() ? S.hovered : -1; }

	/** Nocten item tooltips drawn so far (all screens): grows each frame a skinned stack's tooltip is Nocten's. */
	public static long tooltipDraws() { return S.tipDraws; }

	/** True when the open container's tooltip has fallen back to vanilla's (the Nocten one failed). */
	public static boolean tooltipFallback() { return S.tipBroken; }
}
