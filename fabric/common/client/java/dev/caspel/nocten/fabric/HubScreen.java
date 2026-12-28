package dev.caspel.nocten.fabric;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.contents.TranslatableContents;

/**
 * The Nocten menu as a left rail (ui/02-pause.png): a vertical thread at x = 23 gu that bends into the hotbar
 * thread, entries in Space Grotesk, and a diamond that slides along the thread to the focused entry. The blur covers
 * only the rail side; the world turns sharp again towards the right (SharpWorld).
 * In game it replaces the vanilla pause menu with exactly the entries of ui/02: Back to game, Nexus, HUD Studio,
 * Theme, Settings, Shift, Pulse, Prism, then Options / Advancements / Statistics / Social / Other mods, then Disconnect.
 * Every other vanilla button (Other players, Friends, Give Feedback, Report Bugs, World Options, server links, custom
 * server dialogs, buttons added by other mods) stays reachable inside Social or Other mods, which open the same rail
 * with those buttons; they are pressed on our behalf, so vanilla behaviour is unchanged.
 * Opened with N or from the title screen it is the Hub: the Nocten modules, Echo included.
 */
public final class HubScreen extends Canvas {
	private enum Kind { MAIN, SMALL, END }
	private record Item(String label, Supplier<String> hint, Kind kind, Runnable run, boolean enabled, boolean breakBefore) {
		Item(String label, Supplier<String> hint, Kind kind, Runnable run, boolean enabled) { this(label, hint, kind, run, enabled, false); }
	}

	private static final float RAIL_X = 23, TEXT_X = 39, BAND_W = 160;
	private static final List<String> SOCIAL = List.of("menu.other_players", "menu.shareToLan", "menu.playerReporting",
		"menu.server_links", "menu.friends", "gui.socialInteractions.title");
	private final PauseScreen vanilla;
	/** Submenu mode: a group of vanilla buttons under a title (Social, Other mods). */
	private final String group;
	private final List<AbstractButton> groupButtons;
	private final List<Item> items = new ArrayList<>();
	private final List<Ui.Rect> boxes = new ArrayList<>();
	private final List<Float> rows = new ArrayList<>();
	private int selected;
	private double diamondY = -1, diamondV;
	/** When the focused entry last changed (descriptions appear after 350 ms, audit #36). */
	private long focusSince;
	private int focusSeen = -1;
	/** What an unfamiliar entry does, shown under the rail after a short hover or focus. */
	private static final java.util.Map<String, String> ABOUT = java.util.Map.ofEntries(
		java.util.Map.entry("Nexus", "Turns the hotbar into nine commands: Settings, Theme, Prism and more, one key away."),
		java.util.Map.entry("HUD Studio", "Move and hide the compass, effects, equipment, offhand and biome title on the live world."),
		java.util.Map.entry("Theme", "Colours, material, shape, type and motion, previewed on your HUD."),
		java.util.Map.entry("Settings", "HUD, item lore, keys, Nexus, accessibility and per-server profiles."),
		java.util.Map.entry("Shift", "Exploration or Combat settings. Automatic switches while you fight; pressing here steps through them."),
		java.util.Map.entry("Pulse", "What changed in this version of Nocten. Read from the mod itself, never from the internet."),
		java.util.Map.entry("Prism", "Choose which resource pack supplies blocks, items, sounds and more, without changing your pack list."),
		java.util.Map.entry("Echo", "Your recent play sessions, kept on this computer only."),
		java.util.Map.entry("Social", "Friends, other players, Open to LAN and reporting."),
		java.util.Map.entry("Other mods", "World options, feedback and the buttons other mods add to the pause menu."));
	private double lastMx = -1, lastMy = -1;

	public HubScreen(Screen parent) {
		super("Nocten", parent instanceof PauseScreen p && p.showsPauseMenu() ? null : parent);
		this.vanilla = parent instanceof PauseScreen p && p.showsPauseMenu() ? p : null;
		this.group = null;
		this.groupButtons = List.of();
	}

	private HubScreen(HubScreen parent, String group, List<AbstractButton> buttons) {
		super(group, parent);
		this.vanilla = null;
		this.group = group;
		this.groupButtons = buttons;
	}

	private static boolean inWorld() { return Minecraft.getInstance().player != null; }

