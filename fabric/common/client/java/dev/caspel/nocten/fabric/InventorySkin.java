package dev.caspel.nocten.fabric;

import com.mojang.blaze3d.platform.InputConstants;
import dev.caspel.nocten.core.Contrast;
import dev.caspel.nocten.core.Ease;
import dev.caspel.nocten.core.HotbarLayout;
import dev.caspel.nocten.core.InventoryLayout;
import dev.caspel.nocten.core.InventoryLayout.Box;
import dev.caspel.nocten.core.InventoryLayout.Group;
import dev.caspel.nocten.core.InventoryNav;
import dev.caspel.nocten.core.InventoryPalette;
import dev.caspel.nocten.core.InventoryStats;
import dev.caspel.nocten.core.Themes;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ImageButton;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

/**
 * The Nocten skin of the vanilla inventory and creative inventory (docs/design/inventory.md). The native screens,
 * menus, slots and click handlers stay in charge; this class only draws, and translates the pointer:
 *
 * <ul>
 * <li><b>Drawing.</b> The version shims (NoctenInventoryScreen, NoctenCreativeScreen) hand their whole render pass
 *     here. Everything is laid out in gu by core {@link InventoryLayout}: the glass card, header, armour column, portal
 *     with the real player model, crafting, Recipes, the storage grid, and the hotbar row on the HUD's lifted arc.</li>
 * <li><b>Input.</b> Vanilla still hit-tests its own (invisible) slot positions. Every pointer event is mapped before
 *     the native handler sees it: over a Nocten slot it becomes the centre of the same vanilla slot, inside the card
 *     (or the band down to the hotbar) a neutral inside point, elsewhere a point far outside (a true outside drop).
 *     So shift-click, drag-split, double-click gather, number keys, offhand swap, drop, recipe placement and the
 *     creative rules all run unchanged. The recipe book keeps its native place and input.</li>
 * </ul>
 */
final class InventorySkin {
	/** Implemented by the version shims. */
	interface Host {
		AbstractContainerScreen<?> screen();
		int leftPos();
		int topPos();
		int imageWidth();
		/** Draws the native recipe book (survival only). */
		void drawBook(GuiGraphicsExtractor g, int mx, int my);
		/** Draws the recipe ghost items at the vanilla slot positions of the current pose. */
		void drawGhosts(GuiGraphicsExtractor g);
		/** The lines of an item's tooltip, as the native screen builds them. */
		List<Component> tooltip(Slot slot, ItemStack stack);
		/** Makes {@code slot} the native "hovered" slot (26.3 field, 26.4 override), or null. */
		void hovered(Slot slot);
		/** Draws one widget another mod added to the screen (version-specific render signature). */
		/** Whether a widget of another mod is shown (isVisible on 26.4, the public field on 26.3). */
		default boolean visible(GuiEventListener w) { return false; }
		default void drawForeign(GuiGraphicsExtractor g, net.minecraft.client.gui.components.events.GuiEventListener w, int mx, int my) { }
		/** The real close after the fade-out (the screen's own onClose). */
		default void finishClose() { }
	}

	private final Host host;
	private final boolean creative;
	private final Minecraft mc = Minecraft.getInstance();

	InventorySkin(Host host, boolean creative) {
		this.host = host;
		this.creative = creative;
	}

	// ---- setting ----
	/** Settings > HUD > Nocten inventory (on by default). Off gives the vanilla screens. */
	static boolean enabled() { return ClientPrefs.inventory(); }

	/** True while a Nocten inventory is the open screen: the HUD lifts its hotbar and hides what the card shows. */
	static boolean owning() {
		Screen s = Minecraft.getInstance().gui.screen();
		return s instanceof NoctenInventoryScreen || s instanceof NoctenCreativeScreen;
	}

	/** The skin of a Nocten inventory screen, or null. */
	static InventorySkin of(Screen s) {
		if (s instanceof NoctenInventoryScreen n) return n.skin;
		if (s instanceof NoctenCreativeScreen n) return n.skin;
		return null;
	}

	/**
	 * Swaps the vanilla inventory screens for their Nocten skins when the setting is on (Gui.setScreen). Only the exact
	 * vanilla classes are replaced, so modded subclasses keep their own screens.
	 */
	static Screen replace(Screen screen) {
		if (screen == null || !enabled()) return screen;
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return screen;
		try {
			if (screen.getClass() == InventoryScreen.class) return new NoctenInventoryScreen(mc.player);
			if (screen.getClass() == CreativeModeInventoryScreen.class)
				return new NoctenCreativeScreen(mc.player, mc.player.connection.enabledFeatures(), mc.options.operatorItemsTab().get());
		} catch (RuntimeException e) {
			return screen; // never lose the inventory over the skin
		}
		return screen;
	}

	// ---- per-frame geometry ----
	private float s = 1, W = 640;
	private InventoryLayout lay = new InventoryLayout(640, 24);
	private double px = -1, py = -1;
	/** Per menu slot (list position): centre in gu, its group code, and whether it is drawn. */
	private float[] sx = new float[0], sy = new float[0];
	private int[] kind = new int[0], gidx = new int[0];
	private float[] hover = new float[0];
	private Object carriedItem;
	private long pickupAt;
	private float unfurl;
	private long[] flashAt = new long[0];
	private int[] lastCount = new int[0];
	private Object[] lastItem = new Object[0];
	private int slotCount = -1;
	/** Hotbar item centres in gu (the HUD's lifted arc), and the held knot's top vertex. */
	private final float[] hx = new float[9], hy = new float[9];
	private float knotX, knotY;
	private HotbarLayout hud;
	private double hudU = 1, hudDy, hudCx;
	private int hoveredIdx = -1;
	private long openedAt = -1;
	private long lastNanos;
	private double dt;
	/** GUI units the native recipe book is displaced to centre it with the card (0 when closed or narrow). */
	private double bookDx;
	private InventoryPalette pal;
	/** The player's turn in the portal: drag to spin, double click to face front (core ModelPose). */
	private final dev.caspel.nocten.core.ModelPose pose = new dev.caspel.nocten.core.ModelPose();
	private double poseX = Double.NaN;
	private long poseT;

	private static final int K_HIDDEN = 0, K_ARMOUR = 1, K_OFFHAND = 2, K_CRAFT = 3, K_RESULT = 4, K_STORAGE = 5, K_HOTBAR = 6,
		K_CATALOGUE = 7, K_DESTROY = 8, K_EXTRA = 9;
	/** The tray of slots other mods add beyond vanilla's 46, and how many wells it holds (0: none, no tray). */
	private Box tray;
	private int extras;

	// ---- keyboard ----
	private final InventoryNav nav = new InventoryNav();
	/** What each nav node is: a slot list position (>= 0), or one of the controls below. */
	private final int[] navTarget = new int[InventoryNav.MAX];
	private static final int N_RECIPES = -2, N_SEARCH = -3, N_INVENTORY = -4, N_BACK = -5, N_PREV = -6, N_NEXT = -7, N_TAB = -100;
	private int focus = -1;
	private boolean keyboard;
	/** The slot a synthetic keyboard click acts on (26.4 asks getHoveredSlot during the click). */
	private Slot forced;

	// ---- creative ----
	private int page = -1;
	private final List<CreativeModeTab> tabs = new ArrayList<>();
	private float underlineX = Float.NaN;
	private boolean thumbDrag;
	private CreativeModeTab lastCategory;

	// ---- text, built once ----
	private final String inventoryTitle = Component.translatable("container.inventory").getString();
	private final String craftingTitle = Component.translatable("container.crafting").getString();

	private static final Identifier ARMOUR_ICON = Identifier.withDefaultNamespace("hud/armor_full");
	/** Icons of the Recipes link, the Inventory button and Back to blocks (created with the screen, in game). */
	private final ItemStack BOOK = new ItemStack(Items.KNOWLEDGE_BOOK), CHEST = new ItemStack(Items.DIAMOND_CHESTPLATE),
		BLOCKS = new ItemStack(Items.BRICKS);

	// =====================================================================================================
	// geometry
	// =====================================================================================================

	private Themes.Colors palColors;
	private boolean palPaper, palHc, palBlur;
	private InventoryLayout cachedLay;
	private double cachedW;
	private double cachedPitch, cachedShift;

	/** The layout for these inputs, rebuilt only when the width, pitch or dock shift changes. */
	private InventoryLayout layout(double w, double pitch, double shift) {
		if (cachedLay == null || w != cachedW || pitch != cachedPitch || shift != cachedShift) {
			cachedLay = new InventoryLayout(w, pitch, shift);
			cachedW = w; cachedPitch = pitch; cachedShift = shift;
		}
		return cachedLay;
	}

	private void geometry(GuiGraphicsExtractor g) {
		s = g.guiHeight() / 360f;
		W = g.guiWidth() / s;
		var prof = NoctenState.settings().active();
		HotbarLayout hud = NoctenHud.layout(g, prof);
		double u = NoctenHud.unit(g);
		float dy = NoctenHud.bottomShift(g, u);
		int cx = g.guiWidth() / 2;
		int sel = mc.player == null ? 0 : mc.player.getInventory().getSelectedSlot();
		this.hud = hud;
		hudU = u;
		hudDy = dy;
		hudCx = cx;
		for (int i = 0; i < 9; i++) {
			hx[i] = (float) ((cx + hud.slotX(i + 1) * u) / s);
			hy[i] = (float) (((hud.slotY(i + 1) - InventoryLayout.HUD_LIFT) * u + dy) / s);
		}
		knotX = hx[Math.clamp(sel, 0, 8)];
		knotY = (float) (hy[Math.clamp(sel, 0, 8)] - 15 * u / s);
		double shift = 0;
		bookDx = 0;
		float[] book = bookBounds();
		if (book != null && !bookNarrow()) {
			// vanilla centres [book + its own 176-wide inventory]; the Nocten card is wider, so centre [book + card] instead:
			// the book is drawn (and its input mapped) displaced, and the card docks 8 gu beside it
			double bl = book[0] / s, bw = book[2] / s;
			InventoryLayout.Box c0 = layout(W, hud.pitch(), 0).card();
			double pairW = bw + 8 + c0.w(), pairL = (W - pairW) / 2;
			if (pairL >= 8) bookDx = pairL - bl;
			shift = InventoryLayout.dockShift(W, hud.pitch(), bl + bookDx + bw);
		}
		lay = layout(W, hud.pitch(), shift);
		Themes.Colors c = Ui.colors();
		boolean paper = NoctenState.settings().active().theme() == Themes.PAPER;
		boolean hc = Ui.highContrast(), blur = mc.options.getMenuBackgroundBlurriness() >= 1;
		if (pal == null || !c.equals(palColors) || paper != palPaper || hc != palHc || blur != palBlur) { // only when an input changed
			pal = InventoryPalette.of(c, paper, hc, blur);
			palColors = c; palPaper = paper; palHc = hc; palBlur = blur;
		}
		place();
	}

