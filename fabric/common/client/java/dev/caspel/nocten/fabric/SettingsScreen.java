package dev.caspel.nocten.fabric;

import com.mojang.blaze3d.platform.InputConstants;
import dev.caspel.nocten.core.Ease;
import dev.caspel.nocten.core.HotbarLayout;
import dev.caspel.nocten.core.LoreModel;
import dev.caspel.nocten.core.MapOptions;
import dev.caspel.nocten.core.MenuMetrics;
import dev.caspel.nocten.core.MenuMotion;
import dev.caspel.nocten.core.Settings;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;
import java.util.function.UnaryOperator;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

/**
 * Settings (docs/design/menus.md, spec 5 and 6.2): eight categories of four to nine rows, two subviews (Server profiles,
 * Nexus commands), one search across all of them, on one content-sized glass surface.
 *
 * <p><b>Registry.</b> Every row is declared once in {@link #register()} with a stable id, its category, label, one-sentence
 * help, search words, kind, scope and default; the list, search, the help column, the changed markers, reset, undo and
 * narration all read that one declaration. Values are whole numbers (a switch 0 / 1, a choice its index, a slider its
 * step), so one path applies, compares, resets and undoes every row.
 *
 * <p><b>Scope.</b> Profile rows follow "Editing" (All profiles or one profile; a value that differs between profiles is
 * shown as Mixed and its values are listed in the help); player rows (core Settings.GLOBAL) and this computer's
 * preferences apply to every profile whatever "Editing" says, and say so when a single profile is being edited.
 *
 * <p><b>Editing contract.</b> A change applies at once with a 6-s Undo toast (Ctrl+Z, Ctrl+Y redoes); a slider is one
 * step per drag, written on release or 300 ms after the last key; a changed row carries a diamond in its gutter, and
 * Delete or Reset (in the help) puts back its default; Reset n changes resets the page; Forget seen items and Restore
 * default order are undoable too.
 *
 * <p><b>Keys.</b> Tab / Shift+Tab: search, Editing, categories, rows, footer; arrows inside; Enter or Space acts; typing or
 * Ctrl+F searches; Esc closes a popover, stops listening, clears the search, leaves a subview, then leaves Settings.
 */
public final class SettingsScreen extends Canvas {
	private enum Kind { TOGGLE, SLIDER, CHOICE, DROPDOWN, LINK, ACTION, KEY, INFO }

	/** PROFILE follows Editing; PLAYER is a profile field shared by every profile (Settings.GLOBAL); COMPUTER is ClientPrefs; NONE has no value. */
	private enum Scope { PROFILE, PLAYER, COMPUTER, NONE }

	/** Pages: the eight categories, then the two subviews. */
	private static final String[] PAGES = {"Hotbar", "Widgets", "Screens", "Map", "Item lore", "Profiles", "Keys", "Accessibility",
		"Server profiles", "Nexus commands"};
	private static final String[] PAGE_ICONS = {"hud", "shape", "material", "map", "item_lore", "shift", "keys", "access", "server", "nexus"};
	private static final int CATS = 8, SERVERS = 8, NEXUS = 9;
	private static final int[] PARENT = {-1, -1, -1, -1, -1, -1, -1, -1, 5, 6};
	/** Focus zones, in Tab order. */
	private static final int SEARCH = 0, SCOPE = 1, CATEGORIES = 2, ROWS = 3, BACK = 4, ZONES = 5;
	/** Row heights (spec 2.1): a standard row, a row with a caption line. */
	private static final float ROW = 18, ROW2 = 24, NAV_ROW = 16, NAV_W = 100, HELP_LEAD = 9, P = 12;

	/** One row of the registry. */
	private static final class Row {
		final String id, label, help;
		final int page;
		final Kind kind;
		final Scope scope;
		String keywords = "", crumb, hay, lower, animKey;
		String[] opts, icons, steps;
		ToIntFunction<Settings.Profile> get;
		BiFunction<Settings.Profile, Integer, Settings.Profile> put;
		/** Each profile back to its own default, when that is more than one field (Display time). */
		BiFunction<String, Settings.Profile, Settings.Profile> reset;
		IntSupplier cget;
		IntConsumer cput;
		int cdef;
		Runnable act;
		Supplier<String> value, note, why;
		BooleanSupplier enabled = () -> true;
		KeyMapping key;
		boolean searchOnly, danger;
		String address;
		/** The subview a link row opens, or -1. */
		int linkTo = -1;
		/** Its place in the registry (the marks cache). */
		int idx;

		Row(String id, int page, Kind kind, Scope scope, String label, String help) {
			this.id = id; this.page = page; this.kind = kind; this.scope = scope; this.label = label; this.help = help;
			this.animKey = "row:" + id;
		}

		Row words(String w) { keywords = keywords.isEmpty() ? w : keywords + " " + w; return this; }
		Row opts(String... o) { opts = o; return this; }
		Row steps(String[] s) { steps = s; return this; }
		Row when(BooleanSupplier on, Supplier<String> reason) { enabled = on; why = reason; return this; }
		Row note(Supplier<String> n) { note = n; return this; }
	}

	private final List<Row> all = new ArrayList<>();
	/** Rows of the page or the search results, in display order. */
	private List<Row> shown = List.of();
	/** Search results: where the query matched in each label (start, end), or -1. */
	private int[] hitFrom = new int[0], hitTo = new int[0];
	private final int[] hitsPerCat = new int[CATS];

	/** Profile the changes apply to; null means every profile. */
	private static String target;
	private int cat, sub = -1, subFrom;
	private int selected, zone = ROWS, hot = -1;
	/** The row whose help is open under it (medium and narrow windows): set by the keyboard or a click, never by hover. */
	private int open = -1;
	private boolean revealFocus = true;
	private String query = "", emptyTitle = "";
	private String[] suggestions = new String[0];
	private int caret;
	private boolean selectAll;
	private int dragging = -1;
	private Row listening;
	private double lastMx = -1, lastMy = -1;
	private final Deque<Runnable[]> undo = new ArrayDeque<>(), redo = new ArrayDeque<>();
	private Settings dragStart;
	private Row dragRow;
	private long liveAt;
	private int footFocus;
	private String placeholder;

	public SettingsScreen() { this(null); }

	public SettingsScreen(Screen parent) {
		super("Nocten settings", parent);
		register();
		for (int i = 0; i < all.size(); i++) all.get(i).idx = i;
		for (Row r : all) {
			r.crumb = r.crumb != null ? r.crumb : r.page >= CATS ? PAGES[PARENT[r.page]] + " › " + PAGES[r.page] : PAGES[r.page];
			r.lower = r.label.toLowerCase(Locale.ROOT);
			r.hay = (r.label + " " + r.keywords + " " + r.crumb + " " + r.help).toLowerCase(Locale.ROOT);
		}
		placeholder = "Search " + searchable() + " settings";
		refresh();
	}

	// ---- the registry ----

	private static final String[] ON_OFF = {"Off", "On"};