	@Override
	float[] sharpWorld() { return inWorld() ? new float[] {150 * k(), 236 * k()} : null; }

	@Override
	protected void init() {
		super.init();
		items.clear();
		if (group != null) { initGroup(); return; }
		Minecraft mc = Minecraft.getInstance();
		List<AbstractButton> vb = new ArrayList<>();
		if (vanilla != null) {
			vanilla.init(width, height);
			for (var child : vanilla.children()) if (child instanceof AbstractButton b) vb.add(b);
		}
		AbstractButton back = find(vb, "menu.returnToGame");
		items.add(new Item(inWorld() ? "Back to game" : "Back", () -> "Esc", Kind.MAIN,
			() -> { if (back != null) HudBridge.press(back); else onClose(); }, true));
		if (inWorld()) {
			items.add(new Item("Nexus", () -> null, Kind.MAIN, () -> { HudBridge.show(mc, null); NexusController.toggle(mc); }, true));
			items.add(new Item("HUD Studio", () -> null, Kind.MAIN, () -> open(new StudioScreen(this)), true));
		}
		items.add(new Item("Theme", () -> NoctenState.themeName(), Kind.MAIN, () -> open(new ThemeScreen(this)), true));
		items.add(new Item("Settings", () -> null, Kind.MAIN, () -> open(new SettingsScreen(this)), true));
		items.add(new Item("Shift", ShiftController::hint, Kind.MAIN, ShiftController::cycle, true));
		items.add(new Item("Pulse", Pulse::hint, Kind.MAIN, () -> open(new PulseScreen(this)), true));
		items.add(new Item("Prism", HubScreen::prismHint, Kind.MAIN, () -> open(new PrismScreen(this)), true));
		if (vanilla == null) items.add(new Item("Echo", HubScreen::echoHint, Kind.MAIN, () -> open(new EchoScreen(this)), true));
		if (vanilla == null) return;
		// ui/02's small row, then the two groups that hold every other vanilla (and modded) pause button.
		AbstractButton end = null;
		List<AbstractButton> social = new ArrayList<>(), other = new ArrayList<>();
		for (String key : List.of("menu.options", "gui.advancements", "gui.stats")) {
			AbstractButton b = find(vb, key);
			if (b != null) items.add(new Item(label(b), () -> null, Kind.SMALL, () -> HudBridge.press(b), b.active));
		}
		for (AbstractButton b : vb) {
			String key = key(b);
			if (List.of("menu.returnToGame", "menu.options", "gui.advancements", "gui.stats").contains(key)) continue;
			if ("menu.disconnect".equals(key) || "menu.returnToMenu".equals(key)) { end = b; continue; }
			if (label(b).isEmpty() && !(b instanceof net.minecraft.client.gui.components.FriendsButton)) continue;
			if (SOCIAL.contains(key) || b instanceof net.minecraft.client.gui.components.FriendsButton) social.add(b); else other.add(b);
		}
		items.add(new Item("Social", () -> null, Kind.SMALL, () -> open(new HubScreen(this, "Social", social)), !social.isEmpty(), true));
		items.add(new Item("Other mods", () -> null, Kind.SMALL, () -> open(new HubScreen(this, "Other mods", other)), true));
		if (end != null) {
			AbstractButton e = end;
			String label = "menu.returnToMenu".equals(key(e)) ? "Save and quit" : "Disconnect";
			items.add(new Item(label, () -> null, Kind.END, () -> HudBridge.press(e), e.active));
		}
		selected = Math.min(selected, items.size() - 1);
	}

	/** Social / Other mods: the grouped vanilla buttons, plus the mod list when Mod Menu is installed. */
	private void initGroup() {
		items.add(new Item("Back", () -> "Esc", Kind.MAIN, this::onClose, true));
		if ("Other mods".equals(group)) {
			Screen mods = ModList.screen(this);
			int n = net.fabricmc.loader.api.FabricLoader.getInstance().getAllMods().size();
			items.add(new Item("Mod list", () -> n + " loaded", Kind.MAIN, () -> { if (mods != null) open(mods); }, mods != null));
		}
		for (AbstractButton b : groupButtons) {
			String l = b instanceof net.minecraft.client.gui.components.FriendsButton ? "Friends" : label(b);
			items.add(new Item(l, () -> null, Kind.MAIN, () -> HudBridge.press(b), b.active));
		}
		selected = Math.min(selected, items.size() - 1);
	}