	/** Assigns every menu slot its place in the Nocten layout. */
	private void place() {
		List<Slot> slots = host.screen().getMenu().slots;
		int n = slots.size();
		if (n != slotCount) {
			slotCount = n;
			sx = new float[n]; sy = new float[n]; kind = new int[n]; gidx = new int[n]; hover = new float[n];
			flashAt = new long[n]; lastCount = new int[n]; lastItem = new Object[n];
			java.util.Arrays.fill(lastCount, -1);
		}
		boolean invTab = creative && inventoryTab();
		Slot destroy = creative ? ((InventoryAccess.Creative) host.screen()).nocten$destroySlot() : null;
		int nExtra = 0;
		for (int i = 0; i < n; i++) {
			Slot sl = slots.get(i);
			int k = K_HIDDEN, gi = 0;
			if (creative && !invTab) {
				if (sl.container instanceof Inventory) { k = K_HOTBAR; gi = sl.getContainerSlot(); }
				else { k = K_CATALOGUE; gi = sl.getContainerSlot(); }
				if (gi < 0 || (k == K_HOTBAR && gi > 8) || (k == K_CATALOGUE && gi > 44)) k = K_HIDDEN;
			} else {
				int ix = creative ? sl.getContainerSlot() : i;
				if (creative && sl == destroy) { k = K_DESTROY; }
				else if (ix == 0 && !creative) k = K_RESULT;
				else if (ix >= 1 && ix <= 4 && !creative) { k = K_CRAFT; gi = ix - 1; }
				else if (ix >= 5 && ix <= 8) { k = K_ARMOUR; gi = ix - 5; }
				else if (ix >= 9 && ix <= 35) { k = K_STORAGE; gi = ix - 9; }
				else if (ix >= 36 && ix <= 44) { k = K_HOTBAR; gi = ix - 36; }
				else if (ix == 45) k = K_OFFHAND;
				else if (ix > 45) { k = K_EXTRA; gi = nExtra++; } // another mod's slot (the creative player tab keeps its menu index): never lose it
			}
			kind[i] = k;
			gidx[i] = gi;
			switch (k) {
				case K_ARMOUR -> { sx[i] = (float) lay.slotX(Group.ARMOUR, gi); sy[i] = (float) lay.slotY(Group.ARMOUR, gi); }
				case K_OFFHAND -> { sx[i] = (float) lay.slotX(Group.OFFHAND, 0); sy[i] = (float) lay.slotY(Group.OFFHAND, 0); }
				case K_CRAFT -> { sx[i] = (float) lay.slotX(Group.CRAFT, gi); sy[i] = (float) lay.slotY(Group.CRAFT, gi); }
				case K_RESULT -> { sx[i] = (float) lay.slotX(Group.RESULT, 0); sy[i] = (float) lay.slotY(Group.RESULT, 0); }
				case K_DESTROY -> { sx[i] = (float) lay.slotX(Group.DESTROY, 0); sy[i] = (float) lay.slotY(Group.DESTROY, 0); }
				case K_STORAGE -> { sx[i] = (float) lay.slotX(Group.STORAGE, gi); sy[i] = (float) lay.slotY(Group.STORAGE, gi); }
				case K_CATALOGUE -> { sx[i] = (float) lay.slotX(Group.CATALOGUE, gi); sy[i] = (float) lay.slotY(Group.CATALOGUE, gi); }
				case K_HOTBAR -> { sx[i] = hx[gi]; sy[i] = hy[gi]; }
				case K_EXTRA -> { }
				default -> { sx[i] = -9999; sy[i] = -9999; }
			}
		}
		extras = nExtra;
		tray = null;
		effectsMeasure();
		if (nExtra > 0) {
			// left of the card, or right of it when the recipe book (or no room) takes the left
			boolean book = bookBounds() != null;
			Box left = lay.extrasTray(nExtra, true, 0);
			boolean useLeft = !book && left.x() > 4.5 && left.right() <= lay.card().x() - 7;
			double clear = !useLeft && effOn ? effW + 8 : 0;
			tray = useLeft ? left : lay.extrasTray(nExtra, false, clear);
			for (int i = 0; i < n; i++) {
				if (kind[i] != K_EXTRA) continue;
				sx[i] = (float) InventoryLayout.extraX(tray, gidx[i]);
				sy[i] = (float) InventoryLayout.extraY(tray, gidx[i]);
			}
		}
	}

	/** True when the tray sits right of the card (the tooltip then keeps clear of it). */
	private boolean trayRight() { return tray != null && tray.x() > lay.card().x(); }

	private boolean inventoryTab() {
		CreativeModeTab t = ((InventoryAccess.Creative) host.screen()).nocten$selectedTab();
		return t != null && t.getType() == CreativeModeTab.Type.INVENTORY;
	}

	private RecipeBookComponent<?> book() {
		return !creative && host.screen() instanceof InventoryAccess.Book a ? a.nocten$recipeBook() : null;
	}

	/** Vanilla's rule (AbstractRecipeBookScreen): narrower than 379 GUI units, the book covers the container. */
	private boolean bookNarrow() { return host.screen().width < 379; }

	/** The open recipe book's rectangle {x, y, w, h} in GUI units (its tabs included), or null. */
	private float[] bookBounds() {
		RecipeBookComponent<?> b = book();
		if (b == null || !b.isVisible()) return null;
		int w = host.screen().width, h = host.screen().height;
		int x0 = (w - 147) / 2 - (bookNarrow() ? 0 : 86), y0 = (h - 166) / 2;
		return new float[] {x0 - 32, y0, 147 + 32, 166};
	}

	/** Index of the slot (list position) under a gu point, or -1. */
	private int slotAt(double gx, double gy) {
		if (bookCovers()) return -1;
		if (host.screen().getMenu().slots.size() != slotCount) place(); // the creative tab changed the slots since the last frame
		for (int i = 0; i < slotCount; i++) {
			if (kind[i] == K_HIDDEN) continue;
			if (!host.screen().getMenu().slots.get(i).isActive()) continue;
			if (lay.hits(sx[i], sy[i], gx, gy)) return i;
		}
		return -1;
	}

	/** True while the narrow recipe book overlays the card: vanilla then blocks the slots. */
	private boolean bookCovers() {
		RecipeBookComponent<?> b = book();
		return b != null && b.isVisible() && bookNarrow();
	}

	// =====================================================================================================
	// input mapping
	// =====================================================================================================

	/** The point vanilla should see for a pointer at GUI (x, y). Writes {x, y} into {@code out}. */
	void map(double x, double y, double[] out) {
		float[] book = bookBounds();
		double dx = bookDx * s; // the book is drawn displaced: its pointer is shifted back to where vanilla thinks it is
		if (book != null && x >= book[0] + dx && x < book[0] + dx + book[2] && y >= book[1] && y < book[1] + book[3]) { out[0] = x - dx; out[1] = y; return; }
		double gx = x / s, gy = y / s;
		int i = slotAt(gx, gy);
		if (forced != null) {
			int fi = host.screen().getMenu().slots.indexOf(forced);
			if (fi >= 0) i = fi;
		}
		AbstractContainerScreen<?> sc = host.screen();
		if (i >= 0) {
			Slot sl = sc.getMenu().slots.get(i);
			out[0] = host.leftPos() + sl.x + 8;
			out[1] = host.topPos() + sl.y + 8;
			return;
		}
		if (insideCard(gx, gy)) { out[0] = host.leftPos() + 2; out[1] = host.topPos() + 2; return; }
		out[0] = -10000;
		out[1] = -10000;
	}

	private boolean insideCard(double gx, double gy) {
		float l = Float.MAX_VALUE, r = -Float.MAX_VALUE, b = 0;
		for (int i = 0; i < 9; i++) { l = Math.min(l, hx[i] - 12); r = Math.max(r, hx[i] + 12); b = Math.max(b, hy[i] + 14); }
		return lay.inside(gx, gy, l, r, b) || (tray != null && tray.hit(gx, gy));
	}

	private final double[] tmp = new double[2];

	/** {@link #map} into a shared array (render thread only). */
	double[] mapPoint(double x, double y) {
		map(x, y, tmp);
		return tmp;
	}

	MouseButtonEvent mapped(MouseButtonEvent e) {
		map(e.x(), e.y(), tmp);
		MouseButtonInfo info = e.buttonInfo();
		// a held Shift always counts (synthetic and some platform events carry no modifier bits)
		if (!e.hasShiftDown() && shiftHeld()) info = new MouseButtonInfo(info.button(), info.modifiers() | 1);
		return new MouseButtonEvent(tmp[0], tmp[1], info);
	}

	private static boolean shiftHeld() {
		try {
			return InputConstants.isKeyDown(InputConstants.KEY_LSHIFT) || InputConstants.isKeyDown(InputConstants.KEY_RSHIFT);
		} catch (RuntimeException e) {
			return false;
		}
	}

	/** The native hovered slot for this frame (26.4's getHoveredSlot asks this). */
	Slot hoveredSlot() {
		if (forced != null) return forced;
		int live = hoveredIdx;
		try { // the pointer now, not at the last frame
			var w = mc.getWindow();
			live = slotAt(mc.mouseHandler.getScaledXPos(w) / s, mc.mouseHandler.getScaledYPos(w) / s);
		} catch (RuntimeException ignored) { /* keep the frame's value */ }
		int n = Math.min(slotCount, host.screen().getMenu().slots.size());
		if (live >= 0 && live < n) return host.screen().getMenu().slots.get(live);
		if (keyboard && focus >= 0 && focus < nav.size() && navTarget[focus] >= 0 && navTarget[focus] < n)
			return host.screen().getMenu().slots.get(navTarget[focus]);
		return null;
	}

	// ---- clicks on Nocten's own controls ----
	/** Handles a click on a Nocten control (Recipes, tabs, search, pages, scroll rail). True if consumed. */
	boolean click(MouseButtonEvent e, boolean dbl) {
		if (forced != null) return false; // a keyboard action replayed as a click: straight to the native handler
		if (closing()) return true;
		GuiEventListener fw = foreignAt(e.x(), e.y());
		if (fw != null && fw.mouseClicked(e, dbl)) {
			foreignDown = fw;
			host.screen().setFocused(fw);
			return true;
		}
		keyboard = false;
		double gx = e.x() / s, gy = e.y() / s;
		if (bookBounds() != null && bookNarrow()) return false; // the overlay book owns the pointer
		if (e.button() == InputConstants.MOUSE_BUTTON_LEFT && (!creative || inventoryTab()) && lay.portal().hit(gx, gy)
			&& host.screen().getMenu().getCarried().isEmpty()) {
			if (dbl) pose.reset(Ui.reducedMotion());
			else { pose.press(); poseX = e.x(); poseT = Fx.nanos(); }
			return true;
		}
		boolean left = e.button() == InputConstants.MOUSE_BUTTON_LEFT;
		if (!creative) {
			if (left && lay.recipes().hit(gx, gy) && host.screen().getMenu().getCarried().isEmpty()) {
				toggleRecipes();
				return true;
			}
			return false;
		}
		InventoryAccess.Creative cs = (InventoryAccess.Creative) host.screen();
		if (!left) return false;
		boolean invTab = inventoryTab();
		if (!invTab && lay.search().hit(gx, gy)) {
			openSearch(cs);
			EditBox box = cs.nocten$searchBox();
			if (box != null) box.mouseClicked(e, dbl);
			return true;
		}
		if (invTab) {
			if (lay.recipes().hit(gx, gy)) { backToBlocks(cs); return true; }
			return false;
		}
		for (int c = 0; c < 9; c++) {
			int t = page * 9 + c;
			if (t >= tabs.size()) break;
			double tx = lay.slotX(Group.TAB, c), ty = lay.slotY(Group.TAB, c);
			if (Math.abs(gx - tx) <= lay.len(11) && Math.abs(gy - ty) <= lay.len(11)) {
				cs.nocten$selectTab(tabs.get(t));
				Fx.sound(Fx.Sound.CLICK);
				return true;
			}
		}
		if (pages() > 1) {
			if (Math.abs(gx - lay.pagePrevX()) <= 8 && Math.abs(gy - lay.pageY()) <= 8) { page = Math.floorMod(page - 1, pages()); Fx.sound(Fx.Sound.CLICK); return true; }
			if (Math.abs(gx - lay.pageNextX()) <= 8 && Math.abs(gy - lay.pageY()) <= 8) { page = Math.floorMod(page + 1, pages()); Fx.sound(Fx.Sound.CLICK); return true; }
		}
		if (lay.inventoryButton().hit(gx, gy)) {
			for (CreativeModeTab t : CreativeModeTabs.tabs()) if (t.getType() == CreativeModeTab.Type.INVENTORY) { cs.nocten$selectTab(t); break; }
			Fx.sound(Fx.Sound.CLICK);
			return true;
		}
		if (lay.scrollHit().hit(gx, gy) && canScroll()) {
			thumbDrag = true;
			scrollTo(gy);
			return true;
		}
		return false;
	}

	boolean drag(MouseButtonEvent e, double dx, double dy) {
		if (closing()) return true;
		if (foreignDown != null) {
			foreignDown.mouseDragged(e, dx, dy);
			return true;
		}
		return drag(e);
	}

	private boolean drag(MouseButtonEvent e) {
		if (pose.dragging()) {
			long now = Fx.nanos();
			pose.dragBy(e.x() - poseX, (now - poseT) / 1e9);
			poseX = e.x();
			poseT = now;
			return true;
		}
		if (!thumbDrag) return false;
		scrollTo(e.y() / s);
		return true;
	}

	boolean release(MouseButtonEvent e) {
		if (foreignDown != null) { GuiEventListener f = foreignDown; foreignDown = null; f.mouseReleased(e); return true; }
		if (closing()) return true;
		if (pose.dragging()) { pose.release(Ui.reducedMotion()); return true; }
		if (forced != null || !thumbDrag) return false;
		thumbDrag = false;
		return true;
	}

