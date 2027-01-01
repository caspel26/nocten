package dev.caspel.nocten.fabric;

import com.mojang.blaze3d.platform.InputConstants;
import dev.caspel.nocten.core.HotbarLayout.EquipmentLayout;
import dev.caspel.nocten.core.LoreModel;
import dev.caspel.nocten.core.Settings;
import dev.caspel.nocten.core.Themes;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

/**
 * Settings as in ui/08-settings.png, made compact (audit #21): a 640-gu composition (16 margins, 88 navigation, 12 gaps,
 * a 290-gu settings column with the control right next to its label, the rest for help), centred on wide windows.
 * The search across the top is a real field (audit #23); "Applies to" is a real dropdown; toggles are switches (#22).
 *
 * <p>Editing contract (audit #09): simple settings apply at once and a short toast offers Undo (Ctrl+Z, Ctrl+Y redoes);
 * the one-off actions Forget seen items and Default order (Nexus) apply at once without a toast or Undo, and the Nexus slot
 * cycle is undoable with Ctrl+Z but shows no toast; Reduced motion, Red edges, Death screen and Chat style always apply to
 * every profile (core Settings.GLOBAL); sliders change the HUD live while dragged and are written once, on release or 300 ms after the last key (#24).
 *
 * <p>Keyboard (audit #11): Tab and Shift+Tab move between the search, "Applies to", the categories, the rows and Back;
 * arrows move inside each; Enter or Space acts; Ctrl+F searches; Esc clears the search first, then leaves. Typing
 * anywhere starts a search. PageUp and PageDown change category.
 */
public final class SettingsScreen extends Canvas {
	private enum Type { TOGGLE, SLIDER, CHOICE, CYCLE, LINK, KEY, NOTE }

	private record Row(String cat, String label, Supplier<String> help, String def, Type type, BooleanSupplier on, DoubleSupplier t,
			DoubleConsumer setT, Supplier<String> value, String[] opts, IntSupplier chosen, IntConsumer step, KeyMapping key,
			String keywords, boolean searchOnly) {
		Row(String cat, String label, Supplier<String> help, String def, Type type, BooleanSupplier on, DoubleSupplier t,
				DoubleConsumer setT, Supplier<String> value, String[] opts, IntSupplier chosen, IntConsumer step, KeyMapping key) {
			this(cat, label, help, def, type, on, t, setT, value, opts, chosen, step, key, "", false);
		}
		Row withKeywords(String k) { return new Row(cat, label, help, def, type, on, t, setT, value, opts, chosen, step, key, keywords + " " + k, searchOnly); }
		Row withHelpNote(String note) { Supplier<String> h = help; return new Row(cat, label, () -> h.get() + note, def, type, on, t, setT, value, opts, chosen, step, key, keywords, searchOnly); }
	}

	private static final String[] CATS = {"HUD", "Map", "Item lore", "Keys", "Accessibility", "Server", "Nexus"};
	/** The pages' line icons, in their own column: the names keep one left edge. */
	private static final String[] CAT_ICONS = {"hud", "map", "item_lore", "keys", "access", "server", "nexus"};
	private static final float CAT_TEXT = 15;
	/** Focus zones, in Tab order. */
	private static final int SEARCH = 0, SCOPE = 1, CATEGORIES = 2, ROWS = 3, BACK = 4, ZONES = 5;
	/** Words players use for a setting that its label does not contain (audit #23). */
	private static final Map<String, String> ALIASES = Map.ofEntries(
		Map.entry("Red edges at low health", "hp hearts health low critical danger"),
		Map.entry("Equipment layout", "armor armour offhand shield crests thread split square rail halo"),
		Map.entry("Equipment", "armor armour durability boots helmet broken"),
		Map.entry("Full armour set", "armor armour durability"),
		Map.entry("Performance", "fps ping frames lag latency"),
		Map.entry("Nocten inventory", "inventory crafting creative armour armor items backpack container slots recipe book chest barrel shulker furnace smoker blast hopper dispenser dropper grindstone brewing"),
		Map.entry("Death screen", "death died dying die respawn game over hardcore spectate killed score title screen red"),
		Map.entry("Chat style", "chat message messages input text box typing talk command commands suggestions autocomplete background bars"),
		Map.entry("Status effects", "potions potion effects buffs debuffs timers time left duration beacon"),
		Map.entry("Held item durability", "durability tool weapon pickaxe sword axe bow elytra shield damage broken break wear repair uses mending"),
		Map.entry("Clock", "time day night hour sun moon bed sleep days counter"),
		Map.entry("Clock format", "time 12 24 hour am pm clock"),
		Map.entry("Compass", "coords coordinates xyz direction heading north"),
		Map.entry("Size", "scale gui bigger smaller zoom"),
		Map.entry("Hotbar spacing", "gap gaps space room slots distance wide wider compact comfortable airy spread padding"),
		Map.entry("Lore style", "tooltip description item name"),
		Map.entry("Reduced motion", "animation motion dizzy springs"),
		Map.entry("High contrast", "contrast readability vision low vision"),
		Map.entry("Menu size", "menu scale bigger smaller large small ui interface zoom text size"),
		Map.entry("Theme", "colour color palette"),
		Map.entry("Theme editor", "colour color palette hex"),
		Map.entry("Replay introduction", "tutorial intro welcome onboarding help"),
		Map.entry("Offhand", "shield second hand"),
		Map.entry("Move HUD widgets", "layout position drag studio"),
		Map.entry("World entry title", "biome dimension name arrival particles"),
		Map.entry("Follow the world", "time day night weather rain dimension nether end accent tint colour color"),
		Map.entry("Damage direction", "hit indicator attack arrow pvp combat"),
		Map.entry("Hide HUD (recording)", "record video screenshot clean cinematic f1 hide"),
		Map.entry("Minimap", "map minimap radar north waypoint location navigation"),
		Map.entry("Map shape", "map minimap round square circle"),
		Map.entry("Keep north up", "map minimap north rotate rotation orientation compass"),
		Map.entry("Map zoom", "map minimap zoom scale"),
		Map.entry("Waypoints in the world", "waypoint waypoints marker beacon map navigation"),
		Map.entry("Show mobs and players", "radar mobs players entities map minimap"),
		Map.entry("Cave view", "cave caves underground mine mining tunnel xray map minimap fair"),
		Map.entry("Waypoints", "waypoint map list death home"),
		Map.entry("Add a waypoint", "waypoint map mark home"),
		Map.entry("Minimap zoom", "map minimap zoom"));

	/**
	 * Rows that are the player's, not a profile's (core Settings.GLOBAL): a change applies to every profile whatever
	 * "Applies to" says, so Shift never brings an old value back in a fight.
	 */
	private static final java.util.Set<String> PLAYER_WIDE = java.util.Set.of("Reduced motion", "Red edges at low health", "Death screen", "Chat style");

	private static final String[] MENU_SIZES = java.util.Arrays.stream(dev.caspel.nocten.core.MenuMetrics.Size.values()).map(v -> v.label).toArray(String[]::new);
	private static final String[] SKINS = java.util.Arrays.stream(Settings.Skin.values()).map(v -> v.label).toArray(String[]::new);
	private static final String[] SPACINGS = java.util.Arrays.stream(dev.caspel.nocten.core.HotbarLayout.Spacing.values()).map(v -> v.label).toArray(String[]::new);

	/** Profile the changes apply to; null means every profile (the default, as in ui/08). */
	private static String target;
	private final List<Row> all = new ArrayList<>();
	private List<Row> shown = List.of();
	private final List<Ui.Rect> rowBoxes = new ArrayList<>(), controlBoxes = new ArrayList<>(), scopeBoxes = new ArrayList<>();
	private final List<Ui.Rect[]> choiceBoxes = new ArrayList<>();
	private final Ui.Rect[] catBoxes = new Ui.Rect[CATS.length];
	private Ui.Rect profileBox, backBox, searchBox, clearBox;
	private int cat, selected, zone = ROWS;
	/** Set when the keyboard moved the focus: the list scrolls so the focused row is completely visible. */
	private boolean revealFocus = true;
	private String query = "";
	private int caret;
	private boolean selectAll, scopeOpen;
	private int scopeFocus;
	private int dragging = -1;
	private Row listening;
	private double lastMx = -1, lastMy = -1;
	/** Undo / redo of applied changes: each entry is {undo, redo}. */
	private final Deque<Runnable[]> undo = new ArrayDeque<>(), redo = new ArrayDeque<>();
	private Settings dragStart;

	public SettingsScreen() { this(null); }