	private static String label(AbstractButton b) {
		return b.getMessage().getString().replace("...", "").replace("…", "").trim();
	}

	private static String key(AbstractButton b) {
		return b.getMessage().getContents() instanceof TranslatableContents t ? t.getKey() : "";
	}

	private static AbstractButton find(List<AbstractButton> list, String key) {
		for (AbstractButton b : list) if (key.equals(key(b))) return b;
		return null;
	}

	/** Gu centre of a rail entry, after the first frame (for the game test's real mouse clicks). */
	public float[] point(String label) {
		for (int i = 0; i < Math.min(items.size(), boxes.size()); i++)
			if (items.get(i).label().equals(label)) { Ui.Rect b = boxes.get(i); return new float[] {b.x() + 20, b.y() + b.h() / 2}; }
		return null;
	}

	/** Test hook: the labels of the rail entries, top to bottom. */
	public List<String> labels() { return items.stream().map(Item::label).toList(); }

	private static String prismHint() {
		// the Prism preset in effect, "Everyday" as in ui/02; never called applied before its reload succeeded (audit #05)
		String name = PrismRuntime.effective().name();
		return PrismRuntime.reloading() ? name + ", reloading" : PrismRuntime.needsReload() ? name + ", not applied" : name;
	}

	private static String echoHint() {
		int n = NoctenState.echo().size();
		return n == 0 ? "Nothing yet" : n + (n == 1 ? " session" : " sessions");
	}

	/** ui/02: a calm dark side under the rail that fades out where the world turns sharp; drawn under the HUD. */
	@Override
	protected void backdrop(GuiGraphicsExtractor g) {
		var c = Ui.colors();
		int veil = Ui.mix(c.background(), c.deep(), 0.35f), a = Ui.highContrast() ? 0xE6 : 0xA8;
		Ui.rect(g, 0, 0, 120, H, Ui.alpha(a, veil));
		Ui.fadeRight(g, 120, 0, 130, H, Ui.alpha(a, veil));
		Ui.fadeRight(g, 0, 0, 110, H, Ui.alpha(0x40, c.background()));
	}

