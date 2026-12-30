package dev.caspel.nocten.fabric;

import dev.caspel.nocten.core.Ease;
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
 * Every other vanilla button (Other players, Friends, Give Feedback, Report Bugs, server links, custom
 * server dialogs, buttons added by other mods) stays reachable inside Social or Other mods, which open the same rail
 * with those buttons; they are pressed on our behalf, so vanilla behaviour is unchanged.
 * Opened with N or from the title screen it is the Hub: the Nocten modules, Echo included.
 */
public final class HubScreen extends Canvas {
	/** The rail leaves the right of the screen to the world: the HUD's top widgets stay. */
	@Override
	boolean hudChrome() { return true; }

	private enum Kind { MAIN, SMALL, END }
	private record Item(String label, Supplier<String> hint, Kind kind, Runnable run, boolean enabled, boolean breakBefore) {
		Item(String label, Supplier<String> hint, Kind kind, Runnable run, boolean enabled) { this(label, hint, kind, run, enabled, false); }
	}

	/**
	 * The rail at x = 23, the icon column centred at {@link #ICON_X} and the entries' text at {@link #TEXT_X}: every row,
	 * with or without an icon, keeps the same left edge.
	 */
	private static final float RAIL_X = 23, ICON_X = 34, TEXT_X = 46, BAND_W = 167, ICON = 12, SMALL_ICON = 10, SMALL_TEXT = 17;
	private static final List<String> SOCIAL = List.of("menu.other_players", "menu.shareToLan", "menu.playerReporting",
		"menu.server_links", "menu.friends", "gui.socialInteractions.title");
	private final PauseScreen vanilla;
	/** Submenu mode: a group of vanilla buttons under a title (Social, Other mods). */
	private final String group;
	private final List<AbstractButton> groupButtons;
	private final List<Item> items = new ArrayList<>();
	private final List<Ui.Rect> boxes = new ArrayList<>();
	private final List<Float> rows = new ArrayList<>();
	/** Where each entry's text (with its hint) ends this frame, in gu (the description stands just after it). */
	private float[] rowEnd = new float[32];
	private int selected;
	private double diamondY = -1, diamondV;
	/** When the focused entry last changed (descriptions appear after 350 ms, audit #36). */
	private long focusSince;
	private int focusSeen = -1;
	/** What an unfamiliar entry does, shown under the rail after a short hover or focus. */
	private static final java.util.Map<String, String> ABOUT = java.util.Map.ofEntries(
		java.util.Map.entry("Nexus", "Nine commands on your hotbar, one key away."),
		java.util.Map.entry("HUD Studio", "Move and hide HUD pieces, right on the live world."),
		java.util.Map.entry("Theme", "Colours, material, shape and motion, live on your HUD."),
		java.util.Map.entry("Settings", "HUD, lore, keys, accessibility and servers."),
		java.util.Map.entry("Shift", "Exploration or Combat. Automatic follows the fight; press to step through."),
		java.util.Map.entry("Pulse", "What is new in this version. Read from the mod, never online."),
		java.util.Map.entry("Prism", "Pick which pack supplies blocks, items and sounds, without touching your pack list."),
		java.util.Map.entry("Echo", "Your recent sessions, kept on this computer."),
		java.util.Map.entry("Waypoints", "Places you marked in this world, and your last death."),
		java.util.Map.entry("Social", "Friends, other players, LAN and reporting."),
		java.util.Map.entry("Other mods", "Feedback and buttons from other mods."));
	private double lastMx = -1, lastMy = -1;