	private void scrollTo(double gy) {
		Box t = lay.scrollTrack();
		float v = (float) Math.clamp((gy - t.y()) / t.h(), 0, 1);
		var cs = (InventoryAccess.Creative) host.screen();
		cs.nocten$scroll(v);
		((CreativeModeInventoryScreen.ItemPickerMenu) host.screen().getMenu()).scrollTo(v);
	}

	private boolean canScroll() {
		CreativeModeTab t = ((InventoryAccess.Creative) host.screen()).nocten$selectedTab();
		return t != null && t.canScroll() && ((CreativeModeInventoryScreen.ItemPickerMenu) host.screen().getMenu()).canScroll();
	}

	private void openSearch(InventoryAccess.Creative cs) {
		CreativeModeTab cur = ((InventoryAccess.Creative) host.screen()).nocten$selectedTab();
		if (cur == null || cur.getType() != CreativeModeTab.Type.SEARCH) cs.nocten$selectTab(CreativeModeTabs.searchTab());
		EditBox box = cs.nocten$searchBox();
		if (box != null) {
			host.screen().setFocused(box);
			box.setFocused(true);
		}
	}

	private void backToBlocks(InventoryAccess.Creative cs) {
		CreativeModeTab t = lastCategory != null && lastCategory.shouldDisplay() ? lastCategory : CreativeModeTabs.getDefaultTab();
		cs.nocten$selectTab(t);
		Fx.sound(Fx.Sound.CLICK);
	}

	/** Presses the native recipe-book button: the book toggles with all its native behaviour. */
	void toggleRecipes() {
		for (GuiEventListener c : host.screen().children()) {
			if (c instanceof ImageButton b) { HudBridge.press(b); Fx.sound(Fx.Sound.CLICK); return; }
		}
	}

	// ---- keyboard ----
	/** Tab / Shift+Tab between groups, arrows inside them, Enter or Space acts, Shift+Enter quick-moves. */
	boolean key(KeyEvent e) {
		if (closing()) return true;
		Screen sc = host.screen();
		if (sc.getFocused() instanceof EditBox box && box.isFocused()) return false; // text fields own typing first
		int k = e.key();
		boolean shift = e.hasShiftDown() || shiftHeld();
		if (k == InputConstants.KEY_TAB) { keyboard = true; setFocus(nav.tab(focus, shift)); return true; }
		int dx = k == InputConstants.KEY_LEFT ? -1 : k == InputConstants.KEY_RIGHT ? 1 : 0;
		int dy = k == InputConstants.KEY_UP ? -1 : k == InputConstants.KEY_DOWN ? 1 : 0;
		if (dx != 0 || dy != 0) {
			keyboard = true;
			setFocus(focus < 0 ? nav.tab(-1, false) : nav.move(focus, dx, dy));
			return true;
		}
		if (keyboard && focus >= 0 && focus < nav.size() && (k == InputConstants.KEY_RETURN || k == InputConstants.KEY_NUMPADENTER || k == InputConstants.KEY_SPACE)) {
			consumedKey = k;
			activate(navTarget[focus], shift);
			return true;
		}
		consumedKey = -1;
		return false;
	}

	private int consumedKey = -1;

	/** Swallows the release of a key whose press the skin handled (vanilla would act on it a second time). */
	boolean keyUp(KeyEvent e) {
		if (e.key() != consumedKey) return false;
		consumedKey = -1;
		return true;
	}

	private void setFocus(int f) {
		if (f == focus) return;
		focus = f;
		Fx.sound(Fx.Sound.HOVER);
		if (f >= 0 && f < nav.size()) narrate(describe(navTarget[f]));
	}