	@Override
	protected void paint(GuiGraphicsExtractor g) {
		var c = Ui.colors();
		// Left veil: the world stays visible on the right, the menu side is calm and dark.
		if (!backdropDrawn) backdrop(g);
		backdropDrawn = false;
		layout();
		rail(g);
		if (!inWorld() && group == null) Ui.lockup(g, TEXT_X, 10, 14);
		if (group != null) Ui.text(g, group, TEXT_X, 14, Ui.BODY, Ui.dim(), Ui.STRONG);
		hover();
		float target = rows.get(selected);
		if (diamondY < 0) diamondY = target;
		double[] s = spring(diamondY, diamondV, target, 30, dt);
		diamondY = s[0]; diamondV = s[1];
		if (selected != focusSeen) { focusSeen = selected; focusSince = System.currentTimeMillis(); }
		for (int i = 0; i < items.size(); i++) {
			Item it = items.get(i);
			Ui.Rect b = boxes.get(i);
			boolean on = i == selected;
			float cy = rows.get(i);
			if (it.kind() == Kind.END && i > 0) // a restrained separator before leaving the world
				Ui.fadeRight(g, RAIL_X + 4, cy - 13.5f, 150, Ui.highContrast() ? 1 : 0.6f, Ui.alpha(Ui.highContrast() ? 0x90 : 0x38, 0xFFFFFF));
			// hierarchy (audit #36): inactive entries at 85%, the focused one white and indented 2 gu over 120 ms
			float lit = anim("lit" + i, on ? 1 : 0, 120, true);
			if (it.kind() != Kind.SMALL) {
				float band = anim("band" + i, on ? 1 : 0, Ui.HOVER_MS, false);
				if (band > 0.01f) Ui.fadeRight(g, RAIL_X + 0.5f, cy - 9.5f, BAND_W, 19, Ui.alpha(band * 0x7A / 255f, c.highlight()));
				float x = TEXT_X + 2 * lit;
				int col = !it.enabled() ? Ui.faint() : Ui.alpha(0.85f + 0.15f * lit, 0xFFFFFF);
				float w = Ui.text(g, it.label(), x, cy - 5.6f, Ui.H1, col, Ui.TITLE);
				String hint = it.hint().get();
				if (hint != null) Ui.text(g, hint, x + w + 6, cy - 3.2f, Ui.BODY, it.label().equals("Pulse") && Pulse.hasNew() ? Ui.link() : Ui.dim(), Ui.STRONG);
			} else {
				int col = !it.enabled() ? Ui.faint() : Ui.alpha(0.85f + 0.15f * lit, 0xFFFFFF);
				Ui.text(g, it.label(), b.x() + 2, cy - 4f, Ui.BODY, col, Ui.STRONG);
				if (lit > 0.01f) Ui.rect(g, b.x() + 2, cy + 5.2f, (b.w() - 4) * lit, 1, Ui.solid(c.structure()));
			}
		}
		// The focused entry, explained after 350 ms (audit #36), under the last entry.
		String about = ABOUT.get(items.get(selected).label());
		long held = System.currentTimeMillis() - focusSince;
		if (about != null && held >= Ui.TOOLTIP_DELAY_MS && !rows.isEmpty()) {
			float a = Math.min(1, (held - Ui.TOOLTIP_DELAY_MS) / 140f);
			float ay = rows.get(rows.size() - 1) + 22;
			Ui.paragraph(g, about, TEXT_X, ay, Ui.BODY, 150, 10.5f, Ui.alpha(a * ((Ui.dim() >>> 24) / 255f), Ui.dim()), Ui.STRONG);
		}
		narrateFocus(items.get(selected).label() + (items.get(selected).hint().get() == null ? "" : ", " + items.get(selected).hint().get()));
		// The selector: a ringed diamond riding the thread.
		float dy = (float) diamondY;
		Ui.diamond(g, RAIL_X + 0.5f, dy, 12.5f, Ui.alpha(0xB0, c.shadow()));
		Ui.diamond(g, RAIL_X + 0.5f, dy, 11, Ui.solid(Ui.mix(c.deep(), c.background(), 0.4f)));
		Ui.diamondRing(g, RAIL_X + 0.5f, dy, 11, Ui.solid(c.selection()));
		Ui.diamond(g, RAIL_X + 0.5f, dy, 4.5f, Ui.solid(c.highlight()));
		if (NoctenState.lastError() != null) {
			Ui.protect(g, TEXT_X, H - 30, Ui.width(NoctenState.lastError(), Ui.STRONG, Ui.SMALL), 7);
			Ui.text(g, NoctenState.lastError(), TEXT_X, H - 30, Ui.SMALL, Ui.solid(c.dangerText()), Ui.STRONG);
		}
	}

	/** Row centres and hit boxes, top to bottom, as in ui/02. */
	private void layout() {
		boxes.clear();
		rows.clear();
		float y = 38, x = TEXT_X;
		Kind prev = null;
		boolean first = true;
		for (Item it : items) {
			if (it.kind() == Kind.SMALL) {
				float w = Ui.width(it.label(), Ui.STRONG, Ui.BODY) + 4;
				if (prev != Kind.SMALL) { y += 23.5f; x = TEXT_X; }
				else if (it.breakBefore() || x + w > TEXT_X + 175) { y += 15; x = TEXT_X; }
				boxes.add(new Ui.Rect(x - 2, y - 7, w, 14));
				x += w + 4; // 8 gu between links (the box already holds 4)
			} else {
				if (!first) y += prev == null ? 0 : prev == Kind.SMALL ? 23.5f : (items.indexOf(it) == 1 ? 25.5f : 18.5f);
				boxes.add(new Ui.Rect(RAIL_X, y - 9.5f, BAND_W, 19));
			}
			rows.add(y);
			prev = it.kind();
			first = false;
		}
	}