	/** The line icon of an entry, by label (vanilla and modded buttons in Social / Other mods fall back to a diamond). */
	private static String iconFor(String label) {
		return switch (label) {
			case "Back to game", "Back" -> "back";
			case "Nexus" -> "nexus";
			case "HUD Studio" -> "studio";
			case "Theme" -> "theme";
			case "Settings" -> "settings";
			case "Shift" -> "shift";
			case "Pulse" -> "pulse";
			case "Prism" -> "prism";
			case "Waypoints" -> "waypoints";
			case "Echo" -> "echo";
			case "Social", "Friends", "Other players" -> "social";
			case "Other mods", "Mod list" -> "mods";
			case "Options" -> "options";
			case "Advancements" -> "advancements";
			case "Statistics" -> "stats";
			case "World options" -> "world";
			case "Save and quit", "Disconnect" -> "quit";
			case "Give feedback" -> "feedback";
			case "Report bugs", "Player Reporting", "Player reporting" -> "report";
			case "Open to LAN" -> "lan";
			case "Server links" -> "world";
			default -> "dot";
		};
	}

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
		if (vanilla == null && inWorld()) items.add(new Item("Waypoints", HubScreen::waypointHint, Kind.MAIN, () -> open(new WaypointsScreen(this)), true));
		if (vanilla == null) items.add(new Item("Echo", HubScreen::echoHint, Kind.MAIN, () -> open(new EchoScreen(this)), true));
		if (vanilla == null) return;
		// ui/02's small row, then the two groups that hold every other vanilla (and modded) pause button.
		AbstractButton end = null;
		List<AbstractButton> social = new ArrayList<>(), other = new ArrayList<>();
		for (String key : List.of("menu.options", "gui.advancements", "gui.stats", "options.worldOptions.button")) {
			AbstractButton b = find(vb, key);
			if (b != null) items.add(new Item(label(b), () -> null, Kind.SMALL, () -> HudBridge.press(b), b.active));
		}
		for (AbstractButton b : vb) {
			String key = key(b);
			if (List.of("menu.returnToGame", "menu.options", "gui.advancements", "gui.stats", "options.worldOptions.button").contains(key)) continue;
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
			int n = NoctenClient.loader().getAllMods().size();
			items.add(new Item("Mod list", () -> mods == null ? n + " loaded · Needs Mod Menu" : n + " loaded", Kind.MAIN, () -> { if (mods != null) open(mods); }, mods != null));
		}
		for (AbstractButton b : groupButtons) {
			String l = b instanceof net.minecraft.client.gui.components.FriendsButton ? "Friends" : label(b);
			String reason = b.active ? null : "Other players".equals(l) && Minecraft.getInstance().getSingleplayerServer() != null
					? "Singleplayer" : "Unavailable";
			items.add(new Item(l, () -> reason, Kind.MAIN, () -> HudBridge.press(b), b.active));
		}
		selected = Math.min(selected, items.size() - 1);
	}

	private static String label(AbstractButton b) {
		String text = b.getMessage().getString().replace("...", "").replace("…", "").trim();
		return switch (text) {
			case "World Options" -> "World options";
			case "Other Players" -> "Other players";
			case "Give Feedback" -> "Give feedback";
			case "Report Bugs" -> "Report bugs";
			case "Server Links" -> "Server links";
			default -> text;
		};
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

	private static String waypointHint() {
		int n = Waypoints.count();
		return n == 0 ? "None yet" : n == 1 ? "1 here" : n + " here";
	}

	private static String echoHint() {
		int n = NoctenState.echo().size();
		return n == 0 ? "None yet" : n + (n == 1 ? " session" : " sessions");
	}

	/** ui/02: a calm dark side under the rail that fades out where the world turns sharp; drawn under the HUD. */
	@Override
	protected void backdrop(GuiGraphicsExtractor g) {
		var c = Ui.colors();
		float in = (float) Ease.outCubic(Ease.progress(sinceOpen(), 0, Canvas.BLUR_MS));
		float prev = Fx.fade(exiting ? 1 : in);
		try {
			if (Ui.light()) { // Paper: a pale sheet under the rail, solid as far as the entries' hints reach, so the ink reads
				int a = Ui.highContrast() ? 0xFF : Ui.lightPalette().screenVeilA();
				Ui.rect(g, 0, 0, 168, H, Ui.alpha(a, Ui.veilColor()));
				Ui.fadeRight(g, 168, 0, 110, H, Ui.alpha(a, Ui.veilColor()));
			} else {
				int veil = Ui.mix(c.background(), c.deep(), 0.35f), a = Ui.veilAlpha();
				Ui.rect(g, 0, 0, 120, H, Ui.alpha(a, veil));
				Ui.fadeRight(g, 120, 0, 130, H, Ui.alpha(a, veil));
				Ui.fadeRight(g, 0, 0, 110, H, Ui.alpha(0x40, c.background()));
			}
			// depth: a lilac aurora drifting behind the entries, and a soft light along the rail's inner side
			aurora(g, -40, 0, 300, H, 1);
			if (Fx.lights()) Ui.fadeRight(g, RAIL_X + 1, 0, 70, H, Ui.alpha(0x14, c.structure()));
		} finally { Fx.restore(prev); }
	}

	@Override
	protected boolean ownEntrance() { return true; }

	@Override
	protected boolean fadesOwnBackdrop() { return true; }

	/** Set while the HUD plays this rail's exit (no hover, no narration, no sounds). */
	private boolean exiting;
	private float exitP;

	/** Closing: entries slide back toward the rail and fade, the rail retracts, the veil fades (150 ms). */
	@Override
	protected void paintExit(GuiGraphicsExtractor g, float p) {
		exiting = true;
		exitP = p;
		float prev = Fx.fade(1 - (float) Ease.outCubic(p));
		try { backdrop(g); paintRail(g); } finally { Fx.restore(prev); exiting = false; }
	}

	/** Entrance of part {@code i} (0 is the rail itself): the rail draws down first, the entries follow 32 ms apart. */
	private float part(int i) {
		if (exiting) return 1;
		return i == 0 ? reveal(0, 0, 0, 300) : reveal(Math.min(i, 10), 40, 22, 220);
	}

	@Override
	protected void paint(GuiGraphicsExtractor g) {
		// Left veil: the world stays visible on the right, the menu side is calm and dark.
		if (!backdropDrawn) backdrop(g);
		backdropDrawn = false;
		paintRail(g);
	}

	private void paintRail(GuiGraphicsExtractor g) {
		var c = Ui.colors();
		layout();
		rail(g, part(0));
		boolean travel = Fx.travel();
		if (!inWorld() && group == null) {
			float a = part(1), prev = Fx.fade(a);
			Ui.lockup(g, ICON_X - 7 + (travel ? (1 - a) * -10 : 0), 10, 14);
			Fx.restore(prev);
		}
		if (group != null) {
			float prev = Fx.fade(part(1));
			Ui.railTitle(g, group, TEXT_X, 13, RAIL_X);
			Ui.hairline(g, TEXT_X, 28, BAND_W - 16);
			Fx.restore(prev);
		}
		if (inWorld() && group == null) status(g, part(1));
		if (!exiting) hover();
		float target = rows.get(selected);
		if (diamondY < 0) diamondY = target;
		double[] s = spring(diamondY, diamondV, target, 30, dt);
		if (!exiting) { diamondY = s[0]; diamondV = s[1]; }
		if (selected != focusSeen) {
			if (focusSeen >= 0 && !exiting) Fx.sound(Fx.Sound.HOVER);
			focusSeen = selected;
			focusSince = Fx.millis();
		}
		// The selector: a backlight behind the focused entry, anchored on the thread. One light that glides from row to row
		// (it jumps with Reduced motion) and eases in once the rail has drawn; the small links get their own, smaller light.
		Item cur = items.get(selected);
		float bandY = (float) diamondY;
		float slide = exiting && travel ? -12 * (float) Ease.inCubic(exitP) : 0;
		float mainLight = anim("mainLight", cur.kind() != Kind.SMALL ? 1 : 0, 200, false) * (exiting ? 1 : reveal(0, 140, 0, 260));
		Ui.backlight(g, RAIL_X + 0.5f, bandY, BAND_W + 20, 22, mainLight * part(1 + selected));
		if (rowEnd.length < items.size()) rowEnd = new float[items.size()];
		for (int i = 0; i < items.size(); i++) {
			Item it = items.get(i);
			Ui.Rect b = boxes.get(i);
			boolean on = i == selected;
			float cy = rows.get(i);
			float in = part(1 + i);
			float prev = Fx.fade(in);
			float dx = (travel ? (1 - in) * -14 : 0) + slide;
			if (it.kind() == Kind.END && i > 0) // a restrained separator before leaving the world
				Ui.fadeRight(g, RAIL_X + 4 + dx, cy - 14.5f, 150, Ui.highContrast() ? 1 : 0.6f, Ui.separator());
			// hierarchy (audit #36): inactive entries at 82%, the focused one white over 140 ms
			float lit = anim("lit" + i, on ? 1 : 0, 140, true);
			if (it.kind() != Kind.SMALL) {
				float x = TEXT_X + dx;
				int col = !it.enabled() ? Ui.faint() : Ui.alpha(0.82f + 0.18f * lit, 0xFFFFFF);
				if (it.label().equals("Mod list")) col = Ui.WHITE;
				float k = it.kind() == Kind.END ? Ui.H1 : MAIN_K;
				Ui.glyph(g, iconFor(it.label()), ICON_X - ICON / 2 + dx, cy - 0.4f, ICON, lit, it.enabled());
				float w = Ui.text(g, it.label(), x, cy - 6.2f * k / Ui.H1, k, col, Ui.TITLE);
				String hint = it.hint().get();
				float end = x + w;
				if ("Esc".equals(hint)) end = Ui.keycap(g, x + w + 6, cy - 3.4f, hint, null) - 3; // a key, as everywhere else
				else if (group != null && hint != null) end = x + w + 6 + Ui.chip(g, hint, x + w + 6, cy, Math.max(32, W - x - w - 16), false);
				else if (hint != null) end = x + w + 6 + Ui.text(g, hint, x + w + 6, cy - 3.0f, Ui.BODY, it.label().equals("Pulse") && Pulse.hasNew() ? Ui.link() : it.label().equals("Mod list") ? Ui.faint() : Ui.dim(), Ui.STRONG);
				rowEnd[i] = end;
			} else {
				int col = !it.enabled() ? Ui.faint() : Ui.alpha(0.82f + 0.18f * lit, 0xFFFFFF);
				float sl = anim("small" + i, on ? 1 : 0, 180, false);
				Ui.backlight(g, b.x() + 2 + dx, cy, b.w() + 10, 15, sl);
				Ui.glyph(g, iconFor(it.label()), b.x() + 2 + dx, cy - 0.2f, SMALL_ICON, lit, it.enabled());
				Ui.text(g, it.label(), b.x() + 2 + SMALL_TEXT + dx, cy - 4f, Ui.BODY, col, Ui.STRONG);
				rowEnd[i] = b.x() + b.w();
			}
			Fx.restore(prev);
		}
		// The focused entry, explained after 350 ms (audit #36), under the last entry.
		String about = ABOUT.get(items.get(selected).label());
		long held = Fx.millis() - focusSince;
		if (about != null && held >= Ui.TOOLTIP_DELAY_MS && !rows.isEmpty() && !exiting) {
			float a = Math.min(1, (held - Ui.TOOLTIP_DELAY_MS) / 160f);
			// beside the focused row, 12 gu after its text, its node level with the row (it pointed at the sky)
			float fx = rowEnd[selected] + 12 + (Fx.travel() ? (1 - a) * 3 : 0);
			float prevA = Fx.fade(a);
			Ui.tooltipBeside(g, about, fx, rows.get(selected), 170, 1f, W);
			Fx.restore(prevA);
		}
		if (!exiting) narrateFocus(items.get(selected).label() + (items.get(selected).hint().get() == null ? "" : ", " + items.get(selected).hint().get()));
		if (NoctenState.lastError() != null) {
			Ui.protect(g, TEXT_X, H - 30, Ui.width(NoctenState.lastError(), Ui.STRONG, Ui.SMALL), 7);
			Ui.text(g, NoctenState.lastError(), TEXT_X, H - 30, Ui.SMALL, Ui.dangerText(), Ui.STRONG);
		}
	}

	/** Main entries in the rail: a little larger than body titles, so the menu reads at a glance. */
	private static final float MAIN_K = Ui.ENTRY;

	/**
	 * A quiet line of world status above the entries: the day and time, the weather and how long this session has run.
	 * Character without clutter: the theme and profile are already on their entries.
	 */
	private void status(GuiGraphicsExtractor g, float a) {
		var mc = Minecraft.getInstance();
		if (mc.level == null) return;
		long t = mc.level.getOverworldClockTime();
		long day = t / 24000 + 1, tod = Math.floorMod(t, 24000L);
		int hh = (int) ((tod / 1000 + 6) % 24), mm = (int) (tod % 1000 * 60 / 1000);
		String weather = mc.level.isThundering() ? "Storm" : mc.level.isRaining() ? "Rain" : "Clear";
		long mins = Math.max(0, (System.currentTimeMillis() - NoctenState.sessionStart()) / 60000);
		String session = NoctenState.sessionStart() <= 0 ? null : mins < 1 ? "Just started" : mins < 60 ? mins + " min" : (mins / 60) + " h " + (mins % 60) + " min";
		String line = "Day " + day + "  ·  " + String.format(java.util.Locale.ROOT, "%02d:%02d", hh, mm) + "  ·  " + weather
			+ (session == null ? "" : "  ·  " + session);
		float prev = Fx.fade(a * 0.95f);
		Ui.diamond(g, ICON_X, 16.2f, 4.5f, Ui.solid(Ui.colors().structure()));
		Ui.text(g, line, TEXT_X, 12.6f, Ui.SMALL, Ui.dim(), Ui.STRONG);
		Fx.restore(prev);
	}

	/** Row centres and hit boxes, top to bottom, as in ui/02 (main rows a little taller for the larger type). */
	private void layout() {
		boxes.clear();
		rows.clear();
		float y = 40;
		Kind prev = null;
		boolean first = true;
		// the small links stand in a fixed grid of two columns (they wrapped 3 / 1 / 2), the second column after the
		// widest link of the first
		float start = ICON_X - SMALL_ICON / 2, col = 0;
		int k = 0;
		for (Item it : items) if (it.kind() == Kind.SMALL && k++ % 2 == 0) col = Math.max(col, SMALL_TEXT + Ui.width(it.label(), Ui.STRONG, Ui.BODY) + 4);
		k = 0;
		for (Item it : items) {
			if (it.kind() == Kind.SMALL) {
				float w = SMALL_TEXT + Ui.width(it.label(), Ui.STRONG, Ui.BODY) + 4;
				if (prev != Kind.SMALL) { y += 24.5f; k = 0; }
				else if (k % 2 == 0) y += 15;
				float x = start + (k % 2 == 0 ? 0 : col + 10);
				boxes.add(new Ui.Rect(x - 2, y - 7, w, 14));
				k++;
			} else {
				if (!first) y += prev == null ? 0 : prev == Kind.SMALL ? 25.5f : (items.indexOf(it) == 1 ? 26.5f : 20.5f);
				boxes.add(new Ui.Rect(RAIL_X, y - 10, BAND_W, 20));
			}
			rows.add(y);
			prev = it.kind();
			first = false;
		}
	}

	/**
	 * The thread: down the left edge, a quarter bend, then along the bottom into the hotbar thread. It draws itself
	 * from the top on entrance ({@code reveal} 0..1), glows softly, and a slow light travels down it.
	 */
	private void rail(GuiGraphicsExtractor g, float reveal) {
		var c = Ui.colors();
		int line = Ui.alpha(0xD8, Ui.thread()), under = Ui.alpha(Ui.light() ? 0x18 : 0x50, c.shadow());
		float bottom = 348, r = 15, x0 = RAIL_X;
		boolean travel = Fx.travel();
		float drawn = travel ? reveal : 1;
		float prevA = Fx.fade(travel ? 1 : reveal);
		float vlen = (bottom - r) * Math.min(1, drawn / 0.75f);
		if (exiting && travel) vlen *= 1 - (float) Ease.inCubic(exitP) * 0.7f;
		if (Fx.lights()) Fx.glowLine(g, x0 + 0.5f, 0, x0 + 0.5f, vlen, 7, Ui.alpha(0.20f, c.structure()));
		Ui.rect(g, x0 - 0.7f, 0, 2.4f, vlen, under);
		Ui.rect(g, x0, 0, 1, vlen, line);
		// a slow light travelling down the rail every 6 s
		if (travel && Fx.lights() && drawn >= 1 && !exiting) {
			long ph = Math.floorMod(Fx.millis() - 600, 6000L);
			if (ph < 2600) {
				float t = (float) Ease.inOutSine(ph / 2600.0), ly = -30 + (bottom - r + 30) * t;
				float fade = Math.min(1, Math.min((ly + 30) / 60, (bottom - r - ly) / 60));
				Fx.streak(g, x0 + 0.5f, ly - 26, x0 + 0.5f, ly + 26, 5, Ui.alpha(0.55f * fade, c.selection()));
				Fx.streak(g, x0 + 0.5f, ly - 8, x0 + 0.5f, ly + 8, 2, Ui.alpha(0.8f * fade, Ui.fg()));
			}
		}
		if (drawn < 0.75f || (exiting && travel && exitP > 0.05f)) { Fx.restore(prevA); return; }
		float rest = travel ? (drawn - 0.75f) / 0.25f : 1;
		// The bend as rotated strokes (audit #13), not 1-gu steps.
		int n = 16;
		float[] bx = BX, by = BY;
		for (int i = 0; i <= n; i++) {
			double a = Math.PI / 2 * i / n;
			bx[i] = (float) (x0 + 0.5f + r - r * Math.cos(a));
			by[i] = (float) (bottom - r + r * Math.sin(a) + 0.5f);
		}
		for (int i = 1; i <= n; i++) Ui.line(g, bx[i - 1], by[i - 1], bx[i], by[i], 2.4f, under);
		for (int i = 1; i <= n; i++) Ui.line(g, bx[i - 1], by[i - 1], bx[i], by[i], 1f, line);
		// Along the bottom, then ease up into the hotbar thread where it is already clearly drawn (x = -110 gu).
		var lay = NoctenHud.layout(360, W, NoctenState.settings().active()); // the hotbar's own spacing
		float jx = (float) (-110 * lay.scale()), cx = W / 2f, join = cx + jx, ease = 50;
		float target = (float) lay.base(jx);
		boolean world = inWorld();
		float stop = world ? join : join + 30;
		stop = x0 + r + 0.5f + (stop - x0 - r - 0.5f) * (float) Ease.outCubic(rest);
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
		Fx.restore(prevA);
	}

	private static final float[] BX = new float[17], BY = new float[17];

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
				Fx.sound(Fx.Sound.CLICK);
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
				focusSeen = i;
				Fx.sound(Fx.Sound.CLICK);
				items.get(i).run().run();
				return true;
			}
		}
		return false;
	}

	@Override
	public void onClose() {
		if (group != null) { Fx.sound(Fx.Sound.BACK); HudBridge.show(Minecraft.getInstance(), parent); return; }
		if (vanilla != null) {
			Fx.sound(Fx.Sound.BACK);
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