	private void register() {
		String[] skins = Arrays.stream(Settings.Skin.values()).map(v -> v.label).toArray(String[]::new);
		// Hotbar
		add(prof("hud.size", 0, Kind.CHOICE, "HUD size", "Auto fits the HUD to your window; 2×, 3× and 4× fix its pixel size.",
			p -> Math.max(0, p.features().size() - 1), (p, i) -> feat(p, f -> f.withSize(i == 0 ? 0 : i + 1))).opts("Auto", "2×", "3×", "4×")
			.words("scale gui bigger smaller zoom size hotbar"));
		add(prof("hotbar.curve", 0, Kind.SLIDER, "Hotbar curve", "Adjust how far the hotbar bends, from a straight line to a deep arc.",
			p -> (int) Math.round(p.curvature() * 10), (p, i) -> p.withCurvature(i / 10.0)).steps(labels(17, i -> i * 10 + "%"))
			.words("arc bend straight flat curvature hotbar"));
		add(prof("hotbar.spacing", 0, Kind.CHOICE, "Slot spacing", "Choose how much room sits between slots; narrow windows close it up.",
			p -> p.features().spacing().ordinal(), (p, i) -> feat(p, f -> f.withSpacing(HotbarLayout.Spacing.values()[i])))
			.opts(Arrays.stream(HotbarLayout.Spacing.values()).map(v -> v.label).toArray(String[]::new))
			.words("gap gaps space room slots distance wide wider compact comfortable airy spread padding hotbar spacing"));
		add(featToggle("hotbar.highlight", 0, "Highlight selected slot", "Give the selected slot a thicker outline and a filled centre.",
			Settings.Features::strongSelection, Settings.Features::withStrongSelection).words("strong selection bold ring active slot hotbar"));
		add(featToggle("hotbar.worldColours", 0, "Match world colours", "Adjust the HUD tint with the weather, time of day and dimension.",
			Settings.Features::followWorld, Settings.Features::withFollowWorld)
			.words("follow the world time day night weather rain dimension nether end accent tint colour color"));
		// Widgets
		add(featToggle("widgets.compass", 1, "Compass", "Show your heading and coordinates at the top; it hides while you fight.",
			Settings.Features::compass, Settings.Features::withCompass).words("coords coordinates xyz direction heading north"));
		add(prof("widgets.clock", 1, Kind.CHOICE, "Clock", "Show the world's time and day, or your computer's time, beside the compass.",
			p -> p.features().clock().ordinal(), (p, i) -> feat(p, f -> f.withClock(Settings.Clock.values()[i])))
			.opts(Arrays.stream(Settings.Clock.values()).map(v -> v.label).toArray(String[]::new))
			.words("time day night hour sun moon bed sleep days counter"));
		add(prof("widgets.clockFormat", 1, Kind.CHOICE, "Clock format", "Show times as 07:30 or as 7:30 AM.",
			p -> p.features().clock12h() ? 1 : 0, (p, i) -> feat(p, f -> f.withClock12h(i == 1))).opts("24-hour", "12-hour")
			.when(() -> p().features().clock() != Settings.Clock.OFF, () -> "Turn on Clock to choose its format.")
			.words("time 12 24 hour am pm clock"));
		add(featToggle("widgets.effects", 1, "Status effects", "Show active effects with their time left in the top right.",
			Settings.Features::effects, Settings.Features::withEffects).words("potions potion effects buffs debuffs timers time left duration beacon"));
		add(featToggle("widgets.fps", 1, "FPS and ping", "Show your frame rate and, on servers, your connection delay.",
			Settings.Features::performance, Settings.Features::withPerformance).words("fps ping frames lag latency performance"));
		add(featToggle("widgets.equipment", 1, "Equipment", "Show your armour beside the hotbar when it changes or wears thin.",
			Settings.Features::equipment, Settings.Features::withEquipment).words("armor armour durability boots helmet broken wear"));
		Row layout = prof("widgets.equipmentLayout", 1, Kind.DROPDOWN, "Equipment layout", "Choose how armour and the offhand are arranged around the hotbar.",
			p -> p.features().equipmentLayout().ordinal(), (p, i) -> feat(p, f -> f.withEquipmentLayout(HotbarLayout.EquipmentLayout.values()[i])))
			.opts(Arrays.stream(HotbarLayout.EquipmentLayout.values()).map(v -> v.label).toArray(String[]::new))
			.words("armor armour offhand shield ward thread split square rail halo");
		add(layout);
		add(prof("widgets.durability", 1, Kind.CHOICE, "Held item durability", "Show how worn the item in your hand is, always or only when low.",
			p -> p.features().heldDurability().ordinal(), (p, i) -> feat(p, f -> f.withHeldDurability(Settings.HeldDurability.values()[i])))
			.opts(Arrays.stream(Settings.HeldDurability.values()).map(v -> v.label).toArray(String[]::new))
			.words("durability tool weapon pickaxe sword axe bow elytra shield damage broken break wear repair uses mending"));
		add(featToggle("widgets.damageDirection", 1, "Damage direction", "Show a short arc on the screen edge toward whatever hit you.",
			Settings.Features::damageDirection, Settings.Features::withDamageDirection).words("hit indicator attack arrow pvp combat"));
		// Screens
		add(comp("screens.inventory", 2, Kind.TOGGLE, "Inventory and containers", "Use Nocten's glass layout for inventories, chests and crafting screens.",
			() -> ClientPrefs.inventory() ? 1 : 0, v -> ClientPrefs.inventory(v == 1), 1).opts(ON_OFF)
			.words("nocten inventory crafting creative items backpack container containers slots recipe book chest barrel shulker furnace smoker blast hopper dispenser dropper grindstone brewing anvil"));
		add(new Row("screens.death", 2, Kind.CHOICE, Scope.PLAYER, "Death screen", "Choose Nocten's quiet death screen or the game's red one.")
			.opts(skins).words("death died dying die respawn game over hardcore spectate killed score"));
		last().get = p -> p.features().deathScreen().ordinal();
		last().put = (p, i) -> feat(p, f -> f.withDeathScreen(Settings.Skin.values()[i]));
		add(new Row("screens.chat", 2, Kind.CHOICE, Scope.PLAYER, "Chat style", "Choose Nocten's glass chat or the game's black bars.")
			.opts(skins).words("chat message messages input text box typing talk command commands suggestions autocomplete background bars"));
		last().get = p -> p.features().chatStyle().ordinal();
		last().put = (p, i) -> feat(p, f -> f.withChatStyle(Settings.Skin.values()[i]));
		add(prof("screens.biomeTitle", 2, Kind.CHOICE, "Biome title style", "Choose how the biome name appears when you enter a new area.",
			p -> p.features().worldEntry().ordinal(), (p, i) -> feat(p, f -> f.withWorldEntry(Settings.WorldEntry.values()[i])))
			.opts("Off", "Simple", "Full").words("world entry title biome dimension name arrival"));
		// Map
		add(mapToggle("map.minimap", "Minimap", "Show a small map of the loaded ground around you in the top right.",
			MapOptions::shown, MapOptions::withShown).words("map minimap radar location navigation"));
		add(prof("map.shape", 3, Kind.CHOICE, "Map shape", "Draw the minimap as a circle or a rounded square.",
			p -> p.features().map().square() ? 1 : 0, (p, i) -> map(p, m -> m.withSquare(i == 1))).opts("Round", "Square")
			.words("map minimap round square circle"));
		add(mapToggle("map.northUp", "Keep north up", "Keep north at the top and turn the arrow instead of the map.",
			MapOptions::northUp, MapOptions::withNorthUp).words("map minimap north rotate rotation orientation compass"));
		add(prof("map.zoom", 3, Kind.CHOICE, "Map zoom", "Choose how much ground the minimap shows; 1× shows the most.",
			p -> p.features().map().zoomIndex(), (p, i) -> map(p, m -> m.withZoom(MapOptions.ZOOMS[i]))).opts("1×", "2×", "4×")
			.words("map minimap zoom scale"));
		add(mapToggle("map.caves", "Cave view", "Show the cave around you underground instead of the surface far above.",
			MapOptions::caves, MapOptions::withCaves).words("cave caves underground mine mining tunnel map minimap"));
		add(mapToggle("map.markers", "Waypoint markers", "Show a marker over each waypoint you can see, with its distance.",
			MapOptions::worldMarkers, MapOptions::withWorldMarkers).words("world markers waypoint waypoints marker beacon navigation"));
		add(mapToggle("map.radar", "Show mobs and players", "Show nearby mobs and players as dots; some servers forbid radar.",
			MapOptions::radar, MapOptions::withRadar).words("radar mobs players entities map minimap"));
		Row wp = new Row("map.waypoints", 3, Kind.LINK, Scope.NONE, "Manage waypoints", "Rename, recolour, hide or delete the waypoints of this world.")
			.when(() -> Minecraft.getInstance().player != null, () -> "Open a world to manage its waypoints.")
			.words("waypoint waypoints list death home mark");
		wp.value = () -> Waypoints.count() == 0 ? "None yet" : Integer.toString(Waypoints.count());
		wp.act = () -> open(new WaypointsScreen(this));
		add(wp);
		// Item lore
		add(prof("lore.style", 4, Kind.DROPDOWN, "Lore style", "Choose how much of an item's description appears when you hold it.",
			p -> p.loreMode().ordinal(), (p, i) -> p.withLoreMode(LoreModel.Mode.values()[i]))
			.opts("Compact", "Expanded", "Original", "Structured", "Off").words("tooltip description item name lore"));
		Row time = prof("lore.time", 4, Kind.SLIDER, "Display time", "Choose how long item details stay visible after switching slots.",
			p -> Math.clamp((p.loreDuration().baseMs() - 400) / 100, 0, 36), (p, i) -> {
				var ld = p.loreDuration();
				int base = 400 + i * 100;
				return p.withLoreDuration(new LoreModel.DurationPolicy(base, ld.perCharacterMs(), Math.max(base, ld.maxMs())));
			}).steps(labels(37, i -> String.format(Locale.ROOT, "%.1f s", (400 + i * 100) / 1000.0))).words("lore time duration seconds long");
		time.reset = (id, p) -> p.withLoreDuration(defaults(id).loreDuration());
		add(time);
		add(prof("lore.once", 4, Kind.TOGGLE, "Show full lore once", "Show full details the first time you hold an item, then only its name.",
			p -> p.trackSeen() ? 1 : 0, (p, i) -> p.withTrackSeen(i == 1)).opts(ON_OFF).words("seen items once remember first time"));
		Row forget = new Row("lore.forget", 4, Kind.ACTION, Scope.NONE, "Forget seen items", "Show full details again for every item you have already held.")
			.when(() -> NoctenState.seenCount() > 0, () -> "No seen items yet.").words("seen items reset clear forget");
		forget.value = () -> "Forget " + Ui.num(NoctenState.seenCount());
		forget.danger = true;
		forget.act = this::forgetSeen;
		add(forget);
		// Profiles
		Row active = new Row("profiles.active", 5, Kind.INFO, Scope.NONE, "Active profile", "The profile the HUD is using right now.")
			.note(ShiftController::source).words("current profile exploration combat shift");
		active.value = () -> cap(NoctenState.settings().activeProfile());
		add(active);
		List<String> ids = ShiftController.profiles();
		String[] modes = new String[ids.size() + 1];
		modes[0] = "Automatic";
		for (int i = 0; i < ids.size(); i++) modes[i + 1] = cap(ids.get(i));
		add(comp("profiles.mode", 5, Kind.CHOICE, "Shift mode", "Let Shift pick a profile as you play, or keep one profile everywhere.",
			ShiftController::mode, v -> ShiftController.keep(v == 0 ? null : ShiftController.profiles().get(Math.min(v, ShiftController.profiles().size()) - 1)), 0)
			.opts(modes).words("shift automatic manual keep exploration combat profile"));
		add(comp("profiles.delay", 5, Kind.SLIDER, "Return delay", "How long Combat stays after the last sign of a fight.",
			ClientPrefs::returnDelay, ClientPrefs::returnDelay, ClientPrefs.DEFAULT_RETURN_DELAY).steps(labels(31, i -> i + " s"))
			.words("combat hold seconds shift fight back exploration"));
		Row servers = new Row("profiles.servers", 5, Kind.LINK, Scope.NONE, "Server profiles", "Give a saved server its own profile; it applies each time you join.")
			.words("server servers multiplayer address per server");
		servers.value = () -> serverCount == 0 ? "None saved" : serverCount == 1 ? "1 server" : serverCount + " servers";
		servers.act = () -> openSub(SERVERS);
		servers.linkTo = SERVERS;
		add(servers);
		// Keys
		keyRow("keys.menu", "Open Nocten menu", "Open the Nocten menu from the game.", NoctenClient.openSettings);
		keyRow("keys.nexus", "Open Nexus", "Turn the hotbar into nine commands; press again to close.", NoctenClient.openNexus);
		keyRow("keys.lore", "Read full lore", "Hold to show every line of the held item's description.", NoctenClient.expandLore);
		keyRow("keys.profile", "Switch profile", "Step Shift through Automatic, Exploration and Combat.", NoctenClient.shiftProfile);
		keyRow("keys.waypoint", "Add waypoint", "Mark where you stand and name the waypoint.", NoctenClient.addWaypoint);
		keyRow("keys.zoom", "Cycle map zoom", "Step the minimap through 1×, 2× and 4×.", NoctenClient.mapZoom);
		keyRow("keys.hide", "Hide HUD", "Hide the Nocten HUD for a clean screenshot; press again to bring it back.", NoctenClient.recordHud);
		add(comp("keys.nexusNames", 6, Kind.CHOICE, "Nexus command names", "Show command names above the Nexus slots: at first, always or never.",
			ClientPrefs::nexusLabels, ClientPrefs::nexusLabels, 0).opts("First uses", "Always", "Off").words("nexus labels names"));
		Row arrange = new Row("keys.arrange", 6, Kind.LINK, Scope.NONE, "Arrange Nexus commands", "Choose which command sits on each of the nine Nexus slots.")
			.words("nexus slots order commands hotbar");
		arrange.value = () -> ClientPrefs.nexusDefaultOrder() ? "Default" : "Custom";
		arrange.act = () -> openSub(NEXUS);
		arrange.linkTo = NEXUS;
		add(arrange);
		// Accessibility
		add(new Row("a11y.motion", 7, Kind.TOGGLE, Scope.PLAYER, "Reduced motion", "Replace movement in the HUD and menus with short fades.")
			.opts(ON_OFF).words("animation motion dizzy springs movement"));
		last().get = p -> p.reducedMotion() ? 1 : 0;
		last().put = (p, i) -> p.withReducedMotion(i == 1);
		add(comp("a11y.contrast", 7, Kind.TOGGLE, "High contrast", "Use opaque panels, brighter text and stronger outlines in every menu.",
			() -> ClientPrefs.highContrast() ? 1 : 0, v -> ClientPrefs.highContrast(v == 1), 0).opts(ON_OFF)
			.words("contrast readability vision low vision outline"));
		add(new Row("a11y.lowHealth", 7, Kind.TOGGLE, Scope.PLAYER, "Low-health border", "Show a red border when you have three hearts or fewer.")
			.opts(ON_OFF).words("red edges hp hearts health low critical danger vignette"));
		last().get = p -> p.features().criticalBorders() ? 1 : 0;
		last().put = (p, i) -> feat(p, f -> f.withCriticalBorders(i == 1));
		add(comp("a11y.menuSize", 7, Kind.CHOICE, "Menu size", "Draw Nocten's menus smaller or larger; the HUD keeps its own size.",
			ClientPrefs::menuSize, ClientPrefs::menuSize, ClientPrefs.DEFAULT_MENU_SIZE).opts(Arrays.stream(MenuMetrics.Size.values()).map(v -> v.label).toArray(String[]::new))
			.words("menu scale bigger smaller large small ui interface zoom text size"));
		add(comp("a11y.sounds", 7, Kind.TOGGLE, "Interface sounds", "Play quiet clicks in Nocten menus and for the Hide HUD and zoom keys.",
			() -> ClientPrefs.interfaceSounds() ? 1 : 0, v -> ClientPrefs.interfaceSounds(v == 1), 1).opts(ON_OFF)
			.words("sound sounds click audio quiet mute"));
		// Subview: Server profiles (the saved servers, and the one you are on)
		serverRows(modes, ids);
		// Subview: Nexus commands
		String[] names = new String[9], icons = new String[9];
		for (int c = 0; c < 9; c++) { names[c] = NexusController.commandName(c); icons[c] = NexusController.commandIcon(c); }
		for (int s = 0; s < 9; s++) {
			int slot = s;
			Row r = comp("nexus.slot" + (s + 1), NEXUS, Kind.DROPDOWN, "Slot " + (s + 1), "Choosing a command that sits on another slot swaps the two.",
				() -> ClientPrefs.nexusCommand(slot), v -> ClientPrefs.nexusAssign(slot, v), s).opts(names).words("nexus command slot");
			r.icons = icons;
			add(r);
		}
		// Found by search only: what lives in other screens, so a search leads there.
		jump("search.theme", "Theme", "Choose colours, material, shape and type in the Theme editor.", "Theme",
			"theme colour color palette editor custom lilac ember tide orchard paper", () -> open(new ThemeScreen(this)));
		jump("search.prism", "Prism", "Choose which resource pack supplies blocks, items and sounds.", "Prism",
			"resource pack packs texture textures blocks sounds", () -> open(new PrismScreen(this)));
		jump("search.offhand", "Offhand", "Show or hide the offhand item in HUD Studio.", "HUD Studio",
			"shield second hand studio", () -> open(new StudioScreen(this)));
		jump("search.fullSet", "Full armour set", "Show every armour piece, not only worn ones, in HUD Studio.", "HUD Studio",
			"armor armour durability set studio", () -> open(new StudioScreen(this)));
		jump("search.biomeTitle", "Biome title", "Show or hide the biome title in HUD Studio.", "HUD Studio",
			"biome title hide show studio", () -> open(new StudioScreen(this)));
		jump("search.studio", "Move HUD widgets", "Drag the compass, clock, map and other widgets in HUD Studio.", "HUD Studio",
			"layout position drag studio move", () -> open(new StudioScreen(this)));
		jump("search.intro", "Replay introduction", "Replay the short introduction from your first world.", "Nocten",
			"tutorial intro welcome onboarding help", () -> open(new OnboardingScreen(this)));
		jump("search.pulse", "What's new", "See what changed in this version of Nocten.", "Nocten",
			"pulse changelog changes version news", () -> open(new PulseScreen(this)));
		Row order = new Row("search.nexusOrder", NEXUS, Kind.ACTION, Scope.NONE, "Restore default Nexus order",
			"Return all nine Nexus commands to their original slots.").when(() -> !ClientPrefs.nexusDefaultOrder(), () -> "The commands are already in their default slots.")
			.words("nexus default order reset slots");
		order.searchOnly = true;
		order.value = () -> "Restore";
		order.act = this::restoreNexusOrder;
		add(order);
	}

	private int serverCount;

	private void serverRows(String[] modes, List<String> ids) {
		Map<String, String> list = serverCards().names;
		serverCount = list.size();
		if (list.isEmpty()) {
			Row none = new Row("servers.none", SERVERS, Kind.INFO, Scope.NONE, "No saved servers", "Join a server, or add one in Multiplayer, to give it a profile.");
			none.value = () -> "";
			add(none);
			return;
		}
		for (var e : list.entrySet()) {
			String addr = e.getKey();
			Row r = comp("server." + addr, SERVERS, Kind.CHOICE, e.getValue(), "Automatic lets Shift choose; a profile here applies each time you join.",
				() -> { String pr = ClientPrefs.serverProfile(addr); return pr == null ? 0 : Math.max(0, ids.indexOf(pr) + 1); },
				v -> ClientPrefs.serverProfile(addr, v == 0 ? null : ids.get(v - 1)), 0).opts(modes).words("server " + addr);
			r.address = addr;
			add(r);
		}
	}

	private void add(Row r) { all.add(r); }
	private Row last() { return all.getLast(); }

	private static String[] labels(int n, java.util.function.IntFunction<String> f) {
		String[] out = new String[n];
		for (int i = 0; i < n; i++) out[i] = f.apply(i);
		return out;
	}

	private static Row prof(String id, int page, Kind kind, String label, String help, ToIntFunction<Settings.Profile> get,
			BiFunction<Settings.Profile, Integer, Settings.Profile> put) {
		Row r = new Row(id, page, kind, Scope.PROFILE, label, help);
		r.get = get;
		r.put = put;
		if (kind == Kind.TOGGLE) r.opts = ON_OFF;
		return r;
	}

	private static Row featToggle(String id, int page, String label, String help, java.util.function.Predicate<Settings.Features> get,
			BiFunction<Settings.Features, Boolean, Settings.Features> put) {
		return prof(id, page, Kind.TOGGLE, label, help, p -> get.test(p.features()) ? 1 : 0, (p, i) -> p.withFeatures(put.apply(p.features(), i == 1)));
	}

	private static Row mapToggle(String id, String label, String help, java.util.function.Predicate<MapOptions> get, BiFunction<MapOptions, Boolean, MapOptions> put) {
		return prof(id, 3, Kind.TOGGLE, label, help, p -> get.test(p.features().map()) ? 1 : 0, (p, i) -> map(p, m -> put.apply(m, i == 1)));
	}

