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
 * The Nocten menu as a left rail (spec 6.1): a vertical thread at x = 23 u that bends into the hotbar thread, a quiet
 * status line, Back to game, then the nine modules in four groups (Nexus and Waypoints; Theme, HUD Studio and Prism;
 * Settings and Shift; Pulse and Echo), each with its live value in a right-aligned column. The blur covers only the rail
 * side; the world turns sharp again towards the right (SharpWorld).
 *
 * <p>The pause rail (Esc in game) and the hub (the Nocten key, the title screen) list the same modules in the same order;
 * outside a world the world's modules stay in place, unavailable, and say why. Nexus leaves the menu (the small arrow);
 * Shift is a state, not a place: its modes sit on its row, Enter and Left / Right step them and a click picks one.
 * In game the rail keeps every vanilla pause action: Options, Advancements, Statistics and World options in a small
 * grid, Social and Other mods (which open the same rail with the remaining vanilla and modded buttons, Open to LAN,
 * Friends, reporting, server links, custom server dialogs, Mod Menu's list), then Save and quit or Disconnect. They are
 * pressed on our behalf, so vanilla behaviour (pausing, confirmations) is unchanged.
 */
public final class HubScreen extends Canvas {
	/** The rail leaves the right of the screen to the world: the HUD's top widgets stay. */
	@Override
	boolean hudChrome() { return true; }

	private enum Kind { MAIN, SMALL, END }
	/** {@code group}: the first entry of a group (6 u above it). {@code why}: what a disabled entry needs. */
	private record Item(String label, Supplier<String> hint, Kind kind, Runnable run, boolean enabled, boolean group, String why) {
		Item(String label, Supplier<String> hint, Kind kind, Runnable run, boolean enabled) { this(label, hint, kind, run, enabled, false, null); }
	}

	/**
	 * The compact rail, in menu units (MenuSpace): the thread at x = 23, the icon column centred at {@link #ICON_X}, the
	 * entries' text at {@link #TEXT_X} and their values right-aligned in the caption size at the end of a
	 * {@link #BAND_W}-u band. Labels are the body size (8 u), rows {@link #ROW} u apart with a {@link #GROUP}-u gap
	 * between module groups.
	 */
	private static final float RAIL_X = 23, ICON_X = 33, TEXT_X = 42, BAND_W = 172, ICON = 9, SMALL_ICON = 8, SMALL_TEXT = 12;
	/** Type (spec 2.2): Back to game, the main entries, their values, the small links. */
	private static final float BACK_K = 0.88f, MAIN_K = Ui.TEXT_BODY, HINT_K = Ui.CAPTION, SMALL_K = 0.76f;
	/** Row pitch of the main entries and of the link grid, the 6-u gap between module groups, and the gaps around them. */
	private static final float ROW = 13, SMALL_ROW = 11.5f, GROUP = 6, FIRST_Y = 33, AFTER_BACK = 17, BEFORE_GRID = 15, BEFORE_END = 16;
	/** Animation keys per row, made once (a key built per row per frame was garbage for nothing). */
	private static final String[] LIT = new String[64], SMALL_LIT = new String[64];
	static { for (int i = 0; i < LIT.length; i++) { LIT[i] = "lit" + i; SMALL_LIT[i] = "small" + i; } }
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
	/** Each entry's value this frame (read once per frame, for the row and for narration). */
	private String[] hints = new String[32];
	private int selected;
	private double diamondY = -1;
	private float bandFrom;
	/** When the focused entry last changed (descriptions appear after 350 ms, audit #36). */
	private long focusSince;
	private int focusSeen = -1;
	/** What an unfamiliar entry does, shown under the rail after a short hover or focus. */
	private static final java.util.Map<String, String> ABOUT = java.util.Map.ofEntries(
		java.util.Map.entry("Nexus", "Nine commands on your hotbar. Opens over the game."),
		java.util.Map.entry("HUD Studio", "Move and hide HUD widgets on the live world."),
		java.util.Map.entry("Theme", "Colours, material, shape and type, live on your HUD."),
		java.util.Map.entry("Settings", "Hotbar, widgets, map, lore, profiles, keys and accessibility."),
		java.util.Map.entry("Pulse", "What changed in this version."),
		java.util.Map.entry("Prism", "Choose which pack supplies blocks, items and sounds."),
		java.util.Map.entry("Echo", "Your recent sessions on this computer."),
		java.util.Map.entry("Waypoints", "Places you marked in this world, and your last death."),
		java.util.Map.entry("Social", "Friends, other players, LAN and reporting."),
		java.util.Map.entry("Other mods", "The mod list and buttons other mods add."));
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
	float[] sharpWorld() { return inWorld() ? new float[] {186 * k(), 272 * k()} : null; }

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
		// The nine modules, the same in the pause rail and the hub (spec 6.1), in four groups: play, look, set up, read.
		// Outside a world the world's modules stay in their place, unavailable, and say why.
		boolean world = inWorld();
		String needsWorld = "Open a world to use this.";
		items.add(new Item("Nexus", () -> world ? null : "In a world", Kind.MAIN, () -> { HudBridge.show(mc, null); NexusController.toggle(mc); }, world, true, world ? null : needsWorld));
		items.add(new Item("Waypoints", () -> world ? waypointHint() : "In a world", Kind.MAIN, () -> open(new WaypointsScreen(this)), world, false, world ? null : needsWorld));
		items.add(new Item("Theme", () -> NoctenState.themeName(), Kind.MAIN, () -> open(new ThemeScreen(this)), true, true, null));
		items.add(new Item("HUD Studio", () -> world ? null : "In a world", Kind.MAIN, () -> open(new StudioScreen(this)), world, false, world ? null : needsWorld));
		items.add(new Item("Prism", HubScreen::prismHint, Kind.MAIN, () -> open(new PrismScreen(this)), true));
		items.add(new Item("Settings", () -> null, Kind.MAIN, () -> open(new SettingsScreen(this)), true, true, null));
		items.add(new Item("Shift", () -> null, Kind.MAIN, () -> ShiftController.step(1), true));
		items.add(new Item("Pulse", Pulse::hint, Kind.MAIN, () -> open(new PulseScreen(this)), true, true, null));
		items.add(new Item("Echo", HubScreen::echoHint, Kind.MAIN, () -> open(new EchoScreen(this)), true));
		if (vanilla == null) { selected = Math.min(selected, items.size() - 1); return; }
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
		items.add(new Item("Social", () -> null, Kind.SMALL, () -> open(new HubScreen(this, "Social", social)), !social.isEmpty(), false,
			social.isEmpty() ? "Nothing to show here in this world." : null));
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

	/** Test hook: the label of the focused entry. */
	public String selectedLabel() { return items.isEmpty() ? null : items.get(selected).label(); }

	/** Test hook: focuses the entry with this label (no effect when there is none). */
	public void select(String label) {
		for (int i = 0; i < items.size(); i++) if (items.get(i).label().equals(label)) selected = i;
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
		float in = veilIn();
		float prev = Fx.fade(exiting ? 1 : in);
		try {
			if (Ui.light()) { // Paper: a pale sheet under the rail, solid as far as the entries' hints reach, so the ink reads
				int a = Ui.highContrast() ? 0xFF : Ui.lightPalette().screenVeilA();
				Ui.rect(g, 0, 0, 204, H, Ui.alpha(a, Ui.veilColor()));
				Ui.fadeRight(g, 204, 0, 110, H, Ui.alpha(a, Ui.veilColor()));
			} else {
				int veil = Ui.mix(c.background(), c.deep(), 0.35f), a = Ui.veilAlpha();
				Ui.rect(g, 0, 0, 156, H, Ui.alpha(a, veil));
				Ui.fadeRight(g, 156, 0, 130, H, Ui.alpha(a, veil));
				Ui.fadeRight(g, 0, 0, 146, H, Ui.alpha(0x40, c.background()));
			}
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

	/** Entrance of part {@code i} (spec 3: two groups): 0 is the rail and its header, every entry arrives together 30 ms later. */
	private float part(int i) {
		if (exiting) return 1;
		return group(i == 0 ? GROUP_HEADER : GROUP_NAV);
	}

	@Override
	protected void paint(GuiGraphicsExtractor g) {
		// Left veil: the world stays visible on the right, the menu side is calm and dark.
		if (!backdropDrawn) backdrop(g);
		backdropDrawn = false;
		paintRail(g);
	}

	private void paintRail(GuiGraphicsExtractor g) {
		layout();
		rail(g, part(0));
		boolean travel = Fx.travel();
		if (!inWorld() && group == null) {
			float a = part(0), prev = Fx.fade(a);
			Ui.lockup(g, ICON_X - 7 - dev.caspel.nocten.core.MenuMotion.entranceOffset(a, !travel), 10, 14);
			Fx.restore(prev);
		}
		if (group != null) {
			float prev = Fx.fade(part(1));
			groupTitle(g, group);
			Fx.restore(prev);
		}
		if (inWorld() && group == null) status(g, part(0));
		if (!exiting) hover();
		float target = rows.get(selected);
		if (diamondY < 0) diamondY = target;
		if (selected != focusSeen) {
			if (focusSeen >= 0 && !exiting) Fx.sound(Fx.Sound.HOVER);
			focusSeen = selected;
			focusSince = Fx.millis();
			bandFrom = (float) diamondY;
		}
		// the focus fill moves to the new row in 100 ms (outCubic); at once with Reduced motion
		if (!exiting) {
			double p = travel ? Ease.outCubic(Ease.progress(Fx.millis() - focusSince, 0, dev.caspel.nocten.core.MenuMotion.FOCUS)) : 1;
			diamondY = bandFrom + (target - bandFrom) * p;
		}
		// The focused entry: the thread bar on the rail and a faint fill behind the row (spec 2.5); no light, no glow.
		Item cur = items.get(selected);
		float bandY = (float) diamondY;
		float slide = exiting && travel ? -6 * (float) Ease.inCubic(exitP) : 0;
		float mainLight = anim("mainLight", cur.kind() != Kind.SMALL ? 1 : 0, Ui.HOVER_MS, false) * part(1);
		// the fill under the pointer or after keyboard use; the bar always marks the entry Enter acts on
		boolean pointed = boxes.get(selected).hit(mx, my);
		Ui.hoverFill(g, RAIL_X + 3, bandY - (ROW + 2.6f) / 2, BAND_W - 2, ROW + 2.6f, mainLight * anim("railFill", keyboard || pointed ? 1 : 0, Ui.HOVER_MS, false) * (pressed(boxes.get(selected)) ? 1.6f : 1));
		Ui.selectBar(g, RAIL_X + 0.5f, bandY, mainLight);
		if (rowEnd.length < items.size()) { rowEnd = new float[items.size()]; hints = new String[items.size()]; }
		float valueRight = RAIL_X + BAND_W - 4;
		for (int i = 0; i < items.size(); i++) {
			Item it = items.get(i);
			Ui.Rect b = boxes.get(i);
			boolean on = i == selected;
			float cy = rows.get(i);
			float in = part(1);
			float prev = Fx.fade(in);
			float dx = -dev.caspel.nocten.core.MenuMotion.entranceOffset(in, !travel) + slide;
			String hint = hints[i] = it.hint().get();
			if (it.kind() == Kind.END && i > 0) // a restrained separator before leaving the world
				Ui.fadeRight(g, RAIL_X + 4 + dx, cy - BEFORE_END / 2 - 0.5f, BAND_W - 20, Ui.highContrast() ? 1 : 0.6f, Ui.separator());
			// hierarchy (audit #36): inactive entries at 82%, the focused one white over 140 ms
			float lit = anim(i < LIT.length ? LIT[i] : "lit" + i, on ? 1 : 0, 140, true);
			int col = !it.enabled() ? Ui.faint() : Ui.alpha(0.82f + 0.18f * lit, 0xFFFFFF);
			if (it.kind() != Kind.SMALL) {
				float x = TEXT_X + dx;
				boolean back = i == 0;
				if (it.label().equals("Mod list")) col = Ui.WHITE;
				float k = back ? BACK_K : MAIN_K;
				Ui.glyph(g, iconFor(it.label()), ICON_X - ICON / 2 + dx, cy - 0.2f, ICON, lit, it.enabled());
				// the cap line sits so the caps are centred on the row (cap height 0.7 em of the 9.5-unit face)
				Ui.text(g, it.label(), x, capTop(cy, k), k, col, Ui.TITLE);
				if ("Esc".equals(hint)) smallKey(g, valueRight + dx, cy, hint);
				else if ("Shift".equals(it.label()) && group == null) shiftControl(g, valueRight + dx, cy, lit);
				else if ("Nexus".equals(it.label()) && it.enabled()) leaves(g, valueRight + dx, cy, lit);
				else if (hint != null) {
					// the value: small and dim at the end of the band, a little brighter on the focused row; never over the label
					float room = valueRight - (x + Ui.width(it.label(), Ui.TITLE, k) + 8);
					String v = Ui.fitLabel(hint, Ui.STRONG, HINT_K, room);
					int vc = it.label().equals("Pulse") && Pulse.hasNew() ? Ui.link() : Ui.alpha(0.78f + 0.22f * lit, Ui.dim());
					Ui.textRight(g, v, valueRight + dx, capTop(cy, HINT_K), HINT_K, vc, Ui.STRONG);
				}
				if (back && group == null) Ui.hairline(g, TEXT_X + dx, cy + AFTER_BACK / 2 + 0.2f, BAND_W - TEXT_X + RAIL_X - 4);
				rowEnd[i] = RAIL_X + BAND_W;
			} else {
				float sl = anim(i < SMALL_LIT.length ? SMALL_LIT[i] : "small" + i, on && (keyboard || b.hit(mx, my)) ? 1 : 0, Ui.HOVER_MS, false);
				if (on) Ui.selectBar(g, b.x() - 2 + dx, cy, 1);
				Ui.hoverFill(g, b.x() - 1 + dx, cy - (SMALL_ROW + 1.5f) / 2, b.w() + 4, SMALL_ROW + 1.5f, sl);
				// the game's own actions are plain text links, aligned with the module labels: no icons of their own
				Ui.text(g, it.label(), b.x() + 2 + SMALL_TEXT + dx, capTop(cy, SMALL_K), SMALL_K, col, Ui.STRONG);
				rowEnd[i] = b.x() + b.w();
			}
			Fx.restore(prev);
		}
		// The focused entry, explained after 350 ms (audit #36), beside its row.
		Item focused = items.get(selected);
		String about = focused.why() != null ? focused.why() : "Shift".equals(focused.label()) ? shiftAbout() : ABOUT.get(focused.label());
		long held = Fx.millis() - focusSince;
		if (about != null && held >= Ui.TOOLTIP_DELAY_MS && !rows.isEmpty() && !exiting) {
			float a = Math.min(1, (held - Ui.TOOLTIP_DELAY_MS) / (float) dev.caspel.nocten.core.MenuMotion.TOOLTIP_FADE);
			// beside the focused row, 8 units after the band (a linear fade, no travel)
			float fx = rowEnd[selected] + 8;
			float prevA = Fx.fade(a);
			Ui.tooltipBeside(g, about, fx, rows.get(selected), 170, 1f, W);
			Fx.restore(prevA);
		}
		if (!exiting) {
			String h = hints[selected];
			if (selected != narratedSel || !java.util.Objects.equals(h, narratedHint)) { // the text is built only when it changes
				narratedSel = selected;
				narratedHint = h;
				narrateFocus(items.get(selected).label() + (h == null ? "" : ", " + h));
			}
		}
		if (NoctenState.lastError() != null) {
			Ui.protect(g, TEXT_X, H - 30, Ui.width(NoctenState.lastError(), Ui.STRONG, Ui.SMALL), 7);
			Ui.text(g, NoctenState.lastError(), TEXT_X, H - 30, Ui.SMALL, Ui.dangerText(), Ui.STRONG);
		}
	}

	/**
	 * Where to draw text of size {@code k} so its capitals are centred on {@code cy}: a Nocten face's caps start about
	 * 1.75 units under the draw position and are 6.65 units tall, so the centre is 5.05 units down (at the legible size).
	 */
	private static float capTop(float cy, float k) { return Ui.capTop(cy, k); }

	private int narratedSel = -1;
	private String narratedHint;

	/** A small key cap, right-aligned at {@code right} and centred on the row: "Esc" on Back to game. */
	private static void smallKey(GuiGraphicsExtractor g, float right, float cy, String key) {
		Ui.keycap(g, right - Ui.keycapWidth(key), capTop(cy, Ui.SMALL), key, null);
	}

	/** Hit boxes of the Shift modes this frame (Automatic, then each profile). */
	private final Ui.Rect[] shiftBoxes = new Ui.Rect[4];
	private String[] shiftNames = new String[0];
	private int shiftNamesFor = -1;

	/**
	 * Shift as the state it is (spec 6.1, audit #09): the modes as a small segmented choice at the end of the row, the
	 * mode underlined and the profile in use in ink (with Automatic, it is the one Shift chose). Enter steps, Left / Right
	 * step back and forth, a click picks a mode. It never leaves the rail.
	 */
	private void shiftControl(GuiGraphicsExtractor g, float right, float cy, float lit) {
		List<String> ids = ShiftController.profiles();
		if (shiftNamesFor != ids.size()) {
			shiftNamesFor = ids.size();
			shiftNames = new String[Math.min(4, ids.size() + 1)];
			shiftNames[0] = "Auto";
			for (int i = 1; i < shiftNames.length; i++) { String n = SettingsScreen.cap(ids.get(i - 1)); shiftNames[i] = "Exploration".equals(n) ? "Explore" : n; }
		}
		int mode = ShiftController.mode(), active = 1 + ids.indexOf(NoctenState.settings().activeProfile());
		float k = HINT_K, gap = 7, w = -gap;
		for (String n : shiftNames) w += Ui.width(n, Ui.STRONG, k) + gap;
		float x = right - w, ty = capTop(cy, k), base = cy + 4.2f;
		for (int i = 0; i < shiftNames.length; i++) {
			float tw = Ui.width(shiftNames[i], Ui.STRONG, k);
			boolean on = i == mode || i == active;
			Ui.Rect b = new Ui.Rect(x - 3, cy - 6, tw + 6, 12);
			shiftBoxes[i] = exiting ? null : b;
			if (!exiting && b.hit(mx, my)) Ui.hoverFill(g, b.x(), b.y(), b.w(), b.h(), 1);
			Ui.text(g, shiftNames[i], x, ty, k, on ? Ui.alpha(0.86f + 0.14f * lit, Ui.ink()) : Ui.dim(), Ui.STRONG);
			if (i == mode) Ui.underline(g, x, base, tw, 1);
			x += tw + gap;
		}
		for (int i = shiftNames.length; i < shiftBoxes.length; i++) shiftBoxes[i] = null;
	}

	/** What Shift is doing, for its description. */
	private static String shiftAbout() {
		String now = SettingsScreen.cap(NoctenState.settings().activeProfile());
		return ShiftController.manual() ? now + " is kept until you change it." : "Automatic follows the fight. Now: " + now + ".";
	}

	/** The mark of an entry that leaves the menu (Nexus opens over the game): a small arrow out to the upper right. */
	private static void leaves(GuiGraphicsExtractor g, float right, float cy, float lit) {
		int col = Ui.alpha(0.7f + 0.3f * lit, Ui.dim());
		float s = 4.2f, x0 = right - s - 1, y0 = cy + s / 2, x1 = right - 1, y1 = cy - s / 2;
		Ui.line(g, x0, y0, x1, y1, 0.9f, col);
		Ui.line(g, x1 - 2.6f, y1, x1, y1, 0.9f, col);
		Ui.line(g, x1, y1, x1, y1 + 2.6f, 0.9f, col);
	}

	/** Social / Other mods: the group's name on the thread, small, with a hairline under it. */
	private static void groupTitle(GuiGraphicsExtractor g, String title) {
		float cy = 17;
		Ui.diamond(g, RAIL_X, cy, 8, Ui.solid(Ui.glassFill()));
		Ui.diamondRing(g, RAIL_X, cy, 8, Ui.focusColor());
		Ui.diamond(g, RAIL_X, cy, 3.4f, Ui.link());
		Ui.text(g, title, TEXT_X, capTop(cy, 1f), 1f, Ui.ink(), Ui.TITLE);
		Ui.hairline(g, TEXT_X, 26, BAND_W - TEXT_X + RAIL_X - 4);
	}

	/**
	 * A quiet line of world status above the entries: the day and time, the weather and how long this session has run.
	 * Character without clutter: the theme and profile are already on their entries. The text is rebuilt only when one
	 * of its parts changes (it used a String.format every frame).
	 */
	private void status(GuiGraphicsExtractor g, float a) {
		var mc = Minecraft.getInstance();
		if (mc.level == null) return;
		long t = mc.level.getOverworldClockTime();
		long day = t / 24000 + 1, tod = Math.floorMod(t, 24000L);
		int hh = (int) ((tod / 1000 + 6) % 24), mm = (int) (tod % 1000 * 60 / 1000);
		int weather = mc.level.isThundering() ? 2 : mc.level.isRaining() ? 1 : 0;
		long mins = NoctenState.sessionStart() <= 0 ? -1 : Math.max(0, (System.currentTimeMillis() - NoctenState.sessionStart()) / 60000);
		long key = ((day * 1440 + hh * 60 + mm) * 4 + weather) * 100_000 + (mins + 1);
		if (key != statusKey || statusLine == null) {
			statusKey = key;
			String session = mins < 0 ? null : mins < 1 ? "Just started" : mins < 60 ? mins + " min" : (mins / 60) + " h " + (mins % 60) + " min";
			statusLine = "Day " + day + "  ·  " + (hh < 10 ? "0" : "") + hh + ":" + (mm < 10 ? "0" : "") + mm + "  ·  "
				+ (weather == 2 ? "Storm" : weather == 1 ? "Rain" : "Clear") + (session == null ? "" : "  ·  " + session);
		}
		float prev = Fx.fade(a * 0.95f);
		Ui.text(g, statusLine, TEXT_X, capTop(15.2f, 0.74f), 0.74f, Ui.dim(), Ui.STRONG);
		Fx.restore(prev);
	}

	private long statusKey = Long.MIN_VALUE;
	private String statusLine;

	/** Row centres and hit boxes, top to bottom: Back to game, the main entries, the link grid, then Save and quit. */
	private void layout() {
		boxes.clear();
		rows.clear();
		float y = group != null ? 40 : FIRST_Y;
		Kind prev = null;
		// the small links stand in a fixed grid of two columns, the second column after the widest link of the first
		float start = ICON_X - SMALL_ICON / 2, col = 0;
		int k = 0;
		for (Item it : items) if (it.kind() == Kind.SMALL && k++ % 2 == 0) col = Math.max(col, SMALL_TEXT + Ui.width(it.label(), Ui.STRONG, SMALL_K) + 4);
		k = 0;
		for (int i = 0; i < items.size(); i++) {
			Item it = items.get(i);
			if (it.kind() == Kind.SMALL) {
				float w = SMALL_TEXT + Ui.width(it.label(), Ui.STRONG, SMALL_K) + 4;
				if (prev != Kind.SMALL) { y += BEFORE_GRID; k = 0; }
				else if (k % 2 == 0) y += SMALL_ROW;
				float x = start + (k % 2 == 0 ? 0 : col + 8 - (SMALL_TEXT - 4));
				boxes.add(new Ui.Rect(x - 2, y - SMALL_ROW / 2, w, SMALL_ROW));
				k++;
			} else {
				if (i > 0) y += prev == Kind.SMALL ? BEFORE_END : i == 1 && group == null ? AFTER_BACK : it.kind() == Kind.END ? BEFORE_END : ROW + (it.group() ? GROUP : 0);
				boxes.add(new Ui.Rect(RAIL_X, y - ROW / 2, BAND_W, ROW));
			}
			rows.add(y);
			prev = it.kind();
		}
	}

	/**
	 * The thread: down the left edge, a quarter bend, then along the bottom into the hotbar thread. It draws itself
	 * from the top on entrance ({@code reveal} 0..1), glows softly, and a slow light travels down it.
	 */
	private void rail(GuiGraphicsExtractor g, float reveal) {
		var c = Ui.colors();
		// Paper (audit #38): the thread in the theme's deep brown at full strength with a pale halo, so it holds over a bright world
		boolean paper = Ui.light();
		int line = paper ? Ui.solid(Ui.accent()) : Ui.alpha(0xD8, Ui.thread()), under = paper ? Ui.alpha(0x90, Ui.lightPalette().card()) : Ui.alpha(0x50, c.shadow());
		float lw = paper ? 1.3f : 1f;
		// the rail bends into the hotbar thread, which the HUD draws in its own units: meet it where the HUD puts it
		float bottom = H - MenuSpace.fromHud(12), r = 15, x0 = RAIL_X;
		boolean travel = Fx.travel();
		float drawn = travel ? reveal : 1;
		float prevA = Fx.fade(travel ? 1 : reveal);
		float vlen = (bottom - r) * Math.min(1, drawn / 0.75f);
		if (exiting && travel) vlen *= 1 - (float) Ease.inCubic(exitP) * 0.7f;
		Ui.rect(g, x0 - 0.7f, 0, 2.4f, vlen, under);
		Ui.rect(g, x0, 0, lw, vlen, line);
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
		for (int i = 1; i <= n; i++) Ui.line(g, bx[i - 1], by[i - 1], bx[i], by[i], lw, line);
		// Along the bottom, then ease up into the hotbar thread where it is already clearly drawn (x = -110 gu).
		var lay = NoctenHud.layout(360, MenuSpace.toHud(W), NoctenState.settings().active()); // the hotbar's own spacing, in HUD gu
		float jx = (float) (-110 * lay.scale()), cx = W / 2f, join = cx + MenuSpace.fromHud(jx), ease = 50;
		float target = H - MenuSpace.fromHud(360 - lay.base(jx));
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
				Ui.line(g, px, py, xx, y, 2.4f, Ui.alpha(((under >>> 24) / 255f) * fade, under));
				Ui.line(g, px, py, xx, y, lw, Ui.alpha(((line >>> 24) / 255f) * fade, line));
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
		for (int i = 0; i < boxes.size(); i++) if ((items.get(i).enabled() || items.get(i).why() != null) && boxes.get(i).hit(mx, my)) { selected = i; return; }
	}

	/**
	 * Up / Down. In the two-column grid of small links they walk the column (Options, Statistics, Social), as the eye
	 * reads it, and leave the grid from its top or bottom row; everywhere else they walk the list. Tab keeps the
	 * list order.
	 */
	private void vertical(int d) {
		if (items.get(selected).kind() != Kind.SMALL) {
			// entering the grid from below lands in its left column, at the bottom row
			int before = selected;
			move(d);
			if (d < 0 && items.get(selected).kind() == Kind.SMALL && items.get(before).kind() != Kind.SMALL) {
				int first = firstSmall(), k = selected - first;
				if (k % 2 == 1 && items.get(selected - 1).enabled()) selected--;
			}
			return;
		}
		int first = firstSmall(), k = selected - first;
		for (int t = k + 2 * d; ; t += 2 * d) {
			int i = first + t;
			if (t < 0 || i >= items.size() || items.get(i).kind() != Kind.SMALL) break;
			if (items.get(i).enabled()) { selected = i; return; }
		}
		// out of the grid: the entry before its first link, or after its last
		selected = d < 0 ? first : lastSmall();
		move(d);
	}

	private int firstSmall() {
		for (int i = 0; i < items.size(); i++) if (items.get(i).kind() == Kind.SMALL) return i;
		return selected;
	}

	private int lastSmall() {
		int last = selected;
		for (int i = 0; i < items.size(); i++) if (items.get(i).kind() == Kind.SMALL) last = i;
		return last;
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
			case 265 -> vertical(-1);
			case 264 -> vertical(1);
			case 258 -> move(shift(mods) ? -1 : 1);
			case 263, 262 -> {
				Item it = items.get(selected);
				if (it.kind() == Kind.SMALL) move(key == 262 ? 1 : -1);
				else if ("Shift".equals(it.label()) && group == null) { ShiftController.step(key == 262 ? 1 : -1); Fx.sound(Fx.Sound.CLICK); }
			}
			default -> {
				if (!activate(key)) return false;
				if (!items.get(selected).enabled()) { Fx.sound(Fx.Sound.OFF); return true; }
				Fx.sound(Fx.Sound.CLICK);
				items.get(selected).run().run();
			}
		}
		return true;
	}

	@Override
	protected boolean click(double x, double y, int button) {
		if (button != LEFT) return false;
		for (int i = 0; i < shiftBoxes.length; i++) if (shiftBoxes[i] != null && shiftBoxes[i].hit(x, y)) { // a Shift mode, picked directly
			List<String> ids = ShiftController.profiles();
			ShiftController.keep(i == 0 ? null : ids.get(Math.min(i, ids.size()) - 1));
			Fx.sound(Fx.Sound.CLICK);
			return true;
		}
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