	/** The thread: down the left edge, a quarter bend, then along the bottom into the hotbar thread. */
	private void rail(GuiGraphicsExtractor g) {
		var c = Ui.colors();
		int line = Ui.alpha(0xD8, c.structure()), under = Ui.alpha(0x50, c.shadow());
		float bottom = 348, r = 15, x0 = RAIL_X;
		Ui.rect(g, x0 - 0.7f, 0, 2.4f, bottom - r, under);
		Ui.rect(g, x0, 0, 1, bottom - r, line);
		// The bend as rotated strokes (audit #13), not 1-gu steps.
		int n = 16;
		float[] bx = new float[n + 1], by = new float[n + 1];
		for (int i = 0; i <= n; i++) {
			double a = Math.PI / 2 * i / n;
			bx[i] = (float) (x0 + 0.5f + r - r * Math.cos(a));
			by[i] = (float) (bottom - r + r * Math.sin(a) + 0.5f);
		}
		Ui.polyline(g, bx, by, 2.4f, under);
		Ui.polyline(g, bx, by, 1f, line);
		// Along the bottom, then ease up into the hotbar thread where it is already clearly drawn (x = -110 gu).
		float cx = W / 2f, join = cx - 110, ease = 50;
		dev.caspel.nocten.core.HotbarLayout lay = new dev.caspel.nocten.core.HotbarLayout(360, NoctenState.settings().active().curvature());
		float target = (float) lay.base(-110);
		boolean world = inWorld();
		float stop = world ? join : join + 30;
		float px = -1, py = 0;
		for (float x = x0 + r + 0.5f; x <= stop + 3; x += 3) {
			float xx = Math.min(x, stop);
			float t = Math.clamp((xx - (join - ease)) / ease, 0f, 1f);
			t = t * t * (3 - 2 * t);
			float y = bottom + (target - bottom) * t + 0.5f;
			float fade = !world && xx > join ? 1 - (xx - join) / 30f : 1;
			if (px >= 0) {
				Ui.line(g, px, py, xx, y, 2.4f, Ui.alpha(0x50 * fade / 255f, c.shadow()));
				Ui.line(g, px, py, xx, y, 1f, Ui.alpha((0xD8 / 255f) * fade, c.structure()));
			}
			px = xx;
			py = y;
			if (xx >= stop) break;
		}
	}

	private void hover() {
		if (mx == lastMx && my == lastMy) return;
		boolean first = lastMx < 0 && lastMy < 0;
		lastMx = mx; lastMy = my;
		if (first) return; // a pointer resting where the screen opens must not steal the keyboard focus
		lastMx = mx; lastMy = my;
		for (int i = 0; i < boxes.size(); i++) if (items.get(i).enabled() && boxes.get(i).hit(mx, my)) { selected = i; return; }
	}

	private void move(int d) {
		for (int n = 0; n < items.size(); n++) {
			selected = Math.floorMod(selected + d, items.size());
			if (items.get(selected).enabled()) return;
		}
	}

	@Override
	protected boolean key(int key, int mods) {
		switch (key) {
			case 256 -> onClose();
			case 265 -> move(-1);
			case 264, 258 -> move(shift(mods) && key == 258 ? -1 : 1);
			case 263 -> { if (items.get(selected).kind() == Kind.SMALL) move(-1); }
			case 262 -> { if (items.get(selected).kind() == Kind.SMALL) move(1); }
			default -> {
				if (!activate(key)) return false;
				items.get(selected).run().run();
			}
		}
		return true;
	}

	@Override
	protected boolean click(double x, double y, int button) {
		if (button != LEFT) return false;
		for (int i = 0; i < boxes.size(); i++) {
			if (items.get(i).enabled() && boxes.get(i).hit(x, y)) {
				selected = i;
				items.get(i).run().run();
				return true;
			}
		}
		return false;
	}

	@Override
	public void onClose() {
		if (group != null) { HudBridge.show(Minecraft.getInstance(), parent); return; }
		if (vanilla != null) {
			HudBridge.show(Minecraft.getInstance(), null);
		} else super.onClose();
	}

	@Override
	public boolean isPauseScreen() { return vanilla != null || super.isPauseScreen(); }

	/** Esc while Nexus is open closes Nexus instead of pausing (GuiMixin). */
	public static boolean escapeClosesNexus() {
		if (!NexusController.open()) return false;
		NexusController.close();
		return true;
	}

	/** The vanilla pause screen behind the rail (submenus press its buttons). */
	PauseScreen vanilla() { return vanilla; }
}