	private static Row comp(String id, int page, Kind kind, String label, String help, IntSupplier get, IntConsumer put, int def) {
		Row r = new Row(id, page, kind, Scope.COMPUTER, label, help);
		r.cget = get;
		r.cput = put;
		r.cdef = def;
		return r;
	}

	private void keyRow(String id, String label, String help, KeyMapping k) {
		if (k == null) return;
		Row r = new Row(id, 6, Kind.KEY, Scope.NONE, label, help).words("keybind bind hotkey shortcut key");
		r.key = k;
		r.value = () -> k.isUnbound() ? "Not bound" : k.getTranslatedKeyMessage().getString();
		r.note = () -> conflicts(k);
		add(r);
	}

	private void jump(String id, String label, String help, String where, String words, Runnable go) {
		Row r = new Row(id, 0, Kind.LINK, Scope.NONE, label, help).words(words);
		r.crumb = where;
		r.searchOnly = true;
		r.value = () -> "";
		r.act = go;
		add(r);
	}

	private static Settings.Profile feat(Settings.Profile p, UnaryOperator<Settings.Features> f) { return p.withFeatures(f.apply(p.features())); }
	private static Settings.Profile map(Settings.Profile p, UnaryOperator<MapOptions> f) { return feat(p, x -> x.withMap(f.apply(x.map()))); }

	/** A profile's own defaults (Combat's lore timing is short and flat). */
	private static Settings.Profile defaults(String id) { return Settings.COMBAT.equals(id) ? Settings.COMBAT_PROFILE : Settings.DEFAULT_PROFILE; }

	private static String conflicts(KeyMapping k) {
		if (k.isUnbound()) return null;
		String clash = null;
		for (KeyMapping o : Minecraft.getInstance().options.keyMappings)
			// the game's debug keys only act while F3 is held (F3 + B), so sharing their key is no conflict
			if (o != k && o.same(k) && !o.getName().startsWith("key.debug.")) { String n = net.minecraft.network.chat.Component.translatable(o.getName()).getString(); clash = clash == null ? n : clash + ", " + n; }
		return clash == null ? null : "Also used by " + clash;
	}

	// ---- values, scope, defaults ----

	/** Values shown are those of the profile being edited, or of the active one when editing every profile. */
	private static Settings.Profile p() {
		var s = NoctenState.settings();
		return target != null && s.profiles().containsKey(target) ? s.profiles().get(target) : s.active();
	}

	private static boolean hasValue(Row r) { return r.scope != Scope.NONE && r.kind != Kind.INFO; }

	private int value(Row r) {
		return switch (r.scope) {
			case PROFILE, PLAYER -> r.get.applyAsInt(p());
			case COMPUTER -> r.cget.getAsInt();
			case NONE -> 0;
		};
	}

	// ---- changed and mixed, worked out once when something may have changed (not per row per frame) ----
	private boolean[] changedMark = new boolean[0], mixedMark = new boolean[0];
	private final boolean[] catMark = new boolean[CATS];
	private Settings marksFor;
	private String marksTarget;
	private long marksAt = -1;
	private boolean marksDirty = true;

	private void marks() {
		Settings now = NoctenState.settings();
		long t = Fx.millis();
		if (!marksDirty && now == marksFor && java.util.Objects.equals(target, marksTarget) && t - marksAt < 500) return;
		marksDirty = false;
		marksFor = now;
		marksTarget = target;
		marksAt = t;
		if (changedMark.length != all.size()) { changedMark = new boolean[all.size()]; mixedMark = new boolean[all.size()]; }
		Arrays.fill(catMark, false);
		for (int i = 0; i < all.size(); i++) {
			Row r = all.get(i);
			changedMark[i] = hasDefault(r) && computeChanged(r);
			mixedMark[i] = computeMixed(r);
			int c = r.searchOnly ? -1 : r.page >= CATS ? PARENT[r.page] : r.page;
			if (changedMark[i] && c >= 0) catMark[c] = true;
		}
	}

	/** True when editing every profile and the profiles hold different values for this row. */
	private boolean mixed(Row r) { marks(); return mixedMark[r.idx]; }

	private boolean computeMixed(Row r) {
		if (r.scope != Scope.PROFILE || target != null) return false;
		int first = Integer.MIN_VALUE;
		for (Settings.Profile pr : NoctenState.settings().profiles().values()) {
			int v = r.get.applyAsInt(pr);
			if (first == Integer.MIN_VALUE) first = v; else if (v != first) return true;
		}
		return false;
	}

	/** The default shown for the row: the active (or edited) profile's own. */
	private int def(Row r) {
		return switch (r.scope) {
			case PROFILE, PLAYER -> r.get.applyAsInt(defaults(target != null ? target : NoctenState.settings().activeProfile()));
			case COMPUTER -> r.cdef;
			case NONE -> 0;
		};
	}

	/** True when the row differs from its default in the profiles it edits. */
	private boolean changed(Row r) { marks(); return changedMark[r.idx]; }

	private boolean computeChanged(Row r) {
		switch (r.scope) {
			case PROFILE -> {
				for (var e : NoctenState.settings().profiles().entrySet())
					if ((target == null || target.equals(e.getKey())) && r.get.applyAsInt(e.getValue()) != r.get.applyAsInt(defaults(e.getKey()))) return true;
				return false;
			}
			case PLAYER -> { return r.get.applyAsInt(NoctenState.settings().active()) != r.get.applyAsInt(Settings.DEFAULT_PROFILE); }
			case COMPUTER -> { return r.cget.getAsInt() != r.cdef; }
			default -> { return r.kind == Kind.KEY && !r.key.isDefault(); }
		}
	}

	private String text(Row r, int v) {
		if (r.kind == Kind.SLIDER) return r.steps[Math.clamp(v, 0, r.steps.length - 1)];
		if (r.opts != null) return r.opts[Math.clamp(v, 0, r.opts.length - 1)];
		return r.value == null ? "" : r.value.get();
	}

	/** The row's value as the player reads it. */
	private String shownValue(Row r) {
		if (r.kind == Kind.KEY || r.kind == Kind.INFO || r.kind == Kind.LINK || r.kind == Kind.ACTION) return r.value.get();
		return mixed(r) ? "Mixed" : text(r, value(r));
	}

	/** Which profiles a profile row writes: null for every profile. Player rows always reach every profile. */
	private static String writeTo(Row r) { return r.scope == Scope.PROFILE ? target : null; }

	/** Applies {@code v} to the row now: saved, one undo step, a toast. */
	private void set(Row r, int v) {
		if (!r.enabled.getAsBoolean()) return;
		switch (r.scope) {
			case PROFILE, PLAYER -> {
				Settings before = NoctenState.saved();
				NoctenState.update(writeTo(r), p -> r.put.apply(p, v));
				Settings after = NoctenState.saved();
				if (before.equals(after)) return;
				push(() -> NoctenState.restore(before), () -> NoctenState.restore(after));
			}
			case COMPUTER -> {
				int was = r.cget.getAsInt();
				if (was == v) return;
				r.cput.accept(v);
				push(() -> r.cput.accept(was), () -> r.cput.accept(v));
			}
			default -> { return; }
		}
		toast(r.label + ": " + text(r, v) + scopeNote(r), this::undo);
		narrate(r.label + ", " + text(r, v));
	}

	/** A slider step or drag: live in memory, written on release or 300 ms after the last key (one undo step per edit). */
	private void live(Row r, int v) {
		marksDirty = true;
		if (r.scope == Scope.COMPUTER) { // a preference: written now, undone as one step when the edit ends
			if (dragRow != r) { endLive(); dragRow = r; dragFrom = r.cget.getAsInt(); }
			r.cput.accept(v);
			liveAt = Fx.millis();
			return;
		}
		if (dragRow != r) { endLive(); dragRow = r; }
		if (dragStart == null) dragStart = NoctenState.saved();
		NoctenState.updateLive(writeTo(r), p -> r.put.apply(p, v));
		liveAt = Fx.millis();
	}

	private int dragFrom;

	/** Ends a slider edit: writes it, records one undo step and says what changed. */
	private void endLive() {
		NoctenState.flush();
		Row r = dragRow;
		dragRow = null;
		if (r == null) { dragStart = null; return; }
		if (r.scope == Scope.COMPUTER) {
			int was = dragFrom, now = r.cget.getAsInt();
			if (was != now) { push(() -> r.cput.accept(was), () -> r.cput.accept(now)); toast(r.label + ": " + text(r, now), this::undo); }
			return;
		}
		Settings before = dragStart, after = NoctenState.saved();
		dragStart = null;
		if (before != null && !before.equals(after)) {
			push(() -> NoctenState.restore(before), () -> NoctenState.restore(after));
			toast(r.label + ": " + shownValue(r) + scopeNote(r), this::undo);
		}
	}

	/** Puts the row back to its default (each profile to its own), with Undo. */
	private void reset(Row r) {
		if (!changed(r)) return;
		if (r.kind == Kind.KEY) {
			String was = r.key.saveString();
			bind(r, r.key.getDefaultKey());
			push(() -> bind(r, InputConstants.getKey(was)), () -> bind(r, r.key.getDefaultKey()));
			toast(r.label + " reset to " + r.value.get(), this::undo);
			return;
		}
		if (r.scope == Scope.COMPUTER) { set(r, r.cdef); return; }
		Settings before = NoctenState.saved();
		NoctenState.updateEach((id, p) -> target == null || r.scope == Scope.PLAYER || target.equals(id) ? resetOne(r, id, p) : p);
		Settings after = NoctenState.saved();
		if (before.equals(after)) return;
		push(() -> NoctenState.restore(before), () -> NoctenState.restore(after));
		toast(r.label + " reset to " + shownValue(r) + scopeNote(r), this::undo);
	}

	private static Settings.Profile resetOne(Row r, String id, Settings.Profile p) {
		return r.reset != null ? r.reset.apply(id, p) : r.put.apply(p, r.get.applyAsInt(defaults(id)));
	}

	/** Every changed row of the page back to its default, as one step with Undo. */
	private void resetPage() {
		List<Row> rows = new ArrayList<>();
		for (Row r : shown) if (changed(r)) rows.add(r);
		if (rows.isEmpty()) return;
		Settings before = NoctenState.saved();
		int[] prefs = new int[rows.size()];
		String[] keys = new String[rows.size()];
		for (int i = 0; i < rows.size(); i++) {
			Row r = rows.get(i);
			if (r.scope == Scope.COMPUTER) prefs[i] = r.cget.getAsInt();
			if (r.kind == Kind.KEY) keys[i] = r.key.saveString();
		}
		Runnable apply = () -> {
			NoctenState.updateEach((id, p) -> {
				for (Row r : rows) if ((r.scope == Scope.PROFILE && (target == null || target.equals(id))) || r.scope == Scope.PLAYER) p = resetOne(r, id, p);
				return p;
			});
			for (Row r : rows) {
				if (r.scope == Scope.COMPUTER) r.cput.accept(r.cdef);
				if (r.kind == Kind.KEY) bind(r, r.key.getDefaultKey());
			}
		};
		apply.run();
		Settings after = NoctenState.saved();
		push(() -> {
			NoctenState.restore(before);
			for (int i = 0; i < rows.size(); i++) {
				Row r = rows.get(i);
				if (r.scope == Scope.COMPUTER) r.cput.accept(prefs[i]);
				if (r.kind == Kind.KEY) bind(r, InputConstants.getKey(keys[i]));
			}
		}, () -> { NoctenState.restore(after); apply.run(); });
		toast(PAGES[page()] + " reset to defaults", this::undo);
	}

	private void forgetSeen() {
		int n = NoctenState.seenCount();
		if (n == 0) return;
		long[] was = NoctenState.seenSnapshot();
		NoctenState.clearSeen();
		push(() -> NoctenState.seenRestore(was), NoctenState::clearSeen);
		toast("Forgot " + Ui.num(n) + (n == 1 ? " seen item" : " seen items"), this::undo);
	}

	private void restoreNexusOrder() {
		if (ClientPrefs.nexusDefaultOrder()) return;
		int[] was = ClientPrefs.nexusOrder();
		ClientPrefs.nexusResetOrder();
		push(() -> ClientPrefs.nexusOrder(was), ClientPrefs::nexusResetOrder);
		toast("Nexus commands back in their default slots", this::undo);
	}

	private void push(Runnable u, Runnable r) {
		marksDirty = true;
		undo.push(new Runnable[] {u, r});
		while (undo.size() > 32) undo.removeLast();
		redo.clear();
	}

	private void undo() {
		endLive();
		if (undo.isEmpty()) return;
		Runnable[] e = undo.pop();
		e[0].run();
		marksDirty = true;
		if (e[1] != null) redo.push(e);
		toast("Undone", null);
	}

	private void redoLast() {
		if (redo.isEmpty()) return;
		Runnable[] e = redo.pop();
		e[1].run();
		marksDirty = true;
		undo.push(e);
		toast("Redone", null);
	}

	/** " · Combat only" after a profile row's toast while one profile is edited. */
	private static String scopeNote(Row r) { return r.scope == Scope.PROFILE && target != null ? " · " + cap(target) + " only" : ""; }