	public SettingsScreen(Screen parent) {
		super("Nocten settings", parent);
		// HUD: exactly the rows of ui/08.
		toggle("HUD", "Compass", "Heading and coordinates at the top centre. Hidden while you fight. "
				+ "Where the world or server hides coordinates (the reducedDebugInfo game rule), the compass hides them too.", "On",
			() -> f().compass(), v -> feat(x -> x.withCompass(v)));
		toggle("HUD", "Status effects", "Glass pills in the top right: icon, name, level and time left, the effect ending first on top and endless ones last. "
				+ "Under 10 seconds a pill breathes; a harmful effect carries a small red diamond. More than six: the last row counts the rest. "
				+ "Off: the game's own effect icons come back (so does Hide in HUD Studio).", "On",
			() -> f().effects(), v -> feat(x -> x.withEffects(v)));
		toggle("HUD", "Performance", "Frames per second and, on a server, your ping, in the top left.", "Off",
			() -> f().performance(), v -> feat(x -> x.withPerformance(v)));
		toggle("HUD", "Equipment", "Your armour beside the hotbar. The Ward stays quiet while you wear it and brightens when a piece changes, "
				+ "wears thin or you fight; the other layouts show armour only when it is nearly broken or when it changes. "
				+ "HUD Studio can show the full set and hide the offhand or the biome title.", "On",
			() -> f().equipment(), v -> feat(x -> x.withEquipment(v)));
		choice("HUD", "Size", "Auto fits the HUD to the window height. 2×, 3× and 4× keep it at that many pixels per unit.", "Auto",
			new String[] {"Auto", "2×", "3×", "4×"}, () -> Math.max(0, f().size() - 1),
			i -> feat(x -> x.withSize(i == 0 ? 0 : i + 1)));
		slider("HUD", "Hotbar curve", "At 0% the hotbar is a straight line; 100% is the signature arc, and up to 160% bends it further.", "100%",
			() -> p().curvature() / 1.6, t -> live(x -> x.withCurvature(Math.round(t * 16) / 10.0)), () -> Math.round(p().curvature() * 100) + "%");
		choice("HUD", "Hotbar spacing", "Room between the nine slots. Comfortable gives each item a little more air; Airy the most. "
				+ "On a narrow window it closes up as far as it has to.", "Comfortable",
			SPACINGS, () -> f().spacing().ordinal(), i -> feat(x -> x.withSpacing(dev.caspel.nocten.core.HotbarLayout.Spacing.values()[i])));
		toggle("HUD", "Strong selection", "A bolder ring and a lit inside on the active slot.", "Off",
			() -> f().strongSelection(), v -> feat(x -> x.withStrongSelection(v)));
		toggle("HUD", "Follow the world", "The accent leans a little warmer at dawn and dusk, cooler at night, greyer in rain, warmer in the Nether "
				+ "and more violet in the End. Never more than a tint; off with High contrast.", "On",
			() -> f().followWorld(), v -> feat(x -> x.withFollowWorld(v)));
		toggle("HUD", "Damage direction", "A short arc on the edge of the screen toward whatever hit you. With Reduced motion, a brief tint on that side.", "On",
			() -> f().damageDirection(), v -> feat(x -> x.withDamageDirection(v)));
		all.add(new Row("HUD", "Nocten inventory", () -> "The inventory and creative inventory in Nocten's glass, with the hotbar on its thread below; crafting tables, chests, "
				+ "furnaces, dispensers, hoppers, shulker boxes, grindstones, brewing stands, anvils, smithing and enchanting tables, stonecutters, "
				+ "looms, cartography tables, beacons, crafters and villager trades in the same glass, every slot where the game puts it. "
				+ "Horse, llama and camel inventories and other mods' screens stay as they are. "
				+ "Every click, shortcut and recipe works as in the game. Off shows the vanilla screens. Kept on this computer.",
			"On", Type.TOGGLE, ClientPrefs::inventory, null, null, () -> ClientPrefs.inventory() ? "On" : "Off", null, null,
			d -> prefChange("Nocten inventory", ClientPrefs.inventory(), d == 0 ? !ClientPrefs.inventory() : d > 0, ClientPrefs::inventory), null));
		choice("HUD", "Death screen", "Nocten: the world dims behind a quiet thread, the cause and your score, and two glass actions, Respawn and "
				+ "Title Screen. They wake after a second, as in the game, and work with the mouse or the arrows and Enter. "
				+ "Hardcore, Spectate and the quit question behave exactly as in the game. Vanilla: the game's red screen.", "Nocten",
			SKINS, () -> f().deathScreen().ordinal(), i -> feat(x -> x.withDeathScreen(Settings.Skin.values()[i])));
		choice("HUD", "Chat style", "Nocten: chat lines on soft tinted glass with a thin thread down the left, the typing field as glass with the "
				+ "focus ring, and command suggestions in the same glass. The text, colours, links, scrolling, trust markers and suggestions "
				+ "stay the game's own. Vanilla: the game's black bars.", "Nocten",
			SKINS, () -> f().chatStyle().ordinal(), i -> feat(x -> x.withChatStyle(Settings.Skin.values()[i])));
		choice("HUD", "Equipment layout", "Ward, the default, is one diamond beside the hotbar: its four edges show your helmet, chestplate, leggings and boots, "
				+ "the armour score sits inside, and the offhand has its own round medallion on the other side (both swap sides with Main Hand: Left). "
				+ "Thread follows the curve. Split places a pair on each side. Square groups armour in two rows. "
				+ "Rail runs down the left edge. Halo surrounds the armour score.", EquipmentLayout.DEFAULT.label,
			java.util.Arrays.stream(EquipmentLayout.values()).map(v -> v.label).toArray(String[]::new),
			() -> f().equipmentLayout().ordinal(), i -> feat(x -> x.withEquipmentLayout(EquipmentLayout.values()[i])));
		choice("HUD", "World entry title", "Show the biome name when joining a world, changing dimension or entering a biome. "
				+ "Simple draws the name and thread. Full shows a title card with pixel art of the place. Move or hide Biome title in HUD Studio.", "Full",
			new String[] {"Off", "Simple", "Full"}, () -> f().worldEntry().ordinal(),
			i -> feat(x -> x.withWorldEntry(Settings.WorldEntry.values()[i])));
		choice("HUD", "Held item durability", "For the tool, weapon or other worn-down item in your hand: the knot's upper edges become its gauge and a "
				+ "small tag over the slot says how much is left. When damaged: the tag shows for a moment when you pick a worn item, "
				+ "and stays at 15% or less (amber, an outlined diamond), red at 5% (a solid diamond). When low: only at 15% or less.", "When damaged",
			java.util.Arrays.stream(Settings.HeldDurability.values()).map(v -> v.label).toArray(String[]::new),
			() -> f().heldDurability().ordinal(), i -> feat(x -> x.withHeldDurability(Settings.HeldDurability.values()[i])));
		choice("HUD", "Clock", "A small clock left of the compass. Game time: the world's time and the day count, after a diamond that is solid "
				+ "while the sun is up and hollow at night. Real time: this computer's clock, only shown. Hidden while you fight; move it in HUD Studio.", "Off",
			java.util.Arrays.stream(Settings.Clock.values()).map(v -> v.label).toArray(String[]::new),
			() -> f().clock().ordinal(), i -> feat(x -> x.withClock(Settings.Clock.values()[i])));
		choice("HUD", "Clock format", "24-hour (07:30) or 12-hour (7:30 AM), for game time and real time.", "24-hour",
			new String[] {"24-hour", "12-hour"}, () -> f().clock12h() ? 1 : 0, i -> feat(x -> x.withClock12h(i == 1)));
		// Map: the minimap and waypoints, small and local; nothing is sent anywhere.
		toggle("Map", "Minimap", "A small map of the ground around you, top right. Drawn only from what your game has loaded; "
				+ "nothing is sent anywhere. Hidden while you fight; move it in HUD Studio.", "On",
			() -> m().shown(), v -> map(x -> x.withShown(v)));
		choice("Map", "Map shape", "A circle, or a square with rounded corners.", "Round",
			new String[] {"Round", "Square"}, () -> m().square() ? 1 : 0, i -> map(x -> x.withSquare(i == 1)));
		toggle("Map", "Keep north up", "Off: the map turns with you, so what is ahead is always up. On: north stays at the top and the arrow turns.", "Off",
			() -> m().northUp(), v -> map(x -> x.withNorthUp(v)));
		choice("Map", "Map zoom", "1× shows the most ground (136 blocks across), 4× the most detail. The Minimap zoom key steps through them.", "2×",
			new String[] {"1×", "2×", "4×"}, () -> m().zoomIndex(), i -> map(x -> x.withZoom(dev.caspel.nocten.core.MapOptions.ZOOMS[i])));
		toggle("Map", "Waypoints in the world", "A diamond over each waypoint you can see, with its name and distance. It hides when the waypoint "
				+ "is behind you and fades out as you arrive. The minimap and the compass show waypoints either way.", "On",
			() -> m().worldMarkers(), v -> map(x -> x.withWorldMarkers(v)));
		toggle("Map", "Show mobs and players", "Some servers forbid radar. Off by default. When on: small dots on the minimap, hostile mobs in coral, "
				+ "other creatures muted, players in the theme's light colour.", "Off",
			() -> m().radar(), v -> map(x -> x.withRadar(v)));
		toggle("Map", "Cave view", "Under a rock roof and out of daylight, the map shows the cave around your feet instead of the surface "
				+ "far above. Off: always the surface. Some servers ask players not to use cave maps; this is the switch.", "On",
			() -> m().caves(), v -> map(x -> x.withCaves(v)));
		all.add(new Row("Map", "Waypoints", () -> "The waypoints of this world: show or hide, rename, recolour, delete. The Add a waypoint key "
			+ "marks where you stand; your last death is kept as one.", null, Type.LINK, null, null, null,
			() -> Minecraft.getInstance().player == null ? "Only in a world" : Waypoints.count() == 0 ? "None yet" : Waypoints.count() + "", null, null,
			d -> { if (Minecraft.getInstance().player != null) open(new WaypointsScreen(this)); }, null));
		// Item lore.
		choice("Item lore", "Lore style", "Compact: name and the first line. Expanded: every line. Original: the game font. "
				+ "Structured: aligns key: value lines. Off: no lore.", "Compact",
			new String[] {"Compact", "Expanded", "Original", "Structured", "Off"}, () -> p().loreMode().ordinal(),
			i -> set(x -> x.withLoreMode(LoreModel.Mode.values()[i])));
		slider("Item lore", "Lore time", "How long lore stays after you pick a slot. Longer lore stays a little longer, up to the maximum.", "1.2 s",
			() -> (p().loreDuration().baseMs() - 400) / 3600.0, t -> live(x -> {
				var ld = x.loreDuration();
				int base = (int) Math.round((400 + t * 3600) / 100) * 100;
				return x.withLoreDuration(new LoreModel.DurationPolicy(base, ld.perCharacterMs(), Math.max(base, ld.maxMs())));
			}), () -> String.format(Locale.ROOT, "%.1f s", p().loreDuration().baseMs() / 1000.0));
		toggle("Item lore", "Show seen items once", "Full lore the first time you see an item, only its name afterwards. "
				+ "Remembered on this computer only.", "Off",
			() -> p().trackSeen(), v -> set(x -> x.withTrackSeen(v)));
		all.add(new Row("Item lore", "Forget seen items", () -> "Every item shows its full lore again the next time you hold it.",
			null, Type.LINK, null, null, null, () -> NoctenState.seenCount() == 0 ? "Forget" : "Forget " + NoctenState.seenCount(),
			null, null, d -> NoctenState.clearSeen(), null));
		// Keys.
		keyRow("Nocten menu", "Opens the Nocten menu from the game: Settings, Theme, HUD Studio, Shift, Pulse, Prism, Echo.", () -> NoctenClient.openSettings);
		keyRow("Nexus", "Turns the hotbar into nine commands. Scroll, arrows or the hotbar keys pick one, Enter runs it.", () -> NoctenClient.openNexus);
		keyRow("Read the full lore", "Hold it to show every lore line of the item in your hand.", () -> NoctenClient.expandLore);
		keyRow("Switch profile", "Steps Shift through Automatic, Exploration and Combat, like the Shift entry of the pause menu.", () -> NoctenClient.shiftProfile);
		keyRow("Add a waypoint", "Marks where you stand: a tiny prompt asks for a name (Enter saves, Tab changes the colour, Esc cancels).",
			() -> NoctenClient.addWaypoint);
		keyRow("Minimap zoom", "Steps the minimap through 1×, 2× and 4×.", () -> NoctenClient.mapZoom);
		keyRow("Hide HUD (recording)", "Fades the whole Nocten HUD away for a clean shot, and back with a second press. The hand, the crosshair, the chat and the game's "
			+ "own overlays (boss bars, titles, the action bar, the scoreboard, air bubbles, a mount's health) stay. Only for this session.", () -> NoctenClient.recordHud);
		// Accessibility. The first four rows keep their places (tests and muscle memory).
		toggle("Accessibility", "Reduced motion", "The selection jumps to the slot and lore appears at once. Menus keep short fades only. The same information is shown.", "Off",
			() -> p().reducedMotion(), v -> set(x -> x.withReducedMotion(v)));
		toggle("Accessibility", "Red edges at low health", "A soft red vignette at 3 hearts or fewer, strongest in the corners and slowly breathing (still with Reduced motion, "
				+ "thin borders with High contrast), plus a red left thread and a large number. Off keeps the number.", "On",
			() -> f().criticalBorders(), v -> feat(x -> x.withCriticalBorders(v)));
		all.add(new Row("Accessibility", "Theme", () -> "Colours for the thread, selection and pennant. Every theme keeps text, selection and danger readable.",
			"Lilac Nights", Type.CYCLE, null, null, null, () -> p().style().displayName(), null, null,
			d -> set(x -> x.withTheme(Themes.values()[Math.floorMod(p().theme().ordinal() + (d == 0 ? 1 : d), Themes.values().length)])), null));
		all.add(new Row("Accessibility", "Theme editor", () -> "Browse the five themes on your live HUD, with contrast checked on day, snow, night and combat scenes.",
			null, Type.LINK, null, null, null, () -> "Open", null, null, d -> open(new ThemeScreen(this)), null));
		all.add(new Row("Accessibility", "High contrast", () -> "Opaque panels and a darker veil behind every Nocten menu, brighter secondary text, "
				+ "stronger separators and white focus outlines. Kept on this computer for every profile.",
			"Off", Type.TOGGLE, ClientPrefs::highContrast, null, null, () -> ClientPrefs.highContrast() ? "On" : "Off", null, null,
			d -> prefChange("High contrast", ClientPrefs.highContrast(), d == 0 ? !ClientPrefs.highContrast() : d > 0, ClientPrefs::highContrast), null));
		all.add(new Row("Accessibility", "Interface sounds", () -> "Quiet clicks, ticks and a soft chime in Nocten menus, and when the Hide HUD and Minimap zoom keys are used in game. Kept on this computer.",
			"On", Type.TOGGLE, ClientPrefs::interfaceSounds, null, null, () -> ClientPrefs.interfaceSounds() ? "On" : "Off", null, null,
			d -> prefChange("Interface sounds", ClientPrefs.interfaceSounds(), d == 0 ? !ClientPrefs.interfaceSounds() : d > 0, ClientPrefs::interfaceSounds), null));
		all.add(new Row("Accessibility", "Menu size", () -> "How large Nocten's menus are drawn. They follow your GUI scale; this makes them smaller or larger. "
				+ "The HUD keeps its own Size. Kept on this computer.",
			"Medium", Type.CHOICE, null, null, null, () -> MENU_SIZES[ClientPrefs.menuSize()], MENU_SIZES, ClientPrefs::menuSize,
			d -> { int was = ClientPrefs.menuSize(), to = Math.floorMod(was + (d == 0 ? 1 : d), MENU_SIZES.length); if (was == to) return;
				ClientPrefs.menuSize(to); push(() -> ClientPrefs.menuSize(was), () -> ClientPrefs.menuSize(to)); toast("Menu size: " + MENU_SIZES[to], this::undo); }, null));
		all.add(new Row("Accessibility", "Replay introduction", () -> "The short interactive introduction from your first world: layout, slots and lore, Nexus, theme.",
			null, Type.LINK, null, null, null, () -> "Start", null, null, d -> open(new OnboardingScreen(this)), null));
		// Server.
		servers();
		// Nexus: names over the slots, and which command each slot runs (audit #32).
		all.add(new Row("Nexus", "Command names", () -> "Names above the nine Nexus icons. First uses: the first five times you open it.",
			"First uses", Type.CHOICE, null, null, null, () -> new String[] {"First uses", "Always", "Off"}[ClientPrefs.nexusLabels()],
			new String[] {"First uses", "Always", "Off"}, ClientPrefs::nexusLabels,
				d -> prefInt("Command names", ClientPrefs.nexusLabels(), Math.floorMod(ClientPrefs.nexusLabels() + (d == 0 ? 1 : d), 3), ClientPrefs::nexusLabels), null));
		for (int s = 0; s < 9; s++) {
			int slot = s;
			all.add(new Row("Nexus", "Slot " + (s + 1), () -> "The command on this Nexus slot. Choosing one that is on another slot swaps the two.",
				NexusController.commandName(slot), Type.CYCLE, null, null, null, () -> NexusController.commandName(ClientPrefs.nexusCommand(slot)), null, () -> ClientPrefs.nexusCommand(slot),
				d -> { int was = ClientPrefs.nexusCommand(slot); ClientPrefs.nexusAssign(slot, Math.floorMod(was + (d == 0 ? 1 : d), 9));
					record(() -> ClientPrefs.nexusAssign(slot, was), null); }, null));
		}
		all.add(new Row("Nexus", "Default order", () -> "Puts every command back on its own slot: Settings on 1 to Motion on 9.",
			null, Type.LINK, null, null, null, () -> "Reset", null, null, d -> ClientPrefs.nexusResetOrder(), null));
		// Found by search only: the HUD Studio switches, so a search for "offhand" leads somewhere (audit #23).
		studioLink("Offhand", "Hide or show the offhand item. In HUD Studio: select Offhand, press H.");
		studioLink("Full armour set", "Show every armour piece instead of only the critical one. In HUD Studio: press F.");
		studioLink("Biome title", "The biome name when you enter a new one. In HUD Studio: select Biome title, press H.");
		studioLink("Move HUD widgets", "Drag the compass, clock, effects, equipment, offhand, minimap and biome title where you want them.");
		for (int i = 0; i < all.size(); i++) {
			String k = ALIASES.get(all.get(i).label());
			if (k != null && !serverAddresses.containsKey(all.get(i))) all.set(i, all.get(i).withKeywords(k));
			if (PLAYER_WIDE.contains(all.get(i).label()) && !serverAddresses.containsKey(all.get(i)))
				all.set(i, all.get(i).withHelpNote(" The same in every profile, so Shift never changes it."));
		}
		refresh();
	}