	private void activate(int target, boolean shift) {
		if (target >= 0 && target < slotCount) {
			Slot sl = host.screen().getMenu().slots.get(target);
			double gx = sx[target] * s, gy = sy[target] * s;
			int mods = shift ? 1 : 0;
			MouseButtonEvent ev = new MouseButtonEvent(gx, gy, new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, mods));
			forced = sl;
			try {
				host.screen().mouseClicked(ev, false);
				host.screen().mouseReleased(ev);
			} finally {
				forced = null;
			}
			return;
		}
		if (!creative) { if (target == N_RECIPES) toggleRecipes(); return; }
		InventoryAccess.Creative cs = (InventoryAccess.Creative) host.screen();
		if (target == N_SEARCH) openSearch(cs);
		else if (target == N_INVENTORY) { for (CreativeModeTab t : CreativeModeTabs.tabs()) if (t.getType() == CreativeModeTab.Type.INVENTORY) cs.nocten$selectTab(t); }
		else if (target == N_BACK) backToBlocks(cs);
		else if (target == N_PREV) page = Math.floorMod(page - 1, Math.max(1, pages()));
		else if (target == N_NEXT) page = Math.floorMod(page + 1, Math.max(1, pages()));
		else if (target <= N_TAB) { int t = N_TAB - target; if (t < tabs.size()) cs.nocten$selectTab(tabs.get(t)); }
	}

	private String describe(int target) {
		if (target == N_RECIPES) return "Recipes, button";
		if (target == N_SEARCH) return "Search items, text field";
		if (target == N_INVENTORY) return "Inventory, button";
		if (target == N_BACK) return "Back to blocks, button";
		if (target == N_PREV) return "Previous tabs";
		if (target == N_NEXT) return "Next tabs";
		if (target <= N_TAB) { int t = N_TAB - target; return t < tabs.size() ? tabs.get(t).getDisplayName().getString() + ", tab" : ""; }
		if (target < 0 || target >= slotCount) return "";
		Slot sl = host.screen().getMenu().slots.get(target);
		String group = switch (kind[target]) {
			case K_ARMOUR -> "Equipment"; case K_OFFHAND -> "Offhand"; case K_CRAFT -> "Crafting"; case K_RESULT -> "Crafting result";
			case K_STORAGE -> "Inventory"; case K_HOTBAR -> "Hotbar"; case K_CATALOGUE -> "Items"; case K_DESTROY -> "Destroy item";
			case K_EXTRA -> "Extra slots";
			default -> "";
		};
		ItemStack st = sl.getItem();
		String item = st.isEmpty() ? "empty" : (st.getCount() > 1 ? st.getCount() + " " : "") + st.getHoverName().getString();
		ItemStack carried = host.screen().getMenu().getCarried();
		return group + ", slot " + (gidx[target] + 1) + ", " + item + (carried.isEmpty() ? "" : ", carrying " + carried.getCount() + " " + carried.getHoverName().getString());
	}

	private static void narrate(String s) {
		try {
			var n = Minecraft.getInstance().getNarrator();
			if (n.isActive() && !s.isEmpty()) n.saySystemNow(Component.literal(s));
		} catch (RuntimeException ignored) { /* best effort */ }
	}

	// ---- creative tab pages ----
	private void refreshTabs() {
		tabs.clear();
		for (CreativeModeTab t : CreativeModeTabs.tabs()) {
			if (t.getType() == CreativeModeTab.Type.SEARCH || t.getType() == CreativeModeTab.Type.INVENTORY) continue;
			tabs.add(t);
		}
		CreativeModeTab sel = ((InventoryAccess.Creative) host.screen()).nocten$selectedTab();
		if (sel != null && sel.getType() == CreativeModeTab.Type.CATEGORY) lastCategory = sel;
		if (page < 0 || page >= pages()) {
			int i = sel == null ? -1 : tabs.indexOf(sel);
			page = i < 0 ? 0 : i / 9;
		}
	}

	private int pages() { return Math.max(1, (tabs.size() + 8) / 9); }

	// =====================================================================================================
	// drawing
	// =====================================================================================================

	/** The screen background: the backdrop under the HUD draws the blur and veil; without it (HUD hidden), the veil. */
	void background(GuiGraphicsExtractor g) {
		if (Backdrop.consume()) return;
		if (pal == null) geometry(g);
		Ui.rect(g, 0, 0, g.guiWidth(), g.guiHeight(), Ui.alpha(Math.round(pal.veilA() * entrance()), pal.veil()));
	}

	/** Veil drawn by the HUD backdrop layer, right after the blur. */
	void backdrop(GuiGraphicsExtractor g) {
		if (pal == null) geometry(g);
		Ui.rect(g, 0, 0, g.guiWidth(), g.guiHeight(), Ui.alpha(Math.round(pal.veilA() * entrance()), pal.veil()));
	}

	/** Open: 150 ms cubic ease-out for veil and glass (immediate with Reduced motion). */
	private float entrance() {
		if (openedAt < 0) return Ui.reducedMotion() ? 1 : 0;
		if (Ui.reducedMotion()) return 1;
		return (float) Ease.outCubic(Ease.progress(Fx.millis() - openedAt, 0, 150)) * closeFactor();
	}

	// ---- close: a 90 ms fade-out (none with Reduced motion) before the real close ----
	private long closeAt = -1;
	private boolean closeSent;
	private static final int CLOSE_MS = 90;

	/** True once a fade-out has begun: input is ignored until the screen closes. */
	boolean closing() { return closeAt >= 0; }

	/**
	 * Asks for the close fade. Returns true when it started (the shim must not close yet; {@code finishClose} follows
	 * after the fade), false when the screen should close at once (Reduced motion, High contrast or never drawn).
	 */
	boolean requestClose() {
		if (closeAt >= 0) return true;
		if (!Fx.travel() || Ui.highContrast() || openedAt < 0) return false;
		closeAt = Fx.millis();
		return true;
	}

	private float closeFactor() {
		if (closeAt < 0) return 1;
		return 1 - (float) Ease.inOutSine(Ease.progress(Fx.millis() - closeAt, 0, CLOSE_MS));
	}

	/** Opacity outside the close fade: the item veil is drawn at its own strength, not multiplied by the fade. */
	private float fadeBase = 1;
	/** Colour of the veil that stands in for the item fade (items cannot take an alpha): the well, or the card off the wells. */
	private int veilRgb;

	void render(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		fadeBase = Fx.opacity;
		float outer = Fx.fade(closeFactor());
		try {
			renderBody(g, mouseX, mouseY);
		} finally {
			Fx.restore(outer);
		}
		if (closeAt >= 0 && !closeSent && Fx.millis() - closeAt >= CLOSE_MS) {
			closeSent = true;
			mc.execute(() -> { if (mc.gui.screen() == host.screen()) host.finishClose(); }); // not if another screen took over meanwhile
		}
	}

	private void renderBody(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		if (openedAt < 0) openedAt = Fx.millis();
		long now = Fx.nanos();
		dt = lastNanos == 0 ? 0 : Math.clamp((now - lastNanos) / 1e9, 0, 0.1);
		lastNanos = now;
		Ui.sync();
		geometry(g);
		if (creative) refreshTabs();
		double npx = mouseX / (double) s, npy = mouseY / (double) s;
		if (px >= 0 && (Math.abs(npx - px) > 0.5 || Math.abs(npy - py) > 0.5)) keyboard = false;
		px = npx;
		py = npy;
		hoveredIdx = slotAt(px, py);
		host.hovered(hoveredSlot());
		buildNav();
		trackChanges();
		AbstractContainerMenu menu = host.screen().getMenu();
		ItemStack carried = menu.getCarried();
		InventoryAccess.Container drag = (InventoryAccess.Container) host.screen();
		boolean dragging = drag.nocten$quickCrafting() && !carried.isEmpty();

		g.pose().pushMatrix();
		g.pose().scale(s, s);
		// Grow the thread from its knot while the glass settles. Input stays in the final pose.
		float e = Fx.travel() && !palHc ? (float) Ease.outCubic((Fx.millis() - openedAt) / 150.0) : 1;
		unfurl = Fx.travel() ? (float) Ease.outCubic((Fx.millis() - openedAt) / 235.0) * closeFactor() : 1;
		Box card = lay.card();
		// ---- the glass card ----
		float prev = Fx.fade(e);
		try {
			Ui.spriteN(g, "soft", (float) card.x() - 12, (float) card.y() - 8 + 4, (float) card.w() + 24, (float) card.h() + 24,
				Ui.alpha(Math.round(pal.shadowA() * (float) Ui.material().shadowScale()), pal.shadow()));
			card(g, (float) card.x(), (float) card.y(), (float) card.w(), (float) card.h(), Ui.alpha(pal.cardA(), pal.card()),
				Ui.alpha(Ui.highContrast() ? 0xFF : 0xC8, pal.edge()));
			if (Fx.lights()) {
				float x = (float) card.x(), y = (float) card.y(), w = (float) card.w();
				Fx.glow(g, x + w * 0.32f, y + 34, w * 0.64f, 68, Ui.alpha(pal.light() ? 0x85 : 0x32, pal.sheen()));
				Fx.streak(g, x + 10, y + 0.7f, x + w - 10, y + 0.7f, 3, Ui.alpha(0xB0, pal.sheen()));
				float span = w * 0.46f * unfurl;
				Fx.streak(g, x + w / 2 - span, y + 1, x + w / 2 + span, y + 1, 13, Ui.alpha(0x45, pal.sheen()));
			}
		} finally {
			Fx.restore(prev);
		}
		if (creative && !inventoryTab()) creativeShell(g); else playerShell(g);
		if (tray != null && (!creative || inventoryTab())) {
			Ui.spriteN(g, "soft", (float) tray.x() - 8, (float) tray.y() - 4 + 3, (float) tray.w() + 16, (float) tray.h() + 16,
				Ui.alpha(Math.round(pal.shadowA() * (float) Ui.material().shadowScale() * 0.8f), pal.shadow()));
			card(g, (float) tray.x(), (float) tray.y(), (float) tray.w(), (float) tray.h(), Ui.alpha(pal.cardA(), pal.card()),
				Ui.alpha(Ui.highContrast() ? 0xFF : 0xC8, pal.edge()));
		}

		// ---- hover glow and the connector (behind wells and counts, on glass) ----
		int insp = inspected(carried);
		for (int i = 0; i < slotCount; i++) {
			if (kind[i] == K_HIDDEN) continue;
			float target = i == insp ? 1 : 0;
			hover[i] = Ui.reducedMotion() ? target : approachHover(hover[i], target);
			if (hover[i] > 0.01f && Fx.lights()) Fx.glow(g, sx[i], sy[i], 21 + 8, 21 + 8, Ui.alpha(0.32f * hover[i], pal.glow()));
		}
		if (insp >= 0 && carried.isEmpty() && !dragging) connector(g, insp);

		// ---- wells ----
		for (int i = 0; i < slotCount; i++) {
			if (kind[i] == K_HIDDEN || kind[i] == K_HOTBAR) continue;
			well(g, i, dragging ? drag.nocten$quickCraftSlots() : null, carried, insp);
		}
		// hotbar states (no wells on the arc)
		for (int i = 0; i < slotCount; i++) if (kind[i] == K_HOTBAR) hotbarState(g, i, insp, dragging ? drag.nocten$quickCraftSlots() : null, carried);

		// ---- items ----
		for (int i = 0; i < slotCount; i++) {
			if (kind[i] == K_HIDDEN) continue;
			Slot sl = menu.slots.get(i);
			if (!sl.isActive()) continue;
			ItemStack st = sl.getItem();
			veilRgb = kind[i] == K_HOTBAR ? pal.card() : pal.well();
			String countOverride = null;
			if (dragging && contains(drag.nocten$quickCraftSlots(), sl) && drag.nocten$quickCraftSlots().size() > 1) {
				if (AbstractContainerMenu.canItemQuickReplace(sl, carried, true) && menu.canDragTo(sl)) {
					int max = Math.min(carried.getMaxStackSize(), sl.getMaxStackSize(carried));
					int have = st.isEmpty() ? 0 : st.getCount();
					int count = AbstractContainerMenu.getQuickCraftPlaceCount(drag.nocten$quickCraftSlots().size(), drag.nocten$quickCraftingType(), carried) + have;
					if (count > max) { count = max; countOverride = ChatFormatting.YELLOW.toString() + max; }
					st = carried.copyWithCount(count);
				}
			}
			if (st.isEmpty()) {
				if ((kind[i] == K_ARMOUR || kind[i] == K_OFFHAND)
						&& (carried.isEmpty() || i != hoveredIdx || sl.mayPlace(carried))) ghost(g, sl, sx[i], sy[i]);
				if (kind[i] == K_DESTROY) Ui.icon2(g, "close", sx[i] - 5, sy[i] - 5, 10, Ui.alpha(0x96, pal.ink2()));
				continue;
			}
			float lift = 0, zoom = 1;
			if (Fx.travel()) {
				float hot = carried.isEmpty() ? Ui.ease(hover[i]) : 0;
				float settle = flashAt[i] == 0 ? 0 : (float) (1 - Ease.outBack((Fx.millis() - flashAt[i]) / 175.0, 1.45));
				lift = 0.8f * hot + 0.7f * settle;
				zoom += 0.045f * hot + 0.12f * settle;
			}
			boolean gear = kind[i] == K_ARMOUR || kind[i] == K_OFFHAND;
			if (gear) gearPose(g, i);
			ItemOverlay.Shape shape = gear ? ItemOverlay.Shape.CREST : ItemOverlay.Shape.WELL;
			if (kind[i] == K_HOTBAR) shape = ItemOverlay.Shape.hotbar(gidx[i] == selected(),
					NoctenState.style().shape().slot() == dev.caspel.nocten.core.ThemeStyle.Node.SQUARE);
			item(g, st, sx[i], sy[i], sl.isFake(), countOverride, sl.x + sl.y * 256, zoom, lift, shape);
			if (gear) g.pose().popMatrix();
		}
		if (!creative) ghosts(g);
		g.pose().popMatrix();

		// ---- the player in the portal (GUI units), then its frame on top ----
		if (!creative || inventoryTab()) {
			Box m = lay.modelBox();
			Box pr = lay.portal();
			float size = (float) (lay.len(38) * s);
			int x0 = Math.round((float) pr.x() * s), x1 = Math.round((float) pr.right() * s);
			// centre the model's box so its feet land on the portal's feet line
			float feet = (float) lay.feetY() * s, centre = feet - 0.9f * size;
			int y0 = Math.round((float) m.y() * s), y1 = Math.round(2 * centre - y0);
			if (mc.player != null) {
				double lx = 0, ly = 0;
				if (!keyboard) {
					lx = Math.clamp((pr.x() + pr.w() / 2 - px) / (pr.w() * 1.4), -1, 1);
					ly = Math.clamp((pr.y() + pr.h() * 0.38 - py) / (pr.h() * 1.2), -1, 1);
				}
				pose.step(dt, Fx.millis() / 1000.0, lx, ly, Ui.reducedMotion());
				HudBridge.playerModel(g, x0, y0, x1, y1, size, mc.player, (float) pose.bodyYaw(), (float) pose.headYaw(), (float) pose.pitch());
			}
			g.pose().pushMatrix();
			g.pose().scale(s, s);
			Ui.spriteN(g, "inventory_portal_ring", (float) pr.x(), (float) pr.y(), (float) pr.w(), (float) pr.h(),
				Ui.alpha(palHc ? 0xFF : 0x95, palHc ? pal.focus() : Ui.colors().structure()));
			g.pose().popMatrix();
		}

		// ---- vanilla's status effects, beside the card ----
		boolean effects = drawEffects(g);

		// ---- the recipe book, native, beside (or over) the card ----
		RecipeBookComponent<?> b = book();
		if (b != null && b.isVisible()) {
			g.nextStratum();
			g.pose().pushMatrix();
			g.pose().translate((float) (bookDx * s), 0);
			NoctenTint.set(Ui.highContrast() ? 0xFFFFFF : pal.card());
			try { host.drawBook(g, mouseX - Math.round((float) (bookDx * s)), mouseY); } finally { NoctenTint.clear(); }
			g.pose().popMatrix();
		}

		// ---- widgets other mods added to the screen: drawn where they put them, above the card ----
		drawForeign(g, mouseX, mouseY);

		// ---- tooltip ----
		g.nextStratum();
		g.pose().pushMatrix();
		g.pose().scale(s, s);
		if (insp >= 0 && carried.isEmpty()) tooltip(g, insp, effects || trayRight(), b != null && b.isVisible(), mouseX, mouseY);
		else if (creative && hoveredIdx < 0) tabTooltip(g);
		if (effOn && hoverEff >= 0 && hoveredIdx < 0) effectTip(g);
		// ---- the carried stack: at the pointer, or above the focused slot with the keyboard ----
		Object held = carried.isEmpty() ? null : carried.getItem();
		if (held != carriedItem) { carriedItem = held; pickupAt = Fx.millis(); }
		if (!carried.isEmpty()) {
			ItemStack show = carried;
			if (dragging && drag.nocten$quickCraftSlots().size() > 1) show = carried.copyWithCount(drag.nocten$quickCraftingRemainder());
			float cx = (float) px, cy = (float) py;
			if (keyboard && focus >= 0 && focus < nav.size()) { cx = nav.x(focus) + 2; cy = nav.y(focus) - 4; }
			veilRgb = pal.card();
			if (!show.isEmpty()) {
				float take = Fx.travel() ? (float) Ease.outBack((Fx.millis() - pickupAt) / 145.0, 1.6) : 0;
				if (Fx.lights()) Fx.glow(g, cx, cy + 3, 25, 16, Ui.alpha(0x98, pal.shadow()));
				item(g, show, cx, cy, false, show.getCount() <= 0 ? ChatFormatting.YELLOW + "0" : null, 0,
					1 + 0.12f * take, 1.6f * take);
			}
		}
		g.pose().popMatrix();
	}

	// ---- widgets of other mods (degrade gracefully: native position, drawn above, clickable) ----
	private GuiEventListener foreignDown;

	private boolean foreign(GuiEventListener c) {
		if (!(c instanceof AbstractWidget)) return false;
		if (creative && c == ((InventoryAccess.Creative) host.screen()).nocten$searchBox()) return false; // Nocten places and draws it itself
		// vanilla's own children of the inventory: slot groups and widgets, the recipe book toggle, the portrait
		String n = c.getClass().getName();
		// (and the creative screen's own tab bars and buttons, which 26.4 builds from vanilla Tab components)
		return !n.startsWith("net.minecraft.client.gui.components.inventory.") && !n.startsWith("net.minecraft.client.gui.screens.")
			&& !(n.startsWith("net.minecraft.") && n.contains("Tab"));
	}

	private void drawForeign(GuiGraphicsExtractor g, int mx, int my) {
		boolean any = false;
		for (GuiEventListener c : host.screen().children()) {
			if (!foreign(c) || !host.visible(c)) continue;
			if (!any) { g.nextStratum(); any = true; }
			try {
				host.drawForeign(g, c, mx, my);
			} catch (RuntimeException ex) {
				// a broken widget of another mod never takes the inventory down
			}
		}
	}

	private GuiEventListener foreignAt(double x, double y) {
		List<? extends GuiEventListener> cs = host.screen().children();
		for (int i = cs.size() - 1; i >= 0; i--) {
			GuiEventListener c = cs.get(i);
			if (foreign(c) && host.visible(c) && c.isMouseOver(x, y)) return c;
		}
		return null;
	}

	/** The glass card: radius 9 and a 0.5-gu inner edge (sharp corners when the theme's Shape asks for them). */
	private static void card(GuiGraphicsExtractor g, float x, float y, float w, float h, int fill, int ring) {
		if (Ui.sharp()) { Ui.glassShape(g, x, y, w, h, fill, ring); return; }
		Ui.spriteN(g, "inventory_card", x, y, w, h, fill);
		Ui.spriteN(g, "inventory_card_ring", x, y, w, h, ring);
	}

	private float approachHover(float cur, float target) {
		float step = (float) (dt * 1000 / (target > cur ? 80.0 : 100.0));
		return target > cur ? Math.min(target, cur + step) : Math.max(target, cur - step);
	}

	private static boolean contains(java.util.Set<?> set, Slot slot) {
		for (Object o : set) if (HudBridge.slotOf(o) == slot) return true;
		return false;
	}

	/** The slot being inspected: the hovered one, else the keyboard focus. */
	private int inspected(ItemStack carried) {
		if (hoveredIdx >= 0) return hoveredIdx;
		if (keyboard && focus >= 0 && focus < nav.size() && navTarget[focus] >= 0) return navTarget[focus];
		return -1;
	}

	/** Flash the slot that just received items (90 ms), except with Reduced motion. */
	private void trackChanges() {
		List<Slot> slots = host.screen().getMenu().slots;
		long now = Fx.millis();
		for (int i = 0; i < slotCount; i++) {
			ItemStack st = slots.get(i).getItem();
			int c = st.isEmpty() ? 0 : st.getCount();
			Object it = st.isEmpty() ? null : st.getItem();
			boolean removed = (kind[i] == K_ARMOUR || kind[i] == K_OFFHAND) && lastCount[i] > 0 && c == 0;
			if (lastCount[i] >= 0 && (removed || c > lastCount[i] || (it != null && it != lastItem[i])) && kind[i] != K_CATALOGUE) flashAt[i] = now;
			lastCount[i] = c;
			lastItem[i] = it;
		}
	}

	// ---- the player layout ----
	private void playerShell(GuiGraphicsExtractor g) {
		float tk = 12 / 9f;
		String title = creative ? ((InventoryAccess.Creative) host.screen()).nocten$selectedTab().getDisplayName().getString() : inventoryTitle;
		float tw = Ui.width(title, Ui.TITLE, tk);
		Ui.text(g, title, (float) lay.titleX(), (float) lay.titleY() - 4.65f * tk, tk, Ui.solid(pal.ink()), Ui.TITLE);
		if (!creative) pills(g, (float) lay.titleX() + tw);
		else search(g);
		// armour column, portal, offhand
		portal(g);
		// crafting
		if (!creative) {
			section(g, craftingTitle);
			Ui.spriteF(g, "inventory_chevron", (float) lay.chevronX0() - 1, (float) lay.chevronY() - 4, 8, 8, Ui.solid(pal.link()));
			recipesLink(g, "Recipes", BOOK, N_RECIPES);
		} else {
			section(g, "Destroy");
			recipesLink(g, "Back to blocks", BLOCKS, N_BACK);
		}
		thread(g);
	}

	private void section(GuiGraphicsExtractor g, String title) {
		float x = (float) lay.craftTitleX(), y = (float) lay.craftTitleY();
		float k = Math.min(1.05f, (float) lay.len(78) / Math.max(1, Ui.width(title, Ui.TITLE)));
		float end = x + Ui.text(g, title, x, y - 4.7f * k, k, Ui.solid(pal.ink()), Ui.TITLE) + 5;
		float right = (float) lay.x(426);
		if (right > end + 6) {
			float th = Ui.hair(g, 0.6f);
			Ui.rect(g, end, y - th / 2, right - end, th, Ui.solid(palHc ? pal.focus() : pal.rim()));
			Ui.diamond(g, right, y, 3, Ui.solid(pal.link()));
		}
	}

	private void thread(GuiGraphicsExtractor g) {
		float mid = (float) lay.x(320), y = (float) lay.dividerY() + 1;
		float half = (float) lay.dividerX1() - mid;
		for (int side = -1; side <= 1; side += 2) {
			float x0 = mid, y0 = y;
			for (int j = 1; j <= 10; j++) {
				float t = j * 0.1f * unfurl;
				float x1 = mid + side * half * t, y1 = y - 3 * t * t;
				Ui.bar(g, x0, y0, x1, y1, palHc ? 1 : 0.65f,
					Ui.solid(palHc ? pal.focus() : Ui.mix(pal.link(), pal.rim(), t)));
				x0 = x1; y0 = y1;
			}
		}
		if (Fx.lights()) Fx.glow(g, mid, y, 42, 9, Ui.alpha(0x48, pal.glow()));
		Ui.diamond(g, mid, y, 5, Ui.solid(pal.link()));
		Ui.diamond(g, mid, y, 2, Ui.solid(pal.card()));
	}

	private void recipesLink(GuiGraphicsExtractor g, String label, ItemStack icon, int navId) {
		Box r = lay.recipes();
		boolean hot = r.hit(px, py) || (keyboard && focused(navId));
		if (hot) Ui.glassShape(g, (float) r.x(), (float) r.y(), (float) r.w(), (float) r.h(), Ui.alpha(0x29, Ui.colors().structure()), 0);
		g.pose().pushMatrix();
		g.pose().translate((float) lay.recipesIconX() - 6, (float) lay.recipesY() - 6);
		g.pose().scale(0.75f, 0.75f);
		g.item(icon, 0, 0);
		g.pose().popMatrix();
		veilRgb = pal.well();
		veil(g, (float) lay.recipesIconX(), (float) lay.recipesY(), 12);
		float k = 0.95f;
		Ui.text(g, label, (float) lay.recipesLabelX(), (float) lay.recipesY() - 4.6f * k, k, Ui.solid(pal.link()), Ui.STRONG);
		if (keyboard && focused(navId)) focusRing(g, (float) r.x(), (float) r.y(), (float) r.w(), (float) r.h());
	}

	private boolean focused(int navId) { return focus >= 0 && focus < nav.size() && navTarget[focus] == navId; }

	private final double[] pillW = new double[4], pillL = new double[4];
	private final String[] pillText = new String[4];
	private final int[] pillVal = new int[4];

	private void pills(GuiGraphicsExtractor g, float titleRight) {
		Player p = mc.player;
		if (p == null) return;
		int hp = InventoryStats.healthPoints(p.getHealth()), abs = InventoryStats.absorptionPoints(p.getAbsorptionAmount());
		int food = p.getFoodData().getFoodLevel(), armour = p.getArmorValue(), level = p.experienceLevel;
		int[] v = {hp, food, armour, level};
		for (int i = 0; i < 4; i++) {
			if (pillText[i] == null || pillVal[i] != v[i] + (i == 0 ? abs * 1000 : 0)) {
				pillVal[i] = v[i] + (i == 0 ? abs * 1000 : 0);
				pillText[i] = Integer.toString(v[i]);
			}
			int chars = pillText[i].length() + (i == 0 && abs > 0 ? Integer.toString(abs).length() + 1 : 0);
			pillW[i] = InventoryStats.pillWidth(chars) * lay.scale;
		}
		boolean fits = InventoryStats.layout(lay.contentRight(), pillW, titleRight, pillL);
		float y = (float) lay.pill(0).y(), h = (float) lay.len(14);
		if (!fits) { InventoryStats.layout(lay.contentRight(), pillW, -1e9, pillL); y = (float) lay.card().y() - h - 6; }
		for (int i = 0; i < 4; i++) {
			float x = (float) pillL[i], w = (float) pillW[i], cy = y + h / 2;
			// four equal, quiet chips (the level's accent border read as a selected one); only its diamond glyph is tinted
			Ui.spriteN(g, "inventory_stat", x, y, w, h, Ui.solid(palHc ? pal.well() : Ui.mix(pal.well(), pal.link(), 0.045f)));
			Ui.spriteN(g, "inventory_stat_ring", x, y, w, h, Ui.solid(palHc ? pal.focus() : pal.rim()));
			float ix = x + 9, k = 0.9f;
			switch (i) {
				case 0 -> Ui.spriteF(g, "hud/heart_red", ix - 4.5f, cy - 4.5f, 9, 9, Ui.WHITE);
				case 1 -> Ui.spriteF(g, "hud/food_full", ix - 4.5f, cy - 4.5f, 9, 9, Ui.WHITE);
				case 2 -> { g.pose().pushMatrix(); g.pose().translate(ix - 4.5f, cy - 4.5f); HudBridge.blit(g, ARMOUR_ICON, 0, 0, 9, 9, Ui.WHITE); g.pose().popMatrix(); }
				default -> Ui.diamondRing(g, ix, cy, 8, Ui.solid(pal.link()));
			}
			float tx = x + 17;
			tx += Ui.text(g, pillText[i], tx, cy - 4.6f * k, k, Ui.solid(pal.ink()), Ui.STRONG);
			if (i == 0 && abs > 0) Ui.text(g, "+" + abs, tx, cy - 4.6f * k, k, Ui.solid(pal.light() ? 0x9A6A00 : 0xFFC45E), Ui.STRONG);
		}
	}

	private void portal(GuiGraphicsExtractor g) {
		Box pr = lay.portal();
		float x = (float) pr.x(), y = (float) pr.y(), w = (float) pr.w(), h = (float) pr.h();
		// Backlight the silhouette above the ridge: a night sky, or on Paper a pale one over a darker ridge (core InventoryPalette).
		Ui.spriteN(g, "inventory_portal_mask", x, y, w, h, Ui.solid(pal.portalTop()));
		Ui.spriteF(g, "inventory_sky", x, y, w, h, Ui.alpha(palHc ? 255 : 210, pal.portalBottom()));
		if (Fx.lights()) {
			Fx.glow(g, x + w / 2, y + h * 0.46f, w, h * 0.88f, Ui.alpha(0x80, pal.glow()));
			Fx.streak(g, x, y + h * 0.72f, x + w, y + h * 0.72f, 21, Ui.alpha(0x72, pal.sheen()));
		}
		int star = pal.light() ? Ui.solid(pal.link()) : Ui.WHITE; // white stars vanish in a pale sky
		Ui.diamondRing(g, x + w * 0.79f, y + h * 0.12f, 5, star);
		Ui.diamond(g, x + w * 0.19f, y + h * 0.19f, 3, star);
		Ui.diamond(g, x + w * 0.27f, y + h * 0.10f, 1.6f, star);
		Ui.spriteF(g, "inventory_ridge", x, y, w, h, Ui.solid(pal.ridge()));
		Ui.spriteF(g, "inventory_shadow", (float) lay.feetX() - 18, (float) lay.feetY() - 3.5f, 36, 9, Ui.alpha(0xB0, Themes.Colors.SHADOW));
	}

	// ---- the creative layout ----
	private void creativeShell(GuiGraphicsExtractor g) {
		CreativeModeTab sel = ((InventoryAccess.Creative) host.screen()).nocten$selectedTab();
		float tk = 11 / 9f;
		String title = sel == null ? "" : sel.getDisplayName().getString();
		Ui.text(g, title, (float) lay.titleX(), (float) lay.titleY() - 4.65f * tk, tk, Ui.solid(pal.ink()), Ui.TITLE);
		search(g);
		// tabs
		float lineY = (float) lay.tabLineY();
		float lineTh = Ui.hair(g, Ui.highContrast() ? 1 : 0.5f);
		Ui.rect(g, (float) lay.contentLeft(), lineY - lineTh / 2, (float) (lay.contentRight() - lay.contentLeft()), lineTh,
			Ui.alpha(Ui.highContrast() ? 0xFF : 0x80, pal.rim()));
		float activeX = Float.NaN;
		for (int c = 0; c < 9; c++) {
			int t = page * 9 + c;
			if (t >= tabs.size()) break;
			CreativeModeTab tab = tabs.get(t);
			float tx = (float) lay.slotX(Group.TAB, c), ty = (float) lay.slotY(Group.TAB, c);
			boolean hot = Math.abs(px - tx) <= 11 && Math.abs(py - ty) <= 11;
			if (hot && Fx.lights()) Fx.glow(g, tx, ty, 28, 28, Ui.alpha(0.3f, pal.glow()));
			veilRgb = pal.card();
			item(g, tab.getIconItem(), tx, ty, false, "", 0, 1, 0);
			if (tab == sel) activeX = tx;
			if (keyboard && focused(N_TAB - t)) focusRing(g, tx - 10.5f, ty - 10.5f, 21, 21);
		}
		if (!Float.isNaN(activeX)) {
			underlineX = Float.isNaN(underlineX) || Ui.reducedMotion() ? activeX
				: (float) (underlineX + (activeX - underlineX) * Math.min(1, dt * 1000 / 40.0));
			Ui.rect(g, underlineX - 10, lineY - 0.8f, 20, 1.6f, Ui.solid(Ui.link()));
			Ui.diamond(g, underlineX, lineY, 6, Ui.solid(pal.card()));
			Ui.diamondRing(g, underlineX, lineY, 6, Ui.solid(Ui.link()));
		}
		// scroll rail
		if (canScroll()) {
			Box t = lay.scrollTrack();
			Ui.rect(g, (float) t.x(), (float) t.y(), (float) t.w(), (float) t.h(), Ui.alpha(0x60, pal.rim()));
			float v = ((InventoryAccess.Creative) host.screen()).nocten$scroll();
			float ty = (float) (t.y() + 3 + (t.h() - 6) * v);
			Ui.diamond(g, (float) t.cx(), ty, 6, Ui.solid(thumbDrag ? pal.focus() : Ui.link()));
		}
		// pages
		if (pages() > 1) {
			float k = 0.95f, y = (float) lay.pageY();
			Ui.spriteF(g, "inventory_page_prev", (float) lay.pagePrevX() - 4, y - 4, 8, 8, Ui.solid(Ui.link()));
			Ui.spriteF(g, "inventory_page_next", (float) lay.pageNextX() - 4, y - 4, 8, 8, Ui.solid(Ui.link()));
			String pg = (page + 1) + " / " + pages();
			Ui.textCenter(g, pg, (float) (lay.pagePrevX() + lay.pageNextX()) / 2, y - 4.6f * k, k, Ui.solid(Ui.link()), Ui.STRONG);
			if (keyboard && focused(N_PREV)) focusRing(g, (float) lay.pagePrevX() - 6, y - 6, 12, 12);
			if (keyboard && focused(N_NEXT)) focusRing(g, (float) lay.pageNextX() - 6, y - 6, 12, 12);
		}
		// Inventory button
		Box ib = lay.inventoryButton();
		boolean hot = ib.hit(px, py) || (keyboard && focused(N_INVENTORY));
		if (hot) Ui.glassShape(g, (float) ib.x(), (float) ib.y(), (float) ib.w(), (float) ib.h(), Ui.alpha(0x29, Ui.colors().structure()), 0);
		g.pose().pushMatrix();
		float label = Ui.width("Inventory", Ui.STRONG, 0.92f), ix0 = (float) ib.right() - 3 - label - 14;
		g.pose().translate(ix0, (float) ib.cy() - 6);
		g.pose().scale(0.75f, 0.75f);
		g.item(CHEST, 0, 0);
		g.pose().popMatrix();
		veilRgb = pal.well();
		veil(g, ix0 + 6, (float) ib.cy(), 12);
		Ui.text(g, "Inventory", ix0 + 14, (float) ib.cy() - 4.6f * 0.92f, 0.92f, Ui.solid(pal.ink()), Ui.STRONG);
		if (keyboard && focused(N_INVENTORY)) focusRing(g, (float) ib.x(), (float) ib.y(), (float) ib.w(), (float) ib.h());
	}

	private void search(GuiGraphicsExtractor g) {
		if (inventoryTab()) return;
		InventoryAccess.Creative cs = (InventoryAccess.Creative) host.screen();
		EditBox box = cs.nocten$searchBox();
		Box r = lay.search();
		boolean on = box != null && box.isVisible() && box.isFocused();
		Ui.glassShape(g, (float) r.x(), (float) r.y(), (float) r.w(), (float) r.h(), Ui.alpha(Ui.highContrast() ? 0xFF : 0xF0, pal.well()),
			Ui.alpha(on ? 0xE0 : Ui.highContrast() ? 0xFF : 0x90, on ? pal.focus() : pal.rim()));
		Ui.icon2(g, "search", (float) r.x() + 5, (float) r.cy() - 4.5f, 9, Ui.solid(on ? pal.ink() : pal.ink2()));
		if (box == null) return;
		// the native EditBox draws the query, caret and selection; only its place is Nocten's
		int bx = Math.round((float) (r.x() + 17) * s), by = Math.round((float) (r.cy() - 4) * s);
		box.setX(bx);
		box.setY(by);
		box.setWidth(Math.round((float) (r.w() - 21) * s));
		if (box.isVisible() && !box.getValue().isEmpty() || on) {
			g.pose().pushMatrix();
			g.pose().scale(1 / s, 1 / s);
			HudBridge.widget(box, g, (int) Math.round(px * s), (int) Math.round(py * s));
			g.pose().popMatrix();
		} else {
			Ui.text(g, "Search", (float) r.x() + 17, (float) r.cy() - 4.6f * 0.9f, 0.9f, Ui.solid(pal.ink2()), Ui.STRONG);
		}
		if (keyboard && focused(N_SEARCH)) focusRing(g, (float) r.x(), (float) r.y(), (float) r.w(), (float) r.h());
	}

	private void tabTooltip(GuiGraphicsExtractor g) {
		for (int c = 0; c < 9; c++) {
			int t = page * 9 + c;
			if (t >= tabs.size()) break;
			float tx = (float) lay.slotX(Group.TAB, c), ty = (float) lay.slotY(Group.TAB, c);
			boolean hot = (Math.abs(px - tx) <= 11 && Math.abs(py - ty) <= 11) || (keyboard && focused(N_TAB - t));
			if (!hot) continue;
			String name = tabs.get(t).getDisplayName().getString();
			float k = 0.9f, w = Ui.width(name, Ui.STRONG, k) + 12, h = 15, x = tx - w / 2, y = ty - 13 - h;
			x = Math.clamp(x, 6, Math.max(6, W - 6 - w));
			Ui.glassShape(g, x, y, w, h, Ui.alpha(pal.cardA(), pal.card()), Ui.alpha(0xC8, pal.edge()));
			Ui.text(g, name, x + 6, y + 3.4f, k, Ui.solid(pal.ink()), Ui.STRONG);
			return;
		}
	}

	// ---- slots ----
	private void gearPose(GuiGraphicsExtractor g, int i) {
		g.pose().pushMatrix();
		g.pose().translate(sx[i], sy[i]);
		g.pose().scale((float) lay.scale, (float) lay.scale);
		g.pose().translate(-sx[i], -sy[i]);
	}

	private void well(GuiGraphicsExtractor g, int i, java.util.Set<?> dragSet, ItemStack carried, int insp) {
		float x = sx[i] - 10.5f, y = sy[i] - 10.5f, w = 21;
		var c = Ui.colors();
		float hot = Ui.ease(hover[i]);
		Slot sl = host.screen().getMenu().slots.get(i);
		boolean eligible = i == insp && !carried.isEmpty() && sl.mayPlace(carried);
		if (kind[i] == K_ARMOUR || kind[i] == K_OFFHAND) {
			gearPose(g, i);
			boolean invalid = !carried.isEmpty() && i == hoveredIdx && !eligible && !sl.hasItem();
			boolean focus = i == insp && (carried.isEmpty() || eligible);
			boolean visited = dragSet != null && contains(dragSet, sl);
			long now = Fx.millis();
			float flash = Fx.travel() && flashAt[i] > 0 ? 1 - Ui.ease((now - flashAt[i]) / 175f) : 0;
			int edge = invalid ? pal.danger() : focus ? pal.focus() : visited ? c.structure() : pal.wellRim();
			// the theme's own well, light on Paper (it used to fall back to the dark deep tone: navy crests on paper)
			int fill = Ui.mix(pal.well(), pal.link(), hot * 0.22f + flash * 0.25f);
			if (kind[i] == K_ARMOUR && gidx[i] > 0) {
				float th = Ui.hair(g, 0.5f);
				Ui.rect(g, sx[i] - th / 2, sy[i] - 14, th, 4, HudExtras.threadInk(pal.link()));
			}
			HudExtras.crest(g, sl.getItem(), sx[i], sy[i], false, Ui.solid(fill), Ui.solid(edge), focus || flash > 0.4f, now);
			if (focus || visited) Ui.diamond(g, sx[i] - 9, sy[i], focus && keyboard ? 6 : 4, Ui.solid(edge));
			if (invalid) Ui.spriteF(g, "inventory_invalid", sx[i] - 4, sy[i] - 4, 8, 8, Ui.solid(pal.danger()));
			g.pose().popMatrix();
			return;
		}
		// A reflected lower lip and a darker recess. Keep the output distinct even at rest.
		int base = pal.well(), edge = pal.wellRim();
		if (!palHc) {
			float tint = kind[i] == K_RESULT ? 0.13f : sl.hasItem() ? 0.045f : 0;
			base = Ui.mix(base, pal.link(), tint + hot * (eligible ? 0.32f : 0.22f));
			edge = Ui.mix(edge, pal.link(), tint + hot * 0.8f);
			Ui.spriteN(g, "inventory_well", x, y + 0.55f, w, w, Ui.alpha(0x43, pal.sheen()));
		}
		Ui.spriteN(g, "inventory_well", x, y, w, w, Ui.solid(base));
		Ui.spriteN(g, "inventory_well_ring", x, y, w, w, Ui.solid(edge));
		if (palHc) Ui.spriteN(g, "inventory_well_ring", x + 0.35f, y + 0.35f, w - 0.7f, w - 0.7f, Ui.solid(edge));
		// Keep visited drag slots and invalid targets distinct from the current destination.
		if (dragSet != null && contains(dragSet, sl)) Ui.spriteN(g, "inventory_well_ring", x + 1.5f, y + 1.5f, w - 3, w - 3, Ui.solid(c.structure()));
		if (!carried.isEmpty() && i == hoveredIdx && !eligible && !sl.hasItem()) {
			Ui.spriteN(g, "inventory_well_ring", x, y, w, w, Ui.solid(pal.danger()));
			Ui.spriteF(g, "inventory_invalid", sx[i] - 4, sy[i] - 4, 8, 8, Ui.solid(pal.danger()));
		}
		// press / transfer: the accepted destination flashes for 90 ms
		long since = Fx.millis() - flashAt[i];
		if (flashAt[i] > 0 && since < 90 && Fx.travel() && Fx.lights()) Ui.spriteN(g, "inventory_well", x, y, w, w, Ui.alpha(0.35f * (1 - since / 90f), c.highlight()));
		if (i == insp && (carried.isEmpty() || eligible)) {
			float pad = 0.45f + 0.55f * hot;
			focusRing(g, x - pad, y - pad, w + 2 * pad, w + 2 * pad);
			if (keyboard) Ui.spriteN(g, "inventory_well_ring", x + 1.4f, y + 1.4f, w - 2.8f, w - 2.8f, Ui.solid(pal.focus()));
			Ui.diamond(g, sx[i], y + w + 0.5f, 3 + 1.5f * hot, Ui.solid(pal.focus()));
		}
	}

	private void focusRing(GuiGraphicsExtractor g, float x, float y, float w, float h) {
		int col = Ui.solid(pal.focus());
		Ui.spriteN(g, "inventory_well_ring", x, y, w, h, col);
		Ui.spriteN(g, "inventory_well_ring", x + 0.3f, y + 0.3f, w - 0.6f, h - 0.6f, col);
		if (Ui.highContrast()) Ui.spriteN(g, "inventory_well_ring", x - 1, y - 1, w + 2, h + 2, Ui.solid(pal.light() ? 0xFFFFFF : 0x000000));
	}

	private void hotbarState(GuiGraphicsExtractor g, int i, int insp, java.util.Set<?> dragSet, ItemStack carried) {
		var c = Ui.colors();
		Slot sl = host.screen().getMenu().slots.get(i);
		if (dragSet != null && contains(dragSet, sl)) Ui.spriteN(g, "inventory_well_ring", sx[i] - 9.5f, sy[i] - 9.5f, 19, 19, Ui.solid(c.structure()));
		long since = Fx.millis() - flashAt[i];
		if (flashAt[i] > 0 && since < 90 && !Ui.reducedMotion() && Fx.lights()) Fx.glow(g, sx[i], sy[i], 30, 30, Ui.alpha(0.5f * (1 - since / 90f), c.highlight()));
		if (i == insp && carried.isEmpty() && gidx[i] != selected()) {
			if (Fx.lights()) Fx.glow(g, sx[i], sy[i], 30, 30, Ui.alpha(0.3f, pal.glow()));
			Ui.diamond(g, sx[i], sy[i] + 11.5f, 4.5f, Ui.solid(pal.focus()));
			if (keyboard) focusRing(g, sx[i] - 10.5f, sy[i] - 10.5f, 21, 21);
		}
	}

	private int selected() { return mc.player == null ? 0 : mc.player.getInventory().getSelectedSlot(); }

	/**
	 * While the screen fades out: items are drawn by the game without an alpha (GuiGraphicsExtractor.item and fakeItem take
	 * none), so a veil in the well's colour fades in over each item instead, a {@code size} gu square centred on it.
	 */
	private void veil(GuiGraphicsExtractor g, float cx, float cy, float size) {
		if (closeAt < 0) return;
		float a = 1 - closeFactor();
		if (a <= 0.01f) return;
		float now = Fx.opacity;
		Fx.opacity = fadeBase;
		try {
			Ui.rect(g, cx - size / 2, cy - size / 2, size, size, Ui.alpha(Math.min(1f, a), veilRgb));
		} finally {
			Fx.opacity = now;
		}
	}

	/** Item at 16 gu centred on (cx, cy), with durability bar and cooldown veil, and Nocten's count (Plex 7, keyline). */
	private void item(GuiGraphicsExtractor g, ItemStack st, float cx, float cy, boolean fake, String countOverride, int seed, float zoom, float lift) {
		item(g, st, cx, cy, fake, countOverride, seed, zoom, lift, ItemOverlay.Shape.WELL);
	}

	private void item(GuiGraphicsExtractor g, ItemStack st, float cx, float cy, boolean fake, String countOverride,
			int seed, float zoom, float lift, ItemOverlay.Shape shape) {
		// a soft light under uncommon, rare and epic stacks (enchanted ones count as at least rare), in the rarity's own colour
		var rarity = st.getRarity();
		if (Fx.lights() && rarity != net.minecraft.world.item.Rarity.COMMON && !fake) {
			var tc = net.minecraft.network.chat.Style.EMPTY.withColor(rarity.color()).getColor();
			Integer rc = tc == null ? null : tc.getValue();
			if (rc != null) Ui.spriteF(g, "glow", cx - 12, cy - 12, 24, 24, Ui.alpha(pal != null && pal.light() ? 0x38 : 0x4A, rc));
		}
		g.pose().pushMatrix();
		// Anchor counts to the grid even while the icon lifts.
		g.pose().translate(cx - 8 * zoom, cy - lift - 8 * zoom);
		g.pose().scale(zoom, zoom);
		if (fake) g.fakeItem(st, 0, 0, seed); else g.item(st, 0, 0, seed);
		ItemOverlay.draw(g, mc, st, shape, pal);
		g.pose().popMatrix();
		veil(g, cx, cy - lift, 16 * zoom);
		String n = countOverride != null ? countOverride : st.getCount() > 1 ? Integer.toString(st.getCount()) : null;
		if (n == null || n.isEmpty()) return;
		float k = 0.8f, tx = cx + 9.5f - Ui.width(n, Ui.STRONG, k), ty = cy + 6 - 4.2f * k;
		// white count on a 0.8-gu dark keyline, readable on light (Paper) and dark wells alike
		int key = Ui.alpha(0xE0, pal != null && pal.light() ? pal.ink() : 0x0B0910);
		for (int d = 0; d < 4; d++) Ui.text(g, n, tx + KEY_X[d], ty + KEY_Y[d], k, key, Ui.STRONG);
		Ui.text(g, n, tx, ty, k, Ui.WHITE, Ui.STRONG);
	}

	private static final float[] KEY_X = {-0.5f, 0.5f, 0, 0}, KEY_Y = {0, 0, -0.5f, 0.6f};

	/** Empty equipment: the native helmet, chest, leggings, boots and shield hints as 13-gu silhouettes at 58% ink. */
	private void ghost(GuiGraphicsExtractor g, Slot sl, float cx, float cy) {
		Identifier icon = sl.getNoItemIcon();
		if (icon == null) return;
		g.pose().pushMatrix();
		g.pose().translate(cx, cy);
		g.pose().scale((float) lay.scale, (float) lay.scale);
		g.pose().translate(-6.5f, -6.5f);
		g.pose().scale(13 / 16f, 13 / 16f);
		HudBridge.blit(g, icon, 0, 0, 16, 16, Ui.alpha(palHc ? 255 : 0x94, pal.light() ? Ui.WHITE : pal.ink()));
		g.pose().popMatrix();
	}

	/** Recipe ghosts in the crafting wells: vanilla draws them at its own slot spots, so each well clips its own. */
	private void ghosts(GuiGraphicsExtractor g) {
		RecipeBookComponent<?> b = book();
		if (b == null) return;
		List<Slot> slots = host.screen().getMenu().slots;
		for (int i = 0; i < slotCount && i < 5; i++) {
			if (kind[i] != K_CRAFT && kind[i] != K_RESULT) continue;
			Slot sl = slots.get(i);
			Fx.clip(g, sx[i] - 10.5f, sy[i] - 10.5f, sx[i] + 10.5f, sy[i] + 10.5f);
			g.pose().pushMatrix();
			g.pose().translate(sx[i] - 8 - sl.x, sy[i] - 8 - sl.y);
			host.drawGhosts(g);
			g.pose().popMatrix();
			Fx.unclip(g);
		}
	}

	// ---- the connector ----
	private final float[] cxs = new float[InventoryLayout.CONNECTOR_POINTS], cys = new float[InventoryLayout.CONNECTOR_POINTS];

	private void connector(GuiGraphicsExtractor g, int i) {
		Slot sl = host.screen().getMenu().slots.get(i);
		if (!sl.hasItem()) return;
		var c = Ui.colors();
		int col = Ui.solid(Ui.highContrast() ? pal.focus() : pal.light() ? c.secondary() : mixLink());
		if (kind[i] == K_HOTBAR) {
			// on the arc: the existing thread segment between the item and the knot, lit
			if (gidx[i] == selected()) return;
			float x0 = Math.min(sx[i], knotX), x1 = Math.max(sx[i], knotX);
			float prevX = x0, prevY = (float) arcY(x0);
			for (float x = x0 + 2; x <= x1; x += 2) {
				float y = (float) arcY(x);
				Ui.line(g, prevX, prevY, x, y, 1.2f, col);
				prevX = x;
				prevY = y;
			}
			return;
		}
		int n = lay.connector(sx[i], sy[i], knotX, knotY, cxs, cys);
		if (pal.light() || Ui.highContrast()) for (int j = 1; j < n; j++) Ui.line(g, cxs[j - 1], cys[j - 1], cxs[j], cys[j], 2.2f, Ui.solid(pal.light() ? c.structure() : 0x000000));
		for (int j = 1; j < n; j++) Ui.line(g, cxs[j - 1], cys[j - 1], cxs[j], cys[j], 0.85f, col);
	}

	private int mixLink() { return Ui.mix(Ui.colors().structure(), 0xFFFFFF, 0.1f); }

	/** The lifted HUD thread under the hotbar at gu x (screen). */
	private double arcY(float x) {
		if (hud == null) return hy[4] + 14.5;
		return ((hud.base((x * s - hudCx) / hudU) - InventoryLayout.HUD_LIFT) * hudU + hudDy) / s + 0.5;
	}


	// ---- status effects: vanilla's list (its data and hover), drawn as glass pills at the right of the card ----
	private static final float EFF_H = 22, EFF_GAP = 4, EFF_ICON = 12, EFF_COMPACT = 26, EFF_MIN = 64, EFF_MAX = 150;
	private final List<MobEffectInstance> effs = new ArrayList<>();
	private final List<String> effName = new ArrayList<>(), effTime = new ArrayList<>();
	private final List<Float> effPillW = new ArrayList<>();
	private boolean effOn, effCompact;
	private float effW, effX, effY, effStep;
	private int hoverEff = -1;
	private float[] effHover = new float[0];

	/** Vanilla's name for an effect: its display name and the level for 2 to 10 ("Speed II"). */
	private static String effectName(MobEffectInstance e) {
		MutableComponent n = e.getEffect().value().getDisplayName().copy();
		if (e.getAmplifier() >= 1 && e.getAmplifier() <= 9) n.append(CommonComponents.SPACE).append(Component.translatable("enchantment.level." + (e.getAmplifier() + 1)));
		return n.getString();
	}

	/** Lists the player's effects in vanilla's order with their text, and fits the column right of the card. */
	private void effectsMeasure() {
		effs.clear();
		effName.clear();
		effTime.clear();
		effPillW.clear();
		effOn = false;
		effW = 0;
		if (mc.player == null || mc.player.getActiveEffects().isEmpty() || mc.level == null) return;
		effs.addAll(mc.player.getActiveEffects());
		java.util.Collections.sort(effs);
		float tick = mc.level.tickRateManager().tickrate();
		float k1 = 0.95f, k2 = 0.8f, widest = 0;
		for (MobEffectInstance e : effs) {
			String n = effectName(e), t = MobEffectUtil.formatDuration(e, 1f, tick).getString();
			effName.add(n);
			effTime.add(t);
			float w = 5 + EFF_ICON + 5 + Math.max(Ui.width(n, Ui.STRONG, k1), Ui.width(t, Ui.STRONG, k2)) + 8;
			effPillW.add(Math.clamp(w, EFF_MIN, EFF_MAX));
			widest = Math.max(widest, effPillW.get(effPillW.size() - 1));
		}
		float x0 = (float) lay.card().right() + 8, avail = W - 6 - x0;
		if (avail < EFF_COMPACT) { effs.clear(); return; } // no room: like vanilla, none
		effCompact = avail < EFF_MIN;
		effW = effCompact ? EFF_COMPACT : Math.min(widest, avail);
		effX = x0;
		effY = (float) lay.card().y();
		int n = effs.size();
		float room = 352 - effY;
		effStep = n <= 1 ? 0 : Math.min(EFF_H + EFF_GAP, (room - EFF_H) / (n - 1));
		effOn = true;
		if (effHover.length < n) effHover = new float[n];
	}

	private float effPillWidth(int i) { return effCompact ? EFF_COMPACT : Math.min(effPillW.get(i), effW); }

	/** Draws the effect pills; true when they are shown (the item tooltip then keeps to the left). */
	private boolean drawEffects(GuiGraphicsExtractor g) {
		hoverEff = -1;
		if (!effOn) return false;
		g.nextStratum();
		g.pose().pushMatrix();
		g.pose().scale(s, s);
		float k1 = 0.95f, k2 = 0.8f;
		boolean hc = Ui.highContrast();
		for (int i = 0; i < effs.size(); i++) {
			MobEffectInstance e = effs.get(i);
			float x = effX, y = effY + i * effStep, w = effPillWidth(i);
			if (px >= x && px < x + w && py >= y && py < y + EFF_H && !bookCovers()) hoverEff = i;
			effHover[i] = Ui.reducedMotion() ? (i == hoverEff ? 1 : 0) : approachHover(effHover[i], i == hoverEff ? 1 : 0);
			boolean harmful = !e.getEffect().value().isBeneficial();
			Ui.spriteN(g, "inventory_stat", x, y, w, EFF_H, Ui.alpha(hc ? 0xFF : 0xE6, pal.well()));
			if (effHover[i] > 0.01f) Ui.spriteN(g, "inventory_stat", x, y, w, EFF_H, Ui.alpha(0.16f * effHover[i], Ui.colors().structure()));
			int ring = harmful ? Ui.alpha(hc ? 0xFF : 0xB0, pal.danger()) : e.isAmbient() ? Ui.alpha(0xC0, Ui.colors().structure()) : Ui.alpha(hc ? 0xFF : 0x90, pal.rim());
			Ui.spriteN(g, "inventory_stat_ring", x, y, w, EFF_H, ring);
			float ix = effCompact ? x + (w - EFF_ICON) / 2 : x + 5, iy = y + (EFF_H - EFF_ICON) / 2;
			g.pose().pushMatrix();
			g.pose().translate(ix, iy);
			g.pose().scale(EFF_ICON / 18f, EFF_ICON / 18f);
			int tint = Fx.apply(0xFFFFFFFF);
			if ((tint >>> 24) != 0) HudBridge.blit(g, effectSprite(e), 0, 0, 18, 18, tint);
			g.pose().popMatrix();
			if (effCompact) continue;
			float tx = x + 5 + EFF_ICON + 5, room = x + w - 6 - tx;
			Ui.text(g, clip(effName.get(i), Ui.STRONG, k1, room), tx, y + 4.6f, k1, Ui.solid(pal.ink()), Ui.STRONG);
			boolean low = !e.isInfiniteDuration() && e.getDuration() <= 200;
			Ui.text(g, clip(effTime.get(i), Ui.STRONG, k2, room), tx, y + 13.2f, k2, low ? Ui.solid(pal.danger()) : Ui.solid(pal.ink2()), Ui.STRONG);
		}
		g.pose().popMatrix();
		return true;
	}

	private final java.util.Map<net.minecraft.core.Holder<MobEffect>, Identifier> effSprites = new java.util.HashMap<>();

	private Identifier effectSprite(MobEffectInstance e) {
		Identifier sp = effSprites.get(e.getEffect());
		if (sp == null) {
			Identifier id = Identifier.parse(e.getEffect().getRegisteredName());
			effSprites.put(e.getEffect(), sp = Identifier.fromNamespaceAndPath(id.getNamespace(), "mob_effect/" + id.getPath()));
		}
		return sp;
	}

	/** {@code text} cut with an ellipsis to fit {@code room} gu at scale {@code k}. */
	private static String clip(String text, Style face, float k, float room) {
		if (Ui.width(text, face, k) <= room) return text;
		String t = text;
		while (t.length() > 1 && Ui.width(t + "\u2026", face, k) > room) t = t.substring(0, t.length() - 1);
		return t + "\u2026";
	}

	/** Vanilla's effect tooltip (name and time): shown when the pill is icon-only or its text is cut. */
	private void effectTip(GuiGraphicsExtractor g) {
		int i = hoverEff;
		if (i < 0 || i >= effs.size()) return;
		float k1 = 0.95f, k2 = 0.8f, room = effPillWidth(i) - 5 - EFF_ICON - 5 - 6;
		boolean cut = effCompact || Ui.width(effName.get(i), Ui.STRONG, k1) > room || Ui.width(effTime.get(i), Ui.STRONG, k2) > room;
		if (!cut) return;
		float w = Math.max(Ui.width(effName.get(i), Ui.STRONG, k1), Ui.width(effTime.get(i), Ui.STRONG, k2)) + 16, h = 26;
		float x = Math.clamp((float) px - w - 6, 6, Math.max(6, W - 6 - w)), y = Math.clamp((float) py + 8, 6, 354 - h);
		Ui.glassShape(g, x, y, w, h, Ui.alpha(Math.max(pal.cardA(), 0xF0), pal.card()), Ui.alpha(0xC8, pal.edge()));
		Ui.text(g, effName.get(i), x + 8, y + 4.2f, k1, Ui.solid(pal.ink()), Ui.STRONG);
		Ui.text(g, effTime.get(i), x + 8, y + 14.2f, k2, Ui.solid(pal.ink2()), Ui.STRONG);
	}

	// ---- the tooltip ----
	private ItemStack tipStack = ItemStack.EMPTY;
	private int tipHash;
	private final List<FormattedCharSequence> tipLines = new ArrayList<>();
	private final List<Float> tipGaps = new ArrayList<>();
	private FormattedCharSequence tipName;
	private float tipW;
	private static final float NAME_K = 10.5f / 9f, LINE_K = 0.86f, LEAD = 10;

	private void tooltip(GuiGraphicsExtractor g, int i, boolean effectsRight, boolean bookLeft, int mouseX, int mouseY) {
		Slot sl = host.screen().getMenu().slots.get(i);
		ItemStack st = sl.getItem();
		if (st.isEmpty()) return;
		if (st.getTooltipImage().isPresent()) { // bundles and mod images: the native tooltip, with its picture
			List<Component> lines = host.tooltip(sl, st);
			g.pose().pushMatrix();
			g.pose().scale(1 / s, 1 / s);
			g.setTooltipForNextFrame(Ui.f(), lines, st.getTooltipImage(), mouseX, mouseY);
			g.pose().popMatrix();
			return;
		}
		int hash = System.identityHashCode(st) * 31 + st.getCount() + (mc.options.advancedItemTooltips ? 7 : 0) + (pal.light() ? 13 : 0) + (Ui.highContrast() ? 17 : 0);
		if (st != tipStack || hash != tipHash || tipName == null) buildTooltip(sl, st, hash);
		float h = 14 + 8 + 2;
		for (int j = 0; j < tipLines.size(); j++) h += LEAD + tipGaps.get(j);
		if (tipLines.isEmpty()) h = 26;
		float w = tipW;
		float x = (float) lay.tooltipX(w, effectsRight, bookLeft), y = (float) InventoryLayout.tooltipY(sy[i], h);
		if (kind[i] == K_HOTBAR) y = Math.min(y, sy[i] - 24 - h);
		boolean beside = x >= lay.card().right() + 6 || x + w <= lay.card().x() - 6;
		if (!beside) { // neither side has room (recipe book open, narrow window): over the slot, clear of it
			double[] p = InventoryLayout.tooltipOver(W, sx[i], sy[i], w, h, creative ? null : lay.craftingArea()); // never over the crafting grid when it can be helped
			x = (float) p[0];
			y = (float) p[1];
		}
		y = Math.max(6, y);
		Ui.spriteN(g, "soft", x - 10, y - 6, w + 20, h + 20, Ui.alpha(Math.round(pal.shadowA() * 0.8f), pal.shadow()));
		card(g, x, y, w, h, Ui.alpha(Math.max(pal.cardA(), 0xF0), pal.card()), Ui.alpha(Ui.highContrast() ? 0xFF : 0xC8, pal.edge()));
		Ui.diamond(g, x + 12, y + 15, 5, Ui.solid(pal.light() ? Ui.colors().secondary() : Ui.link()));
		drawSeq(g, tipName, x + 19, y + 14 - 4.9f * NAME_K, NAME_K);
		float ty = y + 28;
		for (int j = 0; j < tipLines.size(); j++) {
			ty += tipGaps.get(j);
			drawSeq(g, tipLines.get(j), x + 10, ty - 4.6f * LINE_K, LINE_K);
			ty += LEAD;
		}
	}

	private void drawSeq(GuiGraphicsExtractor g, FormattedCharSequence seq, float x, float y, float k) {
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(k, k);
		g.text(Ui.f(), seq, 0, 0, Fx.apply(Ui.solid(pal.ink())), false);
		g.pose().popMatrix();
	}

	/** Rebuilds the tooltip lines in Nocten's faces, keeping every line's colours, order and formatting. */
	private void buildTooltip(Slot sl, ItemStack st, int hash) {
		tipStack = st;
		tipHash = hash;
		tipLines.clear();
		tipGaps.clear();
		List<Component> lines = host.tooltip(sl, st);
		if (lines.isEmpty()) lines = List.of(st.getHoverName());
		int card = pal.cardOver(pal.veil());
		// the name: Grenze Bold (or the theme's name face), rarity colour kept, plain white names in the link tone
		MutableComponent name = restyle(lines.get(0), Ui.NAMES, card, true, false);
		tipName = name.getVisualOrderText();
		float nameW = Ui.f().width(name) * NAME_K + 19 + 12;
		ItemLore lore = st.get(DataComponents.LORE);
		String firstLore = lore == null || lore.lines().isEmpty() ? null : lore.lines().get(0).getString();
		boolean inLore = false, gapDone = false;
		float maxW = 220;
		float widest = 0;
		for (int j = 1; j < lines.size(); j++) {
			Component line = lines.get(j);
			String text = line.getString();
			if (!inLore && firstLore != null && text.equals(firstLore)) inLore = true;
			MutableComponent styled = restyle(line, Ui.STRONG, card, false, inLore);
			List<FormattedCharSequence> wrapped = Ui.f().split(styled, Math.round((maxW - 20) / LINE_K));
			if (wrapped.isEmpty()) wrapped = List.of(FormattedCharSequence.EMPTY);
			for (int w = 0; w < wrapped.size(); w++) {
				float gap = 0;
				if (inLore && !gapDone && w == 0) { gap = 4; gapDone = true; }
				tipLines.add(wrapped.get(w));
				tipGaps.add(gap);
				widest = Math.max(widest, Ui.f().width(wrapped.get(w)) * LINE_K);
			}
		}
		tipW = Math.max(110, Math.min(maxW, Math.max(nameW, widest + 22)));
	}

	/** One line in a Nocten face: each styled run keeps its colour and formatting; colours are kept readable on the card. */
	private MutableComponent restyle(Component line, Style face, int card, boolean name, boolean lore) {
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
			if (tc == null || tc.getValue() == 0xFFFFFF) rgb = name ? (pal.light() ? pal.ink() : Ui.mix(Ui.colors().structure(), 0xFFFFFF, 0.25f)) : pal.ink();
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

	// ---- keyboard focus nodes, rebuilt every frame (fixed arrays) ----
	private void buildNav() {
		nav.clear();
		boolean player = !creative || inventoryTab();
		if (player) {
			addSlots(0, K_ARMOUR);
			addSlots(0, K_OFFHAND);
			addSlots(1, K_CRAFT);
			addSlots(1, K_RESULT);
			addSlots(1, K_DESTROY);
			Box r = lay.recipes();
			int id = nav.add(2, r.cx(), r.cy());
			if (id >= 0) navTarget[id] = creative ? N_BACK : N_RECIPES;
			addSlots(3, K_STORAGE);
			addSlots(4, K_HOTBAR);
			addSlots(5, K_EXTRA);
		} else {
			Box sr = lay.search();
			int id = nav.add(0, sr.cx(), sr.cy());
			if (id >= 0) navTarget[id] = N_SEARCH;
			for (int c = 0; c < 9; c++) {
				int t = page * 9 + c;
				if (t >= tabs.size()) break;
				id = nav.add(1, lay.slotX(Group.TAB, c), lay.slotY(Group.TAB, c));
				if (id >= 0) navTarget[id] = N_TAB - t;
			}
			addSlots(2, K_CATALOGUE);
			if (pages() > 1) {
				id = nav.add(3, lay.pagePrevX(), lay.pageY());
				if (id >= 0) navTarget[id] = N_PREV;
				id = nav.add(3, lay.pageNextX(), lay.pageY());
				if (id >= 0) navTarget[id] = N_NEXT;
			}
			Box ib = lay.inventoryButton();
			id = nav.add(3, ib.cx(), ib.cy());
			if (id >= 0) navTarget[id] = N_INVENTORY;
			addSlots(4, K_HOTBAR);
		}
		if (focus >= nav.size()) focus = nav.size() - 1;
	}

	private void addSlots(int group, int k) {
		List<Slot> slots = host.screen().getMenu().slots;
		// in reading order: rows top to bottom, then left to right (the hotbar by x)
		int start = nav.size();
		for (int i = 0; i < slotCount; i++) {
			if (kind[i] != k || !slots.get(i).isActive()) continue;
			int id = nav.add(group, sx[i], sy[i]);
			if (id >= 0) navTarget[id] = i;
		}
		// insertion sort by (y, x) inside the block just added
		for (int a = start + 1; a < nav.size(); a++) {
			for (int b = a; b > start && before(b, b - 1); b--) swap(b, b - 1);
		}
	}

	private boolean before(int a, int b) {
		float ya = nav.y(a), yb = nav.y(b);
		if (Math.abs(ya - yb) > 6) return ya < yb;
		return nav.x(a) < nav.x(b);
	}

	private void swap(int a, int b) {
		int ta = navTarget[a];
		navTarget[a] = navTarget[b];
		navTarget[b] = ta;
		nav.swap(a, b);
	}

	// ---- test hooks ----
	/** The GUI-unit centre of the Nocten slot showing menu slot {@code menuIndex} (list position), or null. */
	float[] slotPoint(int menuIndex) {
		if (menuIndex < 0 || menuIndex >= slotCount || kind[menuIndex] == K_HIDDEN) return null;
		return new float[] {sx[menuIndex] * s, sy[menuIndex] * s};
	}

	/** GUI-unit centre of the Recipes link (player) or Inventory button (creative). */
	float[] controlPoint(String name) {
		Box b = switch (name) {
			case "recipes", "back" -> lay.recipes();
			case "search" -> lay.search();
			case "inventory" -> lay.inventoryButton();
			case "portal" -> lay.portal();
			default -> null;
		};
		if (name.startsWith("tab")) {
			int c = Integer.parseInt(name.substring(3));
			return new float[] {(float) lay.slotX(Group.TAB, c) * s, (float) lay.slotY(Group.TAB, c) * s};
		}
		if (name.equals("outside")) return new float[] {4 * s, 4 * s};
		return b == null ? null : new float[] {(float) b.cx() * s, (float) b.cy() * s};
	}

	int hoveredIndex() { return hoveredIdx; }

	/** GUI-unit centre of the creative destroy slot, or null when it is not shown (test hook). */
	float[] destroyPoint() {
		for (int i = 0; i < slotCount; i++) if (kind[i] == K_DESTROY) return new float[] {sx[i] * s, sy[i] * s};
		return null;
	}

	/** The body yaw of the portal model, in degrees (test hook). */
	double poseYaw() { return pose.bodyYaw(); }

	boolean poseDragging() { return pose.dragging(); }
	int focusedTarget() { return focus >= 0 && focus < nav.size() ? navTarget[focus] : Integer.MIN_VALUE; }
	boolean keyboardMode() { return keyboard; }
	List<CreativeModeTab> pageTabs() { return tabs; }
	int page() { return page; }
	float tooltipWidth() { return tipW; }
}