	static String cap(String s) { return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1).toLowerCase(Locale.ROOT); }

	private static String targetLabel() { return target == null ? "All profiles" : cap(target); }

	// ---- pages, search ----

	private int page() { return sub >= 0 ? sub : cat; }

	private boolean searching() { return !query.isBlank(); }

	private int searchable() { int n = 0; for (Row r : all) if (r.kind != Kind.INFO) n++; return n; }

	/** True when the page (or the results) holds a row that follows Editing. */
	private boolean profileRows() {
		for (int i = 0; i < shown.size(); i++) if (shown.get(i).scope == Scope.PROFILE) return true;
		return false;
	}

	private void openSub(int s) {
		subFrom = selected;
		sub = s;
		selected = 0;
		open = -1;
		refresh();
		Fx.sound(Fx.Sound.CLICK);
	}

	/** Leaves a subview for its category, the row that opened it focused again. */
	private void closeSub() {
		if (sub < 0) return;
		sub = -1;
		refresh();
		selected = Math.clamp(subFrom, 0, Math.max(0, shown.size() - 1));
		revealFocus = true;
		Fx.sound(Fx.Sound.BACK);
	}

	/**
	 * The search (spec 5): every word must appear in the row's label, search words, category or help; results rank exact
	 * label, label prefix (or a label word), search word, then anything else, keeping the registry's order within a rank.
	 */
	private static int rank(Row r, String q, String[] words) {
		if (r.lower.equals(q)) return 0;
		for (String w : words) if (!w.isEmpty() && !r.hay.contains(w)) return -1;
		if (r.lower.startsWith(q) || r.lower.contains(" " + q)) return 1;
		String kw = " " + r.keywords.toLowerCase(Locale.ROOT);
		boolean allKeys = true;
		for (String w : words) if (!w.isEmpty() && !kw.contains(" " + w)) { allKeys = false; break; }
		return allKeys ? 2 : 3;
	}

	private void refresh() {
		String q = query.toLowerCase(Locale.ROOT).strip();
		Arrays.fill(hitsPerCat, 0);
		if (q.isEmpty()) {
			List<Row> out = new ArrayList<>();
			for (Row r : all) if (!r.searchOnly && r.page == page()) out.add(r);
			shown = out;
		} else {
			String[] words = q.split("\\s+");
			List<Row> out = new ArrayList<>();
			List<Integer> ranks = new ArrayList<>();
			for (Row r : all) {
				int k = rank(r, q, words);
				if (k < 0) continue;
				out.add(r);
				ranks.add(k);
				int c = r.searchOnly ? -1 : r.page >= CATS ? PARENT[r.page] : r.page;
				if (c >= 0) hitsPerCat[c]++;
			}
			Integer[] order = new Integer[out.size()];
			for (int i = 0; i < order.length; i++) order[i] = i;
			Arrays.sort(order, (a, b) -> ranks.get(a) != ranks.get(b).intValue() ? Integer.compare(ranks.get(a), ranks.get(b)) : Integer.compare(a, b));
			List<Row> sorted = new ArrayList<>(out.size());
			for (Integer i : order) sorted.add(out.get(i));
			shown = sorted;
			hitFrom = new int[shown.size()];
			hitTo = new int[shown.size()];
			for (int i = 0; i < shown.size(); i++) {
				String l = shown.get(i).lower;
				int at = l.indexOf(q), len = q.length();
				if (at < 0) for (String w : words) if (!w.isEmpty() && (at = l.indexOf(w)) >= 0) { len = w.length(); break; }
				hitFrom[i] = at;
				hitTo[i] = at < 0 ? -1 : at + len;
			}
			emptyTitle = "Nothing matches “" + query.strip() + "”";
			suggestions = shown.isEmpty() ? suggest(q) : new String[0];
		}
		selected = Math.clamp(selected, 0, Math.max(0, shown.size() - 1));
		if (open >= shown.size()) open = -1;
		Arrays.fill(unfold, 0);
		marksDirty = true;
		revealFocus = true;
		rowBoxes.clear(); controlBoxes.clear(); choiceBoxes.clear();
		dragging = -1;
		hot = -1;
	}

	/** Three labels close to what was typed (edit distance on the labels' words and search words), for the empty state. */
	private String[] suggest(String q) {
		String w = q.split("\\s+")[0];
		record Near(String label, int d, int i) {}
		List<Near> near = new ArrayList<>();
		for (int i = 0; i < all.size(); i++) {
			Row r = all.get(i);
			if (r.kind == Kind.INFO || r.page == SERVERS || r.page == NEXUS) continue;
			int best = Integer.MAX_VALUE;
			for (String t : (r.lower + " " + r.keywords).split("\\s+")) if (t.length() > 2) best = Math.min(best, distance(w, t.length() > w.length() + 2 ? t.substring(0, w.length() + 1) : t));
			if (best <= Math.max(1, w.length() / 2)) near.add(new Near(r.label, best, i));
		}
		near.sort((a, b) -> a.d != b.d ? Integer.compare(a.d, b.d) : Integer.compare(a.i, b.i));
		List<String> out = new ArrayList<>();
		for (Near n : near) if (!out.contains(n.label) && out.size() < 3) out.add(n.label);
		for (String f : new String[] {"Minimap", "Low-health border", "Hotbar curve"}) if (out.size() < 3 && !out.contains(f)) out.add(f);
		return out.toArray(String[]::new);
	}

	private static int distance(String a, String b) {
		int[] prev = new int[b.length() + 1], cur = new int[b.length() + 1];
		for (int j = 0; j <= b.length(); j++) prev[j] = j;
		for (int i = 1; i <= a.length(); i++) {
			cur[0] = i;
			for (int j = 1; j <= b.length(); j++)
				cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
			int[] t = prev; prev = cur; cur = t;
		}
		return prev[b.length()];
	}

	// ---- layout (menu units, recomputed each frame from W, H and the tier) ----
	private float sx, sy, sw, sh, rail, listX, listW, helpX, helpW, titleCy, bodyTop, listTop, bodyBottom, footY;
	private MenuMetrics.Tier tier = MenuMetrics.Tier.WIDE;

	private void layout() {
		tier = tier();
		float m = margin();
		float maxW = switch (tier) { case WIDE -> 620; case MEDIUM -> 438; case NARROW -> 10_000; };
		sw = Math.min(maxW, W - 2 * m);
		sx = Math.round((W - sw) / 2);
		rail = sx + P;
		boolean nav = tier != MenuMetrics.Tier.NARROW;
		listX = nav ? rail + NAV_W + 14 : rail + 8;
		listW = tier == MenuMetrics.Tier.WIDE ? 300 : sx + sw - P - listX;
		helpX = tier == MenuMetrics.Tier.WIDE ? listX + listW + 20 : 0;
		helpW = tier == MenuMetrics.Tier.WIDE ? sx + sw - P - helpX : 0;
		float header = nav ? 38 : 56, footer = 30;
		// content-sized: the tallest category, so the surface keeps one height while the player moves between pages
		float body = Math.max(CATS * NAV_ROW + 4, 16 + 14 + 9 * ROW + 6);
		float want = header + body + footer;
		float bottomLimit = H - MenuSpace.fromHud(92) - 4; // the hotbar, hearts and pennant stay visible under the veil
		if (bottomLimit - m < 200) bottomLimit = H - m;
		float avail = bottomLimit - m;
		sh = Math.min(want, avail);
		sy = Math.round(m + Math.max(0, (avail - sh) / 2));
		titleCy = sy + P + 6;
		bodyTop = sy + header;
		footY = sy + sh - 14;
		bodyBottom = sy + sh - footer;
	}

	// ---- hit boxes of this frame ----
	private final List<Ui.Rect> rowBoxes = new ArrayList<>(), controlBoxes = new ArrayList<>(), popBoxes = new ArrayList<>();
	private final List<Ui.Rect[]> choiceBoxes = new ArrayList<>();
	private final Ui.Rect[] catBoxes = new Ui.Rect[CATS];
	private final Ui.Rect[] footBoxes = new Ui.Rect[3];
	private final Ui.Rect[] suggestBoxes = new Ui.Rect[4];
	private Ui.Rect scopeBox, backBox, searchBox, clearBox, catDrop, pageReset, crumbBack, resetLink, stripLink;
	private float[] rowY = new float[16], rowH = new float[16], expand = new float[16], unfold = new float[16];

	/** The veil sits under the HUD, so the HUD stays crisp and bright. */
	@Override
	protected void backdrop(GuiGraphicsExtractor g) { Ui.veil(g, W, H, Ui.veilAlpha()); }

	@Override
	boolean hudChrome() { return false; }

	@Override
	protected boolean ownEntrance() { return true; }

	@Override
	protected boolean popoverOpen() { return pop != 0; }

	@Override
	protected float[] toastAnchor() { return new float[] {sx + sw / 2, Math.min(sy + sh + 26, H - MenuSpace.fromHud(66) - 8)}; }

	@Override
	protected void paint(GuiGraphicsExtractor g) {
		NoctenState.flushIfIdle(300);
		if (dragRow != null && dragging < 0 && Fx.millis() - liveAt >= 300) endLive();
		if (!backdropDrawn) backdrop(g);
		backdropDrawn = false;
		layout();
		float hp = enterGroup(g, GROUP_HEADER);
		Ui.panel(g, sx, sy, sw, sh);
		header(g);
		leave(g, hp);
		float np = enterGroup(g, GROUP_NAV);
		if (tier != MenuMetrics.Tier.NARROW) nav(g);
		footer(g);
		leave(g, np);
		float cp = enterGroup(g, GROUP_CONTENT);
		list(g);
		if (helpW > 60) helpColumn(g);
		leave(g, cp);
		if (NoctenState.lastError() != null) {
			String e = NoctenState.lastError();
			Ui.protect(g, sx + P, sy - 12, Ui.width(e, Ui.STRONG, Ui.CAPTION), 7);
			Ui.text(g, e, sx + P, sy - 12, Ui.CAPTION, Ui.dangerText(), Ui.STRONG);
		}
		popover(g);
	}

	private void header(GuiGraphicsExtractor g) {
		// the frame thread: from the title's node down to the footer, the category bar sits on it
		Ui.rect(g, rail - Ui.THREAD / 2, titleCy, Ui.hair(g, Ui.THREAD), footY - titleCy, Ui.alpha(0xB0, Ui.thread()));
		Ui.diamond(g, rail, titleCy, 7, Ui.solid(Ui.surface()));
		Ui.diamondRing(g, rail, titleCy, 7, Ui.solid(Ui.accent()));
		Ui.diamond(g, rail, titleCy, 3, Ui.solid(Ui.accent()));
		Ui.text(g, "Settings", rail + 10, Ui.capTop(titleCy, Ui.TITLE_K), Ui.TITLE_K, Ui.ink(), Ui.TITLE);
		boolean editing = profileRows();
		float right = sx + sw - P;
		scopeBox = null;
		float scopeLeft = right;
		if (editing) {
			String tl = targetLabel();
			float w = Ui.dropdownWidth(tl, Ui.TEXT_BODY);
			float cy = tier == MenuMetrics.Tier.NARROW ? titleCy : titleCy;
			scopeBox = Ui.dropdown(g, right - w, cy - 7.5f, w, tl, Ui.TEXT_BODY, pop == POP_SCOPE);
			float lw = Ui.width("Editing", Ui.STRONG, Ui.TEXT_BODY);
			Ui.text(g, "Editing", right - w - 6 - lw, Ui.capTop(cy, Ui.TEXT_BODY), Ui.TEXT_BODY, Ui.dim(), Ui.STRONG);
			ring(g, "scope", scopeBox, zone == SCOPE);
			scopeLeft = right - w - 12 - lw;
		}
		float fy, fx, fw;
		if (tier == MenuMetrics.Tier.NARROW) {
			fy = titleCy + 18;
			String c = PAGES[cat];
			float cw = Ui.dropdownWidth(c, Ui.TEXT_BODY) + 14;
			catDrop = Ui.dropdown(g, rail + 8, fy - 7.5f, cw, c, Ui.TEXT_BODY, pop == POP_CATEGORY);
			ring(g, "cat", catDrop, zone == CATEGORIES);
			fx = rail + 8 + cw + 8;
			fw = right - fx;
		} else {
			catDrop = null;
			fy = titleCy;
			fx = listX;
			fw = Math.min(listW, scopeLeft - 10 - listX);
		}
		Ui.Rect[] f = Ui.field(g, fx, fy - 8, fw, 16, query, placeholder, zone == SEARCH, caret, selectAll, Ui.TEXT_BODY);
		searchBox = f[0];
		clearBox = f[1];
		ring(g, "search", searchBox, zone == SEARCH);
		Ui.hairline(g, rail + 8, bodyTop - 8, sx + sw - P - rail - 8);
	}

	private void nav(GuiGraphicsExtractor g) {
		boolean q = searching();
		for (int i = 0; i < CATS; i++) {
			float cy = bodyTop + 6 + i * NAV_ROW;
			boolean on = !q && i == cat;
			Ui.Rect b = new Ui.Rect(rail + 3, cy - NAV_ROW / 2 + 1, NAV_W - 1, NAV_ROW - 2);
			catBoxes[i] = b;
			boolean ptr = b.hit(mx, my) && pop == 0;
			Ui.hoverFill(g, b.x(), b.y(), b.w(), b.h(), pressed(b) ? 1.6f : ptr ? 1 : 0);
			if (on) Ui.selectBar(g, rail, cy, 1);
			if (on) ring(g, "cat", b, zone == CATEGORIES);
			Ui.glyph(g, PAGE_ICONS[i], rail + 8, cy, 9, on ? 1 : ptr ? 0.5f : 0, true);
			Ui.text(g, PAGES[i], rail + 21, Ui.capTop(cy, Ui.TEXT_BODY), Ui.TEXT_BODY, on ? Ui.ink() : Ui.dim(), Ui.TITLE);
			float end = rail + NAV_W - 4;
			if (q) {
				if (hitsPerCat[i] > 0) Ui.textRight(g, Ui.num(hitsPerCat[i]), end, Ui.capTop(cy, Ui.CAPTION), Ui.CAPTION, Ui.link(), Ui.STRONG);
			} else if (catChanged(i)) Ui.diamond(g, end - 2, cy, 3.4f, Ui.solid(Ui.accent()));
		}
		// the nav and the list share one surface: a hairline between them
		Ui.rect(g, listX - 8, bodyTop - 2, Ui.hair(g, 0.5f), bodyBottom - bodyTop + 2, Ui.separator());
	}

	/** Whether a category (or one of its subviews) has a row off its default: the nav's diamond. */
	private boolean catChanged(int c) { marks(); return catMark[c]; }

	private static boolean hasDefault(Row r) { return r.kind == Kind.KEY || hasValue(r); }

	private void footer(GuiGraphicsExtractor g) {
		Ui.hairline(g, rail + 8, footY - 10, sx + sw - P - rail - 8);
		backBox = Ui.backLink(g, rail + 8, Ui.capTop(footY, Ui.BODY), mx, my);
		footBoxes[0] = backBox;
		ring(g, "back", backBox, zone == BACK && footFocus == 0);
		float right = sx + sw - P;
		float vx = right;
		if (tier != MenuMetrics.Tier.NARROW) {
			String v = Pulse.release();
			Ui.textRight(g, v, right, Ui.capTop(footY, Ui.CAPTION), Ui.CAPTION, Ui.dim(), Ui.STRONG);
			vx = right - Ui.width(v, Ui.STRONG, Ui.CAPTION) - 12;
		}
		float ww = Ui.width("What's new", Ui.STRONG, Ui.TEXT_BODY);
		float y = Ui.capTop(footY, Ui.TEXT_BODY);
		Ui.Rect news = new Ui.Rect(vx - ww - 3, footY - 7, ww + 6, 14);
		Ui.actionLink(g, "What's new", vx - ww, y, Ui.TEXT_BODY, news.hit(mx, my));
		float iw = Ui.width("Replay introduction", Ui.STRONG, Ui.TEXT_BODY);
		float ix = vx - ww - 14 - iw;
		Ui.Rect intro = new Ui.Rect(ix - 3, footY - 7, iw + 6, 14);
		Ui.actionLink(g, "Replay introduction", ix, y, Ui.TEXT_BODY, intro.hit(mx, my));
		footBoxes[1] = intro;
		footBoxes[2] = news;
		ring(g, "intro", intro, zone == BACK && footFocus == 1);
		ring(g, "news", news, zone == BACK && footFocus == 2);
		// the keys, once the keyboard is in use, between Back and the links when there is room
		if (keyboard) {
			String hint = searching() ? "Esc clears the search" : "Tab moves between areas · Delete resets a row";
			float hx = backBox.x() + backBox.w() + 14, room = ix - 14 - hx;
			if (room > 60) Ui.text(g, Ui.fitLabel(hint, Ui.STRONG, Ui.CAPTION, room), hx, Ui.capTop(footY, Ui.CAPTION), Ui.CAPTION, Ui.dim(), Ui.STRONG);
		}
	}

	// ---- the list ----

	private String pageTitle() { return PAGES[page()]; }

	private final String[] resetLabels = new String[24], resultLabels = new String[80];

	private String resetLabel(int n) {
		if (n >= resetLabels.length) return "Reset " + n + " changes";
		if (resetLabels[n] == null) resetLabels[n] = n == 1 ? "Reset 1 change" : "Reset " + n + " changes";
		return resetLabels[n];
	}

	private String resultLabel(int n) {
		if (n >= resultLabels.length) return n + " results";
		if (resultLabels[n] == null) resultLabels[n] = n == 1 ? "1 result" : n + " results";
		return resultLabels[n];
	}

	private String stripFor, stripText;

	private String strip() {
		if (!target.equals(stripFor)) { stripFor = target; stripText = "Editing " + cap(target) + " only"; }
		return stripText;
	}

	private void list(GuiGraphicsExtractor g) {
		rowBoxes.clear(); controlBoxes.clear(); choiceBoxes.clear();
		pageReset = crumbBack = stripLink = null;
		float right = listX + listW - 6;
		float hy = bodyTop + 4;
		// the list's heading: the page, the path into a subview, or the number of results; and the page's reset
		if (searching()) {
			if (!shown.isEmpty()) Ui.text(g, resultLabel(shown.size()), listX + 10, Ui.capTop(hy, Ui.HEADING), Ui.HEADING, Ui.dim(), Ui.TITLE);
		} else if (sub >= 0) {
			String parentName = PAGES[PARENT[sub]] + "  ›";
			float pw = Ui.width(parentName, Ui.TITLE, Ui.HEADING);
			crumbBack = new Ui.Rect(listX + 7, hy - 7, pw + 6, 14);
			Ui.quietFill(g, crumbBack, crumbBack.hit(mx, my), pressed(crumbBack));
			Ui.text(g, parentName, listX + 10, Ui.capTop(hy, Ui.HEADING), Ui.HEADING, crumbBack.hit(mx, my) ? Ui.ink() : Ui.link(), Ui.TITLE);
			Ui.text(g, pageTitle(), listX + 10 + pw + 5, Ui.capTop(hy, Ui.HEADING), Ui.HEADING, Ui.ink(), Ui.TITLE);
		} else Ui.text(g, pageTitle(), listX + 10, Ui.capTop(hy, Ui.HEADING), Ui.HEADING, Ui.ink(), Ui.TITLE);
		if (!searching()) {
			String act = null;
			if (sub == NEXUS) act = ClientPrefs.nexusDefaultOrder() ? null : "Restore default order";
			else {
				int n = 0;
				for (int i = 0; i < shown.size(); i++) if (changed(shown.get(i))) n++;
				if (n > 0) act = resetLabel(n);
			}
			if (act != null) {
				float aw = Ui.width(act, Ui.STRONG, Ui.TEXT_BODY);
				pageReset = new Ui.Rect(right - aw - 3, hy - 7, aw + 6, 14);
				Ui.actionLink(g, act, right - aw, Ui.capTop(hy, Ui.TEXT_BODY), Ui.TEXT_BODY, pageReset.hit(mx, my));
			}
		}
		listTop = bodyTop + 14;
		// one profile being edited: say so above the rows, with the way back to every profile
		if (target != null && profileRows()) {
			float cy = listTop + 6;
			String s = strip();
			float tw = Ui.text(g, s, listX + 10, Ui.capTop(cy, Ui.CAPTION), Ui.CAPTION, Ui.ink(), Ui.STRONG);
			String l = "Edit all profiles";
			float lw = Ui.width(l, Ui.STRONG, Ui.CAPTION);
			stripLink = new Ui.Rect(listX + 10 + tw + 8 - 3, cy - 6, lw + 6, 12);
			Ui.actionLink(g, l, listX + 10 + tw + 8, Ui.capTop(cy, Ui.CAPTION), Ui.CAPTION, stripLink.hit(mx, my));
			Ui.selectBar(g, listX + 3, cy, 1);
			listTop += 14;
		}
		if (shown.isEmpty()) { empty(g); return; }
		for (int i = 0; i < suggestBoxes.length; i++) suggestBoxes[i] = null;
		// row heights: two-line rows carry a caption; the open row's help unfolds under it (medium and narrow windows)
		int n = shown.size();
		if (rowY.length < n + 1) { rowY = new float[n + 8]; rowH = new float[n + 8]; expand = new float[n + 8]; unfold = Arrays.copyOf(unfold, n + 8); }
		boolean inline = helpW <= 60;
		float y = 0;
		for (int i = 0; i < n; i++) {
			Row r = shown.get(i);
			float base = caption(r) != null ? ROW2 : ROW;
			// the open row's help unfolds over 120 ms (outCubic), at once with Reduced motion; hover never opens it
			unfold[i] = Ui.approach(unfold[i], inline && i == open ? 1 : 0, dt, MenuMotion.HELP, true);
			expand[i] = unfold[i] <= 0 ? 0 : inlineHeight(r) * (float) Ease.outCubic(unfold[i]);
			rowY[i] = y;
			rowH[i] = base + expand[i];
			y += rowH[i];
		}
		rowY[n] = y;
		float viewH = bodyBottom - listTop;
		Scroll sc = rowsArea();
		if (revealFocus) { sc.reveal(rowY[selected], rowY[selected] + rowH[selected] + (inline && selected == open ? inlineHeight(shown.get(selected)) - expand[selected] : 0)); revealFocus = unfold[selected] < 1 && inline && selected == open; }
		float off = sc.begin(this, g, listX, listTop, listW, viewH, y, ROW);
		hover(sc, off);
		for (int i = 0; i < n; i++) {
			float top = listTop + rowY[i] - off;
			if (top + rowH[i] < listTop || top > bodyBottom) { rowBoxes.add(null); controlBoxes.add(null); choiceBoxes.add(null); continue; }
			drawRow(g, i, shown.get(i), top, right, sc);
		}
		sc.end(g, Ui.surface());
		Row f = shown.get(Math.clamp(selected, 0, n - 1));
		String v = shownValue(f);
		if (f != narrRow || !v.equals(narrValue)) {
			narrRow = f;
			narrValue = v;
			narrateFocus(f.label + (v.isEmpty() ? "" : ", " + v) + (f.enabled.getAsBoolean() ? "" : ", unavailable: " + f.why.get()));
		}
	}

	private Row narrRow;
	private String narrValue;

	private Scroll rowsArea() { return scrollArea(searching() ? "search" : PAGE_KEYS[page()]); }

	private static final String[] PAGE_KEYS = new String[PAGES.length];
	static { for (int i = 0; i < PAGES.length; i++) PAGE_KEYS[i] = "page:" + PAGES[i]; }

	/** The row's caption line: the category of a search result, a server's address, a key conflict, or "All profiles" while one profile is edited. */
	private String caption(Row r) {
		if (searching()) return r.crumb;
		if (r.address != null) return r.address;
		if (r.kind == Kind.KEY) return r.note.get();
		if (target != null && (r.scope == Scope.PLAYER || r.scope == Scope.COMPUTER) && profileRows()) return "All profiles";
		return null;
	}

	private void drawRow(GuiGraphicsExtractor g, int i, Row r, float top, float right, Scroll sc) {
		String cap = caption(r);
		float base = cap != null ? ROW2 : ROW;
		float cy = top + base / 2;
		Ui.Rect rect = new Ui.Rect(listX, top + 1, listW, base - 2);
		boolean enabled = r.enabled.getAsBoolean();
		boolean ptr = i == hot;
		float fill = i == selected && keyboard && (zone == ROWS || zone == SEARCH) ? 1 : ptr ? 1 : 0;
		if (pressed(rect) && sc.visible(mx, my)) fill = 1.6f;
		Ui.hoverFill(g, rect.x(), rect.y(), rect.w(), rect.h() + (i == open ? expand[i] : 0), fill);
		if (i == selected) ring(g, "row", i == open && expand[i] > 0 ? new Ui.Rect(rect.x(), rect.y(), rect.w(), rect.h() + expand[i]) : rect, zone == ROWS);
		// the changed marker: a small thread diamond in the gutter every row reserves
		if (hasDefault(r) && changed(r)) Ui.diamond(g, listX + 4.5f, cap != null && searching() ? cy + 4.5f : cap != null ? cy - 4.5f : cy, 3.4f, Ui.solid(Ui.accent()));
		float lx = listX + 10;
		if (r.icons != null) { // a Nexus slot: the command's own icon
			int c = value(r);
			Ui.icon(g, r.icons[c], lx, cy - 4.5f, 9, enabled ? Ui.link() : Ui.dim());
			lx += 13;
		}
		float cw = controlWidth(r);
		float labelRoom = Math.max(30, right - cw - 10 - lx);
		int labelCol = enabled ? Ui.ink() : Ui.dim();
		float labelCy = cap == null ? cy : searching() ? cy + 4.5f : cy - 4.5f;
		float capCy = searching() ? cy - 5 : cy + 5.5f;
		String shownLabel = Ui.fitLabel(r.label, Ui.TITLE, Ui.TEXT_BODY, labelRoom);
		float ly = Ui.capTop(labelCy, Ui.TEXT_BODY);
		Ui.text(g, shownLabel, lx, ly, Ui.TEXT_BODY, labelCol, Ui.TITLE);
		if (searching() && i < hitFrom.length && hitFrom[i] >= 0 && hitTo[i] <= shownLabel.length()) { // where the query matched
			float ux = lx + Ui.width(r.label.substring(0, hitFrom[i]), Ui.TITLE, Ui.TEXT_BODY);
			float uw = Ui.width(r.label.substring(hitFrom[i], hitTo[i]), Ui.TITLE, Ui.TEXT_BODY);
			Ui.underline(g, ux, labelCy + 4.6f, uw, 1);
		}
		if (cap != null) {
			boolean conflict = r.kind == Kind.KEY;
			Ui.text(g, Ui.fitLabel(cap, Ui.STRONG, Ui.CAPTION, labelRoom), lx, Ui.capTop(capCy, Ui.CAPTION), Ui.CAPTION, conflict ? Ui.dangerText() : Ui.dim(), Ui.STRONG);
		}
		boolean reachable = sc.visible(mx, my) || !rect.hit(mx, my);
		rowBoxes.add(rect);
		Ui.Rect box = null;
		Ui.Rect[] opts = null;
		float prev = Fx.fade(enabled ? 1 : 0.5f);
		try {
			boolean mix = mixed(r);
			int v = hasValue(r) ? value(r) : 0;
			switch (r.kind) {
				case TOGGLE -> {
					if (mix) box = mixedToggle(g, right, cy);
					else box = Ui.toggle(g, right, cy, anim(r.animKey, v, Ui.TOGGLE_MS, false), v == 1);
				}
				case SLIDER -> {
					String t = mix ? "Mixed" : r.steps[Math.clamp(v, 0, r.steps.length - 1)];
					Ui.textRight(g, t, right, Ui.capTop(cy, Ui.TEXT_BODY), Ui.TEXT_BODY, mix ? Ui.dim() : Ui.ink(), Ui.STRONG);
					box = Ui.slider(g, right - 34 - 84, cy, 84, v / (double) (r.steps.length - 1), i == selected);
				}
				case CHOICE -> opts = Ui.choices(g, right, Ui.capTop(cy, Ui.TEXT_BODY), r.opts, mix ? -1 : v, Ui.TEXT_BODY, reachable ? mx : -1, my, mix ? -1 : underline(r, v));
				case DROPDOWN -> {
					String t = mix ? "Mixed" : r.opts[Math.clamp(v, 0, r.opts.length - 1)];
					float w = dropWidth(r);
					box = Ui.dropdown(g, right - w, cy - 7.5f, w, t, Ui.TEXT_BODY, pop == POP_ROW && popRow == r);
					if (!box.hit(mx, my) || pop != 0) { /* the trigger's own hover comes from the row */ }
					else Ui.hoverFill(g, box.x(), box.y(), box.w(), box.h(), 1);
				}
				case LINK -> {
					String t = r.value.get();
					float aw = Ui.width("→", Ui.STRONG, Ui.TEXT_BODY);
					Ui.textRight(g, "→", right, Ui.capTop(cy, Ui.TEXT_BODY), Ui.TEXT_BODY, enabled ? Ui.link() : Ui.dim(), Ui.STRONG);
					if (!t.isEmpty()) Ui.textRight(g, t, right - aw - 5, Ui.capTop(cy, Ui.TEXT_BODY), Ui.TEXT_BODY, Ui.dim(), Ui.STRONG);
					box = rect;
				}
				case ACTION -> {
					if (enabled) {
						String t = r.value.get();
						float w = Ui.width(t, Ui.STRONG, Ui.TEXT_BODY) + 14;
						box = new Ui.Rect(right - w, cy - 7, w, 14);
						Ui.button(g, box, t, false, r.danger, box.hit(mx, my) && pop == 0, pressed(box), Ui.TEXT_BODY);
					} else Ui.textRight(g, r.why.get().replace(".", ""), right, Ui.capTop(cy, Ui.CAPTION), Ui.CAPTION, Ui.dim(), Ui.STRONG);
				}
				case KEY -> {
					boolean wait = listening == r;
					String t = wait ? "Press a key" : r.value.get();
					if (wait) {
						Ui.textRight(g, t, right, Ui.capTop(cy, Ui.TEXT_BODY), Ui.TEXT_BODY, Ui.link(), Ui.STRONG);
						float w = Ui.width(t, Ui.STRONG, Ui.TEXT_BODY);
						box = new Ui.Rect(right - w - 4, cy - 7, w + 8, 14);
						Ui.focusRing(g, box.x(), box.y(), box.w(), box.h(), 1);
					} else if (r.key.isUnbound()) {
						float w = Ui.width(t, Ui.STRONG, Ui.CAPTION);
						box = new Ui.Rect(right - w - 4, cy - 7, w + 8, 14);
						Ui.quietFill(g, box, box.hit(mx, my), pressed(box));
						Ui.textRight(g, t, right, Ui.capTop(cy, Ui.CAPTION), Ui.CAPTION, Ui.dim(), Ui.STRONG.withItalic(true));
					} else {
						float kw = Ui.keycapWidth(t);
						box = new Ui.Rect(right - kw - 2, cy - 7, kw + 4, 14);
						Ui.quietFill(g, box, box.hit(mx, my) && pop == 0, pressed(box));
						Ui.keycap(g, right - kw, Ui.capTop(cy, Ui.SMALL) + 0.4f, t, null);
					}
				}
				case INFO -> {
					String t = r.value.get();
					if (!t.isEmpty()) Ui.textRight(g, t, right, Ui.capTop(cy, Ui.TEXT_BODY), Ui.TEXT_BODY, Ui.ink(), Ui.STRONG);
				}
			}
		} finally { Fx.restore(prev); }
		controlBoxes.add(box);
		choiceBoxes.add(opts);
		if (i == open && expand[i] > 0.5f) inlineHelp(g, r, top + base - 1, expand[i]);
	}

	/** A switch whose profiles disagree: the outlined track with the knob in the middle. */
	private static Ui.Rect mixedToggle(GuiGraphicsExtractor g, float right, float cy) {
		float w = 22, h = 10, x = right - w, y = cy - h / 2;
		Ui.round(g, x, y, w, h, Ui.R_CONTROL, 0, Ui.alpha(Ui.highContrast() ? 0xFF : 0xB0, Ui.fg()));
		Ui.rect(g, x + 6, cy - 0.5f, w - 12, 1, Ui.alpha(0x90, Ui.fg()));
		Ui.knob(g, x + w / 2, cy, 7, false);
		return new Ui.Rect(x - 3, cy - 8, w + 6, 16);
	}

	private float dropWidth(Row r) {
		float w = Ui.width("Mixed", Ui.STRONG, Ui.TEXT_BODY);
		for (String o : r.opts) w = Math.max(w, Ui.width(o, Ui.STRONG, Ui.TEXT_BODY));
		return w + 2 * Ui.DROP_PAD + 11;
	}

	/** How much of the row, from its right edge, the control takes (the label fits what is left). */
	private float controlWidth(Row r) {
		return switch (r.kind) {
			case TOGGLE -> 28;
			case SLIDER -> 124;
			case CHOICE -> Ui.choicesWidth(r.opts, Ui.TEXT_BODY) + 4;
			case DROPDOWN -> dropWidth(r);
			case LINK -> Ui.width(r.value.get() + " →", Ui.STRONG, Ui.TEXT_BODY) + 6;
			case ACTION -> Ui.width(r.enabled.getAsBoolean() ? r.value.get() : r.why.get(), Ui.STRONG, Ui.TEXT_BODY) + 14;
			case KEY -> Math.max(40, Ui.keycapWidth(r.value.get()) + 4);
			case INFO -> Ui.width(r.value.get(), Ui.STRONG, Ui.TEXT_BODY);
		};
	}

	// ---- help: the column on wide windows, inline under the open row elsewhere ----

	/** The lines of the row's help, wrapped to {@code w} at {@code k} (kept per row until the width changes). */
	private List<String> helpLines(Row r, float w, float k) {
		Object[] c = wrapped.get(r);
		if (c == null || (float) c[0] != w || (float) c[1] != k || !(c[3]).equals(helpText(r))) {
			String t = helpText(r);
			c = new Object[] {w, k, Ui.wrap(t, Ui.TEXT, k, w), t};
			wrapped.put(r, c);
		}
		@SuppressWarnings("unchecked") List<String> lines = (List<String>) c[2];
		return lines;
	}

	private final Map<Row, Object[]> wrapped = new java.util.IdentityHashMap<>();

	/** The help sentence, with why the row is unavailable. */
	private String helpText(Row r) {
		if (!r.enabled.getAsBoolean() && r.why != null) return r.help + " " + r.why.get();
		if (r.kind == Kind.INFO && r.note != null) return r.help + " " + r.note.get() + ".";
		return r.help;
	}

	/** The facts under the help: the default (with Reset), what a mixed value holds, where a change applies. */
	private String defaultLine(Row r) {
		if (r.kind == Kind.KEY) return listening == r ? "Esc cancels · Backspace unbinds · Delete restores " + r.key.getDefaultKey().getDisplayName().getString()
			: "Default: " + r.key.getDefaultKey().getDisplayName().getString();
		if (!hasValue(r)) return null;
		return "Default: " + text(r, def(r));
	}

	private String mixedLine(Row r) {
		if (!mixed(r)) return null;
		StringBuilder b = new StringBuilder();
		for (String id : ShiftController.profiles()) {
			Settings.Profile pr = NoctenState.settings().profiles().get(id);
			if (pr == null) continue;
			if (!b.isEmpty()) b.append(" · ");
			b.append(cap(id)).append(": ").append(text(r, r.get.applyAsInt(pr)));
		}
		return b.toString();
	}

	private float inlineHeight(Row r) {
		float w = listW - 20;
		int lines = helpLines(r, w, Ui.CAPTION).size();
		if (mixed(r)) lines++;
		if (defaultLine(r) != null) lines++;
		return lines * HELP_LEAD + 6;
	}

	private void inlineHelp(GuiGraphicsExtractor g, Row r, float y, float h) {
		float x = listX + 10, w = listW - 20;
		Fx.clip(g, listX, y, listX + listW, y + h);
		y += 1;
		try {
			for (String l : helpLines(r, w, Ui.CAPTION)) { Ui.text(g, l, x, y, Ui.CAPTION, Ui.dim(), Ui.TEXT); y += HELP_LEAD; }
			String m = mixedLine(r);
			if (m != null) { Ui.text(g, Ui.fitLabel(m, Ui.STRONG, Ui.CAPTION, w), x, y, Ui.CAPTION, Ui.ink(), Ui.STRONG); y += HELP_LEAD; }
			String d = defaultLine(r);
			resetLink = null;
			if (d != null) {
				float dw = Ui.text(g, d, x, y, Ui.CAPTION, Ui.dim(), Ui.STRONG);
				if (hasDefault(r) && changed(r) && listening != r) {
					float rw = Ui.width("Reset", Ui.STRONG, Ui.CAPTION);
					resetLink = new Ui.Rect(x + dw + 8 - 3, y - 2, rw + 6, 11);
					Ui.actionLink(g, "Reset", x + dw + 8, y, Ui.CAPTION, resetLink.hit(mx, my));
				}
			}
		} finally { Fx.unclip(g); }
	}

	private long helpSince;
	private Row helpRow;

	private void helpColumn(GuiGraphicsExtractor g) {
		resetLink = null;
		Ui.rect(g, helpX - 10, bodyTop - 2, Ui.hair(g, 0.5f), bodyBottom - bodyTop + 2, Ui.separator());
		if (shown.isEmpty()) return;
		Row r = shown.get(Math.clamp(selected, 0, shown.size() - 1));
		if (r != helpRow) { helpRow = r; helpSince = Fx.millis(); }
		// the column crossfades when the focus moves to another row
		float a = (float) Ease.outCubic(Ease.progress(Fx.millis() - helpSince, 0, MenuMotion.HELP));
		float prev = Fx.fade(Fx.travel() ? Math.max(0.35f, a) : 1);
		try {
			float x = helpX, w = helpW, y = bodyTop + 4;
			y = Ui.paragraph(g, r.label, x, Ui.capTop(y, Ui.HEADING), Ui.HEADING, w, 12, Ui.ink(), Ui.TITLE) + 3;
			for (String l : helpLines(r, w, Ui.TEXT_BODY)) { Ui.text(g, l, x, y, Ui.TEXT_BODY, Ui.dim(), Ui.TEXT); y += 11; }
			if (r.kind == Kind.KEY && r.note.get() != null) { y += 3; y = Ui.paragraph(g, r.note.get() + ".", x, y, Ui.CAPTION, w, HELP_LEAD, Ui.dangerText(), Ui.STRONG); }
			if (r.address != null) { y += 3; Ui.text(g, Ui.fitLabel(r.address, Ui.STRONG, Ui.CAPTION, w), x, y, Ui.CAPTION, Ui.dim(), Ui.STRONG); y += HELP_LEAD; }
			y += 8;
			// facts: a small two-column table, labels secondary, values ink
			String m = mixedLine(r);
			if (m != null) y = fact(g, "Profiles", m, x, y, w);
			String d = defaultLine(r);
			if (d != null && r.kind != Kind.KEY) y = fact(g, "Default", text(r, def(r)), x, y, w);
			else if (d != null) y = fact(g, listening == r ? "Keys" : "Default", listening == r ? d : r.key.getDefaultKey().getDisplayName().getString(), x, y, w);
			String scope = scopeFact(r);
			if (scope != null) y = fact(g, "Applies to", scope, x, y, w);
			if (hasDefault(r) && changed(r) && listening != r) {
				y += 4;
				String l = "Reset to default";
				float lw = Ui.width(l, Ui.STRONG, Ui.TEXT_BODY);
				resetLink = new Ui.Rect(x - 3, y - 2.5f, lw + 6, 13);
				Ui.actionLink(g, l, x, y, Ui.TEXT_BODY, resetLink.hit(mx, my));
			}
		} finally { Fx.restore(prev); }
	}

	private float fact(GuiGraphicsExtractor g, String k, String v, float x, float y, float w) {
		Ui.text(g, k, x, y, Ui.CAPTION, Ui.dim(), Ui.STRONG);
		return Ui.paragraph(g, v, x + 48, y, Ui.CAPTION, w - 48, HELP_LEAD, Ui.ink(), Ui.STRONG) + 2;
	}

	/** Where a change to the row lands (spec 5, Editing scope). */
	private static String scopeFact(Row r) {
		return switch (r.scope) {
			case PROFILE -> target == null ? "All profiles" : cap(target) + " only";
			case PLAYER -> "All profiles";
			case COMPUTER -> r.page == SERVERS ? "This server" : "All profiles";
			case NONE -> r.kind == Kind.KEY ? "All profiles" : null;
		};
	}

	/** No results: what was looked for, three close labels, and the way back. */
	private void empty(GuiGraphicsExtractor g) {
		float x = listX + 10, y = bodyTop + 4;
		Ui.text(g, Ui.fitLabel(emptyTitle, Ui.STRONG, Ui.TEXT_BODY, listW - 20), x, Ui.capTop(y, Ui.TEXT_BODY), Ui.TEXT_BODY, Ui.ink(), Ui.STRONG);
		y += 15;
		float tx = x + Ui.text(g, "Try", x, Ui.capTop(y, Ui.CAPTION), Ui.CAPTION, Ui.dim(), Ui.STRONG) + 6;
		for (int i = 0; i < suggestBoxes.length; i++) suggestBoxes[i] = null;
		for (int i = 0; i < suggestions.length && i < 3; i++) {
			String s = suggestions[i];
			float w = Ui.width(s, Ui.STRONG, Ui.CAPTION);
			if (tx + w > listX + listW - 6) break;
			suggestBoxes[i] = new Ui.Rect(tx - 3, y - 6, w + 6, 12);
			Ui.actionLink(g, s, tx, Ui.capTop(y, Ui.CAPTION), Ui.CAPTION, suggestBoxes[i].hit(mx, my));
			tx += w + 10;
		}
		y += 14;
		float cw = Ui.width("Clear search", Ui.STRONG, Ui.CAPTION);
		suggestBoxes[3] = new Ui.Rect(x - 3, y - 6, cw + 6, 12);
		Ui.actionLink(g, "Clear search", x, Ui.capTop(y, Ui.CAPTION), Ui.CAPTION, suggestBoxes[3].hit(mx, my));
	}

	/** The chosen option's underline, sliding 120 ms (outCubic) to a new choice; at once with Reduced motion. */
	private float underline(Row r, int chosen) {
		float[] v = segs.computeIfAbsent(r, x -> new float[] {chosen, chosen, -1});
		if (v[1] != chosen) { v[0] = segShown(v); v[1] = chosen; v[2] = Fx.millis(); }
		return segShown(v);
	}

	private final Map<Row, float[]> segs = new java.util.IdentityHashMap<>();

	private static float segShown(float[] v) {
		if (v[2] < 0 || !Fx.travel()) return v[1];
		double p = Ease.outCubic(Ease.progress(Fx.millis() - v[2], 0, MenuMotion.UNDERLINE));
		if (p >= 1) { v[2] = -1; return v[1]; }
		return (float) (v[0] + (v[1] - v[0]) * p);
	}

	/** The row under the pointer; on wide windows it also takes the focus (the help column follows it, nothing reflows). */
	private void hover(Scroll sc, float off) {
		hot = -1;
		if (pop != 0 || modalOpen()) return;
		if (sc.visible(mx, my))
			for (int i = 0; i < shown.size(); i++) {
				float top = listTop + rowY[i] - off;
				if (my >= top && my < top + rowH[i] && mx >= listX && mx < listX + listW) { hot = i; break; }
			}
		if (mx == lastMx && my == lastMy) return;
		boolean first = lastMx < 0 && lastMy < 0;
		lastMx = mx; lastMy = my;
		if (first) return; // a pointer resting where the screen opens must not steal the keyboard focus
		if (hot >= 0 && helpW > 60) { selected = hot; zone = ROWS; }
	}

	// ---- popovers: a row's dropdown, Editing, the category on narrow windows ----
	private static final int POP_ROW = 1, POP_SCOPE = 2, POP_CATEGORY = 3;
	private int pop, popFocus;
	private Row popRow;
	private long popAt;

	private String[] popItems() {
		return switch (pop) {
			case POP_ROW -> popRow.opts;
			case POP_SCOPE -> scopeItems();
			case POP_CATEGORY -> Arrays.copyOf(PAGES, CATS);
			default -> new String[0];
		};
	}

	private String[] scopeItems() {
		List<String> ids = ShiftController.profiles();
		String[] out = new String[ids.size() + 1];
		out[0] = "All profiles";
		for (int i = 0; i < ids.size(); i++) out[i + 1] = cap(ids.get(i));
		return out;
	}

	private static String scopeNoteFor(int i, String id) {
		if (i == 0) return "Every profile gets the change";
		return Settings.EXPLORATION.equals(id) ? "Only while exploring" : Settings.COMBAT.equals(id) ? "Only while fighting" : "Only this profile";
	}

	private int popChosen() {
		return switch (pop) {
			case POP_ROW -> mixed(popRow) ? -1 : value(popRow);
			case POP_SCOPE -> target == null ? 0 : 1 + ShiftController.profiles().indexOf(target);
			case POP_CATEGORY -> cat;
			default -> -1;
		};
	}

	private void openPop(int kind, Row r) {
		pop = kind;
		popRow = r;
		popAt = Fx.millis();
		popFocus = Math.max(0, popChosen());
		Fx.sound(Fx.Sound.CLICK);
	}

	private void closePop() { pop = 0; popRow = null; }

	private void pick(int i) {
		int kind = pop;
		Row r = popRow;
		closePop();
		switch (kind) {
			case POP_ROW -> { set(r, i); rowSound(r); }
			case POP_SCOPE -> {
				List<String> ids = ShiftController.profiles();
				target = i <= 0 ? null : ids.get(Math.min(i - 1, ids.size() - 1));
				narrate("Editing " + targetLabel());
				Fx.sound(Fx.Sound.CLICK);
			}
			case POP_CATEGORY -> setCategory(i);
			default -> { }
		}
	}

	private void popover(GuiGraphicsExtractor g) {
		popBoxes.clear();
		if (pop == 0) return;
		Ui.Rect anchor = pop == POP_SCOPE ? scopeBox : pop == POP_CATEGORY ? catDrop : rowControl(popRow);
		if (anchor == null) { closePop(); return; }
		String[] items = popItems();
		boolean notes = pop == POP_SCOPE, icons = pop == POP_ROW && popRow.icons != null || pop == POP_CATEGORY;
		float ih = notes ? 22 : 14, iconW = icons ? 13 : 0;
		float w = anchor.w();
		for (int i = 0; i < items.length; i++) {
			w = Math.max(w, Ui.width(items[i], Ui.STRONG, Ui.TEXT_BODY) + 24 + iconW);
			if (notes) w = Math.max(w, Ui.width(scopeNoteFor(i, i == 0 ? null : ShiftController.profiles().get(i - 1)), Ui.STRONG, Ui.CAPTION) + 24);
		}
		float h = items.length * ih + 6;
		float x = pop == POP_CATEGORY ? anchor.x() : Math.max(4, anchor.x() + anchor.w() - w);
		float y = anchor.y() + anchor.h() + 2;
		if (y + h > H - 4) y = Math.max(4, anchor.y() - 2 - h);
		double t = Fx.millis() - popAt;
		float a = (float) Ease.outCubic(Ease.progress(t, 0, Fx.travel() ? MenuMotion.POPOVER_OPEN : MenuMotion.POPOVER_OPEN_REDUCED));
		float prev = Fx.fade(a);
		try {
			float dy = Fx.travel() ? (1 - a) * -MenuMotion.POPOVER_TRAVEL : 0;
			Ui.popover(g, x, y + dy, w, h);
			int chosen = popChosen();
			for (int i = 0; i < items.length; i++) {
				Ui.Rect b = new Ui.Rect(x + 2, y + dy + 3 + i * ih, w - 4, ih);
				boolean focus = b.hit(mx, my) || i == popFocus && keyboard;
				if (focus) Ui.hoverFill(g, b.x(), b.y(), b.w(), b.h(), 1);
				float icy = b.y() + (notes ? 8 : ih / 2);
				if (i == chosen) Ui.selectBar(g, b.x() + 2, icy, 1);
				float tx = b.x() + 8;
				if (icons) {
					String icon = pop == POP_CATEGORY ? PAGE_ICONS[i] : popRow.icons[i];
					Ui.glyph(g, icon, tx, icy, 9, i == chosen ? 1 : 0, true);
					tx += iconW;
				}
				Ui.text(g, items[i], tx, Ui.capTop(icy, Ui.TEXT_BODY), Ui.TEXT_BODY, i == chosen || focus ? Ui.ink() : Ui.dim(), Ui.STRONG);
				if (notes) Ui.text(g, scopeNoteFor(i, i == 0 ? null : ShiftController.profiles().get(i - 1)), tx, Ui.capTop(icy + 9, Ui.CAPTION), Ui.CAPTION, Ui.dim(), Ui.STRONG);
				popBoxes.add(b);
			}
		} finally { Fx.restore(prev); }
		narrateFocus(items[Math.clamp(popFocus, 0, items.length - 1)]);
	}

	private Ui.Rect rowControl(Row r) {
		int i = shown.indexOf(r);
		return i < 0 || i >= controlBoxes.size() ? null : controlBoxes.get(i);
	}

	// ---- test hooks (units of this screen) ----

	/** The centre of a row's control (toggle, slider, dropdown...), after the first frame. */
	public float[] controlPoint(int row) {
		if (row < 0 || row >= controlBoxes.size() || controlBoxes.get(row) == null) return null;
		Ui.Rect b = controlBoxes.get(row);
		return new float[] {b.x() + b.w() / 2, b.y() + b.h() / 2};
	}

	/** A point on a row's label. */
	public float[] rowPoint(int row) {
		if (row < 0 || row >= rowBoxes.size() || rowBoxes.get(row) == null) return null;
		Ui.Rect b = rowBoxes.get(row);
		return new float[] {b.x() + 24, b.y() + b.h() / 2};
	}

	public float[] choicePoint(int row, int option) {
		if (row < 0 || row >= choiceBoxes.size() || choiceBoxes.get(row) == null || option >= choiceBoxes.get(row).length) return null;
		Ui.Rect b = choiceBoxes.get(row)[option];
		return new float[] {b.x() + b.w() / 2, b.y() + b.h() / 2};
	}

	public float[] searchPoint() { return searchBox == null ? null : new float[] {searchBox.x() + 40, searchBox.y() + searchBox.h() / 2}; }
	public float[] clearPoint() { return clearBox == null ? null : new float[] {clearBox.x() + clearBox.w() / 2, clearBox.y() + clearBox.h() / 2}; }
	public float[] resetPoint() { return resetLink == null ? null : new float[] {resetLink.x() + resetLink.w() / 2, resetLink.y() + resetLink.h() / 2}; }
	public float[] pageResetPoint() { return pageReset == null ? null : new float[] {pageReset.x() + pageReset.w() / 2, pageReset.y() + pageReset.h() / 2}; }
	public float[] categoryPoint(int i) { Ui.Rect b = i >= 0 && i < CATS ? catBoxes[i] : null; return b == null ? null : new float[] {b.x() + 30, b.y() + b.h() / 2}; }
	public float[] backPoint() { return backBox == null ? null : new float[] {backBox.x() + backBox.w() / 2, backBox.y() + backBox.h() / 2}; }

	/** The Editing dropdown (-1) or one of its items. */
	public float[] scopePoint(int item) {
		if (item < 0) return scopeBox == null ? null : new float[] {scopeBox.x() + scopeBox.w() / 2, scopeBox.y() + scopeBox.h() / 2};
		if (item >= popBoxes.size()) return null;
		Ui.Rect b = popBoxes.get(item);
		return new float[] {b.x() + b.w() / 2, b.y() + b.h() / 2};
	}

	public int zone() { return zone; }
	public String query() { return query; }
	public String rowLabel(int i) { return i >= 0 && i < shown.size() ? shown.get(i).label : null; }
	/** The index of the shown row with this label, or -1. */
	public int row(String label) { for (int i = 0; i < shown.size(); i++) if (shown.get(i).label.equals(label)) return i; return -1; }
	public String pageName() { return searching() ? null : PAGES[page()]; }
	public static String target() { return target; }
	public static void target(String id) { target = id; }
	public int selectedRow() { return selected; }
	public float listTarget() { return rowsArea().list.target(); }
	public float listOffset() { return rowsArea().offset(); }
	public int rowCount() { return shown.size(); }
	public boolean rowChanged(int i) { return i >= 0 && i < shown.size() && hasDefault(shown.get(i)) && changed(shown.get(i)); }
	public boolean popupShown() { return pop != 0; }
	/** The row's value as shown ("Mixed" when the profiles differ). */
	public String rowValue(int i) { return i >= 0 && i < shown.size() ? shownValue(shown.get(i)) : null; }
	public float[] categoryDropPoint() { return catDrop == null ? null : new float[] {catDrop.x() + catDrop.w() / 2, catDrop.y() + catDrop.h() / 2}; }
	public static int categories() { return CATS; }
	public static String categoryName(int i) { return PAGES[i]; }

	/** Every row label (search-only rows included), for the uniqueness and search tests. */
	public List<String> allLabels() { List<String> out = new ArrayList<>(); for (Row r : all) if (r.kind != Kind.INFO) out.add(r.label); return out; }

	/** The number of rows in each category (what the category shows, not counting its subviews). */
	public int[] categorySizes() {
		int[] n = new int[CATS];
		for (Row r : all) if (!r.searchOnly && r.page < CATS) n[r.page]++;
		return n;
	}

	/** Opens Settings on a category (tests and the hub use it). */
	public SettingsScreen category(int i) { cat = Math.floorMod(i, CATS); sub = -1; selected = 0; refresh(); return this; }

	/** Whether {@code name} is a category or subview (Pulse links to them by name). */
	static boolean hasPage(String name) {
		for (String p : PAGES) if (p.equals(name)) return true;
		return false;
	}

	public SettingsScreen category(String name) {
		for (int i = 0; i < PAGES.length; i++) if (PAGES[i].equals(name)) {
			if (i < CATS) return category(i);
			category(PARENT[i]);
			for (int k = 0; k < shown.size(); k++) if (shown.get(k).linkTo == i) subFrom = k;
			sub = i; selected = 0; refresh(); return this;
		}
		return this;
	}

	public SettingsScreen focus(int row) { selected = Math.clamp(row, 0, Math.max(0, shown.size() - 1)); open = selected; revealFocus = true; return this; }

	public SettingsScreen focus(String label) { int i = row(label); return i < 0 ? this : focus(i); }

	public SettingsScreen search(String q) { query = q; caret = q.length(); zone = SEARCH; selected = 0; refresh(); return this; }

	/** Test hook: focuses the row with this label and acts on it as Enter does. */
	public void activateForTest(String label) { int i = row(label); if (i >= 0) { focus(i); activateRow(shown.get(i)); } }

	public static void open() { Minecraft mc = Minecraft.getInstance(); HudBridge.show(mc, new SettingsScreen(null)); }

	// ---- input ----

	private void bind(Row r, InputConstants.Key key) {
		r.key.setKey(key);
		KeyMapping.resetMapping();
		Minecraft.getInstance().options.save();
	}

	/** A key pressed while a Keys row listens: Esc cancels, Backspace unbinds, Delete restores the default, any other binds. */
	private void listen(int key) {
		Row r = listening;
		listening = null;
		if (key == 256) { Fx.sound(Fx.Sound.BACK); return; }
		String was = r.key.saveString();
		InputConstants.Key to = key == 259 ? InputConstants.UNKNOWN : key == 261 ? r.key.getDefaultKey() : InputConstants.Type.KEYBOARD.getOrCreate(rawKey);
		bind(r, to);
		if (was.equals(r.key.saveString())) return;
		String now = r.key.saveString();
		push(() -> bind(r, InputConstants.getKey(was)), () -> bind(r, InputConstants.getKey(now)));
		toast(r.label + ": " + r.value.get(), this::undo);
	}

	private void setQuery(String q) {
		query = q.length() > 48 ? q.substring(0, 48) : q;
		caret = Math.clamp(caret, 0, query.length());
		selectAll = false;
		selected = 0;
		open = -1;
		refresh();
	}

	private void insert(String s) {
		s = s.replaceAll("[\\r\\n\\t]", " ");
		if (selectAll) { query = ""; caret = 0; }
		String q = query.substring(0, caret) + s + query.substring(caret);
		caret += s.length();
		setQuery(q);
	}

	/** Search field keys: caret, Home/End, Delete, Backspace, Ctrl+A, Ctrl+V, Ctrl+C. Returns false for keys it leaves alone. */
	private boolean searchKey(int key, int mods) {
		boolean ctl = ctrl(mods);
		switch (key) {
			case 263 -> { caret = selectAll ? 0 : Math.max(0, caret - 1); selectAll = false; }
			case 262 -> { caret = selectAll ? query.length() : Math.min(query.length(), caret + 1); selectAll = false; }
			case 268 -> { caret = 0; selectAll = false; }
			case 269 -> { caret = query.length(); selectAll = false; }
			case 259 -> {
				if (selectAll) { caret = 0; setQuery(""); }
				else if (caret > 0) { String q = query.substring(0, caret - 1) + query.substring(caret); caret--; setQuery(q); }
			}
			case 261 -> {
				if (selectAll) { caret = 0; setQuery(""); }
				else if (caret < query.length()) setQuery(query.substring(0, caret) + query.substring(caret + 1));
			}
			case 264, 257, 335 -> { if (!shown.isEmpty()) { zone = ROWS; selected = 0; open = 0; revealFocus = true; } }
			default -> {
				if (ctl && key == 'A') { selectAll = !query.isEmpty(); caret = query.length(); return true; }
				if (ctl && key == 'V') { insert(Minecraft.getInstance().keyboardHandler.getClipboard()); return true; }
				if (ctl && key == 'C') { Minecraft.getInstance().keyboardHandler.setClipboard(query); return true; }
				return false;
			}
		}
		return true;
	}

	private boolean zoneShown(int z) {
		return switch (z) {
			case SCOPE -> scopeBox != null || profileRows();
			case ROWS -> !shown.isEmpty();
			default -> true;
		};
	}

	private void tab(boolean back) {
		for (int n = 0; n < ZONES; n++) {
			zone = Math.floorMod(zone + (back ? -1 : 1), ZONES);
			if (zoneShown(zone)) break;
		}
		footFocus = 0;
		if (zone == ROWS) { open = selected; revealFocus = true; }
	}

	private boolean popKey(int key) {
		int n = popItems().length;
		switch (key) {
			case 265 -> popFocus = Math.floorMod(popFocus - 1, n);
			case 264 -> popFocus = Math.floorMod(popFocus + 1, n);
			case 268 -> popFocus = 0;
			case 269 -> popFocus = n - 1;
			case 256 -> { closePop(); Fx.sound(Fx.Sound.BACK); }
			case 258 -> closePop();
			default -> { if (activate(key)) pick(popFocus); else return true; }
		}
		return true;
	}

	@Override
	protected boolean key(int key, int mods) {
		if (listening != null) { listen(key); return true; }
		if (pop != 0) return popKey(key);
		boolean ctl = ctrl(mods);
		if (ctl && key == 'F') { zone = SEARCH; selectAll = !query.isEmpty(); caret = query.length(); return true; }
		if (ctl && key == 'Z') { if (!shift(mods)) undo(); else redoLast(); return true; }
		if (ctl && key == 'Y') { redoLast(); return true; }
		if (key == 256) { back(); return true; }
		if (key == 258) { tab(shift(mods)); return true; }
		// Ctrl+Page Up / Down (or Page Up / Down on the categories) change category; in the list they page it
		if ((key == 266 || key == 267) && (ctl || zone == CATEGORIES)) { setCategory(cat + (key == 267 ? 1 : -1)); return true; }
		if (zone == SEARCH) {
			if (searchKey(key, mods)) return true;
			if (key != 265) return false; // letters and Space arrive as typed characters
			zone = ROWS;
			return true;
		}
		switch (zone) {
			case SCOPE -> {
				if (activate(key) || key == 264) { openPop(POP_SCOPE, null); return true; }
				return false;
			}
			case CATEGORIES -> {
				if (tier == MenuMetrics.Tier.NARROW && (activate(key) || key == 264)) { openPop(POP_CATEGORY, null); return true; }
				switch (key) {
					case 265 -> setCategory(cat - 1);
					case 264 -> setCategory(cat + 1);
					case 262 -> { zone = ROWS; open = selected; }
					default -> { if (activate(key)) { zone = ROWS; open = selected; } else return false; }
				}
				narrateFocus("Category " + PAGES[cat]);
				return true;
			}
			case BACK -> {
				switch (key) {
					case 263 -> footFocus = Math.floorMod(footFocus - 1, 3);
					case 262 -> footFocus = Math.floorMod(footFocus + 1, 3);
					default -> { if (activate(key)) { footAction(footFocus); return true; } return false; }
				}
				return true;
			}
			default -> { }
		}
		if (key == 259) { // Backspace outside the field still edits the search
			if (!query.isEmpty()) { caret = query.length(); searchKey(259, 0); }
			return true;
		}
		if (shown.isEmpty()) return false;
		zone = ROWS;
		Row r = shown.get(Math.clamp(selected, 0, shown.size() - 1));
		switch (key) {
			case 265 -> { selected = Math.max(0, selected - 1); open = selected; }
			case 264 -> { selected = Math.min(shown.size() - 1, selected + 1); open = selected; }
			case 263, 262 -> step(r, key == 262 ? 1 : -1);
			case 268 -> { selected = 0; open = 0; rowsArea().key(268, Fx.millis()); }
			case 269 -> { selected = shown.size() - 1; open = selected; rowsArea().key(269, Fx.millis()); }
			case 266, 267 -> { // a page: the list scrolls a page and the focus moves with it by as many rows
				int pageRows = Math.max(1, (int) ((bodyBottom - listTop) / ROW) - 1);
				rowsArea().list.page(key == 267 ? 1 : -1, ROW, Fx.millis());
				selected = Math.clamp(selected + (key == 267 ? pageRows : -pageRows), 0, shown.size() - 1);
				open = selected;
			}
			case 261 -> { if (hasDefault(r) && changed(r)) { reset(r); Fx.sound(Fx.Sound.CLICK); } }
			case 257, 335, 32 -> activateRow(r);
			default -> { return false; }
		}
		if (shown.get(selected) != dragRow) endLive();
		revealFocus = true;
		return true;
	}

	/** Esc and Back: one level up each time. */
	private void back() {
		if (!query.isEmpty()) { caret = 0; setQuery(""); zone = ROWS; return; }
		if (sub >= 0) { closeSub(); return; }
		onClose();
	}

	private void footAction(int i) {
		switch (i) {
			case 1 -> open(new OnboardingScreen(this));
			case 2 -> open(new PulseScreen(this));
			default -> back();
		}
	}

	private void setCategory(int i) {
		int to = Math.floorMod(i, CATS);
		if (to != cat || !query.isEmpty() || sub >= 0) Fx.sound(Fx.Sound.CLICK);
		caret = 0;
		query = "";
		cat = to;
		sub = -1;
		selected = 0;
		open = -1;
		refresh();
	}

	/** Left / Right on a row: switches and choices step, sliders move a step (written 300 ms after the last key). */
	private void step(Row r, int d) {
		if (!r.enabled.getAsBoolean() || !hasValue(r)) return;
		int v = value(r);
		switch (r.kind) {
			case TOGGLE -> set(r, d > 0 ? 1 : 0);
			case SLIDER -> live(r, Math.clamp(v + d, 0, r.steps.length - 1));
			case CHOICE, DROPDOWN -> set(r, Math.floorMod(v + d, r.opts.length));
			default -> { return; }
		}
		rowSound(r);
	}

	private void activateRow(Row r) {
		if (!r.enabled.getAsBoolean()) { Fx.sound(Fx.Sound.OFF); return; }
		switch (r.kind) {
			case KEY -> { listening = r; Fx.sound(Fx.Sound.CLICK); }
			case TOGGLE -> { set(r, mixed(r) ? 1 : 1 - value(r)); rowSound(r); }
			case CHOICE -> { set(r, mixed(r) ? 0 : Math.floorMod(value(r) + 1, r.opts.length)); rowSound(r); }
			case DROPDOWN -> openPop(POP_ROW, r);
			case LINK, ACTION -> { Fx.sound(Fx.Sound.CLICK); r.act.run(); }
			default -> { }
		}
	}

	/** The interface sound for a change on a row: on / off for switches, a tick for sliders, a click otherwise. */
	private void rowSound(Row r) {
		switch (r.kind) {
			case TOGGLE -> Fx.sound(hasValue(r) && value(r) == 1 ? Fx.Sound.ON : Fx.Sound.OFF);
			case SLIDER -> Fx.sound(Fx.Sound.TICK);
			default -> Fx.sound(Fx.Sound.CLICK);
		}
	}

	@Override
	protected boolean typed(String s) {
		if (listening != null || pop != 0) return true;
		if (s.isBlank() && (query.isEmpty() || zone != SEARCH)) return false; // Space on a row acts on the row
		if (zone != SEARCH) { zone = SEARCH; caret = query.length(); }
		insert(s);
		return true;
	}

	@Override
	protected boolean click(double x, double y, int button) {
		if (listening != null) { listening = null; return true; }
		if (pop != 0) {
			for (int i = 0; i < popBoxes.size(); i++) if (popBoxes.get(i).hit(x, y)) { pick(i); return true; }
			closePop();
			return true;
		}
		if (clearBox != null && clearBox.hit(x, y)) { caret = 0; setQuery(""); zone = SEARCH; return true; }
		if (searchBox != null && searchBox.hit(x, y)) {
			zone = SEARCH;
			float tx = searchBox.x() + 18;
			int at = query.length();
			for (int i = 0; i <= query.length(); i++) if (tx + Ui.width(query.substring(0, i), Ui.STRONG, Ui.TEXT_BODY) >= x - 1) { at = i; break; }
			caret = at;
			selectAll = doubleClicked && !query.isEmpty();
			return true;
		}
		if (scopeBox != null && scopeBox.hit(x, y)) { zone = SCOPE; openPop(POP_SCOPE, null); return true; }
		if (catDrop != null && catDrop.hit(x, y)) { zone = CATEGORIES; openPop(POP_CATEGORY, null); return true; }
		if (backBox != null && backBox.hit(x, y)) { back(); return true; }
		for (int i = 1; i < 3; i++) if (footBoxes[i] != null && footBoxes[i].hit(x, y)) { footAction(i); return true; }
		if (crumbBack != null && crumbBack.hit(x, y)) { closeSub(); return true; }
		if (stripLink != null && stripLink.hit(x, y)) { target = null; narrate("Editing all profiles"); Fx.sound(Fx.Sound.CLICK); return true; }
		if (pageReset != null && pageReset.hit(x, y)) { if (sub == NEXUS) restoreNexusOrder(); else resetPage(); Fx.sound(Fx.Sound.CLICK); return true; }
		if (resetLink != null && resetLink.hit(x, y) && !shown.isEmpty()) { reset(shown.get(Math.clamp(helpW > 60 ? selected : open, 0, shown.size() - 1))); Fx.sound(Fx.Sound.CLICK); return true; }
		if (tier != MenuMetrics.Tier.NARROW)
			for (int i = 0; i < CATS; i++) if (catBoxes[i] != null && catBoxes[i].hit(x, y)) { zone = CATEGORIES; setCategory(i); return true; }
		if (shown.isEmpty()) {
			for (int i = 0; i < 3; i++) if (suggestBoxes[i] != null && suggestBoxes[i].hit(x, y)) { caret = suggestions[i].length(); setQuery(suggestions[i]); return true; }
			if (suggestBoxes[3] != null && suggestBoxes[3].hit(x, y)) { caret = 0; setQuery(""); zone = ROWS; return true; }
			return false;
		}
		Scroll rows = rowsArea();
		for (int i = 0; i < Math.min(rowBoxes.size(), shown.size()); i++) {
			Ui.Rect rb = rowBoxes.get(i);
			if (rb == null || !rb.hit(x, y) || !rows.visible(x, y)) continue;
			selected = i;
			open = i;
			zone = ROWS;
			Row r = shown.get(i);
			if (!r.enabled.getAsBoolean()) return true;
			Ui.Rect[] opts = choiceBoxes.get(i);
			Ui.Rect box = controlBoxes.get(i);
			if (opts != null) {
				for (int k = 0; k < opts.length; k++) if (opts[k].hit(x, y)) {
					if (mixed(r) || k != value(r)) { set(r, k); rowSound(r); } // the option already chosen stays chosen
					return true;
				}
				return true;
			}
			switch (r.kind) {
				case KEY -> { listening = r; Fx.sound(Fx.Sound.CLICK); }
				case SLIDER -> {
					if (box != null && box.hit(x, y)) {
						if (doubleClicked) { endLive(); reset(r); return true; }
						dragging = i;
						slide(x);
					}
				}
				case TOGGLE -> { set(r, button == RIGHT ? 0 : mixed(r) ? 1 : 1 - value(r)); rowSound(r); }
				case DROPDOWN -> { if (box != null && box.hit(x, y)) openPop(POP_ROW, r); }
				case LINK -> { Fx.sound(Fx.Sound.CLICK); r.act.run(); }
				case ACTION -> { if (box != null && box.hit(x, y)) { Fx.sound(Fx.Sound.CLICK); r.act.run(); } }
				default -> { }
			}
			return true;
		}
		return false;
	}

	private void slide(double x) {
		if (dragging < 0 || dragging >= Math.min(controlBoxes.size(), shown.size()) || controlBoxes.get(dragging) == null) { dragging = -1; return; }
		Ui.Rect box = controlBoxes.get(dragging);
		Row r = shown.get(dragging);
		int n = r.steps.length - 1;
		int v = (int) Math.round(Math.clamp((x - box.x() - 5) / (box.w() - 10), 0, 1) * n);
		int was = value(r);
		if (v != was) { live(r, v); Fx.sound(Fx.Sound.TICK); }
		else if (dragRow != r) { endLive(); dragRow = r; if (r.scope == Scope.COMPUTER) dragFrom = was; else if (dragStart == null) dragStart = NoctenState.saved(); }
	}

	@Override
	protected boolean drag(double x, double y, int button) {
		if (dragging < 0) return false;
		slide(x);
		return true;
	}

	@Override
	protected void release(double x, double y) {
		if (dragging >= 0) endLive(); // one write and one undo step per drag
		dragging = -1;
	}

	@Override
	public void removed() {
		endLive();
		super.removed();
	}

	@Override
	public void onClose() {
		endLive();
		super.onClose();
	}
}