	@Override
	boolean hudChrome() { return false; }

	@Override
	protected boolean ownEntrance() { return true; }

	private int heard = -1;
	private Row helpRow;
	private long helpSince;

	// ---- row builders ----
	private void toggle(String cat, String label, String help, String def, BooleanSupplier on, java.util.function.Consumer<Boolean> set) {
		all.add(new Row(cat, label, () -> help, def, Type.TOGGLE, on, null, null, () -> on.getAsBoolean() ? "On" : "Off", null, null,
			d -> set.accept(d == 0 ? !on.getAsBoolean() : d > 0), null));
	}

	private void slider(String cat, String label, String help, String def, DoubleSupplier t, DoubleConsumer setT, Supplier<String> value) {
		all.add(new Row(cat, label, () -> help, def, Type.SLIDER, null, t, setT, value, null, null,
			d -> setT.accept(Math.clamp(t.getAsDouble() + (d == 0 ? 0 : d * 0.0625), 0, 1)), null));
	}

	private void choice(String cat, String label, String help, String def, String[] opts, IntSupplier chosen, IntConsumer choose) {
		all.add(new Row(cat, label, () -> help, def, Type.CHOICE, null, null, null, () -> opts[chosen.getAsInt()], opts, chosen,
			d -> choose.accept(Math.floorMod(chosen.getAsInt() + (d == 0 ? 1 : d), opts.length)), null));
	}

	private void keyRow(String label, String help, Supplier<KeyMapping> key) {
		KeyMapping k = key.get();
		if (k == null) return;
		all.add(new Row("Keys", label, () -> help + conflicts(k), k.getDefaultKey().getDisplayName().getString(), Type.KEY, null, null, null,
			() -> k.isUnbound() ? "Not bound" : k.getTranslatedKeyMessage().getString(), null, null, d -> {}, k, "keybind bind hotkey shortcut key", false));
	}

	private void studioLink(String label, String help) {
		all.add(new Row("HUD Studio", label, () -> help, null, Type.LINK, null, null, null, () -> "HUD Studio", null, null,
			d -> open(new StudioScreen(this)), null, "studio", true));
	}

	private static String conflicts(KeyMapping k) {
		if (k.isUnbound()) return "";
		List<String> clash = new ArrayList<>();
		for (KeyMapping o : Minecraft.getInstance().options.keyMappings)
			if (o != k && o.same(k)) clash.add(net.minecraft.network.chat.Component.translatable(o.getName()).getString());
		return clash.isEmpty() ? "" : " Also used by " + String.join(", ", clash) + ".";
	}

	/** Server: one row per saved server (and the current one), each with Automatic or a fixed profile. */
	private final Map<Row, String> serverAddresses = new java.util.IdentityHashMap<>();

	private boolean serverPage() { return query.isBlank() && CATS[cat].equals("Server"); }

	private void servers() {
		Map<String, String> list = serverCards().names;
		List<String> ids = profileIds();
		String[] opts = new String[ids.size() + 1];
		opts[0] = "Automatic";
		for (int i = 0; i < ids.size(); i++) opts[i + 1] = cap(ids.get(i));
		if (list.isEmpty()) {
			all.add(new Row("Server", "No servers yet", () -> "Join a server to give it its own profile. Saved multiplayer servers also appear here.", null, Type.NOTE, null, null, null, () -> "", null, null, d -> {}, null));
			return;
		}
		for (var e : list.entrySet()) {
			String addr = e.getKey();
			IntSupplier chosen = () -> {
				String pr = ClientPrefs.serverProfile(addr);
				return pr == null ? 0 : Math.max(0, ids.indexOf(pr) + 1);
			};
			all.add(new Row("Server", e.getValue(), () -> "Automatic lets Shift choose a profile as you play. Pick a profile to keep it on this server: "
					+ "it applies each time you join and replaces a profile kept from the pause menu. While you play, the pause menu's Shift "
					+ "entry or the Switch profile key can still change it."
					+ (ShiftController.manual() ? " Right now Shift keeps " + cap(ClientPrefs.shiftOverride()) + " everywhere (chosen by hand)." : ""),
				null, Type.CHOICE, null, null, null,
				() -> opts[chosen.getAsInt()], opts, chosen,
				d -> {
					String was = ClientPrefs.serverProfile(addr);
					int to = Math.floorMod(chosen.getAsInt() + (d == 0 ? 1 : d), opts.length);
					ClientPrefs.serverProfile(addr, to == 0 ? null : ids.get(to - 1));
					record(() -> ClientPrefs.serverProfile(addr, was), e.getValue() + ": " + opts[to]);
				}, null, addr, false));
			serverAddresses.put(all.getLast(), addr);
		}
	}

	private static List<String> profileIds() {
		return NoctenState.settings().profiles().keySet().stream().sorted(
			java.util.Comparator.comparing((String id) -> !Settings.EXPLORATION.equals(id)).thenComparing(id -> id)).toList();
	}

	/** Values shown are those of the chosen profile, or of the active one when changes go to all profiles. */
	private static Settings.Profile p() {
		var s = NoctenState.settings();
		return target != null && s.profiles().containsKey(target) ? s.profiles().get(target) : s.active();
	}

	private static Settings.Features f() { return p().features(); }
	private void feat(UnaryOperator<Settings.Features> change) { set(x -> x.withFeatures(change.apply(x.features()))); }
	private static dev.caspel.nocten.core.MapOptions m() { return f().map(); }
	private void map(UnaryOperator<dev.caspel.nocten.core.MapOptions> change) { feat(x -> x.withMap(change.apply(x.map()))); }

	/** An immediate change, saved now, with Undo. */
	private void set(UnaryOperator<Settings.Profile> change) {
		Settings before = NoctenState.saved();
		NoctenState.update(target, change);
		Settings after = NoctenState.saved();
		if (before.equals(after)) return;
		Row r = shown.isEmpty() ? null : shown.get(Math.clamp(selected, 0, shown.size() - 1));
		push(() -> NoctenState.restore(before), () -> NoctenState.restore(after));
		if (r != null) toast(r.label() + ": " + r.value().get() + scopeNote(r), this::undo);
	}

	/** A slider change: live in memory, written on release or after 300 ms without keys (one undo step per drag). */
	private void live(UnaryOperator<Settings.Profile> change) {
		if (dragStart == null) dragStart = NoctenState.saved();
		NoctenState.updateLive(target, change);
	}

	/** Ends a slider edit: writes it and records one undo step. */
	private void endLive() {
		NoctenState.flush();
		if (dragStart == null) return;
		Settings before = dragStart, after = NoctenState.saved();
		dragStart = null;
		if (!before.equals(after)) push(() -> NoctenState.restore(before), () -> NoctenState.restore(after));
	}

	private void prefChange(String label, boolean was, boolean now, java.util.function.Consumer<Boolean> set) {
		if (was == now) return;
		set.accept(now);
		push(() -> set.accept(was), () -> set.accept(now));
		toast(label + ": " + (now ? "On" : "Off"), this::undo);
	}

	private void prefInt(String label, int was, int now, IntConsumer set) {
		if (was == now) return;
		set.accept(now);
		push(() -> set.accept(was), () -> set.accept(now));
	}

	/** Records an applied change made elsewhere (ClientPrefs) with its undo; {@code note} shows a toast. */
	private void record(Runnable undoIt, String note) {
		push(undoIt, null);
		if (note != null) toast(note, this::undo);
	}

	private void push(Runnable u, Runnable r) {
		undo.push(new Runnable[] {u, r});
		while (undo.size() > 32) undo.removeLast();
		redo.clear();
	}

	private void undo() {
		if (undo.isEmpty()) return;
		Runnable[] e = undo.pop();
		e[0].run();
		if (e[1] != null) redo.push(e);
	}

	private void redoLast() {
		if (redo.isEmpty()) return;
		Runnable[] e = redo.pop();
		e[1].run();
		undo.push(e);
	}

	private static String scopeNote() { return target == null ? "" : " (" + cap(target) + ")"; }

	/** The scope note for a row: none for the player-wide rows (they change every profile). */
	private static String scopeNote(Row r) { return PLAYER_WIDE.contains(r.label()) ? "" : scopeNote(); }

	static String cap(String s) { return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1).toLowerCase(Locale.ROOT); }

	private static String targetLabel() { return target == null ? "All profiles" : cap(target); }

	private List<String> scopeItems() {
		List<String> out = new ArrayList<>();
		out.add("All profiles");
		for (String id : profileIds()) out.add(cap(id));
		return out;
	}

	private int scopeIndex() { return target == null ? 0 : 1 + profileIds().indexOf(target); }

	private void pickScope(int i) {
		List<String> ids = profileIds();
		target = i <= 0 ? null : ids.get(Math.min(i - 1, ids.size() - 1));
		scopeOpen = false;
		narrate("Applies to " + targetLabel());
	}

	private static boolean matches(Row r, String q) {
		String hay = (r.cat() + " " + r.label() + " " + r.help().get() + " " + r.keywords()).toLowerCase(Locale.ROOT);
		for (String w : q.split("\\s+")) if (!w.isEmpty() && !hay.contains(w)) return false;
		return true;
	}

	private void refresh() {
		String q = query.toLowerCase(Locale.ROOT).strip();
		if (serverPage() && zone == SCOPE) zone = CATEGORIES;
		shown = all.stream().filter(r -> q.isEmpty() ? !r.searchOnly() && r.cat().equals(CATS[cat]) : matches(r, q)).toList();
		selected = Math.clamp(selected, 0, Math.max(0, shown.size() - 1));
		revealFocus = true;
		// The hit boxes belong to the rows drawn last frame; a new list must not be hovered or clicked through them.
		rowBoxes.clear(); controlBoxes.clear(); choiceBoxes.clear();
		dragging = -1;
	}

	private int searchable() { return (int) all.stream().filter(r -> !r.searchOnly() && r.type() != Type.NOTE).count(); }

	// ---- layout ----
	/** Horizontal offset of the centred 640-gu composition on wide windows. */
	private float ox;
	private static final float NAV = 88, GAP = Ui.GUTTER, FULL_COL = 290, MIN_COL = 200, MARGIN = Ui.MARGIN, ROW_H = 22, TOP = 37;

	/** Where the list ends: above the HUD's bottom band (hearts, hotbar and pennant stay visible under the veil). */
	private float listBottom() {
		float room = Math.max(TOP + 3 * ROW_H, H - MenuSpace.fromHud(92));
		// content-sized (spec 1): never taller than the rows need, at least eight rows so the cards keep their height between short pages
		float rh = serverPage() ? 52 : ROW_H;
		return Math.min(room, TOP + Math.max(8, shown.size()) * rh + 2);
	}

	/** The scroll area of the list on screen: one per category and one for search results, each keeping its position. */
	private Scroll rowsArea() { return query.isBlank() ? scrollArea(CAT_KEYS[cat]) : scrollArea("search"); }

	private static final String[] CAT_KEYS = new String[CATS.length];
	static { for (int i = 0; i < CATS.length; i++) CAT_KEYS[i] = "cat:" + CATS[i]; }
	/** The Keys page's key column: caps end on the right edge, "Change" stands this far before it (wider keys push it). */
	private static final float KEY_COL = 40;

	/**
	 * The list's width: 290 gu, narrower on near-square and narrow windows (the help column goes first, then the list
	 * shrinks so its controls end inside the window; each row then fits its label to the room its control leaves).
	 */
	private float col = FULL_COL;

	private float rowsX() { return MARGIN + NAV + GAP; }
	private float rowsRight() { return rowsX() + col; }

	/** The type size of a choice row's options: 1, or the body size when the options would crowd the label out. */
	private float choiceSize(Row r, String address, float room) {
		if (address != null || r.opts().length >= 6) return Ui.BODY;
		return Ui.choicesWidth(r.opts(), 1f) + Math.min(Ui.width(r.label(), Ui.STRONG, 1f), 60) + 12 <= room ? 1f : Ui.BODY;
	}

	/** How much of the row, from its right edge, the control takes (the label is fitted to what is left of {@code room}). */
	private float controlWidth(Row r, float room) {
		return switch (r.type()) {
			case TOGGLE -> 30;
			case SLIDER -> 108;
			case CHOICE -> Ui.choicesWidth(r.opts(), choiceSize(r, null, room)) + 3;
			case CYCLE -> Ui.width(r.value().get(), Ui.STRONG) + 26;
			case LINK -> Ui.width(r.value().get() + "  →", Ui.STRONG) + 4;
			case KEY -> {
				String v = listening == r ? "Press a key" : r.value().get();
				yield Math.max(KEY_COL, Ui.width(v, Ui.STRONG, Ui.SMALL) + 6) + 8 + Ui.width("Change", Ui.STRONG, Ui.BODY);
			}
			case NOTE -> 0;
		};
	}

	/** Gu centre of a row's control (toggle, slider...), after the first frame; for the game test's real clicks. */
	public float[] controlPoint(int row) {
		if (row >= controlBoxes.size() || controlBoxes.get(row) == null) return null;
		Ui.Rect b = controlBoxes.get(row);
		return new float[] {ox + b.x() + b.w() / 2, b.y() + b.h() / 2};
	}

	/** Test hooks: the gu centre of a row's label and of one option of a choice row (after the first frame), the focus. */
	public float[] rowPoint(int row) {
		if (row >= rowBoxes.size()) return null;
		Ui.Rect b = rowBoxes.get(row);
		return new float[] {ox + b.x() + 24, b.y() + b.h() / 2};
	}

	public float[] choicePoint(int row, int option) {
		if (row >= choiceBoxes.size() || choiceBoxes.get(row) == null || option >= choiceBoxes.get(row).length) return null;
		Ui.Rect b = choiceBoxes.get(row)[option];
		return new float[] {ox + b.x() + b.w() / 2, b.y() + b.h() / 2};
	}

	/** Test hooks: the search field's centre and clear button, the scope dropdown and its items, the zone, the query. */
	public float[] searchPoint() { return searchBox == null ? null : new float[] {ox + searchBox.x() + 40, searchBox.y() + searchBox.h() / 2}; }
	public float[] clearPoint() { return clearBox == null ? null : new float[] {ox + clearBox.x() + clearBox.w() / 2, clearBox.y() + clearBox.h() / 2}; }
	public float[] scopePoint(int item) {
		if (item < 0) return profileBox == null ? null : new float[] {ox + profileBox.x() + profileBox.w() / 2, profileBox.y() + profileBox.h() / 2};
		if (item >= scopeBoxes.size()) return null;
		Ui.Rect b = scopeBoxes.get(item);
		return new float[] {ox + b.x() + b.w() / 2, b.y() + b.h() / 2};
	}
	public int zone() { return zone; }
	public String query() { return query; }
	public String rowLabel(int i) { return i < shown.size() ? shown.get(i).label() : null; }
	public static String target() { return target; }
	public static void target(String id) { target = id; }

	public int selectedRow() { return selected; }

	/** Test hooks: the list's scroll target and the offset drawn (units). */
	public float listTarget() { return rowsArea().list.target(); }
	public float listOffset() { return rowsArea().offset(); }
	public int rowCount() { return shown.size(); }

	/** The veil sits under the HUD (ui/08 keeps the HUD crisp and bright). */
	@Override
	protected void backdrop(GuiGraphicsExtractor g) { Ui.veil(g, W, H, Ui.veilAlpha()); }

	@Override
	protected void paint(GuiGraphicsExtractor g) {
		NoctenState.flushIfIdle(300);
		var c = Ui.colors();
		if (!backdropDrawn) backdrop(g);
		backdropDrawn = false;
		float full = W;
		ox = Math.max(0, (full - 640) / 2);
		g.pose().pushMatrix();
		g.pose().translate(ox, 0);
		W = Math.min(full, 640);
		mx -= ox;
		try { layoutAndDraw(g, c); } finally { W = full; mx += ox; g.pose().popMatrix(); }
	}

	private void layoutAndDraw(GuiGraphicsExtractor g, Themes.Colors c) {
		col = Math.clamp(W - MARGIN - rowsX() - 4, MIN_COL, FULL_COL);
		float rowsX = rowsX(), right = rowsRight() - 6;
		float helpX = rowsRight() + GAP + Ui.PAD, helpW = W - MARGIN - helpX;
		float LIST_BOTTOM = listBottom();
		// Entrance (MenuMotion): the header, then the navigation, then the list and its help; no row staggers.
		float hp = enterGroup(g, GROUP_HEADER);
		Ui.frame(g, "Settings", MARGIN + 4, 12, TOP + CATS.length * 16 + 24);
		// One grid: the search field starts on the list card's left edge, and the help card, the hairline and the scope
		// dropdown all end on the right margin.
		float cardX = rowsX - 4;
		if (!serverPage()) Ui.card(g, cardX, TOP - 2, col + 8, LIST_BOTTOM - TOP + 4, false);
		if (helpW > 60) Ui.card(g, helpX - 6, TOP - 2, W - MARGIN - (helpX - 6), LIST_BOTTOM - TOP + 4, false);
		// Reserve the scope control before sizing the search field on narrower windows.
		float scopeWidth = serverPage() ? Ui.width("Per server", Ui.STRONG, Ui.BODY) + 12
				: Ui.width("Applies to", Ui.STRONG, Ui.BODY) + 6 + Ui.dropdownWidth(targetLabel(), Ui.BODY) + 12;
		float searchWidth = Math.clamp(W - MARGIN - cardX - scopeWidth, 96, col + 8);
		Ui.Rect[] sf = Ui.field(g, cardX, 9, searchWidth, 17, query, "Search " + searchable() + " settings",
			zone == SEARCH, caret, selectAll, Ui.BODY);
		searchBox = sf[0];
		clearBox = sf[1];
		ring(g, "search", searchBox, zone == SEARCH);
		Ui.hairline(g, MARGIN, 31, W - 2 * MARGIN);
		// Change for: a real dropdown.
		if (serverPage()) {
			profileBox = null;
			Ui.textRight(g, "Per server", W - MARGIN, 13.6f, Ui.BODY, Ui.link(), Ui.STRONG);
		} else {
			String tl = targetLabel();
			float pw = Ui.dropdownWidth(tl, Ui.BODY), px = W - MARGIN - pw;
			Ui.text(g, "Applies to", px - 6 - Ui.width("Applies to", Ui.STRONG, Ui.BODY), 13.6f, Ui.BODY, Ui.dim(), Ui.STRONG);
			profileBox = Ui.dropdown(g, px + Ui.DROP_PAD, 13.6f, tl, Ui.BODY);
			ring(g, "scope", profileBox, zone == SCOPE);
		}
		leave(g, hp);
		// Categories; while searching they show how many results each has.
		String q = query.toLowerCase(Locale.ROOT).strip();
		float navIn = enterGroup(g, GROUP_NAV);
		for (int i = 0; i < CATS.length; i++) {
			float y = TOP + 4 + i * 16f;
			boolean on = q.isEmpty() && i == cat;
			catBoxes[i] = new Ui.Rect(MARGIN - 4, y - 3, NAV, 15);
			boolean hot = catBoxes[i].hit(mx, my);
			// the page in view: the thread bar on the frame thread and ink; hover: the faint fill; keyboard: the ring
			Ui.hoverFill(g, catBoxes[i].x(), catBoxes[i].y(), catBoxes[i].w(), catBoxes[i].h(), pressed(catBoxes[i]) ? 1.6f : hot ? 1 : 0);
			if (on) Ui.selectBar(g, MARGIN + 4 - Ui.GUTTER, y + 4.6f, 1);
			if (on) ring(g, "cat", catBoxes[i], zone == CATEGORIES);
			int hits = 0;
			if (!q.isEmpty()) for (Row r : all) if (r.cat().equals(CATS[i]) && matches(r, q)) hits++;
			Ui.glyph(g, CAT_ICONS[i], MARGIN, y + 4.6f, 10, on ? 1 : hot ? 0.5f : 0, true);
			float tw = Ui.text(g, CATS[i], MARGIN + CAT_TEXT, y, Ui.H2, on ? Ui.ink() : Ui.dim(), Ui.TITLE);
			if (hits > 0) Ui.text(g, Ui.num(hits), MARGIN + CAT_TEXT + tw + 4, y + 2, Ui.SMALL, Ui.link(), Ui.STRONG);
		}
		float by = TOP + 4 + CATS.length * 16f + 6;
		backBox = Ui.backLink(g, MARGIN, by, mx, my);
		ring(g, "back", backBox, zone == BACK);
		leave(g, navIn);
		float contentIn = enterGroup(g, GROUP_CONTENT);
		// Rows.
		hover();
		rowBoxes.clear(); controlBoxes.clear(); choiceBoxes.clear();
		if (shown.isEmpty()) {
			Ui.text(g, Ui.fitLabel("Nothing matches “" + query + "”", Ui.STRONG, Ui.BODY, col - 16), rowsX + 10, TOP + 6, Ui.BODY, Ui.ink(), Ui.STRONG);
			// the tip goes in the help column when there is one (it stood empty), else under the message
			String tip = "Try a shorter word, or words like hearts, armour, FPS, potions or coordinates.";
			if (helpW > 60) {
				float y = Ui.paragraph(g, "No results", helpX, TOP + 8, Ui.H1, helpW, 14, Ui.ink(), Ui.TITLE) + 4;
				Ui.hairline(g, helpX, y, helpW);
				Ui.paragraph(g, tip, helpX, y + Ui.PAD, Ui.BODY, helpW, 12, Ui.dim(), Ui.STRONG);
			} else Ui.paragraph(g, tip, rowsX + 8, TOP + 19, Ui.BODY, col - 16, 10.5f, Ui.dim(), Ui.STRONG);
		}
		// the list ends above the HUD (pennant, hearts and hotbar stay visible and untouched under the veil)
		float rowHeight = serverPage() ? 52 : ROW_H;
		Scroll sc = rowsArea();
		if (revealFocus && !shown.isEmpty()) { sc.reveal(selected * rowHeight, (selected + 1) * rowHeight); revealFocus = false; }
		float off = sc.begin(this, g, rowsX, TOP, col, LIST_BOTTOM - TOP, shown.size() * rowHeight, rowHeight);
		if (selected != heard) { if (heard >= 0) Fx.sound(Fx.Sound.HOVER); heard = selected; }
		// the focused row's fill shows under the pointer or after keyboard use (spec 2.5); pointing elsewhere leaves none behind
		float fill = anim("rowFocus", keyboard && (zone == ROWS || zone == SEARCH) ? 1 : 0, Ui.HOVER_MS, false);
		for (int i = 0; i < shown.size(); i++) {
			Row r = shown.get(i);
			float cy = TOP + rowHeight / 2 + i * rowHeight - off;
			if (cy + rowHeight / 2 < TOP || cy - rowHeight / 2 > LIST_BOTTOM) { rowBoxes.add(new Ui.Rect(-999, -999, 0, 0)); controlBoxes.add(null); choiceBoxes.add(null); continue; }
			boolean reachable = cy >= TOP && cy <= LIST_BOTTOM; // a row cut by an edge is drawn, but only its visible half takes the pointer
			boolean on = i == selected;
			Ui.Rect rowRect = new Ui.Rect(rowsX, cy - rowHeight / 2 + 1, col, rowHeight - 2);
			if (serverPage()) Ui.card(g, rowsX, cy - 24, col, 48, false);
			// the focused row (pointer or keyboard): the faint fill; the keyboard adds the ring; pressed deepens it
			boolean hot = rowRect.hit(mx, my) && sc.visible(mx, my);
			if (on) Ui.hoverFill(g, rowRect.x(), rowRect.y(), rowRect.w(), rowRect.h(), pressed(rowRect) ? 1.6f : Math.max(fill, hot ? 1 : 0));
			if (on) ring(g, "row", rowRect, zone == ROWS);
			float lx = rowsX + 10;
			if (!q.isEmpty()) lx += Ui.text(g, r.cat() + " ›", lx, cy - 3.4f, Ui.SMALL, Ui.faint(), Ui.STRONG) + 4;
			if (r.cat().equals("Nexus") && r.type() == Type.CYCLE) {
				int command = r.chosen().getAsInt();
				Ui.icon(g, NexusController.commandIcon(command), lx, cy - 6, 12, Ui.link());
				lx += 16;
			}
			String address = serverAddresses.get(r);
			if (address != null && serverPage()) {
				serverCards().identity(g, address, lx, cy - 19, 174);
				// the chosen profile is lit in the choice below (no chip repeating it); the last visit is a quiet fact
				Ui.chip(g, serverCards().last(address), lx, cy + 12, 112, false, "clock");
			} else if (address != null) {
				serverCards().icon(g, address, lx, cy - 7, 14);
				lx += 18;
				float room = right - lx - 6;
				for (String opt : r.opts()) room -= Ui.width(opt, Ui.STRONG, Ui.BODY) + 7;
				Ui.text(g, Ui.fitLabel(r.label(), Ui.STRONG, 1, room), lx, cy - 9, 1, Ui.ink(), Ui.STRONG);
				Ui.text(g, Ui.fitLabel(address, Ui.STRONG, Ui.SMALL, room), lx, cy + 1, Ui.SMALL, Ui.dim(), Ui.STRONG);
			} else Ui.text(g, Ui.fitLabel(r.label(), Ui.STRONG, 1f, Math.max(24, right - controlWidth(r, right - lx) - 8 - lx)), lx, cy - 4.6f, 1f, Ui.ink(), Ui.STRONG);
			rowBoxes.add(reachable ? rowRect : new Ui.Rect(-999, -999, 0, 0));
			Ui.Rect box = null;
			Ui.Rect[] opts = null;
			switch (r.type()) {
				case TOGGLE -> {
					boolean v = r.on().getAsBoolean();
					box = Ui.toggle(g, right, cy, anim(toggleKey(r), v ? 1 : 0, Ui.TOGGLE_MS, false), v);
				}
				case SLIDER -> {
					String v = counted(r.cat() + r.label(), r.value().get());
					Ui.textRight(g, v, right, cy - 4.4f, 1f, Ui.ink(), Ui.STRONG);
					box = Ui.slider(g, right - 34 - 70, cy, 70, r.t().getAsDouble(), on);
				}
				case CHOICE -> {
					int ch = r.chosen().getAsInt();
					opts = Ui.choices(g, right, cy - 4.4f + (serverPage() ? 12 : 0), r.opts(), ch, choiceSize(r, address, right - lx), mx, my,
						underline(r, ch));
				}
				case CYCLE -> {
					// no box (no outlines, like the segments): dim arrows around the lit value, ending on the right edge
					String v = r.value().get();
					float vw = Ui.width(v, Ui.STRONG);
					Ui.text(g, "←", right - vw - 22, cy - 4.4f, 1f, Ui.dim(), Ui.STRONG);
					Ui.textRight(g, v, right - 12, cy - 4.4f, 1f, Ui.ink(), Ui.STRONG);
					Ui.textRight(g, "→", right, cy - 4.4f, 1f, Ui.dim(), Ui.STRONG);
					box = new Ui.Rect(right - vw - 26, cy - 8, vw + 26, 16);
				}
				case LINK -> {
					String v = r.value().get() + "  →";
					box = new Ui.Rect(right - Ui.width(v, Ui.STRONG) - 4, cy - 8, Ui.width(v, Ui.STRONG) + 8, 16);
					Ui.quietFill(g, box, box.hit(mx, my) && sc.visible(mx, my), pressed(box));
					Ui.textRight(g, v, right, cy - 4.4f, 1f, Ui.link(), Ui.STRONG);
				}
				case KEY -> {
					// caps right-aligned on the edge, measured at their own size; "Change" in a fixed column before them
					// (it moved with each key's width); an unbound action is dim italic text, not a key
					boolean wait = listening == r, unbound = !wait && r.key() != null && r.key().isUnbound();
					String v = wait ? "Press a key" : r.value().get();
					float kw = wait || unbound ? Ui.width(v, Ui.STRONG, Ui.SMALL) : Ui.width(v, Ui.STRONG, Ui.SMALL) + 6;
					if (wait) Ui.textRight(g, v, right, cy - 4.4f, 1f, Ui.link(), Ui.STRONG);
					else if (unbound) Ui.textRight(g, v, right, cy - 3.6f, Ui.SMALL, Ui.dim(), Ui.STRONG.withItalic(true));
					else Ui.keycap(g, right - kw, cy - 3.6f, v, null);
					float changeRight = right - Math.max(KEY_COL, kw) - 8;
					if (!wait) Ui.textRight(g, "Change", changeRight, cy - 4.4f, Ui.BODY, Ui.dim(), Ui.STRONG);
					float bw = right - changeRight + Ui.width("Change", Ui.STRONG, Ui.BODY) + 4;
					box = new Ui.Rect(right - bw, cy - 8, bw + 2, 16);
				}
				case NOTE -> { }
			}
			controlBoxes.add(box);
			choiceBoxes.add(opts);
		}
		sc.end(g, Ui.surface());
		// Help: the focused setting, its state and its default.
		if (!shown.isEmpty() && helpW > 60) {
			Row r = shown.get(Math.clamp(selected, 0, shown.size() - 1));
			// the help column crossfades when the focus moves to another row
			if (r != helpRow) { helpRow = r; helpSince = Fx.millis(); }
			float swap = (float) dev.caspel.nocten.core.Ease.outCubic(dev.caspel.nocten.core.Ease.progress(Fx.millis() - helpSince, 0, dev.caspel.nocten.core.MenuMotion.HELP));
			float sp = Fx.fade(swap);
			float y = TOP + 8;
			if (serverAddresses.containsKey(r) && helpW > 100) {
				String address = serverAddresses.get(r);
				int size = 40;
				serverCards().icon(g, address, helpX + (helpW - size) / 2, y + 4, size);
				Ui.textCenter(g, Ui.fitLabel(r.label(), Ui.TITLE, Ui.H1, helpW), helpX + helpW / 2, y + 52, Ui.H1, Ui.WHITE, Ui.TITLE);
				Ui.textCenter(g, Ui.fitLabel(address, Ui.STRONG, Ui.BODY, helpW), helpX + helpW / 2, y + 68, Ui.BODY, Ui.dim(), Ui.STRONG);
				y += 84;
			} else {
				y = Ui.paragraph(g, Ui.fitLabel(r.label(), Ui.TITLE, Ui.H1, helpW), helpX, y, Ui.H1, helpW, 14, Ui.ink(), Ui.TITLE) + 4;
			}
			Ui.hairline(g, helpX, y, helpW);
			y += Ui.PAD;
			y = Ui.paragraph(g, r.help().get(), helpX, y, Ui.BODY, helpW, 12, Ui.dim(), Ui.STRONG);
			String v = r.value().get();
			if (r.type() == Type.TOGGLE || r.type() == Type.SLIDER || r.type() == Type.CHOICE || r.type() == Type.CYCLE) {
				String now = "Set to " + v + scopeNote(r) + (r.def() == null ? "." : r.def().equals(v) ? ", the default." : ". The default is " + r.def() + ".");
				Ui.paragraph(g, serverAddresses.containsKey(r) ? "Profile · " + v : now, helpX, y + Ui.GAP, Ui.BODY, helpW, 10.5f, Ui.ink(), Ui.STRONG);
			} else if (r.def() != null) Ui.paragraph(g, "Default: " + r.def(), helpX, y + Ui.GAP, Ui.BODY, helpW, 10.5f, Ui.dim(), Ui.STRONG);
			if (r.cat().equals("Nexus") && helpW >= 144) {
				float step = helpW / 9;
				for (int slot = 0; slot < 9; slot++) {
					float cx = helpX + (slot + 0.5f) * step;
					int command = ClientPrefs.nexusCommand(slot);
					boolean active = r.type() == Type.CYCLE && r.chosen().getAsInt() == command;
					Ui.card(g, cx - step / 2 + 1, TOP + 124, step - 2, 20, active);
					Ui.icon(g, NexusController.commandIcon(command), cx - 6, TOP + 128, 12, active ? Ui.ink() : Ui.link());
					Ui.textCenter(g, Integer.toString(slot + 1), cx, TOP + 148, Ui.SMALL, Ui.dim(), Ui.STRONG);
				}
			}
			narrateFocus(r.label() + ", " + r.type().name().toLowerCase(Locale.ROOT) + ", " + v);
			Fx.restore(sp);
		}
		// Keys hint (spec 6.2): only once the keyboard is in use or a search runs, as plain text under the list.
		if (keyboard || !query.isEmpty()) {
			String hint = !query.isEmpty() ? "Esc clears the search" : "Tab between areas · arrows inside · Page Up / Down scroll · Enter acts";
			Ui.text(g, Ui.fitLabel(hint, Ui.STRONG, Ui.SMALL, W - rowsX - MARGIN), rowsX, LIST_BOTTOM + 6, Ui.SMALL, Ui.dim(), Ui.STRONG);
		}
		leave(g, contentIn);
		if (NoctenState.lastError() != null) { // danger text needs its backing over a bright world (docs/accessibility.md)
			Ui.protect(g, MARGIN, H - 28, Ui.width(NoctenState.lastError(), Ui.STRONG, Ui.SMALL), 7);
			Ui.text(g, NoctenState.lastError(), MARGIN, H - 28, Ui.SMALL, Ui.dangerText(), Ui.STRONG);
		}
		if (scopeOpen) scopeMenu(g, c);
	}

	private void scopeMenu(GuiGraphicsExtractor g, Themes.Colors c) {
		scopeBoxes.clear();
		List<String> items = scopeItems();
		float a = anim("scopeMenu", 1, Ui.DROPDOWN_MS, false);
		float w = 104;
		for (String item : items) w = Math.max(w, Ui.width(item, Ui.STRONG, Ui.BODY) + 24);
		// right-aligned with the button it drops from, and opaque: the rows under it never show through
		float x = Math.max(MARGIN, profileBox.x() + profileBox.w() - w), y = profileBox.y() + 17 - (1 - a) * (Ui.reducedMotion() ? 0 : 4), h = items.size() * 14 + 6;
		Ui.glassShape(g, x, y, w, h, Ui.solid(Ui.light() ? Ui.lightPalette().card() : Ui.mix(c.deep(), c.background(), 0.55f)), 0);
		Ui.panel(g, x, y, w, h);
		for (int i = 0; i < items.size(); i++) {
			float cy = y + 10 + i * 14;
			Ui.Rect b = new Ui.Rect(x + 2, cy - 7, w - 4, 14);
			Ui.menuItem(g, b, items.get(i), i == scopeIndex(), b.hit(mx, my) || i == scopeFocus);
			scopeBoxes.add(b);
		}
	}

	/** Animation keys per row, made once (a key built per row per frame was garbage). */
	private final Map<Row, String[]> keys = new java.util.IdentityHashMap<>();

	private String[] keysOf(Row r) { return keys.computeIfAbsent(r, x -> new String[] {"tog:" + x.cat() + x.label(), "seg:" + x.cat() + x.label()}); }

	private String toggleKey(Row r) { return keysOf(r)[0]; }

	/** The chosen option's underline, sliding 120 ms (outCubic) to a new choice; at once with Reduced motion. */
	private float underline(Row r, int chosen) {
		float[] v = segs.computeIfAbsent(r, x -> new float[] {chosen, chosen, -1});
		if (v[1] != chosen) { v[0] = segShown(v); v[1] = chosen; v[2] = Fx.millis(); }
		return segShown(v);
	}

	private final Map<Row, float[]> segs = new java.util.IdentityHashMap<>();

	private static float segShown(float[] v) {
		if (v[2] < 0 || !Fx.travel()) return v[1];
		double p = dev.caspel.nocten.core.Ease.outCubic(dev.caspel.nocten.core.Ease.progress(Fx.millis() - v[2], 0, dev.caspel.nocten.core.MenuMotion.UNDERLINE));
		if (p >= 1) { v[2] = -1; return v[1]; }
		return (float) (v[0] + (v[1] - v[0]) * p);
	}

	private void hover() {
		if (mx == lastMx && my == lastMy) return;
		boolean first = lastMx < 0 && lastMy < 0;
		lastMx = mx; lastMy = my;
		if (first) return; // a pointer resting where the screen opens must not steal the keyboard focus
		if (scopeOpen) return;
		Scroll sc = rowsArea();
		for (int i = 0; i < Math.min(rowBoxes.size(), shown.size()); i++) if (rowBoxes.get(i).hit(mx, my) && sc.visible(mx, my)) { selected = i; zone = ROWS; return; }
	}

	// ---- input ----
	private void bind(InputConstants.Key key) {
		listening.key().setKey(key);
		KeyMapping.resetMapping();
		Minecraft.getInstance().options.save();
		listening = null;
	}

	private void setQuery(String q) {
		query = q.length() > 48 ? q.substring(0, 48) : q;
		caret = Math.clamp(caret, 0, query.length());
		selectAll = false;
		selected = 0;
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
			case 264, 257, 335 -> { if (!shown.isEmpty()) { zone = ROWS; selected = 0; } }
			default -> {
				if (ctl && key == 'A') { selectAll = !query.isEmpty(); caret = query.length(); return true; }
				if (ctl && key == 'V') { insert(Minecraft.getInstance().keyboardHandler.getClipboard()); return true; }
				if (ctl && key == 'C') { Minecraft.getInstance().keyboardHandler.setClipboard(query); return true; }
				return false;
			}
		}
		return true;
	}

	@Override
	protected boolean key(int key, int mods) {
		if (listening != null) {
			if (key == 256) listening = null;
			else if (key == 259 || key == 261) bind(InputConstants.UNKNOWN);
			else bind(InputConstants.Type.KEYBOARD.getOrCreate(rawKey));
			return true;
		}
		if (scopeOpen) {
			int n = scopeItems().size();
			switch (key) {
				case 265 -> scopeFocus = Math.floorMod(scopeFocus - 1, n);
				case 264 -> scopeFocus = Math.floorMod(scopeFocus + 1, n);
				case 256 -> scopeOpen = false;
				case 258 -> { scopeOpen = false; zone = Math.floorMod(zone + (shift(mods) ? -1 : 1), ZONES); }
				default -> { if (activate(key)) pickScope(scopeFocus); else return false; }
			}
			if (scopeOpen) narrateFocus(scopeItems().get(scopeFocus));
			return true;
		}
		boolean ctl = ctrl(mods);
		if (ctl && key == 'F') { zone = SEARCH; selectAll = !query.isEmpty(); caret = query.length(); return true; }
		if (ctl && key == 'Z') { if (!shift(mods)) undo(); else redoLast(); return true; }
		if (ctl && key == 'Y') { redoLast(); return true; }
		if (key == 256) { // Esc: clear the search first, then leave
			if (!query.isEmpty()) { caret = 0; setQuery(""); zone = ROWS; return true; }
			onClose();
			return true;
		}
		if (key == 258) { zone = Math.floorMod(zone + (shift(mods) ? -1 : 1), ZONES); if ((zone == SCOPE && serverPage()) || (zone == ROWS && shown.isEmpty())) zone = Math.floorMod(zone + (shift(mods) ? -1 : 1), ZONES); return true; }
		// Ctrl+Page Up / Down (or Page Up / Down on the categories) change category; in the list they page it
		if ((key == 266 || key == 267) && (ctl || zone == CATEGORIES || zone == SCOPE || zone == BACK)) { setCategory(cat + (key == 267 ? 1 : -1)); return true; }
		if (zone == SEARCH) {
			if (searchKey(key, mods)) return true;
			if (key != 265) return false; // letters and Space arrive as typed characters
			zone = ROWS;
			return true;
		}
		switch (zone) {
			case SCOPE -> {
				if (activate(key) || key == 264) { scopeOpen = true; scopeFocus = scopeIndex(); return true; }
				if (key == 263 || key == 262) { pickScope(Math.floorMod(scopeIndex() + (key == 262 ? 1 : -1), scopeItems().size())); return true; }
				return false;
			}
			case CATEGORIES -> {
				switch (key) {
					case 265 -> setCategory(cat - 1);
					case 264 -> setCategory(cat + 1);
					case 262 -> zone = ROWS;
					default -> { if (activate(key)) zone = ROWS; else return false; }
				}
				narrateFocus("Category " + CATS[cat]);
				return true;
			}
			case BACK -> { if (activate(key)) { onClose(); return true; } return false; }
			default -> { }
		}
		if (key == 259) { // Backspace outside the field still edits the search
			if (!query.isEmpty()) { caret = query.length(); searchKey(259, 0); }
			return true;
		}
		if (shown.isEmpty()) return false;
		zone = ROWS;
		switch (key) {
			case 265 -> selected = Math.floorMod(selected - 1, shown.size());
			case 264 -> selected = Math.floorMod(selected + 1, shown.size());
			case 263, 262 -> {
				Row r = shown.get(selected);
				if (r.type() == Type.SLIDER) r.step().accept(key == 262 ? 1 : -1); // live, written 300 ms after the last key
				else if (steps(r)) r.step().accept(key == 262 ? 1 : -1);
				if (steps(r)) rowSound(r);
			}
			case 268 -> selected = 0;
			case 269 -> selected = shown.size() - 1;
			case 266, 267 -> { // a page: the list scrolls a page and the focus moves with it by as many rows
				float rh = serverPage() ? 52 : ROW_H;
				int page = Math.max(1, (int) ((listBottom() - TOP) / rh) - 1);
				rowsArea().list.page(key == 267 ? 1 : -1, rh, Fx.millis());
				selected = Math.clamp(selected + (key == 267 ? page : -page), 0, shown.size() - 1);
			}
			case 257, 335 -> activateRow(shown.get(selected));
			case 32 -> activateRow(shown.get(selected));
			default -> { return false; }
		}
		if (shown.get(selected).type() != Type.SLIDER) endLive();
		revealFocus = true;
		return true;
	}

	private void setCategory(int i) {
		if (Math.floorMod(i, CATS.length) != cat || !query.isEmpty()) Fx.sound(Fx.Sound.CLICK);
		caret = 0;
		query = "";
		cat = Math.floorMod(i, CATS.length);
		selected = 0;
		refresh();
	}

	/** Rows Left/Right change. Links (Forget, Theme editor), keys and notes only react to Enter or a click. */
	private static boolean steps(Row r) {
		return switch (r.type()) { case TOGGLE, SLIDER, CHOICE, CYCLE -> true; case LINK, KEY, NOTE -> false; };
	}

	private void activateRow(Row r) {
		if (r.type() == Type.KEY) { listening = r; Fx.sound(Fx.Sound.CLICK); }
		else if (r.type() != Type.SLIDER) { r.step().accept(0); rowSound(r); }
	}

	/** The interface sound for a change on a row: on / off for switches, a tick for sliders, a click otherwise. */
	private static void rowSound(Row r) {
		switch (r.type()) {
			case TOGGLE -> Fx.sound(r.on().getAsBoolean() ? Fx.Sound.ON : Fx.Sound.OFF);
			case SLIDER -> Fx.sound(Fx.Sound.TICK);
			default -> Fx.sound(Fx.Sound.CLICK);
		}
	}

	@Override
	protected boolean typed(String s) {
		if (listening != null) return true;
		if (scopeOpen) return true;
		if (s.isBlank() && (query.isEmpty() || zone != SEARCH)) return false; // Space on a row acts on the row
		if (zone != SEARCH) { zone = SEARCH; caret = query.length(); }
		insert(s);
		return true;
	}

	@Override
	protected boolean click(double x, double y, int button) {
		x -= ox;
		if (listening != null) { listening = null; return true; }
		if (scopeOpen) {
			for (int i = 0; i < scopeBoxes.size(); i++) if (scopeBoxes.get(i).hit(x, y)) { pickScope(i); return true; }
			scopeOpen = false;
			return true;
		}
		if (clearBox != null && clearBox.hit(x, y)) { caret = 0; setQuery(""); zone = SEARCH; return true; }
		if (searchBox != null && searchBox.hit(x, y)) {
			zone = SEARCH;
			// caret where the text was clicked
			float tx = searchBox.x() + 18;
			int at = query.length();
			for (int i = 0; i <= query.length(); i++) if (tx + Ui.width(query.substring(0, i), Ui.STRONG, Ui.BODY) >= x - 1) { at = i; break; }
			caret = at;
			selectAll = doubleClicked && !query.isEmpty();
			return true;
		}
		if (profileBox != null && profileBox.hit(x, y)) { zone = SCOPE; scopeOpen = true; scopeFocus = scopeIndex(); return true; }
		if (backBox != null && backBox.hit(x, y)) { onClose(); return true; }
		for (int i = 0; i < CATS.length; i++) if (catBoxes[i] != null && catBoxes[i].hit(x, y)) { zone = CATEGORIES; setCategory(i); return true; }
		Scroll rows = rowsArea();
		for (int i = 0; i < Math.min(rowBoxes.size(), shown.size()); i++) {
			if (!rowBoxes.get(i).hit(x, y) || !rows.visible(x, y)) continue;
			selected = i;
			zone = ROWS;
			Row r = shown.get(i);
			Ui.Rect[] opts = choiceBoxes.get(i);
			if (opts != null) {
				for (int k = 0; k < opts.length; k++) if (opts[k].hit(x, y)) {
					int d = k - r.chosen().getAsInt();
					if (d != 0) r.step().accept(d); // the option already chosen stays chosen (step(0) means "next" for Enter)
					return true;
				}
				return true;
			}
			Ui.Rect box = controlBoxes.get(i);
			if (r.type() == Type.KEY) { listening = r; return true; }
			if (r.type() == Type.SLIDER && box != null && box.hit(x, y)) {
				if (doubleClicked && r.def() != null) { resetSlider(r); return true; }
				dragging = i; slide(x); return true;
			}
			if (r.type() == Type.TOGGLE || r.type() == Type.LINK || box != null && box.hit(x, y)) {
				r.step().accept(button == RIGHT ? -1 : r.type() == Type.CYCLE ? 1 : 0);
				rowSound(r);
			}
			return true;
		}
		return false;
	}

	/** Double click on a slider: its default (audit #27 asks the same of the Theme sliders). */
	private void resetSlider(Row r) {
		switch (r.label()) {
			case "Hotbar curve" -> live(x -> x.withCurvature(1));
			case "Lore time" -> { // each profile back to its own default (Combat's is short and flat)
				if (dragStart == null) dragStart = NoctenState.saved();
				for (String id : NoctenState.saved().profiles().keySet()) if (target == null || target.equals(id))
					NoctenState.updateLive(id, x -> x.withLoreDuration(Settings.COMBAT.equals(id) ? Settings.COMBAT_PROFILE.loreDuration() : LoreModel.DurationPolicy.DEFAULT));
			}
			default -> { }
		}
		endLive();
	}

	private void slide(double x) {
		if (dragging < 0 || dragging >= Math.min(controlBoxes.size(), shown.size()) || controlBoxes.get(dragging) == null) { dragging = -1; return; }
		Ui.Rect box = controlBoxes.get(dragging);
		Row r = shown.get(dragging);
		String was = r.value().get();
		r.setT().accept(Math.clamp((x - box.x() - 5) / (box.w() - 10), 0, 1));
		if (!was.equals(r.value().get())) Fx.sound(Fx.Sound.TICK);
	}

	@Override
	protected boolean drag(double x, double y, int button) {
		if (dragging < 0) return false;
		slide(x - ox);
		return true;
	}

	@Override
	protected void release(double x, double y) {
		if (dragging >= 0) endLive(); // one write and one undo step per drag (audit #24)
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

	/** Opens Settings on a category (tests and the hub use it). */
	public SettingsScreen category(int i) { cat = Math.floorMod(i, CATS.length); selected = 0; refresh(); return this; }

	public SettingsScreen focus(int row) { selected = Math.clamp(row, 0, Math.max(0, shown.size() - 1)); return this; }

	public static void open() { Minecraft mc = Minecraft.getInstance(); HudBridge.show(mc, new SettingsScreen(null)); }
}
