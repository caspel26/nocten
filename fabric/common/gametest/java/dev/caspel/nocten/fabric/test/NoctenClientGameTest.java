package dev.caspel.nocten.fabric.test;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

/** Real in-game captures. Output: build/run/clientGameTest/screenshots (see docs/screenshots.md). */
@SuppressWarnings("UnstableApiUsage")
public class NoctenClientGameTest implements FabricClientGameTest {
	private static void give(TestSingleplayerContext sp, int slot, String item) {
		sp.getServer().runCommand("item replace entity @p hotbar." + slot + " with " + item);
	}

	private static void size(ClientGameTestContext context, int w, int h, int scale) {
		context.runOnClient(c -> { c.getWindow().setWindowed(w, h); c.options.guiScale().set(scale); c.resizeGui(); });
		context.waitTicks(8);
	}

	/** Re-selects slot 5 so its pennant is on screen, then waits for the lore lines. */
	private static void lore(ClientGameTestContext context) {
		context.runOnClient(c -> c.player.getInventory().setSelectedSlot(3));
		context.waitTicks(4);
		context.runOnClient(c -> c.player.getInventory().setSelectedSlot(4));
		context.waitTicks(10);
	}

	/** HUD, pause rail, settings and hub at one window size and GUI scale. */
	private static void matrix(ClientGameTestContext context, int w, int h, int scale) {
		String tag = w + "x" + h + "-s" + scale;
		size(context, w, h, scale);
		context.setScreen(() -> null);
		lore(context);
		context.takeScreenshot("res-" + tag + "-hud");
		context.setScreen(() -> new net.minecraft.client.gui.screens.PauseScreen(true));
		context.waitTicks(6);
		context.takeScreenshot("res-" + tag + "-pause");
		if ((w == 854 && h == 480) || (w == 2560 && h == 1440 && scale == 4)) { // the compact rail at the smallest and a large window
			for (int i = 0; i < 4; i++) context.getInput().pressKey(InputConstants.KEY_DOWN);
			context.waitTicks(12); // the focused entry's description appears after 350 ms
			context.takeScreenshot("hub-compact-" + w + "x" + h);
		}
		context.setScreen(() -> new dev.caspel.nocten.fabric.SettingsScreen().focus(5));
		context.waitTicks(16); // past the staggered entrance (about 700 ms)
		context.takeScreenshot("res-" + tag + "-settings");
		context.setScreen(() -> new dev.caspel.nocten.fabric.HubScreen(null));
		context.waitTicks(16);
		context.takeScreenshot("res-" + tag + "-hub");
		context.setScreen(() -> null);
	}

	/** Clicks at a point in the open screen's units (menu units; HUD Studio's HUD space), MenuSpace.windowPerUnit. */
	private static void click(ClientGameTestContext context, float[] gu) {
		if (gu == null) throw new AssertionError("nothing to click");
		double k = k(context);
		context.getInput().setCursorPos(gu[0] * k, gu[1] * k);
		context.waitTicks(2);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(3);
	}

	private static void point(ClientGameTestContext context, float[] gu) {
		double k = k(context);
		context.getInput().setCursorPos(gu[0] * k, gu[1] * k);
		context.waitTicks(3);
	}

	private static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }

	private static <T> T screen(ClientGameTestContext context, Class<T> type) {
		return context.computeOnClient(c -> type.isInstance(c.gui.screen()) ? type.cast(c.gui.screen()) : null);
	}

	private static String screenName(ClientGameTestContext context) {
		return context.computeOnClient(c -> c.gui.screen() == null ? "none" : c.gui.screen().getClass().getSimpleName());
	}

	/** Window pixels per unit of the open screen. */
	private static double k(ClientGameTestContext context) {
		return context.computeOnClient(c -> dev.caspel.nocten.fabric.MenuSpace.windowPerUnit(c.gui.screen()));
	}

	private static void ctrl(ClientGameTestContext context, int key) {
		context.getInput().holdControl();
		context.getInput().pressKey(key);
		context.getInput().releaseControl();
		context.waitTicks(2);
	}

	private static dev.caspel.nocten.core.WidgetOffsets.Offset compass(ClientGameTestContext context) {
		return context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.offsets().get("compass"));
	}

	private static int hudSize(ClientGameTestContext context) {
		return context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.settings().active().features().size());
	}

	/**
	 * A 100-character lore line and a long name: the pennant must clip to the screen (it used to throw from Math.clamp
	 * every frame once it was wider than the screen less 8 gu), compact and expanded, on the HUD and in Theme's preview.
	 */
	private static void longLore(ClientGameTestContext context, TestSingleplayerContext sp) {
		String line = "WHEN WORN: MAXIMUM WARDING, MOVEMENT WHILE WADING, WRATH AGAINST MONSTERS WITHIN WIDE MEADOWS AT NIGHT";
		line = (line + " " + line).substring(0, 100);
		give(sp, 2, "minecraft:paper[custom_name={text:\"Relic of the Endless Northern Watchtower\",color:\"gold\",italic:false},"
			+ "lore=[{text:\"" + line + "\",color:\"#F28FA5\",italic:false},{text:\"Second line\",color:\"gray\",italic:false}]]");
		var before = context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.settings().active().loreMode());
		int[][] sizes = {{854, 480}, {480, 854}};
		for (int[] wh : sizes) {
			size(context, wh[0], wh[1], 2);
			String tag = wh[0] + "x" + wh[1];
			for (var mode : new dev.caspel.nocten.core.LoreModel.Mode[] {dev.caspel.nocten.core.LoreModel.Mode.COMPACT, dev.caspel.nocten.core.LoreModel.Mode.EXPANDED}) {
				context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.update(null, p -> p.withLoreMode(mode)));
				context.runOnClient(c -> c.player.getInventory().setSelectedSlot(1));
				context.waitTicks(4);
				context.runOnClient(c -> c.player.getInventory().setSelectedSlot(2));
				context.waitTicks(12);
				context.takeScreenshot("long-lore-" + tag + "-" + mode.name().toLowerCase(java.util.Locale.ROOT));
			}
			context.setScreen(() -> new dev.caspel.nocten.fabric.ThemeScreen());
			context.waitTicks(4);
			context.takeScreenshot("long-lore-" + tag + "-theme-preview");
			context.setScreen(() -> null);
		}
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.update(null, p -> p.withLoreMode(before)));
		size(context, 1920, 1080, 3);
	}

	/** Settings: hover a low row then switch to a shorter list; clicking the chosen option keeps it; the Theme rows. */
	private static void settingsInput(ClientGameTestContext context) {
		context.setScreen(() -> new dev.caspel.nocten.fabric.SettingsScreen().category(0));
		context.waitTicks(4);
		point(context, new float[] {300, 300}); // the first pointer position never takes the focus
		var ss = screen(context, dev.caspel.nocten.fabric.SettingsScreen.class);
		// the lowest row on screen (the HUD list grew with the minimap rows and now scrolls)
		int low = context.computeOnClient(c -> { int i = ss.rowCount() - 1; while (i > 0 && (ss.rowPoint(i) == null || ss.rowPoint(i)[1] < 0)) i--; return i; });
		float[] lowRow = context.computeOnClient(c -> ss.rowPoint(low));
		point(context, lowRow);
		check(context.computeOnClient(c -> ss.selectedRow()) == low, "hovering the lowest HUD row focuses it");
		context.runOnClient(c -> ss.category(1)); // Map: fewer rows (Page Down now pages the list; Ctrl+Page Down changes category)
		context.getInput().setCursorPos(lowRow[0] * k(context) + 3, lowRow[1] * k(context) + 1);
		context.waitTicks(4);
		check(context.computeOnClient(c -> ss.selectedRow() < ss.rowCount()), "the focus stays on a row of the new list");
		context.getInput().typeChars("motion"); // search: fewer rows again, with the pointer still low
		context.getInput().setCursorPos(lowRow[0] * k(context) - 3, lowRow[1] * k(context));
		context.waitTicks(4);
		check(context.computeOnClient(c -> ss.selectedRow() < ss.rowCount()), "search keeps the focus inside the results");
		// Hotbar > HUD size is a choice: clicking the option already chosen keeps it.
		context.setScreen(() -> new dev.caspel.nocten.fabric.SettingsScreen().category("Hotbar"));
		context.waitTicks(4);
		var hud = screen(context, dev.caspel.nocten.fabric.SettingsScreen.class);
		int sizeRow = context.computeOnClient(c -> hud.row("HUD size"));
		check(hudSize(context) == 0, "Size starts on Auto");
		click(context, context.computeOnClient(c -> hud.choicePoint(sizeRow, 0)));
		check(hudSize(context) == 0, "clicking Auto again keeps Auto, got " + hudSize(context));
		click(context, context.computeOnClient(c -> hud.choicePoint(sizeRow, 2)));
		check(hudSize(context) == 3, "clicking 3× picks 3×");
		click(context, context.computeOnClient(c -> hud.choicePoint(sizeRow, 2)));
		check(hudSize(context) == 3, "and clicking it again keeps it, got " + hudSize(context));
		click(context, context.computeOnClient(c -> hud.choicePoint(sizeRow, 0)));
		check(hudSize(context) == 0, "back to Auto");
		// Map > Map shape: Enter steps to the next option, Left steps back; the Manage waypoints link ignores Left and Right.
		context.setScreen(() -> new dev.caspel.nocten.fabric.SettingsScreen().category("Map").focus("Map shape"));
		context.waitTicks(4);
		boolean square = context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.settings().active().features().map().square());
		context.getInput().pressKey(InputConstants.KEY_RETURN);
		context.waitTicks(2);
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.settings().active().features().map().square()) != square, "Enter on Map shape picks the next shape");
		context.getInput().pressKey(InputConstants.KEY_LEFT);
		context.waitTicks(2);
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.settings().active().features().map().square()) == square, "Left steps back");
		context.runOnClient(c -> ((dev.caspel.nocten.fabric.SettingsScreen) c.gui.screen()).focus("Manage waypoints"));
		context.getInput().pressKey(InputConstants.KEY_RIGHT);
		context.getInput().pressKey(InputConstants.KEY_LEFT);
		context.waitTicks(3);
		check(screen(context, dev.caspel.nocten.fabric.SettingsScreen.class) != null, "Left/Right on the Manage waypoints link do not open it, got " + screenName(context));
		context.getInput().pressKey(InputConstants.KEY_RETURN);
		context.waitTicks(3);
		check(screen(context, dev.caspel.nocten.fabric.WaypointsScreen.class) != null, "Enter opens it, got " + screenName(context));
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(3);
		check(screen(context, dev.caspel.nocten.fabric.SettingsScreen.class) != null, "Esc in Waypoints returns to Settings, got " + screenName(context));
		context.setScreen(() -> null);
		// Theme: hover a row of a longer tab, then switch tab: the stale row must not take the focus.
		context.setScreen(() -> new dev.caspel.nocten.fabric.ThemeScreen().tab(1));
		context.waitTicks(4);
		var ts = screen(context, dev.caspel.nocten.fabric.ThemeScreen.class);
		float[] row4 = context.computeOnClient(c -> ts.rowPoint(4));
		point(context, row4);
		check(context.computeOnClient(c -> ts.focus()) == 4, "hover focuses the fifth Shape & motion row");
		context.getInput().pressKey(InputConstants.KEY_PAGEDOWN); // next tab, Type: four rows (Tab moves between areas)
		context.getInput().setCursorPos(row4[0] * k(context) + 2, row4[1] * k(context));
		context.waitTicks(4);
		int f = context.computeOnClient(c -> ts.focus());
		check(f == 0, "after a tab switch the stale row does not take the focus, got " + f);
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(3);
	}

	/** Studio: a whole drag is one undo step, a burst of nudges another; Ctrl+Z / Ctrl+Y. A good layout save keeps a settings error. */
	private static void studioUndo(ClientGameTestContext context) {
		context.setScreen(() -> new dev.caspel.nocten.fabric.StudioScreen());
		context.waitTicks(4);
		var st = screen(context, dev.caspel.nocten.fabric.StudioScreen.class);
		var start = compass(context);
		float[] p = context.computeOnClient(c -> st.widgetPoint("compass"));
		double kk = k(context);
		context.getInput().setCursorPos(p[0] * kk, p[1] * kk);
		context.waitTicks(2);
		context.getInput().holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(1);
		for (int i = 1; i <= 30; i++) { context.getInput().setCursorPos((p[0] + i * 1.5) * kk, (p[1] + i) * kk); context.waitTicks(1); }
		context.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(2);
		var dragged = compass(context);
		check(!dragged.equals(start), "the drag moved the compass");
		for (int i = 0; i < 5; i++) context.getInput().pressKey(InputConstants.KEY_RIGHT);
		context.waitTicks(2);
		var nudged = compass(context);
		check(Math.abs(nudged.dx() - dragged.dx() - 5) < 1e-6, "five nudges of 1 gu, got " + nudged + " after " + dragged);
		ctrl(context, InputConstants.KEY_Z);
		check(compass(context).equals(dragged), "Ctrl+Z undoes the five nudges at once, got " + compass(context));
		ctrl(context, InputConstants.KEY_Z);
		check(compass(context).equals(start), "a second Ctrl+Z puts the compass back where the drag started, got " + compass(context));
		ctrl(context, InputConstants.KEY_Y);
		check(compass(context).equals(dragged), "Ctrl+Y redoes the drag, got " + compass(context));
		context.getInput().pressKey(InputConstants.KEY_R); // reset the compass, so later captures are unchanged
		context.waitTicks(2);
		// A failed settings save stays on screen when the layout then saves fine (one error per concern).
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.settingsError("Could not save settings: test"));
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(3);
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.layoutError() == null), "the layout saved");
		check("Could not save settings: test".equals(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.lastError())), "saving the layout keeps the settings error");
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.settingsError(null));
	}

	/**
	 * The vanilla buttons the rail reaches: Options, Advancements, Statistics, and Open to LAN (26.3 and 26.4 moved it into
	 * World options on the main rail), each and back to the rail.
	 */
	private static void railVanilla(ClientGameTestContext context) {
		String[][] entries = {{"Options", "OptionsScreen"}, {"Advancements", "AdvancementsScreen"}, {"Statistics", "StatsScreen"}};
		for (String[] e : entries) {
			context.setScreen(() -> new net.minecraft.client.gui.screens.PauseScreen(true));
			context.waitTicks(6);
			var hub = screen(context, dev.caspel.nocten.fabric.HubScreen.class);
			check(hub != null, "the pause menu is the rail");
			click(context, context.computeOnClient(c -> hub.point(e[0])));
			context.waitTicks(4);
			check(screenName(context).equals(e[1]), e[0] + " opens " + e[1] + ", got " + screenName(context));
			context.takeScreenshot("rail-" + e[0].toLowerCase(java.util.Locale.ROOT));
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitTicks(5);
			check(screen(context, dev.caspel.nocten.fabric.HubScreen.class) != null, "Esc in " + e[1] + " returns to the rail, got " + screenName(context));
		}
		var hub = screen(context, dev.caspel.nocten.fabric.HubScreen.class);
		float[] lan = context.computeOnClient(c -> hub.point("World options"));
		check(lan != null, "Rail holds World options, got " + context.computeOnClient(c -> hub.labels()));
		click(context, lan);
		context.waitTicks(4);
		check(screenName(context).equals("WorldOptionsScreen"), "World Options opens, got " + screenName(context));
		context.takeScreenshot("rail-world-options");
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(5);
		var back = screen(context, dev.caspel.nocten.fabric.HubScreen.class);
		check(back != null, "and Esc returns to the rail, got " + screenName(context));
		check(context.computeOnClient(c -> back.point("Save and quit")) != null, "Save and quit is on the rail in single player");
		context.setScreen(() -> null);
		context.waitTicks(3);
	}

	/** Real left clicks (SDL button numbering on 26.x): a pause-rail entry, a Settings toggle, a Theme slider. */
	private static void mouse(ClientGameTestContext context) {
		context.setScreen(() -> new net.minecraft.client.gui.screens.PauseScreen(true));
		context.waitTicks(6);
		click(context, context.computeOnClient(c -> c.gui.screen() instanceof dev.caspel.nocten.fabric.HubScreen h ? h.point("Settings") : null));
		check(context.computeOnClient(c -> c.gui.screen() instanceof dev.caspel.nocten.fabric.SettingsScreen), "a left click on the rail opens Settings");
		var fromRail = screen(context, dev.caspel.nocten.fabric.SettingsScreen.class);
		click(context, context.computeOnClient(c -> fromRail.categoryPoint(1))); // Widgets, by a real click
		check("Widgets".equals(context.computeOnClient(c -> fromRail.pageName())), "a click on Widgets shows Widgets, got " + context.computeOnClient(c -> fromRail.pageName()));
		int compassRow = context.computeOnClient(c -> fromRail.row("Compass"));
		boolean compass = context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.settings().active().features().compass());
		click(context, context.computeOnClient(c -> fromRail.controlPoint(compassRow)));
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.settings().active().features().compass()) != compass, "a left click flips the Compass toggle");
		context.takeScreenshot("mouse-settings-toggle");
		click(context, context.computeOnClient(c -> fromRail.controlPoint(compassRow)));
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.settings().active().features().compass()) == compass, "and back");
		context.setScreen(() -> new dev.caspel.nocten.fabric.ThemeScreen());
		context.waitTicks(4);
		click(context, context.computeOnClient(c -> ((dev.caspel.nocten.fabric.ThemeScreen) c.gui.screen()).sliderAt(0, 0.8)));
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.style().material().tint()) == 160, "a left click on the Tint slider sets 160%");
		context.takeScreenshot("mouse-theme-slider");
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(4);
		var tsm = screen(context, dev.caspel.nocten.fabric.ThemeScreen.class);
		check(tsm != null && context.computeOnClient(c -> tsm.modalShown()), "Esc with changes asks Save, Discard or Continue editing");
		context.takeScreenshot("theme-leave-modal");
		click(context, context.computeOnClient(c -> tsm.modalPoint(1))); // Discard, by a real click
		context.waitTicks(3);
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.style().material().tint()) == 100, "Discard reverts the draft");
		check(screen(context, dev.caspel.nocten.fabric.ThemeScreen.class) == null, "and leaves");
	}

	/** ui/09: each tab, a custom colour by mouse, "Match others", and the custom theme saved on the live HUD. */
	private static void theme(ClientGameTestContext context) {
		context.runOnClient(c -> c.player.getInventory().setSelectedSlot(4)); // the enchanted diamond sword
		context.waitTicks(4);
		// Motion merged into Shape & motion (spec 6.3): the "theme-motion" capture shows that tab
		String[] tabs = {"theme", "theme-shape", "theme-type", "theme-motion"};
		int[] tabOf = {0, 1, 2, 1};
		for (int i = 0; i < tabs.length; i++) {
			int t = tabOf[i];
			context.setScreen(() -> new dev.caspel.nocten.fabric.ThemeScreen().tab(t));
			context.waitTicks(5);
			context.takeScreenshot(tabs[i]);
		}
		context.setScreen(() -> new dev.caspel.nocten.fabric.ThemeScreen());
		context.waitTicks(4);
		click(context, context.computeOnClient(c -> ((dev.caspel.nocten.fabric.ThemeScreen) c.gui.screen()).channelPoint(0, 300 / 359.0)));
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.style().displayName()).equals("Custom"), "a hue change makes the theme Custom");
		context.takeScreenshot("theme-custom");
		click(context, context.computeOnClient(c -> ((dev.caspel.nocten.fabric.ThemeScreen) c.gui.screen()).matchPoint()));
		context.takeScreenshot("theme-match");
		// Shape: square slot, sharp corners (keyboard), then save with Enter and look at the real HUD.
		context.getInput().pressKey(InputConstants.KEY_PAGEDOWN);
		context.getInput().pressKey(InputConstants.KEY_RIGHT);
		context.getInput().pressKey(InputConstants.KEY_DOWN);
		context.getInput().pressKey(InputConstants.KEY_RIGHT);
		context.waitTicks(3);
		context.takeScreenshot("theme-custom-shape");
		context.getInput().pressKey(InputConstants.KEY_RETURN);
		context.waitTicks(3);
		context.setScreen(() -> null);
		lore(context);
		context.takeScreenshot("theme-custom-hud");
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.saved().active().style().displayName()).equals("Custom"), "Enter saves the custom theme");
		// Reset theme by mouse-free key R, saved: the captures that follow use Lilac Nights again.
		context.setScreen(() -> new dev.caspel.nocten.fabric.ThemeScreen());
		context.waitTicks(3);
		context.getInput().pressKey(InputConstants.KEY_R);
		context.getInput().pressKey(InputConstants.KEY_RETURN);
		context.waitTicks(3);
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.style().equals(dev.caspel.nocten.core.ThemeStyle.of(dev.caspel.nocten.core.Themes.LILAC_NIGHTS))), "Reset theme");
	}

	private static void reloadPacks(ClientGameTestContext context) {
		context.runOnClient(c -> c.reloadResourcePacks());
		context.waitTicks(5);
		context.waitFor(c -> c.gui.overlay() == null, 2400);
		context.waitTicks(10);
	}

	/** ui/07 with real packs: columns, try and keep a diamond, reload, and the world changes. */
	private static void prism(ClientGameTestContext context) {
		java.util.List<String> before = context.computeOnClient(c -> {
			try { TestPacks.write(c.getResourcePackDirectory()); } catch (java.io.IOException e) { throw new RuntimeException(e); }
			var repo = c.getResourcePackRepository();
			java.util.List<String> was = new java.util.ArrayList<>(repo.getSelectedIds());
			repo.reload();
			java.util.List<String> ids = new java.util.ArrayList<>(was);
			for (String p : new String[] {"file/Ember", "file/Meadow", "file/Quiet Rain", "file/Softline"}) if (repo.isAvailable(p) && !ids.contains(p)) ids.add(p);
			repo.setSelected(ids);
			return was;
		});
		reloadPacks(context);
		context.setScreen(() -> null);
		context.waitTicks(10);
		context.takeScreenshot("prism-world-meadow");
		context.setScreen(() -> new dev.caspel.nocten.fabric.PrismScreen());
		context.waitTicks(1);
		context.waitFor(c -> !dev.caspel.nocten.fabric.PrismScreen.scanning(), 600); // packs are read off the render thread
		context.waitTicks(3);
		// A resize runs init again: the columns stay and no pack is read again.
		int scans = context.computeOnClient(c -> dev.caspel.nocten.fabric.PrismScreen.scans());
		var prismScreen = screen(context, dev.caspel.nocten.fabric.PrismScreen.class);
		size(context, 1280, 720, 2);
		size(context, 1920, 1080, 3);
		check(screen(context, dev.caspel.nocten.fabric.PrismScreen.class) == prismScreen, "Prism stays open across a resize");
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.PrismScreen.scans()) == scans && !context.computeOnClient(c -> dev.caspel.nocten.fabric.PrismScreen.scanning()),
			"a resize does not rescan the packs");
		context.takeScreenshot("prism");
		// Point at the game's Blocks diamond: tried, not kept.
		point(context, context.computeOnClient(c -> ((dev.caspel.nocten.fabric.PrismScreen) c.gui.screen()).cell(0, "Default")));
		context.takeScreenshot("prism-try");
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(3);
		context.getInput().setCursorPos(5, 5);
		context.waitTicks(3);
		context.takeScreenshot("prism-kept");
		context.getInput().pressKey(InputConstants.KEY_R); // Reload to apply
		context.waitTicks(5);
		context.waitFor(c -> c.gui.overlay() == null, 2400);
		context.waitTicks(10);
		context.takeScreenshot("prism-reloaded");
		context.setScreen(() -> null);
		context.waitTicks(40);
		context.takeScreenshot("prism-world-default-blocks");
		// Back to the player's own list and an empty mix, so the captures that follow are unchanged.
		context.runOnClient(c -> {
			dev.caspel.nocten.fabric.PrismRuntime.reset();
			c.getResourcePackRepository().setSelected(before);
		});
		reloadPacks(context);
	}

	private static void dblClick(ClientGameTestContext context, float[] gu) {
		if (gu == null) throw new AssertionError("nothing to click");
		double k = k(context);
		context.getInput().setCursorPos(gu[0] * k, gu[1] * k);
		context.waitTicks(2);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(3);
	}

	private static boolean compassOn(ClientGameTestContext context) {
		return context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.settings().active().features().compass());
	}

	/** Audit #21-#24, #09, #11, #03: the search field, the scope dropdown by keyboard, Undo, slider writes, High contrast. */
	private static void settingsMore(ClientGameTestContext context) {
		// Search: Ctrl+F, an alias, caret keys, paste, the clear button; Esc clears first, then leaves.
		context.setScreen(() -> new dev.caspel.nocten.fabric.SettingsScreen(new dev.caspel.nocten.fabric.HubScreen(null)));
		context.waitTicks(4);
		var ss = screen(context, dev.caspel.nocten.fabric.SettingsScreen.class);
		ctrl(context, InputConstants.KEY_F);
		check(context.computeOnClient(c -> ss.zone()) == 0, "Ctrl+F focuses the search field");
		context.takeScreenshot("settings-search-focused");
		context.getInput().typeChars("hp");
		context.waitTicks(3);
		check("Low-health border".equals(context.computeOnClient(c -> ss.rowLabel(0))), "the alias hp finds the low-health setting, got " + context.computeOnClient(c -> ss.rowLabel(0)));
		context.takeScreenshot("settings-search-alias");
		context.getInput().pressKey(InputConstants.KEY_HOME);
		context.getInput().typeChars("x");
		context.waitTicks(2);
		check("xhp".equals(context.computeOnClient(c -> ss.query())), "Home puts the caret first, got " + context.computeOnClient(c -> ss.query()));
		context.getInput().pressKey(InputConstants.KEY_DELETE);
		context.waitTicks(2);
		check("xp".equals(context.computeOnClient(c -> ss.query())), "Delete removes the next letter, got " + context.computeOnClient(c -> ss.query()));
		ctrl(context, InputConstants.KEY_A);
		context.getInput().pressKey(InputConstants.KEY_BACKSPACE);
		context.waitTicks(2);
		check(context.computeOnClient(c -> ss.query()).isEmpty(), "Ctrl+A and Backspace empty the field");
		context.runOnClient(c -> c.keyboardHandler.setClipboard("fps"));
		ctrl(context, InputConstants.KEY_V);
		check("FPS and ping".equals(context.computeOnClient(c -> ss.rowLabel(0))), "pasted fps finds FPS and ping, got " + context.computeOnClient(c -> ss.rowLabel(0)));
		click(context, context.computeOnClient(c -> ss.clearPoint()));
		check(context.computeOnClient(c -> ss.query()).isEmpty(), "the clear button empties the search");
		context.getInput().typeChars("zzqx");
		context.waitTicks(3);
		context.takeScreenshot("settings-search-empty");
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(2);
		check(screen(context, dev.caspel.nocten.fabric.SettingsScreen.class) == ss && context.computeOnClient(c -> ss.query()).isEmpty(), "the first Esc clears the search");
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(3);
		check(screen(context, dev.caspel.nocten.fabric.HubScreen.class) != null, "the second Esc leaves, got " + screenName(context));
		// Change for: a real dropdown, by keyboard (Tab to it, Enter, Down, Enter).
		context.setScreen(() -> new dev.caspel.nocten.fabric.SettingsScreen().category(0));
		context.waitTicks(4);
		var sk = screen(context, dev.caspel.nocten.fabric.SettingsScreen.class);
		for (int i = 0; i < 3; i++) context.getInput().pressKey(InputConstants.KEY_TAB);
		context.waitTicks(2);
		check(context.computeOnClient(c -> sk.zone()) == 1, "three Tabs reach Change for, got zone " + context.computeOnClient(c -> sk.zone()));
		context.getInput().pressKey(InputConstants.KEY_RETURN);
		context.getInput().pressKey(InputConstants.KEY_DOWN);
		context.getInput().pressKey(InputConstants.KEY_DOWN);
		context.waitTicks(4);
		context.takeScreenshot("settings-scope-menu");
		context.getInput().pressKey(InputConstants.KEY_RETURN);
		context.waitTicks(2);
		check("combat".equals(context.computeOnClient(c -> dev.caspel.nocten.fabric.SettingsScreen.target())), "the dropdown picks Combat by keyboard");
		context.runOnClient(c -> dev.caspel.nocten.fabric.SettingsScreen.target(null));
		context.getInput().pressKey(InputConstants.KEY_TAB);
		context.getInput().pressKey(InputConstants.KEY_TAB);
		context.waitTicks(4);
		check(context.computeOnClient(c -> sk.zone()) == 3, "and two more reach the rows");
		context.takeScreenshot("settings-keyboard-focus");
		// A toggle applies at once with an Undo toast; Ctrl+Z takes it back.
		context.runOnClient(c -> sk.category("Widgets"));
		context.waitTicks(3);
		int cRow = context.computeOnClient(c -> sk.row("Compass"));
		boolean was = compassOn(context);
		click(context, context.computeOnClient(c -> sk.controlPoint(cRow)));
		check(compassOn(context) != was, "the switch flips Compass");
		context.takeScreenshot("settings-undo-toast");
		ctrl(context, InputConstants.KEY_Z);
		check(compassOn(context) == was, "Ctrl+Z undoes it");
		// A slider drag changes the HUD live and is written once, on release (audit #24).
		context.runOnClient(c -> sk.category("Hotbar"));
		context.waitTicks(3);
		int curveRow = context.computeOnClient(c -> sk.row("Hotbar curve"));
		double curve = context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.settings().active().curvature());
		float[] sp = context.computeOnClient(c -> sk.controlPoint(curveRow));
		double kk = k(context);
		context.getInput().setCursorPos(sp[0] * kk, sp[1] * kk);
		context.waitTicks(2);
		context.getInput().holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(1);
		for (int i = 1; i <= 10; i++) { context.getInput().setCursorPos((sp[0] - i * 2.5) * kk, sp[1] * kk); context.waitTicks(1); }
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.pendingWrite()), "during the drag nothing is written yet");
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.settings().active().curvature()) < curve, "but the HUD already follows");
		context.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(2);
		check(!context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.pendingWrite()), "release writes it");
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.saved().active().curvature()) < curve, "the saved value is the dragged one");
		ctrl(context, InputConstants.KEY_Z);
		check(Math.abs(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.saved().active().curvature()) - curve) < 1e-9, "one Ctrl+Z undoes the whole drag");
		dblClick(context, context.computeOnClient(c -> sk.controlPoint(curveRow)));
		check(Math.abs(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.saved().active().curvature()) - 1.0) < 1e-9, "a double click restores the default curve");
		// High contrast (Settings > Accessibility).
		context.setScreen(() -> new dev.caspel.nocten.fabric.SettingsScreen().category("Accessibility").focus("High contrast"));
		context.waitTicks(4);
		context.getInput().pressKey(InputConstants.KEY_RETURN);
		context.waitTicks(4);
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.highContrast()), "Enter turns High contrast on");
		context.takeScreenshot("settings-high-contrast");
		context.setScreen(() -> new net.minecraft.client.gui.screens.PauseScreen(true));
		context.waitTicks(6);
		context.takeScreenshot("pause-high-contrast");
		context.setScreen(() -> new dev.caspel.nocten.fabric.ThemeScreen());
		context.waitTicks(5);
		context.takeScreenshot("theme-high-contrast");
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.highContrast(false));
		context.setScreen(() -> null);
		context.waitTicks(2);
		// Paper, the light theme: every Nocten menu is a pale sheet with ink text (Ui's light surface)
		var themeBefore = context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.settings().active().theme());
		prof(context, p -> p.withTheme(dev.caspel.nocten.core.Themes.PAPER));
		context.setScreen(() -> new dev.caspel.nocten.fabric.SettingsScreen());
		context.waitTicks(6);
		context.takeScreenshot("settings-paper");
		context.setScreen(() -> new net.minecraft.client.gui.screens.PauseScreen(true));
		context.waitTicks(6);
		context.takeScreenshot("hub-paper");
		context.setScreen(() -> new dev.caspel.nocten.fabric.ThemeScreen());
		context.waitTicks(6);
		context.takeScreenshot("theme-paper");
		context.setScreen(() -> new dev.caspel.nocten.fabric.PrismScreen());
		context.waitTicks(6);
		context.takeScreenshot("prism-paper");
		prof(context, p -> p.withTheme(themeBefore));
		context.setScreen(() -> null);
		context.waitTicks(2);
	}

	/** Audit #25-#28, #09, #11: hex entry, picker, undo, double-click reset, previewing another profile, a scene enlarged. */
	private static void themeMore(ClientGameTestContext context) {
		context.setScreen(() -> new dev.caspel.nocten.fabric.ThemeScreen());
		context.waitTicks(4);
		var ts = screen(context, dev.caspel.nocten.fabric.ThemeScreen.class);
		String start = context.computeOnClient(c -> ts.roleHex());
		click(context, context.computeOnClient(c -> ts.hexPoint()));
		context.getInput().typeChars("D08C");
		context.waitTicks(2);
		context.takeScreenshot("theme-hex-edit");
		context.getInput().typeChars("F0");
		context.waitTicks(3);
		String typed = context.computeOnClient(c -> ts.roleHex());
		check(!typed.equals(start), "typing a hex changes the Thread colour, got " + typed);
		ctrl(context, InputConstants.KEY_Z);
		check(context.computeOnClient(c -> ts.roleHex()).equals(start), "Ctrl+Z undoes it");
		ctrl(context, InputConstants.KEY_Y);
		check(context.computeOnClient(c -> ts.roleHex()).equals(typed), "Ctrl+Y redoes it");
		click(context, context.computeOnClient(c -> ts.swatchPoint()));
		check(context.computeOnClient(c -> ts.pickerOpen()), "the swatch opens the picker");
		click(context, context.computeOnClient(c -> ts.squarePoint(0.35, 0.8)));
		context.takeScreenshot("theme-picker");
		check(!context.computeOnClient(c -> ts.roleHex()).equals(typed), "a click in the square sets the colour");
		click(context, context.computeOnClient(c -> ((dev.caspel.nocten.fabric.ThemeScreen) c.gui.screen()).sliderAt(0, 0.8)));
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.style().material().tint()) == 160, "Tint at 160%");
		dblClick(context, context.computeOnClient(c -> ((dev.caspel.nocten.fabric.ThemeScreen) c.gui.screen()).sliderAt(0, 0.8)));
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.style().material().tint()) == 100,
			"a double click restores the default Tint, got " + context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.style().material().tint()));
		for (int i = 0; i < 2; i++) context.getInput().pressKey(InputConstants.KEY_TAB);
		context.waitTicks(4);
		context.takeScreenshot("theme-keyboard-focus");
		context.getInput().pressKey(InputConstants.KEY_ESCAPE); // closes the picker
		context.getInput().pressKey(InputConstants.KEY_ESCAPE); // asks
		context.waitTicks(3);
		check(context.computeOnClient(c -> ts.modalShown()), "leaving with changes asks");
		context.getInput().pressKey(InputConstants.KEY_RIGHT);
		context.getInput().pressKey(InputConstants.KEY_RETURN); // Discard
		context.waitTicks(3);
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.style().equals(dev.caspel.nocten.core.ThemeStyle.of(dev.caspel.nocten.core.Themes.LILAC_NIGHTS))), "Discard keeps the saved theme");
		// Editing Combat previews Combat (audit #26) and gives the profile in use back on leaving.
		String active = context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.saved().activeProfile());
		context.setScreen(() -> new dev.caspel.nocten.fabric.ThemeScreen().scope("combat"));
		context.waitTicks(5);
		check("combat".equals(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.settings().activeProfile())), "the HUD previews Combat");
		context.takeScreenshot("theme-preview-combat");
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(3);
		check(active.equals(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.settings().activeProfile())), "leaving gives the profile in use back");
		// A scene, enlarged with the real HUD in it.
		context.setScreen(() -> new dev.caspel.nocten.fabric.ThemeScreen());
		context.waitTicks(4);
		var t2 = screen(context, dev.caspel.nocten.fabric.ThemeScreen.class);
		click(context, context.computeOnClient(c -> t2.scenePoint(1)));
		check(context.computeOnClient(c -> t2.expandedScene()) == 1, "a click enlarges the Snow scene");
		context.takeScreenshot("theme-scene-expanded");
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(2);
		check(context.computeOnClient(c -> t2.expandedScene()) == -1, "Esc closes it");
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(3);
	}

	private static void waitReload(ClientGameTestContext context) {
		context.waitTicks(5);
		context.waitFor(c -> c.gui.overlay() == null && !dev.caspel.nocten.fabric.PrismScreen.scanning(), 2400);
		context.waitTicks(10);
	}

	/** Audit #29-#31, #05: pending changes and Undo, the drawer, a failed reload with Restore previous, many packs. */
	private static void prismMore(ClientGameTestContext context) {
		java.util.List<String> before = context.computeOnClient(c -> {
			try { TestPacks.write(c.getResourcePackDirectory()); } catch (java.io.IOException e) { throw new RuntimeException(e); }
			var repo = c.getResourcePackRepository();
			java.util.List<String> was = new java.util.ArrayList<>(repo.getSelectedIds());
			repo.reload();
			java.util.List<String> ids = new java.util.ArrayList<>(was);
			for (String p : new String[] {"file/Ember", "file/Meadow", "file/Quiet Rain", "file/Softline"}) if (repo.isAvailable(p) && !ids.contains(p)) ids.add(p);
			repo.setSelected(ids);
			return was;
		});
		reloadPacks(context);
		context.setScreen(() -> new dev.caspel.nocten.fabric.PrismScreen());
		waitReload(context);
		var ps = screen(context, dev.caspel.nocten.fabric.PrismScreen.class);
		point(context, context.computeOnClient(c -> ps.cell(0, "Default")));
		context.waitTicks(6); // the tooltip waits 160 ms
		context.takeScreenshot("prism-tooltip");
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(2);
		context.getInput().setCursorPos(5, 5);
		context.waitTicks(3);
		check(context.computeOnClient(c -> ps.changes()) == 1, "a click is one pending change, not a saved one");
		context.takeScreenshot("prism-pending");
		click(context, context.computeOnClient(c -> ps.undoPoint()));
		check(context.computeOnClient(c -> ps.changes()) == 0, "Undo takes it back");
		// The drawer: I opens it, typing searches it, a click puts a pack in.
		context.getInput().pressKey(InputConstants.KEY_I);
		context.waitTicks(4);
		check(context.computeOnClient(c -> ps.drawerOpen()), "I opens the drawer");
		context.takeScreenshot("prism-drawer");
		context.getInput().typeChars("tall");
		context.waitTicks(3);
		context.takeScreenshot("prism-drawer-search");
		click(context, context.computeOnClient(c -> ps.drawerItemPoint(0)));
		check(!context.computeOnClient(c -> ps.drawerOpen()) && context.computeOnClient(c -> ps.changes()) == 1, "a click puts Tall Grass in");
		// A failed reload: the previous mix stays applied, the error stays with Retry / Restore previous / Details.
		String applied = context.computeOnClient(c -> dev.caspel.nocten.fabric.PrismScreen.appliedName());
		context.runOnClient(c -> dev.caspel.nocten.fabric.PrismRuntime.failNextReload = true);
		context.getInput().pressKey(InputConstants.KEY_R);
		context.waitTicks(6);
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.PrismScreen.reloadError()) != null, "the failure is shown");
		check(!context.computeOnClient(c -> ps.reloadingNow()), "and the loading state is released");
		check(java.util.Objects.equals(applied, context.computeOnClient(c -> dev.caspel.nocten.fabric.PrismScreen.appliedName())), "nothing counts as applied");
		context.takeScreenshot("prism-reload-failed");
		click(context, context.computeOnClient(c -> ps.restorePoint()));
		waitReload(context);
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.PrismScreen.reloadError()) == null, "Restore previous clears the error");
		check(context.computeOnClient(c -> ps.changes()) == 0, "and the draft is the previous mix");
		// Leaving with pending changes asks first.
		point(context, context.computeOnClient(c -> ps.cell(0, "Default")));
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(2);
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(4);
		check(context.computeOnClient(c -> ps.modalShown()), "Esc with pending changes asks");
		context.takeScreenshot("prism-leave-modal");
		context.getInput().pressKey(InputConstants.KEY_RIGHT);
		context.getInput().pressKey(InputConstants.KEY_RETURN); // Discard
		context.waitTicks(3);
		check(screen(context, dev.caspel.nocten.fabric.PrismScreen.class) == null, "Discard leaves");
		// Twenty more packs, long names: columns keep 62 gu and scroll; the drawer lists the rest with icons.
		context.runOnClient(c -> {
			try { TestPacks.writeMany(c.getResourcePackDirectory()); } catch (java.io.IOException e) { throw new RuntimeException(e); }
			var repo = c.getResourcePackRepository();
			repo.reload();
			java.util.List<String> ids = new java.util.ArrayList<>(repo.getSelectedIds());
			for (int i = 0; i < 8; i++) if (repo.isAvailable("file/" + TestPacks.MANY[i])) ids.add("file/" + TestPacks.MANY[i]);
			repo.setSelected(ids);
		});
		reloadPacks(context);
		context.setScreen(() -> new dev.caspel.nocten.fabric.PrismScreen());
		waitReload(context);
		var many = screen(context, dev.caspel.nocten.fabric.PrismScreen.class);
		check(context.computeOnClient(c -> many.columns()) >= 12, "the many-pack list has columns");
		context.takeScreenshot("prism-many-packs");
		for (int i = 0; i < 12; i++) context.getInput().pressKey(InputConstants.KEY_RIGHT);
		context.waitTicks(4);
		check(context.computeOnClient(c -> many.scrollX()) > 0, "keyboard focus scrolls the columns");
		context.takeScreenshot("prism-many-scrolled");
		context.getInput().pressKey(InputConstants.KEY_I);
		context.waitTicks(4);
		context.takeScreenshot("prism-many-drawer");
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(3);
		context.runOnClient(c -> {
			dev.caspel.nocten.fabric.PrismRuntime.reset();
			c.getResourcePackRepository().setSelected(before);
		});
		reloadPacks(context);
	}

	/**
	 * CPU time inside Nocten's HUD extraction (the whole per-frame HUD: hotbar, thread, hearts, minimap, pennant), measured
	 * with the thread CPU clock around each frame in a real client: still HUD, switching slots with lore, turning (the
	 * minimap repaints), and hidden (recording mode: Nocten draws nothing, the baseline of its fixed cost). Also the bytes
	 * the render thread allocates per extraction (com.sun.management, here in the test only) and the text-run cache's hit
	 * rate. CPU time on the render thread only; GPU time is not measured. The game test runs in a virtual display with a
	 * software-ish GPU, so absolute numbers are for comparing passes and builds, not for promising FPS on real machines.
	 * The log lines are quoted in docs/status.md.
	 */
	private static void profile(ClientGameTestContext context) {
		String[] names = {"still", "switching", "turning", "hidden"};
		context.waitTicks(400); // warm-up: let the JIT compile the HUD path before measuring steady state
		context.runOnClient(c -> {
			var bean = java.lang.management.ManagementFactory.getThreadMXBean();
			if (bean instanceof com.sun.management.ThreadMXBean sun && sun.isThreadAllocatedMemorySupported()) {
				sun.setThreadAllocatedMemoryEnabled(true);
				dev.caspel.nocten.fabric.NoctenState.hudAllocProbe(sun::getCurrentThreadAllocatedBytes);
			}
		});
		double[] meanCpu = new double[names.length];
		for (int k = 0; k < names.length; k++) {
			int pass = k;
			if (k == 3) { context.runOnClient(c -> dev.caspel.nocten.fabric.HudSignals.recording(true)); context.waitTicks(10); }
			long[] d0 = context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.drawCounts());
			long[] r0 = context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.textRuns());
			context.runOnClient(c -> dev.caspel.nocten.fabric.Waypoints.mapStats()); // restart the minimap counters
			context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.profileHud(true));
			for (int i = 0; i < 40; i++) {
				if (pass == 1) { int slot = i % 9; context.runOnClient(c -> c.player.getInventory().setSelectedSlot(slot)); }
				if (pass == 2) {
					for (int t = 0; t < 6; t++) { context.runOnClient(c -> c.player.setYRot(c.player.getYRot() + 1.5f)); context.waitTicks(1); }
				} else context.waitTicks(6);
			}
			long[] us = context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.hudCosts());
			long[] wl = context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.hudWall());
			long[] al = context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.hudAlloc());
			double[] sec = context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.hudSections());
			long frames = context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.hudFrames());
			long[] d1 = context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.drawCounts());
			long[] r1 = context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.textRuns());
			String map = context.computeOnClient(c -> dev.caspel.nocten.fabric.Waypoints.mapStats());
			context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.profileHud(false));
			if (pass == 3) context.runOnClient(c -> dev.caspel.nocten.fabric.HudSignals.recording(false));
			int n = us.length;
			if (n == 0) { check(false, "the profile recorded no frames"); continue; }
			meanCpu[k] = java.util.Arrays.stream(us).average().orElse(0) / 1e3;
			System.out.printf("PROFILE calibration: 470 plain fills with a matrix push each cost %.3f ms on this machine%n", (Double) context.computeOnClient(c -> (Double) dev.caspel.nocten.fabric.NoctenState.hudBaseline()));
			System.out.printf("PROFILE primitives %s per frame: fills %.0f, sprites %.0f, texts %.0f%n", names[k], (d1[0] - d0[0]) / (double) frames, (d1[1] - d0[1]) / (double) frames, (d1[2] - d0[2]) / (double) frames);
			System.out.printf("PROFILE sections %s (mean ms per frame): thread %.3f, node+items %.3f, extras %.3f, nexus+pennant %.3f%n", names[k], sec[2], sec[3], sec[4], sec[5]);
			System.out.printf("PROFILE hud-extract %s: frames=%d cpu mean=%.1f p50=%.1f p95=%.1f p99=%.1f max=%.1f us; wall p50=%.1f p95=%.1f us%n", names[k], n,
				meanCpu[k], us[n / 2] / 1e3, us[(int) (n * 0.95)] / 1e3, us[Math.min(n - 1, (int) (n * 0.99))] / 1e3, us[n - 1] / 1e3,
				wl[n / 2] / 1e3, wl[(int) (n * 0.95)] / 1e3);
			if (al.length > 0)
				System.out.printf("PROFILE hud-alloc %s: mean=%.1f KB p95=%.1f KB per frame%n", names[k], java.util.Arrays.stream(al).average().orElse(0) / 1024.0, al[(int) (al.length * 0.95)] / 1024.0);
			long hits = r1[0] - r0[0], misses = r1[1] - r0[1];
			System.out.printf("PROFILE text-runs %s: %.1f lookups per frame, %.2f%% misses; minimap: %s%n", names[k], (hits + misses) / (double) frames, hits + misses == 0 ? 0 : 100.0 * misses / (hits + misses), map);
			if (k < 2) check(us[n / 2] < (k == 0 ? 6_000_000L : 9_000_000L), "median HUD extraction CPU time under the regression guard (" + us[n / 2] / 1e6 + " ms)"); // loose on purpose: a VM, not a benchmark rig
		}
		System.out.printf("PROFILE nocten-hud on vs hidden: %.1f us vs %.1f us mean CPU per frame (difference %.1f us)%n", meanCpu[0], meanCpu[3], meanCpu[0] - meanCpu[3]);
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.hudAllocProbe(null));
	}

	/**
	 * README captures wear a full vanilla diamond set in good condition, so the Ward shows its calm emblem and no detail
	 * card opens; {@code false} puts back the test world's own equipment (iron chestplate, boots at 11%) for the
	 * scenarios that follow.
	 */
	private static void readmeArmour(ClientGameTestContext context, TestSingleplayerContext sp, boolean on) {
		cmd(sp, "item replace entity @p armor.head with minecraft:" + (on ? "diamond_helmet" : "air"));
		cmd(sp, "item replace entity @p armor.chest with minecraft:" + (on ? "diamond_chestplate" : "iron_chestplate"));
		cmd(sp, "item replace entity @p armor.legs with minecraft:" + (on ? "diamond_leggings" : "air"));
		cmd(sp, "item replace entity @p armor.feet with minecraft:" + (on ? "diamond_boots" : "diamond_boots[damage=380]"));
		context.waitTicks(on ? 90 : 4); // past the 2 s "just changed" tags and the 4 s brighter context, into the calm state
	}

	/** The four steps with real keys and clicks (theme cards, layout and spacing, motion and contrast, try it), then Skip (nothing changes). */
	private static void onboarding(ClientGameTestContext context, TestSingleplayerContext sp) {
		readmeArmour(context, sp, true);
		var themeBefore = context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.saved().active().theme());
		context.setScreen(() -> new dev.caspel.nocten.fabric.OnboardingScreen());
		context.waitTicks(40); // the opening (symbol, name, slogan) runs 900 ms before the card settles
		var ob = screen(context, dev.caspel.nocten.fabric.OnboardingScreen.class);
		context.takeScreenshot("onboarding");
		for (int k = 1; k <= 5; k++) { // a lap round the five theme cards (the README reel); the fifth press wraps back to Lilac Nights
			context.getInput().pressKey(InputConstants.KEY_RIGHT);
			context.waitTicks(14);
			context.takeScreenshot("reel-theme-" + k);
		}
		check(context.computeOnClient(c -> ob.theme()) == 0, "five Right presses make a lap");
		context.getInput().pressKey(InputConstants.KEY_RIGHT); // Ember
		context.waitTicks(10);
		check(context.computeOnClient(c -> ob.theme()) == 1, "Right picks the next theme card");
		context.takeScreenshot("onboarding-theme-ember");
		click(context, context.computeOnClient(c -> ob.themePoint(2))); // Tide, by a real click
		context.waitTicks(10);
		check(context.computeOnClient(c -> ob.theme()) == 2, "a click on a theme card picks it");
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.colors().structure() == dev.caspel.nocten.core.Themes.values()[2].colors().structure()),
			"and the HUD behind previews it");
		context.takeScreenshot("onboarding-theme");
		context.getInput().pressKey(InputConstants.KEY_RETURN);
		context.waitTicks(4);
		check(context.computeOnClient(c -> ob.step()) == 1, "Enter goes on");
		context.getInput().pressKey(InputConstants.KEY_RIGHT); // Detailed
		context.waitTicks(4);
		check(context.computeOnClient(c -> ob.layout()) == 2, "Right picks Detailed");
		click(context, context.computeOnClient(c -> ob.spacingPoint(2))); // Airy
		context.waitTicks(4);
		check(context.computeOnClient(c -> ob.spacing()) == 2, "a click on Airy sets the spacing");
		context.takeScreenshot("onboarding-layout-detailed");
		click(context, context.computeOnClient(c -> ob.layoutPoint(0))); // Compact: also sets the spacing
		context.waitTicks(4);
		check(context.computeOnClient(c -> ob.layout() == 0 && ob.spacing() == 0), "a layout card sets the spacing it goes with");
		click(context, context.computeOnClient(c -> ob.layoutPoint(1)));
		context.waitTicks(4);
		context.takeScreenshot("onboarding-layout");
		click(context, context.computeOnClient(c -> ob.nextPoint()));
		check(context.computeOnClient(c -> ob.step()) == 2, "Next by mouse");
		context.takeScreenshot("onboarding-comfort"); // step 3: Reduced motion and High contrast, the rest named
		context.getInput().pressKey(InputConstants.KEY_RETURN);
		context.waitTicks(4);
		check(context.computeOnClient(c -> ob.step()) == 3, "Enter goes on to Try it");
		context.getInput().pressKey(c -> c.keyHotbarSlots[2]);
		context.waitTicks(3);
		context.getInput().pressKey(c -> c.keyHotbarSlots[4]);
		context.waitTicks(3);
		check(context.computeOnClient(c -> ob.triedSlots()), "two slot switches with the real hotbar keys count");
		context.getInput().holdKey(dev.caspel.nocten.fabric.NoctenClient.expandLore);
		context.waitTicks(12);
		check(context.computeOnClient(c -> ob.triedLore()), "holding the full-lore key counts");
		context.takeScreenshot("onboarding-step2");
		context.getInput().releaseKey(dev.caspel.nocten.fabric.NoctenClient.expandLore);
		context.waitTicks(2);
		context.getInput().pressKey(dev.caspel.nocten.fabric.NoctenClient.openNexus);
		context.getInput().pressKey(InputConstants.KEY_RIGHT);
		context.getInput().pressKey(InputConstants.KEY_RETURN);
		context.waitTicks(4);
		check(context.computeOnClient(c -> ob.triedNexus()), "Nexus, Right, Enter: a harmless preview");
		check(screen(context, dev.caspel.nocten.fabric.OnboardingScreen.class) == ob, "and nothing else opened");
		context.takeScreenshot("onboarding-nexus");
		context.getInput().pressKey(InputConstants.KEY_ESCAPE); // Skip: nothing changes
		context.waitTicks(3);
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.saved().active().theme()) == themeBefore, "Skip keeps the theme");
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.settings().active().features().performance()) == false, "and the layout");
		check(context.computeOnClient(c -> c.gui.screen() == null), "and returns to the game");
		// Finish: the "You're set" moment plays, then the game is back
		context.setScreen(() -> new dev.caspel.nocten.fabric.OnboardingScreen());
		context.waitTicks(40);
		var ob2 = screen(context, dev.caspel.nocten.fabric.OnboardingScreen.class);
		for (int i = 0; i < 3; i++) context.getInput().pressKey(InputConstants.KEY_RETURN);
		context.waitTicks(4);
		check(context.computeOnClient(c -> ob2.step()) == 3, "three Enters reach the last step");
		context.getInput().pressKey(InputConstants.KEY_RETURN); // Finish
		context.waitTicks(6); // "You're set" lasts 600 ms (spec 6.10): capture it at about 300 ms
		context.takeScreenshot("onboarding-ready");
		check(context.computeOnClient(c -> c.gui.screen() instanceof dev.caspel.nocten.fabric.OnboardingScreen), "the card leaves, the screen stays for the moment");
		context.waitTicks(40);
		check(context.computeOnClient(c -> c.gui.screen() == null), "and then the game is back");
		readmeArmour(context, sp, false);
	}


	// ---- Showcase (impact pass): frame sequences of the motion, with the animation clock frozen and stepped ----
	/**
	 * Steps the frozen animation clock to each of {@code ms} (milliseconds after the event) and saves one frame per step:
	 * {@code motion-<name>-<ms>.png}. tools/contact_sheet.py tiles them into docs/assets/ingame/motion/.
	 */
	private static void frames(ClientGameTestContext context, String name, int... ms) {
		long t = 0;
		for (int m : ms) {
			long step = m - t;
			t = m;
			context.runOnClient(c -> dev.caspel.nocten.fabric.Fx.advance(step));
			context.waitTicks(1);
			context.takeScreenshot(String.format(java.util.Locale.ROOT, "motion-%s-%04d", name, m));
		}
	}

	private static void freeze(ClientGameTestContext context) { context.runOnClient(c -> dev.caspel.nocten.fabric.Fx.freeze()); }

	private static void release(ClientGameTestContext context) { context.runOnClient(c -> dev.caspel.nocten.fabric.Fx.release()); }

	/** Waits (frozen clock, real ticks) until the client sees {@code done}, at most {@code ticks}. */
	private static void until(ClientGameTestContext context, java.util.function.Predicate<net.minecraft.client.Minecraft> done, int ticks, String what) {
		for (int i = 0; i < ticks; i++) {
			if (context.computeOnClient(done::test)) return;
			context.waitTicks(1);
		}
		throw new AssertionError("timed out waiting for " + what);
	}

	private static final int[] GLIDE = {0, 30, 60, 90, 120, 160, 200, 260, 340, 480};

	private static void motion(ClientGameTestContext context, TestSingleplayerContext sp) {
		context.setScreen(() -> null);
		readmeArmour(context, sp, true); // the README hero and reel come from these frames
		// 1. Slot change: the node glides (spring, no overshoot) with its comet trail and pulse ring; the pennant unfurls.
		context.runOnClient(c -> c.player.getInventory().setSelectedSlot(0));
		context.waitTicks(5);
		until(context, c -> dev.caspel.nocten.fabric.NoctenState.pennantShown() == 0f, 400, "the axe's lore to go");
		freeze(context);
		context.runOnClient(c -> c.player.getInventory().setSelectedSlot(4));
		frames(context, "slot", GLIDE);
		// 2. The lore lines arrive (110 ms dwell, then 30 ms apart), then the pennant retracts when its time is up.
		frames(context, "lines", 500, 540, 580, 620, 700);
		for (int i = 0; i < 80 && context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.pennantShown() >= 1f); i++) {
			context.runOnClient(c -> dev.caspel.nocten.fabric.Fx.advance(100));
			context.waitTicks(1);
		}
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.pennantShown() < 1f), "the pennant retracts when its time is up");
		frames(context, "retract", 0, 40, 80, 120, 160);
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.pennantShown() == 0f), "and is gone after 150 ms");
		// 3. Pause rail: entrance (blur ramp, rail draws down, entries stagger in, selector appears), then the exit.
		context.setScreen(() -> new net.minecraft.client.gui.screens.PauseScreen(true));
		frames(context, "rail-in", 0, 40, 80, 120, 160, 200, 260, 340, 460);
		context.getInput().pressKey(InputConstants.KEY_DOWN);
		frames(context, "rail-move", 0, 30, 60, 100, 160);
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		frames(context, "rail-out", 0, 30, 60, 90, 120, 160);
		check(context.computeOnClient(c -> c.gui.screen() == null), "Esc closes the rail at once (the exit plays on the HUD)");
		// 4. Settings: header, categories and rows stagger in; a switch snaps with a small overshoot.
		context.setScreen(() -> new dev.caspel.nocten.fabric.SettingsScreen().category("Widgets"));
		frames(context, "settings-in", 0, 40, 80, 120, 160, 220, 300, 420);
		var ss = screen(context, dev.caspel.nocten.fabric.SettingsScreen.class);
		float[] tog = context.computeOnClient(c -> ss.controlPoint(ss.row("Compass")));
		click(context, tog);
		frames(context, "toggle", 0, 30, 60, 90, 120, 170, 240);
		click(context, tog);
		frames(context, "toggle-back", 0, 240);
		// 5. Theme crossfade: Lilac Nights to Ember over 250 ms, on the rail and the HUD together.
		context.setScreen(() -> new net.minecraft.client.gui.screens.PauseScreen(true));
		frames(context, "theme-base", 0, 600);
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.update(dev.caspel.nocten.fabric.NoctenState.saved().active().withTheme(dev.caspel.nocten.core.Themes.EMBER)));
		frames(context, "theme", 0, 50, 100, 150, 200, 260);
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.update(dev.caspel.nocten.fabric.NoctenState.saved().active().withTheme(dev.caspel.nocten.core.Themes.LILAC_NIGHTS)));
		frames(context, "theme-back", 0, 300);
		context.setScreen(() -> null);
		frames(context, "settle", 0, 400);
		// 6. Level up: a light runs out along the thread both ways, the number swells once.
		int level = context.computeOnClient(c -> c.player.experienceLevel);
		sp.getServer().runCommand("xp add @p 1 levels");
		until(context, c -> c.player.experienceLevel > level, 40, "the level up");
		frames(context, "levelup", 0, 80, 160, 240, 360, 500, 700, 900);
		// 7. Pickup: the bread's slot breathes once.
		int bread = context.computeOnClient(c -> c.player.getInventory().getItem(6).getCount());
		sp.getServer().runCommand("give @p minecraft:bread 4");
		until(context, c -> c.player.getInventory().getItem(6).getCount() > bread, 40, "the pickup");
		frames(context, "pickup", 0, 60, 120, 170, 230, 340);
		// 8. Low health: the heartbeat behind the hearts (1 Hz).
		sp.getServer().runCommand("damage @p 15 minecraft:magic");
		until(context, c -> c.player.getHealth() <= 6, 40, "low health");
		frames(context, "heartbeat", 0, 80, 160, 300, 500);
		sp.getServer().runCommand("effect give @p minecraft:instant_health 1 5 true");
		until(context, c -> c.player.getHealth() >= 20, 40, "healing");
		frames(context, "heal", 0, 60, 120, 200, 320);
		// 9. The introduction: the symbol fades in with a small lift, then the name and the slogan, then the card (900 ms).
		context.setScreen(() -> new dev.caspel.nocten.fabric.OnboardingScreen());
		frames(context, "intro", 0, 60, 120, 180, 240, 340, 460, 560, 700, 800, 900, 1100);
		context.getInput().pressKey(InputConstants.KEY_ESCAPE); // Skip
		frames(context, "intro-out", 0, 160);
		release(context);
		context.setScreen(() -> null);
		readmeArmour(context, sp, false);
		context.waitTicks(20);
	}

	// ---- Phase B of the menu redesign (docs/design/menus.md): Settings' registry and pages, search, reset and undo, the rail ----
	private static dev.caspel.nocten.fabric.SettingsScreen settingsOn(ClientGameTestContext context, String page) {
		context.setScreen(() -> new dev.caspel.nocten.fabric.SettingsScreen(new dev.caspel.nocten.fabric.HubScreen(null)).category(page));
		context.waitTicks(8);
		return screen(context, dev.caspel.nocten.fabric.SettingsScreen.class);
	}

	/** A saved server, so Settings > Profiles > Server profiles has something to fix a profile for. */
	private static void savedServer(ClientGameTestContext context) {
		context.runOnClient(c -> {
			var list = new net.minecraft.client.multiplayer.ServerList(c);
			list.load();
			if (list.get("play.example.net") == null) {
				list.add(new net.minecraft.client.multiplayer.ServerData("Example SMP", "play.example.net",
					net.minecraft.client.multiplayer.ServerData.Type.OTHER), false);
				list.save();
			}
		});
	}

	private static String slug(String s) { return s.toLowerCase(java.util.Locale.ROOT).replace(' ', '-'); }

	private static void settingsPages(ClientGameTestContext context) {
		// 1. The registry: every label unique and found first by its own name; every category holds 4 to 9 rows.
		var ss = settingsOn(context, "Hotbar");
		java.util.List<String> labels = context.computeOnClient(c -> ss.allLabels());
		check(new java.util.HashSet<>(labels).size() == labels.size(), "every Settings label is unique: " + labels);
		for (String l : labels) {
			String first = context.computeOnClient(c -> { ss.search(l); return ss.rowLabel(0); });
			check(l.equals(first), "searching '" + l + "' finds it first, got " + first);
		}
		context.runOnClient(c -> ss.search(""));
		int[] sizes = context.computeOnClient(c -> ss.categorySizes());
		for (int i = 0; i < sizes.length; i++) {
			int n = sizes[i], at = i;
			check(n >= 4 && n <= 9, context.computeOnClient(c -> dev.caspel.nocten.fabric.SettingsScreen.categoryName(at)) + " holds " + n + " rows (4 to 9)");
		}
		// 2. Every category and both subviews: 1920 x 1080 Medium, then 854 x 480, Paper and High contrast for two.
		String[] pages = new String[10];
		for (int i = 0; i < 8; i++) { int at = i; pages[i] = context.computeOnClient(c -> dev.caspel.nocten.fabric.SettingsScreen.categoryName(at)); }
		pages[8] = "Server profiles";
		pages[9] = "Nexus commands";
		for (int[] r : new int[][] {{1920, 1080, 3}, {854, 480, 2}}) {
			size(context, r[0], r[1], r[2]);
			for (String pg : pages) {
				settingsOn(context, pg);
				context.takeScreenshot("b-settings-" + r[0] + "-" + slug(pg));
			}
		}
		size(context, 1920, 1080, 3);
		prof(context, p -> p.withTheme(dev.caspel.nocten.core.Themes.PAPER));
		for (String pg : new String[] {"Hotbar", "Keys"}) { settingsOn(context, pg); context.takeScreenshot("b-settings-paper-" + slug(pg)); }
		prof(context, p -> p.withTheme(dev.caspel.nocten.core.Themes.LILAC_NIGHTS));
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.highContrast(true));
		for (String pg : new String[] {"Widgets", "Accessibility"}) { settingsOn(context, pg); context.takeScreenshot("b-settings-hc-" + slug(pg)); }
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.highContrast(false));
		// 3. Search: results with their category, the matches marked; an empty search and its suggestions.
		var sr = settingsOn(context, "Hotbar");
		context.getInput().typeChars("armour");
		context.waitTicks(4);
		check(context.computeOnClient(c -> sr.rowCount()) >= 2, "'armour' finds the armour rows");
		context.takeScreenshot("b-settings-search");
		ctrl(context, InputConstants.KEY_A);
		context.getInput().typeChars("zzqx");
		context.waitTicks(4);
		check(context.computeOnClient(c -> sr.rowCount()) == 0, "'zzqx' finds nothing");
		context.takeScreenshot("b-settings-search-empty");
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(2);
		check(context.computeOnClient(c -> sr.query()).isEmpty() && "Hotbar".equals(context.computeOnClient(c -> sr.pageName())), "Esc clears the search and shows the page again");
		// 4. A change: the Undo toast, the changed marker, Delete resets, Ctrl+Z brings the change back.
		var sw = settingsOn(context, "Widgets");
		int compass = context.computeOnClient(c -> sw.row("Compass"));
		boolean was = compassOn(context);
		click(context, context.computeOnClient(c -> sw.controlPoint(compass)));
		check(compassOn(context) != was, "the switch flips Compass");
		check(context.computeOnClient(c -> sw.toastHasUndo()), "a change shows a toast with Undo, got " + context.computeOnClient(c -> sw.toastText()));
		check(context.computeOnClient(c -> sw.rowChanged(compass)) == was, "Compass off its default shows the changed marker");
		context.takeScreenshot("b-settings-undo-toast");
		click(context, context.computeOnClient(c -> sw.toastUndoPoint()));
		check(compassOn(context) == was, "the toast's Undo takes the change back");
		click(context, context.computeOnClient(c -> sw.controlPoint(compass)));
		context.getInput().pressKey(InputConstants.KEY_DOWN);
		context.getInput().pressKey(InputConstants.KEY_UP);
		context.waitTicks(2);
		context.runOnClient(c -> sw.focus("Compass"));
		context.getInput().pressKey(InputConstants.KEY_DELETE);
		context.waitTicks(2);
		check(compassOn(context), "Delete resets Compass to its default (on)");
		ctrl(context, InputConstants.KEY_Z);
		check(!compassOn(context), "Ctrl+Z brings the change back");
		context.takeScreenshot("b-settings-reset");
		click(context, context.computeOnClient(c -> sw.resetPoint())); // Reset to default, in the help column
		check(compassOn(context), "Reset to default in the help column resets it");
		// the page's reset: two changes, one step, one Undo
		int fps = context.computeOnClient(c -> sw.row("FPS and ping"));
		click(context, context.computeOnClient(c -> sw.controlPoint(compass)));
		click(context, context.computeOnClient(c -> sw.controlPoint(fps)));
		context.waitTicks(2);
		context.takeScreenshot("b-settings-page-reset");
		click(context, context.computeOnClient(c -> sw.pageResetPoint()));
		check(compassOn(context) && !context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.settings().active().features().performance()), "Reset 2 changes resets both");
		ctrl(context, InputConstants.KEY_Z);
		check(!compassOn(context) && context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.settings().active().features().performance()), "one Ctrl+Z brings both back");
		click(context, context.computeOnClient(c -> sw.pageResetPoint()));
		check(compassOn(context), "and the page is back to its defaults");
		// inline help on a medium window: the open row unfolds its help with Reset
		size(context, 1280, 720, 3);
		var sm = settingsOn(context, "Hotbar");
		context.runOnClient(c -> sm.focus("Hotbar curve"));
		context.getInput().pressKey(InputConstants.KEY_LEFT);
		context.waitTicks(8);
		context.takeScreenshot("b-settings-inline-help");
		context.getInput().pressKey(InputConstants.KEY_DELETE);
		context.waitTicks(2);
		check(Math.abs(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.saved().active().curvature()) - 1.0) < 1e-9, "Delete resets the curve");
		size(context, 1920, 1080, 3);
		// Editing one profile: a strip says so, shared rows say "All profiles"; back on All profiles the value reads Mixed.
		var se = settingsOn(context, "Screens");
		context.runOnClient(c -> dev.caspel.nocten.fabric.SettingsScreen.target("combat"));
		context.waitTicks(3);
		int biome = context.computeOnClient(c -> se.row("Biome title style"));
		click(context, context.computeOnClient(c -> se.choicePoint(biome, 1))); // Simple, in Combat only
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.settings().profiles().get("combat").features().worldEntry()) == dev.caspel.nocten.core.Settings.WorldEntry.SIMPLE
			&& context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.settings().profiles().get("exploration").features().worldEntry()) == dev.caspel.nocten.core.Settings.WorldEntry.FULL,
			"a change while editing Combat reaches Combat only");
		context.takeScreenshot("b-settings-combat-only");
		context.runOnClient(c -> dev.caspel.nocten.fabric.SettingsScreen.target(null));
		context.waitTicks(3);
		check("Mixed".equals(context.computeOnClient(c -> se.rowValue(biome))), "the profiles differ: the row reads Mixed, got " + context.computeOnClient(c -> se.rowValue(biome)));
		context.runOnClient(c -> se.focus("Biome title style"));
		context.waitTicks(3);
		context.takeScreenshot("b-settings-mixed");
		context.getInput().pressKey(InputConstants.KEY_DELETE);
		context.waitTicks(2);
		check("Full".equals(context.computeOnClient(c -> se.rowValue(biome))), "Delete puts every profile back to Full");
		// a narrow window (Large menus at 854 x 480): the categories become a dropdown
		size(context, 854, 480, 2);
		menuSize(context, 2);
		var sq = settingsOn(context, "Widgets");
		context.takeScreenshot("b-settings-narrow");
		click(context, context.computeOnClient(c -> sq.categoryDropPoint()));
		check(context.computeOnClient(c -> sq.popupShown()), "the category dropdown opens");
		context.takeScreenshot("b-settings-narrow-categories");
		click(context, context.computeOnClient(c -> sq.scopePoint(3))); // Map
		check("Map".equals(context.computeOnClient(c -> sq.pageName())), "picking Map shows Map, got " + context.computeOnClient(c -> sq.pageName()));
		menuSize(context, dev.caspel.nocten.fabric.MenuSpace.DEFAULT_SIZE);
		size(context, 1920, 1080, 3);
		// 5. Destructive actions undo: Restore default order (Nexus commands).
		var sn = settingsOn(context, "Nexus commands");
		click(context, context.computeOnClient(c -> sn.controlPoint(0)));
		check(context.computeOnClient(c -> sn.popupShown()), "a slot's dropdown opens");
		context.takeScreenshot("b-settings-nexus-dropdown");
		click(context, context.computeOnClient(c -> sn.scopePoint(2))); // the third command
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.nexusCommand(0)) == 2, "slot 1 takes the third command");
		click(context, context.computeOnClient(c -> sn.pageResetPoint()));
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.nexusCommand(0)) == 0, "Restore default order");
		check(context.computeOnClient(c -> sn.toastHasUndo()), "with Undo");
		ctrl(context, InputConstants.KEY_Z);
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.nexusCommand(0)) == 2, "Ctrl+Z puts the custom order back");
		click(context, context.computeOnClient(c -> sn.pageResetPoint()));
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.nexusCommand(8)) == 8
			&& "Waypoints".equals(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.nexusCommandName(8))), "slot 9 is Waypoints by default");
		// 6. Esc and Back: a subview goes up to its category, the search clears first, then Settings leaves.
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(2);
		check("Keys".equals(context.computeOnClient(c -> sn.pageName())) && "Arrange Nexus commands".equals(context.computeOnClient(c -> sn.rowLabel(sn.selectedRow()))),
			"Esc in Nexus commands goes up to Keys, on the row that opened it");
		context.runOnClient(c -> sn.activateForTest("Arrange Nexus commands"));
		context.waitTicks(2);
		click(context, context.computeOnClient(c -> sn.backPoint()));
		check("Keys".equals(context.computeOnClient(c -> sn.pageName())), "Back in a subview goes up too");
		context.getInput().typeChars("map");
		context.waitTicks(2);
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(2);
		check(screen(context, dev.caspel.nocten.fabric.SettingsScreen.class) == sn && context.computeOnClient(c -> sn.query()).isEmpty(), "the first Esc clears the search");
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(3);
		check(screen(context, dev.caspel.nocten.fabric.HubScreen.class) != null, "the next Esc leaves to the hub, got " + screenName(context));
		// 7. The rail: the same modules in the same order in the pause rail and the hub; the keyboard walks them; Shift is a state.
		java.util.List<String> modules = java.util.List.of("Nexus", "Waypoints", "Theme", "HUD Studio", "Prism", "Settings", "Shift", "Pulse", "Echo");
		var hub = screen(context, dev.caspel.nocten.fabric.HubScreen.class);
		check(context.computeOnClient(c -> hub.labels()).subList(1, 10).equals(modules), "the hub's modules: " + context.computeOnClient(c -> hub.labels()));
		context.takeScreenshot("b-hub");
		context.setScreen(() -> new net.minecraft.client.gui.screens.PauseScreen(true));
		context.waitTicks(8);
		var rail = screen(context, dev.caspel.nocten.fabric.HubScreen.class);
		check(context.computeOnClient(c -> rail.labels()).subList(1, 10).equals(modules), "the pause rail's modules: " + context.computeOnClient(c -> rail.labels()));
		check("Back to game".equals(context.computeOnClient(c -> rail.selectedLabel())), "the rail opens on Back to game");
		for (String m : modules) {
			context.getInput().pressKey(InputConstants.KEY_DOWN);
			context.waitTicks(1);
			check(m.equals(context.computeOnClient(c -> rail.selectedLabel())), "Down walks the modules in order: expected " + m + ", got " + context.computeOnClient(c -> rail.selectedLabel()));
			if (m.equals("Shift")) {
				context.getInput().pressKey(InputConstants.KEY_RIGHT);
				context.waitTicks(12);
				check("exploration".equals(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.shiftOverride())), "Right on Shift keeps Exploration");
				context.takeScreenshot("b-rail-shift");
				context.getInput().pressKey(InputConstants.KEY_LEFT);
				context.waitTicks(2);
				check(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.shiftOverride()) == null, "Left goes back to Automatic");
				check(screen(context, dev.caspel.nocten.fabric.HubScreen.class) == rail, "Shift never leaves the rail");
			}
		}
		context.runOnClient(c -> rail.select("Theme"));
		context.waitTicks(12);
		context.takeScreenshot("b-rail");
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(3);
		check(context.computeOnClient(c -> c.gui.screen() == null), "Esc on the rail goes back to the game, got " + screenName(context));
		prof(context, p -> p.withTheme(dev.caspel.nocten.core.Themes.PAPER));
		context.setScreen(() -> new net.minecraft.client.gui.screens.PauseScreen(true));
		context.waitTicks(8);
		context.takeScreenshot("b-rail-paper");
		prof(context, p -> p.withTheme(dev.caspel.nocten.core.Themes.LILAC_NIGHTS));
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.highContrast(true));
		context.setScreen(() -> new net.minecraft.client.gui.screens.PauseScreen(true));
		context.waitTicks(8);
		context.takeScreenshot("b-rail-hc");
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.highContrast(false));
		size(context, 854, 480, 2);
		context.setScreen(() -> new net.minecraft.client.gui.screens.PauseScreen(true));
		context.waitTicks(8);
		context.takeScreenshot("b-rail-854");
		size(context, 1920, 1080, 3);
		context.setScreen(() -> null);
		context.waitTicks(3);
	}

	// ---- The menu kit (docs/design/menus.md, phase A): menu units, the selection language, motion tokens, scrolling ----
	private static final String[] MENU_SIZES = {"small", "medium", "large", "xlarge"};

	/** Every menu at one window size, menu size and GUI scale: {@code kit-<tag>-<screen>.png}. */
	private static void kitScreens(ClientGameTestContext context, String tag, boolean all) {
		context.setScreen(() -> new net.minecraft.client.gui.screens.PauseScreen(true));
		context.waitTicks(8);
		context.takeScreenshot("kit-" + tag + "-pause");
		context.setScreen(() -> new dev.caspel.nocten.fabric.SettingsScreen().category(0));
		context.waitTicks(8);
		context.takeScreenshot("kit-" + tag + "-settings");
		if (!all) return;
		context.setScreen(() -> new dev.caspel.nocten.fabric.HubScreen(null));
		context.waitTicks(8);
		context.takeScreenshot("kit-" + tag + "-hub");
		context.setScreen(() -> new dev.caspel.nocten.fabric.ThemeScreen());
		context.waitTicks(8);
		context.takeScreenshot("kit-" + tag + "-theme");
		context.setScreen(() -> new dev.caspel.nocten.fabric.PrismScreen(null));
		context.waitTicks(12);
		context.takeScreenshot("kit-" + tag + "-prism");
		context.setScreen(() -> new dev.caspel.nocten.fabric.PulseScreen(null));
		context.waitTicks(8);
		context.takeScreenshot("kit-" + tag + "-pulse");
		context.setScreen(() -> new dev.caspel.nocten.fabric.EchoScreen());
		context.waitTicks(8);
		context.takeScreenshot("kit-" + tag + "-echo");
		context.setScreen(() -> new dev.caspel.nocten.fabric.WaypointsScreen(null));
		context.waitTicks(8);
		context.takeScreenshot("kit-" + tag + "-waypoints");
		context.setScreen(() -> new dev.caspel.nocten.fabric.StudioScreen());
		context.waitTicks(8);
		context.takeScreenshot("kit-" + tag + "-studio");
		context.setScreen(() -> new dev.caspel.nocten.fabric.OnboardingScreen());
		context.waitTicks(30);
		context.takeScreenshot("kit-" + tag + "-onboarding");
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(3);
		context.setScreen(() -> null);
	}

	private static void menuSize(ClientGameTestContext context, int size) {
		context.runOnClient(c -> dev.caspel.nocten.fabric.MenuSpace.menuSize(size));
		context.waitTicks(2);
	}

	private static void menuKit(ClientGameTestContext context) {
		context.runOnClient(c -> {
			for (int i = 0; i < 14; i++) dev.caspel.nocten.fabric.Waypoints.addForTest("Kit " + (i + 1), 10 * i, 64, -8 * i, "minecraft:overworld", i % 6);
			dev.caspel.nocten.fabric.NoctenState.echoStart("Singleplayer");
			dev.caspel.nocten.fabric.NoctenState.echoEnd();
		});
		// 1. One unit is the same number of physical pixels at 1080p and 1440p for the same GUI scale (spec 2.1).
		size(context, 1920, 1080, 3);
		menuSize(context, 1);
		double ppu1080 = context.computeOnClient(c -> dev.caspel.nocten.fabric.MenuSpace.ppu());
		size(context, 2560, 1440, 3);
		double ppu1440 = context.computeOnClient(c -> dev.caspel.nocten.fabric.MenuSpace.ppu());
		check(Math.abs(ppu1080 - ppu1440) < 1e-9 && Math.abs(ppu1080 - 2.25) < 1e-9, "menu units follow the GUI scale, not the window: " + ppu1080 + " / " + ppu1440);
		// 2. The three menu sizes at the reference (1920 x 1080, GUI scale 3), every screen at Medium.
		size(context, 1920, 1080, 3);
		for (int m = 0; m < MENU_SIZES.length; m++) {
			menuSize(context, m);
			kitScreens(context, MENU_SIZES[m] + "-1920x1080-s3", m == 1);
		}
		menuSize(context, dev.caspel.nocten.fabric.MenuSpace.DEFAULT_SIZE);
		// 3. Window sizes and GUI scales at Medium (the smallest and the largest show every screen), and Large at 854 x 480.
		for (int[] r : new int[][] {{854, 480, 2}, {854, 480, 1}, {1280, 720, 2}, {1280, 720, 3}, {1920, 1080, 2}, {1920, 1080, 4}, {2560, 1440, 3}, {2560, 1440, 4}}) {
			size(context, r[0], r[1], r[2]);
			kitScreens(context, "medium-" + r[0] + "x" + r[1] + "-s" + r[2], (r[0] == 854 && r[2] == 2) || (r[0] == 2560 && r[2] == 3));
		}
		size(context, 854, 480, 2);
		menuSize(context, 2);
		kitScreens(context, "large-854x480-s2", true);
		menuSize(context, dev.caspel.nocten.fabric.MenuSpace.DEFAULT_SIZE);
		// 4. Scrolling: the wheel, a page, Home, End; the thumb and the counts (Settings > Widgets at 854 x 480 scrolls).
		context.setScreen(() -> new dev.caspel.nocten.fabric.SettingsScreen().category("Widgets"));
		context.waitTicks(8);
		var ss = screen(context, dev.caspel.nocten.fabric.SettingsScreen.class);
		float[] r0 = context.computeOnClient(c -> ss.rowPoint(0));
		point(context, new float[] {r0[0] + 40, r0[1] + 30});
		context.takeScreenshot("kit-scroll-top");
		context.getInput().scroll(-3);
		context.waitTicks(6);
		float scrolled = context.computeOnClient(c -> ss.listTarget());
		check(scrolled > 1, "the wheel scrolls the Settings list, target " + scrolled);
		context.takeScreenshot("kit-scroll-wheel");
		context.getInput().pressKey(InputConstants.KEY_END);
		context.waitTicks(6);
		context.takeScreenshot("kit-scroll-end");
		check(context.computeOnClient(c -> ss.selectedRow()) == context.computeOnClient(c -> ss.rowCount() - 1), "End focuses the last row");
		context.getInput().pressKey(InputConstants.KEY_HOME);
		context.waitTicks(6);
		check(context.computeOnClient(c -> ss.listTarget()) < 0.5f, "Home scrolls back to the top");
		context.getInput().pressKey(InputConstants.KEY_PAGEDOWN);
		context.waitTicks(6);
		check(context.computeOnClient(c -> ss.selectedRow()) > 0 && context.computeOnClient(c -> ss.listTarget()) > 0, "Page Down pages the list");
		context.takeScreenshot("kit-scroll-page");
		// the wheel over the Echo and Waypoints lists and Pulse's changes
		context.setScreen(() -> new dev.caspel.nocten.fabric.WaypointsScreen(null));
		context.waitTicks(8);
		context.getInput().setCursorPos(context.computeOnClient(c -> c.getWindow().getScreenWidth() / 2.0), context.computeOnClient(c -> c.getWindow().getScreenHeight() * 0.3));
		context.getInput().scroll(-2);
		context.waitTicks(6);
		context.takeScreenshot("kit-scroll-waypoints");
		size(context, 1920, 1080, 3);
		// 5. The selection language: hover, keyboard focus, pressed, a dropdown over the list, a toast, a modal.
		context.setScreen(() -> new dev.caspel.nocten.fabric.SettingsScreen().category("Widgets"));
		context.waitTicks(8);
		var st = screen(context, dev.caspel.nocten.fabric.SettingsScreen.class);
		point(context, context.computeOnClient(c -> st.rowPoint(2)));
		context.takeScreenshot("kit-state-hover");
		context.getInput().pressKey(InputConstants.KEY_DOWN);
		context.waitTicks(3);
		context.takeScreenshot("kit-state-focus");
		context.getInput().pressKey(InputConstants.KEY_TAB);
		context.waitTicks(3);
		context.takeScreenshot("kit-state-focus-back");
		float[] link = context.computeOnClient(c -> st.rowPoint(st.row("Compass")));
		context.getInput().setCursorPos(link[0] * k(context), link[1] * k(context));
		context.waitTicks(2);
		context.getInput().holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(2);
		context.takeScreenshot("kit-state-pressed");
		context.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(3);
		context.takeScreenshot("kit-state-toast");
		ctrl(context, InputConstants.KEY_Z);
		click(context, context.computeOnClient(c -> st.scopePoint(-1)));
		context.takeScreenshot("kit-state-dropdown");
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(2);
		context.setScreen(() -> new dev.caspel.nocten.fabric.ThemeScreen());
		context.waitTicks(6);
		click(context, context.computeOnClient(c -> ((dev.caspel.nocten.fabric.ThemeScreen) c.gui.screen()).sliderAt(0, 0.8)));
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(6);
		var tm = screen(context, dev.caspel.nocten.fabric.ThemeScreen.class);
		check(context.computeOnClient(c -> tm.modalShown()), "Esc with changes asks");
		check(java.util.List.of("Continue editing", "Discard", "Save").equals(context.computeOnClient(c -> tm.modalButtons())), "modal actions, left to right: Continue editing, Discard, Save");
		context.takeScreenshot("kit-state-modal");
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(3);
		check(context.computeOnClient(c -> !tm.modalShown() && c.gui.screen() == tm), "Esc in the modal returns to editing");
		click(context, context.computeOnClient(c -> tm.rowPoint(0))); // keep the pointer away
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(4);
		click(context, context.computeOnClient(c -> tm.modalPoint(1))); // Discard
		check(context.computeOnClient(c -> c.gui.screen() == null), "Discard leaves");
		// 6. High contrast and Paper.
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.highContrast(true));
		context.setScreen(() -> new dev.caspel.nocten.fabric.SettingsScreen().category(0).focus(2));
		context.waitTicks(8);
		context.getInput().pressKey(InputConstants.KEY_DOWN);
		context.waitTicks(3);
		context.takeScreenshot("kit-hc-settings");
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.highContrast(false));
		prof(context, p -> p.withTheme(dev.caspel.nocten.core.Themes.PAPER));
		context.setScreen(() -> new dev.caspel.nocten.fabric.SettingsScreen().category(0).focus(2));
		context.waitTicks(8);
		context.getInput().pressKey(InputConstants.KEY_DOWN);
		context.waitTicks(3);
		context.takeScreenshot("kit-paper-settings");
		context.setScreen(() -> new net.minecraft.client.gui.screens.PauseScreen(true));
		context.waitTicks(8);
		context.takeScreenshot("kit-paper-pause");
		prof(context, p -> p.withTheme(dev.caspel.nocten.core.Themes.LILAC_NIGHTS));
		context.setScreen(() -> null);
		// 7. Transitions on the frozen clock: 0, 60, 120, 200 and 260 ms.
		freeze(context);
		context.setScreen(() -> new dev.caspel.nocten.fabric.SettingsScreen().category(0));
		frames(context, "kit-settings-in", 0, 60, 120, 200, 260);
		context.setScreen(() -> new net.minecraft.client.gui.screens.PauseScreen(true));
		frames(context, "kit-rail-in", 0, 60, 120, 200, 260);
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		frames(context, "kit-rail-out", 0, 60, 120);
		context.setScreen(() -> new dev.caspel.nocten.fabric.ThemeScreen());
		frames(context, "kit-theme-in", 0, 60, 120, 200, 260);
		context.setScreen(() -> new dev.caspel.nocten.fabric.PulseScreen(null));
		frames(context, "kit-pulse-in", 0, 60, 120, 200, 260);
		context.setScreen(() -> new dev.caspel.nocten.fabric.SettingsScreen().category("Widgets"));
		frames(context, "kit-settle", 0, 300);
		var sf = screen(context, dev.caspel.nocten.fabric.SettingsScreen.class);
		int kitCompass = context.computeOnClient(c -> sf.row("Compass"));
		click(context, context.computeOnClient(c -> sf.controlPoint(kitCompass)));
		frames(context, "kit-toggle", 0, 60, 120);
		click(context, context.computeOnClient(c -> sf.controlPoint(kitCompass)));
		frames(context, "kit-toggle-back", 0, 120);
		point(context, context.computeOnClient(c -> sf.rowPoint(3)));
		context.getInput().scroll(-2);
		frames(context, "kit-scroll", 0, 60, 120);
		prof(context, p -> p.withReducedMotion(true));
		context.setScreen(() -> new dev.caspel.nocten.fabric.SettingsScreen().category(1));
		frames(context, "kit-reduced-in", 0, 60, 120);
		prof(context, p -> p.withReducedMotion(false));
		release(context);
		context.setScreen(() -> null);
		size(context, 1920, 1080, 3);
	}

	// ---- Phase C of the menu redesign (docs/design/menus.md): the editors, the reading screens, Nexus and the introduction ----
	private static void phaseC(ClientGameTestContext context, TestSingleplayerContext sp) {
		size(context, 1920, 1080, 3);
		context.runOnClient(c -> c.player.getInventory().setSelectedSlot(4));
		context.setScreen(() -> new dev.caspel.nocten.fabric.SettingsScreen().category("Widgets"));
		context.waitTicks(8);
		context.takeScreenshot("c-ref-settings");
		cTheme(context);
		cPrism(context);
		cStudio(context);
		cNexus(context);
		cReading(context);
		cOnboarding(context);
		size(context, 1920, 1080, 3);
		context.setScreen(() -> null);
	}

	/** The three looks every screen is checked in besides the default: 854 x 480, Paper, High contrast. */
	private static void cVariants(ClientGameTestContext context, String name, java.util.function.Supplier<net.minecraft.client.gui.screens.Screen> open, boolean paper, boolean hc) {
		size(context, 854, 480, 2);
		context.setScreen(open::get);
		context.waitTicks(10);
		context.takeScreenshot("c-" + name + "-854x480");
		menuSize(context, 2);
		context.setScreen(open::get);
		context.waitTicks(10);
		context.takeScreenshot("c-" + name + "-854x480-large");
		menuSize(context, dev.caspel.nocten.fabric.MenuSpace.DEFAULT_SIZE);
		size(context, 1920, 1080, 3);
		if (paper) {
			prof(context, p -> p.withTheme(dev.caspel.nocten.core.Themes.PAPER));
			context.setScreen(open::get);
			context.waitTicks(10);
			context.takeScreenshot("c-" + name + "-paper");
			prof(context, p -> p.withTheme(dev.caspel.nocten.core.Themes.LILAC_NIGHTS));
		}
		if (hc) {
			context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.highContrast(true));
			context.setScreen(open::get);
			context.waitTicks(10);
			context.takeScreenshot("c-" + name + "-hc");
			context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.highContrast(false));
		}
		context.setScreen(() -> null);
		context.waitTicks(2);
	}

	private static void cTheme(ClientGameTestContext context) {
		String[] names = {"material", "shape", "type"};
		for (int t = 0; t < 3; t++) {
			int tab = t;
			context.setScreen(() -> new dev.caspel.nocten.fabric.ThemeScreen().tab(tab));
			context.waitTicks(8);
			context.takeScreenshot("c-theme-" + names[t]);
		}
		context.setScreen(() -> new dev.caspel.nocten.fabric.ThemeScreen());
		context.waitTicks(6);
		var ts = screen(context, dev.caspel.nocten.fabric.ThemeScreen.class);
		check(context.computeOnClient(c -> ts.verdicts().size()) == 4, "four scene verdicts");
		click(context, context.computeOnClient(c -> ts.presetsPoint()));
		context.takeScreenshot("c-theme-presets");
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(2);
		click(context, context.computeOnClient(c -> ts.swatchPoint()));
		check(context.computeOnClient(c -> ts.pickerOpen()), "the swatch folds the picker into the inspector");
		context.takeScreenshot("c-theme-picker");
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(2);
		// Reduced motion lives in Accessibility: the Shape & motion link opens it (a clean draft leaves at once) and Esc comes back
		context.runOnClient(c -> ts.tab(1));
		context.waitTicks(3);
		click(context, context.computeOnClient(c -> ts.motionPoint()));
		context.waitTicks(3);
		check(screen(context, dev.caspel.nocten.fabric.SettingsScreen.class) != null, "the motion link opens Settings, got " + screenName(context));
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(4);
		check(screen(context, dev.caspel.nocten.fabric.ThemeScreen.class) == ts, "Esc returns to Theme, got " + screenName(context));
		// a change, then Back: one modal, Continue editing first
		context.runOnClient(c -> ts.tab(0));
		context.waitTicks(3);
		click(context, context.computeOnClient(c -> ts.sliderAt(0, 0.8)));
		check(context.computeOnClient(c -> ts.edited()), "a slider makes the draft edited");
		context.takeScreenshot("c-theme-edited");
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(4);
		check(java.util.List.of("Continue editing", "Discard", "Save").equals(context.computeOnClient(c -> ts.modalButtons())), "Theme's modal order");
		context.takeScreenshot("c-theme-modal");
		click(context, context.computeOnClient(c -> ts.modalPoint(1)));
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.style().material().tint()) == 100, "Discard restores the entry state");
		cVariants(context, "theme", () -> new dev.caspel.nocten.fabric.ThemeScreen(), true, false);
	}

	private static void cPrism(ClientGameTestContext context) {
		java.util.List<String> before = context.computeOnClient(c -> {
			try { TestPacks.write(c.getResourcePackDirectory()); } catch (java.io.IOException e) { throw new RuntimeException(e); }
			var repo = c.getResourcePackRepository();
			java.util.List<String> was = new java.util.ArrayList<>(repo.getSelectedIds());
			repo.reload();
			java.util.List<String> ids = new java.util.ArrayList<>(was);
			for (String p : new String[] {"file/Ember", "file/Meadow", "file/Quiet Rain", "file/Softline"}) if (repo.isAvailable(p) && !ids.contains(p)) ids.add(p);
			repo.setSelected(ids);
			return was;
		});
		reloadPacks(context);
		context.setScreen(() -> new dev.caspel.nocten.fabric.PrismScreen());
		waitReload(context);
		var ps = screen(context, dev.caspel.nocten.fabric.PrismScreen.class);
		context.getInput().setCursorPos(5, 5);
		context.waitTicks(3);
		context.takeScreenshot("c-prism");
		point(context, context.computeOnClient(c -> ps.cell(0, "Default")));
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(2);
		context.getInput().setCursorPos(5, 5);
		context.waitTicks(3);
		check(context.computeOnClient(c -> ps.changes()) == 1, "a click is one pending change");
		context.takeScreenshot("c-prism-pending");
		context.getInput().pressKey(InputConstants.KEY_I);
		context.waitTicks(4);
		check(context.computeOnClient(c -> ps.drawerOpen()), "I opens the drawer");
		context.takeScreenshot("c-prism-drawer");
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(2);
		context.runOnClient(c -> dev.caspel.nocten.fabric.PrismRuntime.failNextReload = true);
		context.getInput().pressKey(InputConstants.KEY_R);
		context.waitTicks(6);
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.PrismScreen.reloadError()) != null, "the failure stays on screen");
		context.takeScreenshot("c-prism-failure");
		click(context, context.computeOnClient(c -> ps.restorePoint()));
		waitReload(context);
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.PrismScreen.reloadError()) == null, "Restore previous clears the failure");
		cVariants(context, "prism", () -> new dev.caspel.nocten.fabric.PrismScreen(), false, true);
		// a narrow, short window (the LabyMod report): the toolbar joins the title row and the hold key must not sit on it
		size(context, 720, 405, 2);
		context.setScreen(() -> new dev.caspel.nocten.fabric.PrismScreen());
		context.waitTicks(10);
		context.takeScreenshot("c-prism-narrow-short");
		size(context, 1920, 1080, 3);
		context.setScreen(() -> null);
		context.runOnClient(c -> {
			dev.caspel.nocten.fabric.PrismRuntime.reset();
			c.getResourcePackRepository().setSelected(before);
		});
		reloadPacks(context);
	}

	private static void cStudio(ClientGameTestContext context) {
		context.setScreen(() -> new dev.caspel.nocten.fabric.StudioScreen());
		context.waitTicks(8);
		var st = screen(context, dev.caspel.nocten.fabric.StudioScreen.class);
		context.getInput().setCursorPos(5, 5);
		context.takeScreenshot("c-studio");
		context.runOnClient(c -> st.select("equipment"));
		context.waitTicks(3);
		context.takeScreenshot("c-studio-equipment");
		context.runOnClient(c -> st.select("compass"));
		var start = compass(context);
		for (int i = 0; i < 6; i++) context.getInput().pressKey(InputConstants.KEY_RIGHT);
		context.waitTicks(3);
		check(context.computeOnClient(c -> st.dirty()), "nudges make the draft dirty");
		context.takeScreenshot("c-studio-inspector-moved");
		// Reset (R) puts the compass back with an Undo toast; Ctrl+Z brings the move back
		var moved = compass(context);
		context.getInput().pressKey(InputConstants.KEY_R);
		context.waitTicks(3);
		check(compass(context).equals(start) && context.computeOnClient(c -> st.toastHasUndo()), "Reset puts the widget back and offers Undo, got " + compass(context));
		context.takeScreenshot("c-studio-reset-undo");
		ctrl(context, InputConstants.KEY_Z);
		check(compass(context).equals(moved), "Undo brings the move back, got " + compass(context));
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(4);
		check(java.util.List.of("Continue editing", "Discard", "Save").equals(context.computeOnClient(c -> st.modalButtons())), "Studio asks once with the shared modal");
		context.takeScreenshot("c-studio-modal");
		click(context, context.computeOnClient(c -> st.modalPoint(1)));
		check(compass(context).equals(start), "Discard puts the compass back, got " + compass(context));
		check(screen(context, dev.caspel.nocten.fabric.StudioScreen.class) == null, "and leaves");
		cVariants(context, "studio", () -> new dev.caspel.nocten.fabric.StudioScreen(), false, true);
	}

	private static void cNexus(ClientGameTestContext context) {
		context.setScreen(() -> null);
		context.waitTicks(3);
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.nexusLabels(1));
		context.getInput().pressKey(dev.caspel.nocten.fabric.NoctenClient.openNexus);
		context.waitTicks(5);
		context.takeScreenshot("c-nexus");
		// Item lore steps in place: the value changes on screen and Nexus stays open
		var mode = context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.settings().active().loreMode());
		int cur = context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.nexusCursor());
		for (int i = 0; i < Math.floorMod(1 - cur, 9); i++) { context.getInput().holdKeyFor(InputConstants.KEY_RIGHT, 2); context.waitTicks(2); }
		context.waitTicks(3);
		context.takeScreenshot("c-nexus-steps");
		context.getInput().holdKeyFor(InputConstants.KEY_RETURN, 2);
		context.waitTicks(4);
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.nexusOpen()), "a value command keeps Nexus open");
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.settings().active().loreMode()) != mode, "and steps the lore style");
		context.takeScreenshot("c-nexus-stepped");
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(3);
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.update(null, p -> p.withLoreMode(mode)));
		size(context, 854, 480, 2);
		context.getInput().pressKey(dev.caspel.nocten.fabric.NoctenClient.openNexus);
		context.waitTicks(5);
		context.takeScreenshot("c-nexus-854x480");
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(3);
		size(context, 1920, 1080, 3);
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.nexusLabels(0));
	}

	private static void cReading(ClientGameTestContext context) {
		context.setScreen(() -> new dev.caspel.nocten.fabric.PulseScreen(null));
		context.waitTicks(8);
		var pulse = screen(context, dev.caspel.nocten.fabric.PulseScreen.class);
		check(context.computeOnClient(c -> pulse.lines().contains("New")), "Pulse groups changes under New");
		context.takeScreenshot("c-pulse");
		cVariants(context, "pulse", () -> new dev.caspel.nocten.fabric.PulseScreen(null), true, false);
		// Echo: empty, with real sessions, Clear history with Undo
		var saved = context.computeOnClient(c -> java.util.List.copyOf(dev.caspel.nocten.fabric.NoctenState.echo()));
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.echoClear());
		context.setScreen(() -> new dev.caspel.nocten.fabric.EchoScreen());
		context.waitTicks(8);
		context.takeScreenshot("c-echo-empty");
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.echoRestore(saved));
		context.runOnClient(c -> {
			dev.caspel.nocten.fabric.NoctenState.echoStart("Singleplayer");
			dev.caspel.nocten.fabric.NoctenState.echoEnd();
			dev.caspel.nocten.fabric.NoctenState.echoStart("play.example.net");
			dev.caspel.nocten.fabric.NoctenState.echoEnd();
		});
		context.setScreen(() -> new dev.caspel.nocten.fabric.EchoScreen());
		context.waitTicks(8);
		var echo = screen(context, dev.caspel.nocten.fabric.EchoScreen.class);
		check(context.computeOnClient(c -> echo.days().contains("Today")), "Echo groups sessions by day");
		context.takeScreenshot("c-echo");
		int n = context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.echo().size());
		click(context, context.computeOnClient(c -> echo.clearPoint()));
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.echo().isEmpty() && echo.toastHasUndo()), "Clear history offers Undo");
		context.takeScreenshot("c-echo-cleared");
		ctrl(context, InputConstants.KEY_Z);
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.echo().size()) == n, "Undo brings the history back");
		cVariants(context, "echo", () -> new dev.caspel.nocten.fabric.EchoScreen(), false, true);
		// Waypoints: empty (teaches the key), a list, hover actions, Delete with Undo
		context.runOnClient(c -> dev.caspel.nocten.fabric.Waypoints.clearWorldForTest());
		context.setScreen(() -> new dev.caspel.nocten.fabric.WaypointsScreen(null));
		context.waitTicks(8);
		context.takeScreenshot("c-waypoints-empty");
		context.runOnClient(c -> {
			for (int i = 0; i < 5; i++) dev.caspel.nocten.fabric.Waypoints.addForTest("Spot " + (i + 1), 30 * i, 64, -20 * i, i == 4 ? "minecraft:the_nether" : "minecraft:overworld", i % 6);
		});
		context.setScreen(() -> new dev.caspel.nocten.fabric.WaypointsScreen(null));
		context.waitTicks(8);
		var wp = screen(context, dev.caspel.nocten.fabric.WaypointsScreen.class);
		context.takeScreenshot("c-waypoints");
		point(context, context.computeOnClient(c -> wp.rowPoint(2)));
		context.takeScreenshot("c-waypoints-hover");
		int count = context.computeOnClient(c -> wp.size());
		context.getInput().pressKey(InputConstants.KEY_DELETE);
		context.waitTicks(3);
		check(context.computeOnClient(c -> wp.size()) == count - 1 && context.computeOnClient(c -> wp.toastHasUndo()), "Delete removes with an Undo toast");
		context.takeScreenshot("c-waypoints-delete-undo");
		ctrl(context, InputConstants.KEY_Z);
		check(context.computeOnClient(c -> wp.size()) == count, "Undo brings the waypoint back");
		cVariants(context, "waypoints", () -> new dev.caspel.nocten.fabric.WaypointsScreen(null), true, false);
		context.runOnClient(c -> dev.caspel.nocten.fabric.Waypoints.clearWorldForTest());
	}

	private static void cOnboarding(ClientGameTestContext context) {
		for (int[] r : new int[][] {{1920, 1080, 3}, {854, 480, 2}}) {
			size(context, r[0], r[1], r[2]);
			String tag = r[0] == 854 ? "-854x480" : "";
			context.setScreen(() -> new dev.caspel.nocten.fabric.OnboardingScreen());
			context.waitTicks(30);
			for (int step = 0; step < 4; step++) {
				context.takeScreenshot("c-onboarding-" + step + tag);
				context.getInput().pressKey(InputConstants.KEY_RETURN);
				context.waitTicks(8);
			}
			if (r[0] == 1920) { context.waitTicks(2); context.takeScreenshot("c-onboarding-ready"); }
			context.waitTicks(30);
			context.setScreen(() -> null);
		}
		size(context, 1920, 1080, 3);
	}

	/** Key frames of the motion at other window sizes: nothing clips mid-animation. */
	private static void motionSizes(ClientGameTestContext context) {
		context.waitTicks(200); // Shift returns to Exploration after the heartbeat's damage (a profile change resets the lore)
		for (int[] r : new int[][] {{1280, 720, 2}, {3440, 1440, 3}}) {
			String tag = r[0] + "x" + r[1];
			size(context, r[0], r[1], r[2]);
			context.setScreen(() -> null);
			context.runOnClient(c -> c.player.getInventory().setSelectedSlot(0));
			context.waitTicks(5);
			until(context, c -> dev.caspel.nocten.fabric.NoctenState.pennantShown() == 0f, 400, "the axe's lore to go");
			freeze(context);
			context.runOnClient(c -> c.player.getInventory().setSelectedSlot(4));
			frames(context, "slot-" + tag, 0, 60, 120, 260, 620);
			context.setScreen(() -> new net.minecraft.client.gui.screens.PauseScreen(true));
			frames(context, "rail-in-" + tag, 0, 80, 160, 460);
			// the opening settled, and the brand art at this density (BrandArt: linear, mipmapped textures)
			context.setScreen(() -> new dev.caspel.nocten.fabric.OnboardingScreen());
			frames(context, "intro-" + tag, 0, 600);
			release(context);
			context.setScreen(() -> null);
		}
		// the title-screen entry: the mark at 13 gu, drawn with the optical frame at GUI scale 1 and 2 (13 and 26 px)
		for (int[] r : new int[][] {{1280, 720, 1}, {1280, 720, 2}, {1920, 1080, 3}, {3840, 2160, 6}}) {
			size(context, r[0], r[1], r[2]);
			context.setScreen(() -> new net.minecraft.client.gui.screens.TitleScreen());
			context.waitTicks(10);
			context.takeScreenshot("brand-entry-" + r[0] + "x" + r[1] + "-s" + r[2]);
			context.setScreen(() -> new dev.caspel.nocten.fabric.OnboardingScreen());
			freeze(context);
			frames(context, "brand-intro-" + r[0] + "x" + r[1] + "-s" + r[2], 0, 600);
			release(context);
			context.setScreen(() -> null);
		}
		size(context, 1920, 1080, 3);
	}


	// ---- Quality-of-life signals: world accent, durability ring, vignette, effect pills, recording, death marker,
	// damage direction, rare item glint. Frame sequences use the frozen animation clock like the motion showcase. ----
	private static dev.caspel.nocten.core.HotbarLayout.Spacing spacingNow(ClientGameTestContext context) {
		return context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.settings().active().features().spacing());
	}

	/**
	 * Hotbar spacing: Settings > HUD > Hotbar spacing picks Compact / Comfortable / Airy by mouse, search finds it, and
	 * each spacing is captured with lore, absorption, a short effect pill beside the food row and the offhand at the
	 * resolutions of the matrix (and a 4:3 window, where Airy closes up).
	 */
	private static void spacing(ClientGameTestContext context, TestSingleplayerContext sp) {
		size(context, 1920, 1080, 3);
		heldFit(context, sp);
		context.setScreen(() -> new dev.caspel.nocten.fabric.SettingsScreen().category("Hotbar"));
		context.waitTicks(4);
		var hud = screen(context, dev.caspel.nocten.fabric.SettingsScreen.class);
		int spacingRow = context.computeOnClient(c -> hud.row("Slot spacing"));
		check(spacingRow >= 0, "Hotbar holds Slot spacing");
		check(spacingNow(context) == dev.caspel.nocten.core.HotbarLayout.Spacing.COMFORTABLE, "Comfortable is the default spacing");
		click(context, context.computeOnClient(c -> hud.choicePoint(spacingRow, 2)));
		check(spacingNow(context) == dev.caspel.nocten.core.HotbarLayout.Spacing.AIRY, "clicking Airy picks Airy, got " + spacingNow(context));
		click(context, context.computeOnClient(c -> hud.choicePoint(spacingRow, 0)));
		check(spacingNow(context) == dev.caspel.nocten.core.HotbarLayout.Spacing.COMPACT, "clicking Compact picks Compact");
		context.getInput().typeChars("gap");
		context.waitTicks(3);
		check("Slot spacing".equals(context.computeOnClient(c -> hud.rowLabel(0))), "search 'gap' finds Slot spacing, got " + context.computeOnClient(c -> hud.rowLabel(0)));
		context.setScreen(() -> null);
		cmd(sp, "effect give @p minecraft:absorption 60 1 true");
		int[][] res = {{1280, 720, 2}, {1920, 1080, 3}, {2560, 1440, 4}, {3440, 1440, 3}, {854, 480, 2}, {1024, 768, 2}};
		for (var sv : dev.caspel.nocten.core.HotbarLayout.Spacing.values()) {
			prof(context, p -> p.withFeatures(p.features().withSpacing(sv)));
			for (int[] r : res) {
				size(context, r[0], r[1], r[2]);
				cmd(sp, "effect give @p minecraft:haste 8 0 false"); // with particles: a hidden effect has no HUD icon
				lore(context);
				context.takeScreenshot("spacing-" + sv.name().toLowerCase(java.util.Locale.ROOT) + "-" + r[0] + "x" + r[1] + "-s" + r[2]);
			}
		}
		size(context, 1920, 1080, 3);
		var before = context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.settings().active().features());
		cmd(sp, "item replace entity @p armor.head with minecraft:iron_helmet");
		cmd(sp, "item replace entity @p armor.legs with minecraft:iron_leggings");
		for (var layout : dev.caspel.nocten.core.HotbarLayout.EquipmentLayout.values()) {
			prof(context, p -> p.withFeatures(before.withSpacing(dev.caspel.nocten.core.HotbarLayout.Spacing.COMFORTABLE)
					.withEquipment(true).withOffhand(true).withFullEquipmentSet(true).withEquipmentLayout(layout)));
			lore(context);
			String name = layout.name().toLowerCase(java.util.Locale.ROOT);
			context.takeScreenshot("equipment-layout-" + name);
			if (layout == dev.caspel.nocten.core.HotbarLayout.EquipmentLayout.WARD) {
				size(context, 854, 480, 2);
				for (var spacing : dev.caspel.nocten.core.HotbarLayout.Spacing.values()) {
					prof(context, p -> p.withFeatures(p.features().withSpacing(spacing)));
					lore(context);
					context.takeScreenshot("equipment-layout-" + name + "-854x480-" + spacing.name().toLowerCase(java.util.Locale.ROOT));
				}
				size(context, 1920, 1080, 3);
			}
		}
		wardStates(context, sp, before);
		cmd(sp, "item replace entity @p armor.head with minecraft:air");
		cmd(sp, "item replace entity @p armor.legs with minecraft:air");
		prof(context, p -> p.withFeatures(before));
		// Nexus and HUD Studio follow the spacing
		prof(context, p -> p.withFeatures(p.features().withSpacing(dev.caspel.nocten.core.HotbarLayout.Spacing.AIRY)));
		context.getInput().pressKey(dev.caspel.nocten.fabric.NoctenClient.openNexus);
		context.waitTicks(4);
		context.takeScreenshot("spacing-airy-nexus");
		context.getInput().pressKey(dev.caspel.nocten.fabric.NoctenClient.openNexus);
		context.waitTicks(3);
		context.setScreen(() -> new dev.caspel.nocten.fabric.StudioScreen(null));
		context.waitTicks(5);
		context.takeScreenshot("spacing-airy-studio");
		context.setScreen(() -> null);
		prof(context, p -> p.withFeatures(p.features().withSpacing(dev.caspel.nocten.core.HotbarLayout.Spacing.DEFAULT)));
		cmd(sp, "effect clear @p minecraft:absorption");
		cmd(sp, "effect clear @p minecraft:haste");
		cmd(sp, "effect give @p minecraft:instant_health 1 5 true");
		context.waitTicks(25); // full health and no absorption left for the next scenarios
	}

	/**
	 * The Ward (the default equipment layout) in its states, at 1920x1080 and 854x480: a full diamond set with a shield
	 * in the offhand (the resting emblem alone), one weak piece (the chestplate at 40%: under 60%, so the detail card is
	 * open), the detail card with the chestplate at 12% (amber, highlighted; {@code equipment-layout-ward-detail-*}), a
	 * critical piece (boots at 2%: red, solid diamond), and nothing worn or held (both fade away, the thread's tails stay
	 * clean).
	 */
	private static void wardStates(ClientGameTestContext context, TestSingleplayerContext sp, dev.caspel.nocten.core.Settings.Features before) {
		prof(context, p -> p.withFeatures(before.withSpacing(dev.caspel.nocten.core.HotbarLayout.Spacing.COMFORTABLE)
				.withEquipment(true).withOffhand(true).withFullEquipmentSet(false)
				.withEquipmentLayout(dev.caspel.nocten.core.HotbarLayout.EquipmentLayout.WARD)));
		String[][] states = {
			{"full-set", "diamond_helmet", "diamond_chestplate", "diamond_leggings", "diamond_boots", "shield"},
			{"one-weak", "diamond_helmet", "diamond_chestplate[damage=317]", "diamond_leggings", "diamond_boots", "shield"},
			// the detail card open by itself: the chestplate at 12% (63 of 528 left), amber with its outline diamond, highlighted
			{"detail", "diamond_helmet", "diamond_chestplate[damage=465]", "diamond_leggings", "diamond_boots", "shield"},
			{"critical", "diamond_helmet", "diamond_chestplate", "diamond_leggings", "diamond_boots[damage=420]", "shield"},
			{"nothing-worn", "air", "air", "air", "air", "air"}};
		String[] slots = {"armor.head", "armor.chest", "armor.legs", "armor.feet", "weapon.offhand"};
		// what the offhand held before, put back afterwards (by item and count)
		String held = context.computeOnClient(c -> c.player.getOffhandItem().isEmpty() ? null
				: net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(c.player.getOffhandItem().getItem()) + " " + c.player.getOffhandItem().getCount());
		for (String[] state : states) {
			for (int i = 0; i < slots.length; i++) cmd(sp, "item replace entity @p " + slots[i] + " with minecraft:" + state[i + 1]);
			context.waitTicks(90); // past the 2 s "just changed" tags and the 4 s brighter context, into the calm state
			for (int[] r : new int[][] {{1920, 1080, 3}, {854, 480, 2}, {854, 480, 3}}) {
				size(context, r[0], r[1], r[2]);
				lore(context);
				context.takeScreenshot("equipment-layout-ward-" + state[0] + "-" + r[0] + "x" + r[1] + (r[2] == 3 && r[0] == 854 ? "-s3" : ""));
			}
			size(context, 1920, 1080, 3);
			if (state[0].equals("detail")) wardDetailLooks(context);
		}
		for (String slot : slots) cmd(sp, "item replace entity @p " + slot + " with minecraft:air");
		if (held != null) cmd(sp, "item replace entity @p weapon.offhand with " + held);
		context.waitTicks(4);
	}

	/**
	 * The Ward's detail card (beside the Ward, on the hotbar's row) in the other looks, at 1920x1080: Compact and Airy
	 * (the gap is a spacing token), Paper, High contrast, Main Hand = Left (Ward and card on the right, the medallion
	 * on the left) and HUD Studio open ({@code equipment-layout-ward-detail-<look>}).
	 */
	private static void wardDetailLooks(ClientGameTestContext context) {
		var theme = context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.settings().active().theme());
		for (var sv : new dev.caspel.nocten.core.HotbarLayout.Spacing[] {dev.caspel.nocten.core.HotbarLayout.Spacing.COMPACT, dev.caspel.nocten.core.HotbarLayout.Spacing.AIRY}) {
			prof(context, p -> p.withFeatures(p.features().withSpacing(sv)));
			lore(context);
			context.takeScreenshot("equipment-layout-ward-detail-" + sv.name().toLowerCase(java.util.Locale.ROOT));
		}
		prof(context, p -> p.withFeatures(p.features().withSpacing(dev.caspel.nocten.core.HotbarLayout.Spacing.COMFORTABLE)));
		prof(context, p -> p.withTheme(dev.caspel.nocten.core.Themes.PAPER));
		lore(context);
		context.takeScreenshot("equipment-layout-ward-detail-paper");
		prof(context, p -> p.withTheme(theme));
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.highContrast(true));
		lore(context);
		context.takeScreenshot("equipment-layout-ward-detail-hc");
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.highContrast(false));
		context.runOnClient(c -> c.options.mainHand().set(net.minecraft.world.entity.HumanoidArm.LEFT));
		lore(context);
		context.takeScreenshot("equipment-layout-ward-detail-left");
		context.runOnClient(c -> c.options.mainHand().set(net.minecraft.world.entity.HumanoidArm.RIGHT));
		context.setScreen(() -> new dev.caspel.nocten.fabric.StudioScreen(null));
		context.waitTicks(8);
		context.takeScreenshot("equipment-layout-ward-detail-studio");
		context.setScreen(() -> null);
		context.waitTicks(4);
	}

	/**
	 * The held item in the selector diamond (vanilla items: a diamond sword and a trident-long diagonal, a bow, a
	 * pickaxe, a shovel), at 1920x1080: the arrival as frames of the frozen clock ({@code motion-held-<item>-<ms>},
	 * the accent peaks near 115 ms) and settled ({@code held-fit-<item>}). Slot 5's own item is put back afterwards.
	 */
	private static void heldFit(ClientGameTestContext context, TestSingleplayerContext sp) {
		var kept = sp.getServer().computeOnServer(srv -> srv.getPlayerList().getPlayers().get(0).getInventory().getItem(4).copy());
		for (String item : new String[] {"diamond_sword", "bow", "diamond_pickaxe", "diamond_shovel"}) {
			give(sp, 4, "minecraft:" + item);
			context.runOnClient(c -> c.player.getInventory().setSelectedSlot(3));
			context.waitTicks(12);
			freeze(context);
			context.runOnClient(c -> c.player.getInventory().setSelectedSlot(4));
			frames(context, "held-" + item.replace("diamond_", ""), 0, 60, 90, 115, 140, 200, 600);
			release(context);
			context.waitTicks(10);
			context.takeScreenshot("held-fit-" + item.replace("diamond_", ""));
		}
		sp.getServer().runOnServer(srv -> srv.getPlayerList().getPlayers().get(0).getInventory().setItem(4, kept));
		context.waitTicks(6);
	}

	/** Six points of magic damage straight through the server API; logs whether the game applied it (the command gave no feedback when it failed). */
	private static void hurt(TestSingleplayerContext sp, String which) {
		boolean applied = sp.getServer().computeOnServer(srv -> {
			var pl = srv.getPlayerList().getPlayers().get(0);
			return pl.hurtServer(pl.level(), pl.level().damageSources().magic(), 6f);
		});
		System.out.println("[nocten-test] " + which + " damage applied by the server: " + applied + " (" + serverState(sp) + ")");
	}

	private static void cmd(TestSingleplayerContext sp, String c) { sp.getServer().runCommand(c); }

	private static void prof(ClientGameTestContext context, java.util.function.UnaryOperator<dev.caspel.nocten.core.Settings.Profile> f) {
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.update(null, f));
		context.waitTicks(2);
	}

	private static void look(TestSingleplayerContext sp, ClientGameTestContext context, float yaw, float pitch) {
		cmd(sp, String.format(java.util.Locale.ROOT, "tp @p ~ ~ ~ %.1f %.1f", yaw, pitch));
		context.waitTicks(3);
	}

	private static String tint(ClientGameTestContext context) {
		return context.computeOnClient(c -> dev.caspel.nocten.fabric.HudSignals.tintInfo());
	}

	private static String serverState(TestSingleplayerContext sp) {
		return sp.getServer().computeOnServer(srv -> {
			var p = srv.getPlayerList().getPlayers().get(0);
			return "health " + p.getHealth() + " absorption " + p.getAbsorptionAmount()
				+ " effects " + p.getActiveEffects().size()
				+ " invulnerableToMagic " + p.isInvulnerableTo(p.level(), p.level().damageSources().magic()) + " mode " + p.gameMode.getGameModeForPlayer()
				+ " dead " + p.isDeadOrDying() + " changingDim " + p.isChangingDimension() + " tempInvuln " + p.isTemporarilyInvulnerable()
				+ " hurtTime " + p.hurtTime + " dim " + p.level().dimension().identifier();
		});
	}

	private static void entryCapture(ClientGameTestContext context, String kind) {
		until(context, c -> c.gui.screen() == null && c.level != null && c.player != null
			&& c.level.hasChunk(c.player.getBlockX() >> 4, c.player.getBlockZ() >> 4), 200, kind + " entry");
		context.waitTicks(4);
		// forest and nether: the card through time as well (the art building itself, the hold, the dissolve), with
		// world-entry-<kind> at 1450 ms among them
		boolean timeline = kind.equals("forest") || kind.equals("nether");
		long at = 0;
		for (long t : timeline ? new long[] {500, 1200, 1450, 2200, 4300} : new long[] {1450}) {
			long step = t - at;
			context.runOnClient(c -> dev.caspel.nocten.fabric.Fx.advance(step));
			context.waitTicks(2);
			at = t;
			context.takeScreenshot(t == 1450 ? "world-entry-" + kind : String.format(java.util.Locale.ROOT, "world-entry-%s-t%04d", kind, t));
		}
	}

	private static void entryBiomes(ClientGameTestContext context, TestSingleplayerContext sp) {
		// The flat test world has one biome. Cover the neighbouring biome cells used by client sampling.
		String original = context.computeOnClient(c -> c.level.getBiome(c.player.blockPosition()).getRegisteredName());
		String fill = "execute at @p run fillbiome ~-8 ~-4 ~-8 ~8 ~8 ~8 ";
		freeze(context);
		try {
			// capture name, biome: the Full card's scenes (pines or grove, dunes, sea, snowy peaks, a cave's teeth)
			for (String[] entry : new String[][] {{"forest", "forest"}, {"desert", "desert"}, {"ocean", "ocean"},
					{"snow", "snowy_plains"}, {"cave", "dripstone_caves"}}) {
				String kind = entry[0], biome = "minecraft:" + entry[1];
				cmd(sp, fill + biome);
				until(context, c -> c.level.getBiome(c.player.blockPosition()).getRegisteredName().equals(biome),
					100, kind + " biome update");
				entryCapture(context, kind);
			}
		} finally {
			release(context);
			cmd(sp, fill + original);
		}
	}

	/**
	 * The three HUD additions of the tester review, each at 1920x1080 and 854x480: the held item's durability (a diamond
	 * pickaxe at 40% just picked, then settled, and at 8%; When low, Off, High contrast, Paper), the effect stack
	 * (names, m:ss, hours, infinity, harmful marks, one running out, and the +N row past six effects) and the clock
	 * (game time by day and night, 12-hour, real time, HUD Studio). Settings search finds the new rows.
	 */
	private static void hudFeatures(ClientGameTestContext context, TestSingleplayerContext sp) {
		context.setScreen(() -> null);
		size(context, 1920, 1080, 3);
		var before = context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.settings().active());
		cmd(sp, "gamemode survival @p");
		cmd(sp, "weather clear");
		cmd(sp, "time set 1000");
		cmd(sp, "effect clear @p");
		cmd(sp, "effect give @p minecraft:instant_health 1 5 true");
		look(sp, context, 0, 0);
		context.waitTicks(10);
		// Settings: the new rows are found by the words players use
		context.setScreen(() -> new dev.caspel.nocten.fabric.SettingsScreen().category(0));
		context.waitTicks(4);
		var set = screen(context, dev.caspel.nocten.fabric.SettingsScreen.class);
		context.getInput().typeChars("pickaxe");
		context.waitTicks(3);
		check("Held item durability".equals(context.computeOnClient(c -> set.rowLabel(0))), "search 'pickaxe' finds Held item durability, got " + context.computeOnClient(c -> set.rowLabel(0)));
		context.setScreen(() -> new dev.caspel.nocten.fabric.SettingsScreen().category(0));
		context.waitTicks(4);
		var set2 = screen(context, dev.caspel.nocten.fabric.SettingsScreen.class);
		context.getInput().typeChars("sleep");
		context.waitTicks(3);
		check("Clock".equals(context.computeOnClient(c -> set2.rowLabel(0))), "search 'sleep' finds Clock, got " + context.computeOnClient(c -> set2.rowLabel(0)));
		context.setScreen(() -> null);
		context.waitTicks(3);
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.settings().active().features().heldDurability())
			== dev.caspel.nocten.core.Settings.HeldDurability.DAMAGED, "Held item durability is When damaged by default");
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.settings().active().features().clock())
			== dev.caspel.nocten.core.Settings.Clock.OFF, "the clock is off by default");

		// 1. Held item durability: a diamond pickaxe (1561 uses) at 40% (937 used) and 8% (1436 used)
		int[][] res = {{1920, 1080, 3}, {854, 480, 2}};
		for (int[] r : res) {
			size(context, r[0], r[1], r[2]);
			String tag = r[0] + "x" + r[1];
			give(sp, 2, "minecraft:diamond_pickaxe[damage=937]");
			context.runOnClient(c -> c.player.getInventory().setSelectedSlot(4));
			context.waitTicks(4);
			context.runOnClient(c -> c.player.getInventory().setSelectedSlot(2));
			context.waitTicks(8);
			context.takeScreenshot("held-durability-40-picked-" + tag);
			context.waitTicks(70); // past the tag's moment and the lore: the gauge on the knot stays
			context.takeScreenshot("held-durability-40-" + tag);
			give(sp, 2, "minecraft:diamond_pickaxe[damage=1436]");
			context.waitTicks(20);
			context.takeScreenshot("held-durability-8-" + tag);
			context.runOnClient(c -> c.player.getInventory().setSelectedSlot(4));
			context.waitTicks(4);
			context.runOnClient(c -> c.player.getInventory().setSelectedSlot(2));
			context.waitTicks(10);
			context.takeScreenshot("held-durability-8-picked-" + tag);
		}
		size(context, 1920, 1080, 3);
		check(context.computeOnClient(c -> c.player.getInventory().getItem(2).getDamageValue()) == 1436, "the pickaxe is at 8%");
		prof(context, p -> p.withFeatures(p.features().withHeldDurability(dev.caspel.nocten.core.Settings.HeldDurability.OFF)));
		context.waitTicks(10);
		context.takeScreenshot("held-durability-8-off");
		prof(context, p -> p.withFeatures(p.features().withHeldDurability(dev.caspel.nocten.core.Settings.HeldDurability.LOW)));
		give(sp, 2, "minecraft:diamond_pickaxe[damage=937]");
		context.runOnClient(c -> c.player.getInventory().setSelectedSlot(4));
		context.waitTicks(4);
		context.runOnClient(c -> c.player.getInventory().setSelectedSlot(2));
		context.waitTicks(8);
		context.takeScreenshot("held-durability-40-whenlow");
		give(sp, 2, "minecraft:diamond_pickaxe[damage=1500]");
		context.waitTicks(20);
		context.takeScreenshot("held-durability-4-whenlow");
		prof(context, p -> p.withFeatures(p.features().withHeldDurability(dev.caspel.nocten.core.Settings.HeldDurability.DAMAGED)));
		give(sp, 2, "minecraft:diamond_pickaxe[damage=1436]");
		context.waitTicks(10);
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.highContrast(true));
		context.waitTicks(4);
		context.takeScreenshot("held-durability-8-contrast");
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.highContrast(false));
		prof(context, p -> p.withTheme(dev.caspel.nocten.core.Themes.PAPER));
		context.waitTicks(4);
		context.takeScreenshot("held-durability-8-paper");
		prof(context, p -> p.withTheme(before.theme()).withStyle(before.style()));
		prof(context, p -> p.withReducedMotion(true));
		context.takeScreenshot("held-durability-8-reduced");
		prof(context, p -> p.withReducedMotion(false));
		context.runOnClient(c -> c.player.getInventory().setSelectedSlot(4));
		context.waitTicks(40);

		// 2. Effect timers (given with particles: an effect given hidden has no HUD icon, in the game and in Nocten): six effects (beneficial and harmful, one running out, an hour-long one, an endless one), then nine
		cmd(sp, "effect give @p minecraft:strength 40 1 false");
		cmd(sp, "effect give @p minecraft:speed 600 0 false");
		cmd(sp, "effect give @p minecraft:haste infinite 2 false");
		cmd(sp, "effect give @p minecraft:night_vision 7300 0 false");
		cmd(sp, "effect give @p minecraft:weakness 95 0 false");
		for (int[] r : res) {
			size(context, r[0], r[1], r[2]);
			cmd(sp, "effect give @p minecraft:slowness 8 1 false");
			context.waitTicks(10);
			context.takeScreenshot("effects-timers-" + r[0] + "x" + r[1]);
		}
		size(context, 1920, 1080, 3);
		int pills = context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.effectRows());
		check(pills == 6, "six effects make six rows, got " + pills);
		cmd(sp, "effect give @p minecraft:regeneration 30 0 false");
		cmd(sp, "effect give @p minecraft:jump_boost 50 1 false");
		cmd(sp, "effect give @p minecraft:fire_resistance 120 0 false");
		cmd(sp, "effect give @p minecraft:slowness 8 1 false");
		for (int[] r : res) {
			size(context, r[0], r[1], r[2]);
			context.waitTicks(6);
			context.takeScreenshot("effects-timers-overflow-" + r[0] + "x" + r[1]);
		}
		size(context, 1920, 1080, 3);
		pills = context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.effectRows());
		check(pills == dev.caspel.nocten.core.EffectPills.MAX_ROWS, "nine effects: the stack is capped with a +N row, got " + pills);
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.highContrast(true));
		context.waitTicks(3);
		context.takeScreenshot("effects-timers-contrast");
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.highContrast(false));
		prof(context, p -> p.withTheme(dev.caspel.nocten.core.Themes.PAPER));
		context.takeScreenshot("effects-timers-paper");
		prof(context, p -> p.withTheme(before.theme()).withStyle(before.style()));
		cmd(sp, "effect clear @p");
		context.waitTicks(4);

		// 3. Clock: off by default; game time by day and by night, 12-hour, real time; in HUD Studio
		for (int[] r : res) {
			size(context, r[0], r[1], r[2]);
			String tag = r[0] + "x" + r[1];
			prof(context, p -> p.withFeatures(p.features().withClock(dev.caspel.nocten.core.Settings.Clock.GAME).withClock12h(false)));
			cmd(sp, "time set 1000");
			context.waitTicks(6);
			context.takeScreenshot("clock-game-" + tag);
			cmd(sp, "time set 14500");
			context.waitTicks(6);
			context.takeScreenshot("clock-game-night-" + tag);
			prof(context, p -> p.withFeatures(p.features().withClock12h(true)));
			context.waitTicks(3);
			context.takeScreenshot("clock-game-12h-" + tag);
			prof(context, p -> p.withFeatures(p.features().withClock(dev.caspel.nocten.core.Settings.Clock.REAL).withClock12h(false)));
			context.waitTicks(3);
			context.takeScreenshot("clock-real-" + tag);
		}
		size(context, 1920, 1080, 3);
		cmd(sp, "time set 1000");
		prof(context, p -> p.withFeatures(p.features().withClock(dev.caspel.nocten.core.Settings.Clock.GAME)));
		context.setScreen(() -> new dev.caspel.nocten.fabric.StudioScreen(null));
		context.waitTicks(16); // every box has arrived (they enter one after another)
		context.takeScreenshot("clock-studio");
		context.setScreen(() -> null);
		context.waitTicks(3);
		prof(context, p -> before);
		give(sp, 2, "minecraft:air");
		cmd(sp, "time set day");
		context.waitTicks(4);
	}

	private static void signals(ClientGameTestContext context, TestSingleplayerContext sp) {
		context.setScreen(() -> null);
		size(context, 1920, 1080, 3);
		cmd(sp, "gamemode survival @p");
		cmd(sp, "weather clear");
		cmd(sp, "effect clear @p");
		cmd(sp, "attribute @p minecraft:max_health base set 20");
		cmd(sp, "effect give @p minecraft:instant_health 1 5 true");
		look(sp, context, 0, 0);
		context.waitTicks(10);
		// 1. Follow the world: the same HUD at clear noon, dawn, dusk, midnight, in rain and thunder.
		String[][] times = {{"noon", "time set 6000", "weather clear"}, {"dawn", "time set 0", "weather clear"}, {"dusk", "time set 12000", "weather clear"},
			{"midnight", "time set 18000", "weather clear"}, {"rain", "time set 6000", "weather rain"}, {"thunder", "time set 6000", "weather thunder"}};
		for (String[] t : times) {
			cmd(sp, t[1]);
			cmd(sp, t[2]);
			context.waitTicks(t[0].equals("rain") || t[0].equals("thunder") ? 140 : 10); // rain fades in over a few seconds
			lore(context);
			System.out.println("[nocten-test] world tint " + t[0] + ": " + tint(context));
			context.takeScreenshot("signal-world-" + t[0]);
		}
		check(tint(context).contains("shimmer 0.6"), "a thunderstorm slows the shimmer: " + tint(context));
		prof(context, p -> p.withFeatures(p.features().withFollowWorld(false)));
		cmd(sp, "time set 18000");
		cmd(sp, "weather clear");
		context.waitTicks(10);
		lore(context);
		check(tint(context).contains("@0.000"), "Follow the world off: no tint, got " + tint(context));
		context.takeScreenshot("signal-world-midnight-off");
		prof(context, p -> p.withFeatures(p.features().withFollowWorld(true)));
		context.waitTicks(3);
		check(!tint(context).contains("@0.000"), "Follow the world on: midnight is tinted, got " + tint(context));
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.highContrast(true));
		context.waitTicks(3);
		check(tint(context).contains("@0.000"), "High contrast: no tint, got " + tint(context));
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.highContrast(false));
		cmd(sp, "time set 6000");
		entryBiomes(context, sp);
		// the Nether roof and the End island, safely (no fall or fire damage while there)
		var home = context.computeOnClient(c -> c.player.position());
		cmd(sp, "effect give @p minecraft:resistance 60 4 true");
		cmd(sp, "effect give @p minecraft:fire_resistance 60 0 true");
		freeze(context);
		try {
			cmd(sp, "execute in minecraft:the_nether run tp @p 0.5 128 0.5 0 0");
			until(context, c -> c.level != null && c.level.dimension() == net.minecraft.world.level.Level.NETHER, 200, "the Nether");
			context.waitTicks(60);
			entryCapture(context, "nether");
		} finally {
			release(context);
		}
		lore(context);
		System.out.println("[nocten-test] world tint nether: " + tint(context));
		context.takeScreenshot("signal-world-nether");
		freeze(context);
		try {
			cmd(sp, "execute in minecraft:the_end run tp @p 0.5 75 0.5 0 0");
			until(context, c -> c.level != null && c.level.dimension() == net.minecraft.world.level.Level.END, 200, "the End");
			context.waitTicks(80);
			entryCapture(context, "end");
		} finally {
			release(context);
		}
		lore(context);
		System.out.println("[nocten-test] world tint end: " + tint(context));
		context.takeScreenshot("signal-world-end");
		cmd(sp, String.format(java.util.Locale.ROOT, "execute in minecraft:overworld run tp @p %.2f %.2f %.2f 0 0", home.x, home.y, home.z));
		until(context, c -> c.level != null && c.level.dimension() == net.minecraft.world.level.Level.OVERWORLD, 200, "the Overworld");
		context.waitTicks(40);
		sp.getConnection().waitForChunksRender();
		cmd(sp, "effect clear @p");
		look(sp, context, 0, 0);

		// 2. Durability ring: a pickaxe at 60%, 12% (soft pulse) and 4% (stronger pulse); none for a fresh one.
		give(sp, 2, "minecraft:iron_pickaxe[damage=100]");
		context.runOnClient(c -> c.player.getInventory().setSelectedSlot(2));
		context.waitTicks(30);
		context.takeScreenshot("signal-durability-60");
		give(sp, 2, "minecraft:iron_pickaxe[damage=220]");
		context.waitTicks(4);
		freeze(context);
		frames(context, "durability-low", 0, 300, 600, 900);
		release(context);
		give(sp, 2, "minecraft:iron_pickaxe[damage=240]");
		context.waitTicks(4);
		freeze(context);
		frames(context, "durability-critical", 0, 150, 300, 450);
		release(context);
		prof(context, p -> p.withReducedMotion(true));
		context.takeScreenshot("signal-durability-critical-reduced");
		prof(context, p -> p.withReducedMotion(false));
		give(sp, 2, "minecraft:iron_pickaxe");
		context.waitTicks(4);
		context.takeScreenshot("signal-durability-fresh");

		// 2b. Item cooldown: the selected diamond sword and the bow on the thread, 6 s of cooldown, then its end
		context.runOnClient(c -> c.player.getInventory().setSelectedSlot(3));
		context.waitTicks(10);
		sp.getServer().runOnServer(srv -> {
			var pl = srv.getPlayerList().getPlayers().get(0);
			pl.getCooldowns().addCooldown(pl.getInventory().getItem(3), 120);
			pl.getCooldowns().addCooldown(pl.getInventory().getItem(1), 120);
		});
		context.waitTicks(30);
		context.takeScreenshot("signal-cooldown-early");
		context.waitTicks(50);
		context.takeScreenshot("signal-cooldown-late");
		context.waitTicks(50);
		context.takeScreenshot("signal-cooldown-end");

		// 3. Rare item glint: selecting the enchanted diamond sword (it is enchanted) sends a sparkle over the diamond, then across the pennant.
		context.runOnClient(c -> c.player.getInventory().setSelectedSlot(3));
		context.waitTicks(20);
		freeze(context);
		context.runOnClient(c -> c.player.getInventory().setSelectedSlot(4));
		frames(context, "rare", 0, 40, 80, 120, 160, 200, 250, 360, 420, 480, 540, 620);
		release(context);

		// 4. Hit: the thread shivers, the hearts hold white 140 ms and drain as a ghost over 380 ms; low health: the vignette.
		// The game ignores damage (or counts only the excess) while the player is inside the 20-tick immunity of the previous hit, and
		// the server state is not the client's (health reaches it by packet): wait it out, then the check is exact.
		until(context, c -> c.player.hurtTime == 0, 80, "the end of the hurt animation");
		context.waitTicks(4);
		// The server decides: damage that does not exceed the last hit is ignored while the player's invulnerableTime is above 10.
		// Wait on the server's own counter (read by reflection: it is not exposed) instead of a fixed number of ticks, which was
		// the cause of the rare "the server never took the damage" failure (server health stayed 20.0).
		for (int i = 0; i < 200 && serverImmunity(sp) > 0; i++) context.waitTicks(1);
		check(serverImmunity(sp) <= 0, "the damage immunity of the previous hit ended on the server (" + serverImmunity(sp) + ")");
		freeze(context);
		float healthBefore = context.computeOnClient(c -> c.player.getHealth() + c.player.getAbsorptionAmount());
		hurt(sp, "first");
		int late = -1; // ticks until the client sees the hit (a packet away); on a miss the message carries the server's state
		boolean reissued = false;
		for (int i = 0; i < 400; i++) {
			if (context.computeOnClient(c -> c.player.getHealth() + c.player.getAbsorptionAmount() <= healthBefore - 5.9f)) { late = i; break; }
			// The server sometimes does not apply the command's damage at all (health stays as it was, no hurt time; seen about once in
			// four full runs, cause unknown). What is under test here is the client's reaction to a hit, so ask once more and say so.
			if (i == 30 && !reissued && sp.getServer().computeOnServer(srv -> srv.getPlayerList().getPlayers().get(0).getHealth()) >= healthBefore - 0.01f) {
				System.out.println("[nocten-test] the server ignored the first damage (" + serverState(sp) + " immunity " + serverImmunity(sp) + "); asking again");
				hurt(sp, "second");
				reissued = true;
			}
			context.waitTicks(1);
		}
		System.out.println("[nocten-test] hit seen on the client after " + late + " ticks; server " + serverState(sp)
			+ " client hurtTime " + context.computeOnClient(c -> c.player.hurtTime + " tick " + c.level.getGameTime()) + " server tick " + sp.getServer().computeOnServer(srv -> srv.getTickCount()));
		check(late >= 0 && late < 40, "the hit reached the client within 40 ticks (took " + late + "; server " + serverState(sp) + ")");
		float healthAfter = context.computeOnClient(c -> c.player.getHealth() + c.player.getAbsorptionAmount());
		check(Math.abs(healthBefore - healthAfter - 6f) < 0.01f, "the hit took exactly 6 (" + healthBefore + " -> " + healthAfter + ")");
		frames(context, "hit", 0, 40, 80, 140, 200, 280, 380, 520);
		release(context);
		cmd(sp, "effect give @p minecraft:instant_health 1 5 true");
		context.waitTicks(25); // full again, and past the hit's invulnerability window
		freeze(context);
		cmd(sp, "damage @p 16 minecraft:magic");
		until(context, c -> c.player.getHealth() <= 6, 40, "low health");
		context.runOnClient(c -> dev.caspel.nocten.fabric.Fx.advance(700)); // past the hit's own feedback
		frames(context, "vignette", 0, 450, 900, 1350);
		prof(context, p -> p.withReducedMotion(true));
		frames(context, "vignette-reduced", 0);
		prof(context, p -> p.withReducedMotion(false));
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.highContrast(true));
		frames(context, "vignette-contrast", 0);
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.highContrast(false));
		release(context);
		cmd(sp, "effect give @p minecraft:instant_health 1 5 true");
		context.waitTicks(10);

		// 5. Damage direction: facing south (yaw 0), hits from the east (left), the west (right), behind and ahead.
		look(sp, context, 0, 0);
		String[][] dirs = {{"left", "~6 ~1 ~"}, {"right", "~-6 ~1 ~"}, {"behind", "~ ~1 ~-6"}, {"ahead", "~2 ~1 ~6"}};
		for (String[] d : dirs) {
			cmd(sp, "effect give @p minecraft:instant_health 1 5 true");
			context.waitTicks(30);
			freeze(context);
			cmd(sp, "damage @p 1 minecraft:generic at " + d[1]);
			until(context, c -> c.player.hurtTime > 0, 40, "the hit from " + d[0]);
			if (d[0].equals("left")) frames(context, "direction-left", 0, 30, 80, 140, 200, 250);
			else frames(context, "direction-" + d[0], 40);
			release(context);
		}
		prof(context, p -> p.withReducedMotion(true));
		cmd(sp, "effect give @p minecraft:instant_health 1 5 true");
		context.waitTicks(30);
		freeze(context);
		cmd(sp, "damage @p 1 minecraft:generic at ~6 ~1 ~");
		until(context, c -> c.player.hurtTime > 0, 40, "the reduced-motion hit");
		frames(context, "direction-reduced", 40);
		release(context);
		prof(context, p -> p.withReducedMotion(false));
		cmd(sp, "effect give @p minecraft:instant_health 1 5 true");
		context.waitTicks(200); // Shift returns to Exploration

		// 6. Effect pills: one stack in the top right (names, numerals, rings at different levels), short ones breathing in it.
		// Given with particles: an effect given hidden has no HUD icon (the game hides it too), so these captures showed none.
		cmd(sp, "effect give @p minecraft:strength 40 1 false");
		cmd(sp, "effect give @p minecraft:speed 600 0 false");
		cmd(sp, "effect give @p minecraft:haste infinite 2 false");
		cmd(sp, "effect give @p minecraft:night_vision 20 0 false");
		context.waitTicks(200);
		cmd(sp, "effect give @p minecraft:regeneration 9 0 false");
		cmd(sp, "effect give @p minecraft:jump_boost 7 1 false");
		context.waitTicks(10);
		freeze(context);
		frames(context, "pills", 0, 250, 500);
		release(context);
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.offsets().set("effects", -40, 30, 0));
		context.waitTicks(3);
		context.takeScreenshot("signal-pills-studio-offset");
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.offsets().reset("effects"));
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.highContrast(true));
		context.waitTicks(3);
		context.takeScreenshot("signal-pills-contrast");
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.highContrast(false));
		size(context, 1280, 720, 2);
		context.takeScreenshot("signal-pills-1280x720");
		size(context, 1920, 1080, 3);

		// 7. Recording mode: the whole Nocten HUD fades out over 200 ms, with a toast the first time; then back.
		freeze(context);
		context.runOnClient(c -> dev.caspel.nocten.fabric.HudSignals.toggleRecordingForTest());
		frames(context, "record-out", 0, 50, 100, 150, 200, 1200);
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.HudSignals.recording()), "recording mode on");
		context.runOnClient(c -> dev.caspel.nocten.fabric.HudSignals.toggleRecordingForTest());
		frames(context, "record-in", 0, 100, 200);
		release(context);
		check(!context.computeOnClient(c -> dev.caspel.nocten.fabric.HudSignals.recording()), "recording mode off");

		// 8. Death marker: die 14 blocks from the spawn, respawn, and the spot shows on the compass and in the world.
		cmd(sp, "effect clear @p");
		cmd(sp, "gamerule keep_inventory true");
		cmd(sp, "gamerule immediate_respawn true");
		cmd(sp, "gamerule respawn_radius 0");
		var spawn = context.computeOnClient(c -> c.player.position());
		cmd(sp, String.format(java.util.Locale.ROOT, "spreadplayers %.2f %.2f 0 1 false @p", spawn.x + 12, spawn.z + 7));
		context.waitTicks(10);
		cmd(sp, "kill @p");
		until(context, c -> dev.caspel.nocten.fabric.HudSignals.deathMarker().waiting() || (c.player != null && c.player.isDeadOrDying()), 60, "the death");
		for (int i = 0; i < 100 && context.computeOnClient(c -> c.player == null || c.player.isDeadOrDying() || c.gui.screen() != null); i++) {
			context.runOnClient(c -> { if (c.player != null && c.player.isDeadOrDying()) c.player.respawn(); });
			if (context.computeOnClient(c -> c.gui.screen() != null)) context.setScreen(() -> null);
			context.waitTicks(5);
		}
		sp.getConnection().waitForChunksRender();
		context.runOnClient(c -> c.player.getInventory().setSelectedSlot(4));
		context.waitTicks(200); // Shift returns to Exploration after the death (the compass hides while you fight)
		var dm = context.computeOnClient(c -> new double[] {dev.caspel.nocten.fabric.HudSignals.deathMarker().x(),
			dev.caspel.nocten.fabric.HudSignals.deathMarker().y(), dev.caspel.nocten.fabric.HudSignals.deathMarker().z(),
			dev.caspel.nocten.fabric.HudSignals.deathMarker().distance(c.player.getX(), c.player.getY(), c.player.getZ())});
		System.out.println("[nocten-test] death marker at " + dm[0] + " " + dm[1] + " " + dm[2] + ", " + dm[3] + " blocks away");
		check(dm[3] > 6, "respawned away from the death spot (" + dm[3] + " blocks)");
		cmd(sp, String.format(java.util.Locale.ROOT, "tp @p ~ ~ ~ facing %.2f %.2f %.2f", dm[0], dm[1] + 1.3, dm[2]));
		context.waitTicks(5);
		context.takeScreenshot("signal-death-ahead");
		cmd(sp, "tp @p ~ ~ ~ ~70 ~");
		context.waitTicks(5);
		context.takeScreenshot("signal-death-side");
		cmd(sp, "tp @p ~ ~ ~ ~110 ~");
		context.waitTicks(5);
		context.takeScreenshot("signal-death-behind");
		cmd(sp, String.format(java.util.Locale.ROOT, "tp @p %.2f %.2f %.2f facing %.2f %.2f %.2f", dm[0] - 4, dm[1], dm[2] - 1, dm[0], dm[1] + 1.3, dm[2]));
		context.waitTicks(10);
		context.takeScreenshot("signal-death-near");
		size(context, 1280, 720, 2);
		cmd(sp, String.format(java.util.Locale.ROOT, "tp @p %.2f %.2f %.2f facing %.2f %.2f %.2f", dm[0] - 10, dm[1] + 1, dm[2] - 6, dm[0], dm[1] + 1.3, dm[2]));
		context.waitTicks(10);
		context.takeScreenshot("signal-death-1280x720");
		size(context, 1920, 1080, 3);
		cmd(sp, String.format(java.util.Locale.ROOT, "tp @p %.2f %.2f %.2f", dm[0], dm[1], dm[2]));
		context.waitTicks(5);
		check(!context.computeOnClient(c -> dev.caspel.nocten.fabric.HudSignals.deathMarker().active(c.player.getX(), c.player.getY(), c.player.getZ(),
			c.level.dimension().identifier().toString(), dev.caspel.nocten.fabric.Fx.millis())), "arriving dismisses the marker");
		cmd(sp, "gamerule immediate_respawn false");
		cmd(sp, "gamerule keep_inventory true"); // no dropped items floating in front of the captures
		cmd(sp, "kill @e[type=item]");
		context.setScreen(() -> null);
		context.waitTicks(5);
	}


	// ---- Minimap and waypoints: a small landscape built with commands, real key input, every state captured ----
	private static void shot(ClientGameTestContext context, String name) { context.waitTicks(2); context.takeScreenshot("map-" + name); }

	private static void mapOpt(ClientGameTestContext context, java.util.function.UnaryOperator<dev.caspel.nocten.core.MapOptions> f) {
		prof(context, p -> p.withFeatures(p.features().withMap(f.apply(p.features().map()))));
	}

	/**
	 * Hills, a cliff, a lake with a sloping bed, a sand patch, a lava pool and oak trees on a plateau raised over the
	 * superflat ground, around (x, z). Returns the plateau's surface height (the block the player stands on).
	 */
	private static int landscape(TestSingleplayerContext sp, int x, int z, int g) {
		int top = g + 9;
		cmd(sp, String.format("fill %d %d %d %d %d %d dirt", x - 40, g + 1, z - 40, x + 39, g + 5, z + 39));
		cmd(sp, String.format("fill %d %d %d %d %d %d dirt", x - 40, g + 6, z - 40, x + 39, g + 8, z + 39));
		cmd(sp, String.format("fill %d %d %d %d %d %d grass_block", x - 40, top, z - 40, x + 39, top, z + 39));
		// a cliff: the north is 12 blocks higher, stone faced, grass on top
		cmd(sp, String.format("fill %d %d %d %d %d %d stone", x - 40, top + 1, z - 40, x + 39, top + 11, z - 23));
		cmd(sp, String.format("fill %d %d %d %d %d %d grass_block", x - 40, top + 12, z - 40, x + 39, top + 12, z - 24));
		// a round hill in the south-west
		for (int dx = -10; dx <= 10; dx++) for (int dz = -10; dz <= 10; dz++) {
			double r = Math.sqrt(dx * dx + dz * dz);
			int h = (int) Math.round(8 * (1 - (r / 10) * (r / 10)));
			if (h <= 0) continue;
			cmd(sp, String.format("fill %d %d %d %d %d %d stone", x - 18 + dx, top, z + 16 + dz, x - 18 + dx, top + h - 1, z + 16 + dz));
			cmd(sp, String.format("setblock %d %d %d grass_block", x - 18 + dx, top + h, z + 16 + dz));
		}
		// a lake in the south-east, deeper toward its middle, with a sand shore
		for (int dx = -13; dx <= 13; dx++) for (int dz = -13; dz <= 13; dz++) {
			double r = Math.sqrt(dx * dx + dz * dz);
			if (r > 12.5) continue;
			if (r > 10.5) { cmd(sp, String.format("setblock %d %d %d sand", x + 16 + dx, top, z + 14 + dz)); continue; }
			int depth = (int) Math.round(1 + 6 * (1 - r / 10.5));
			cmd(sp, String.format("fill %d %d %d %d %d %d water", x + 16 + dx, top - depth + 1, z + 14 + dz, x + 16 + dx, top, z + 14 + dz));
		}
		// a sand patch, a gravel path and a lava pool
		cmd(sp, String.format("fill %d %d %d %d %d %d sand", x - 30, top, z - 12, x - 22, top, z - 5));
		cmd(sp, String.format("fill %d %d %d %d %d %d dirt_path", x - 1, top, z - 22, x + 1, top, z + 2));
		cmd(sp, String.format("fill %d %d %d %d %d %d stone", x + 19, top - 1, z - 15, x + 25, top, z - 9));
		cmd(sp, String.format("fill %d %d %d %d %d %d lava", x + 20, top, z - 14, x + 24, top, z - 10));
		// oak trees: a log trunk and a leaf crown
		int[][] trees = {{x + 6, z + 2}, {x - 8, z - 4}, {x + 30, z + 30}, {x - 30, z + 4}, {x + 4, z + 28}, {x - 4, z + 34}, {x + 32, z - 2}};
		for (int[] t : trees) {
			cmd(sp, String.format("fill %d %d %d %d %d %d oak_leaves[persistent=true]", t[0] - 2, top + 3, t[1] - 2, t[0] + 2, top + 4, t[1] + 2));
			cmd(sp, String.format("fill %d %d %d %d %d %d oak_leaves[persistent=true]", t[0] - 1, top + 5, t[1] - 1, t[0] + 1, top + 6, t[1] + 1));
			cmd(sp, String.format("fill %d %d %d %d %d %d oak_log", t[0], top + 1, t[1], t[0], top + 5, t[1]));
		}
		return top;
	}

	private static void mapWait(ClientGameTestContext context, int x, int z, String what) {
		for (int i = 0; i < 60; i++) {
			int known = context.computeOnClient(c -> dev.caspel.nocten.fabric.Waypoints.knownColumns(x, z, 34));
			if (known >= 68 * 68 * 95 / 100) return;
			context.waitTicks(10);
		}
		throw new AssertionError("the minimap did not fill: " + what);
	}

	/** Turns the player where it stands (a plain "tp @p ~ ~ ~" would be relative to the server's spawn). */
	private static void mapLook(TestSingleplayerContext sp, ClientGameTestContext context, float yaw, float pitch) {
		cmd(sp, String.format(java.util.Locale.ROOT, "execute as @p at @s run tp @s ~ ~ ~ %.1f %.1f", yaw, pitch));
		context.waitTicks(3);
	}

	// ---- the Nocten inventory (docs/design/inventory.md): real keys and clicks, item counts asserted ----
	private static void guiPoint(ClientGameTestContext context, float[] gui) {
		if (gui == null) throw new AssertionError("no such point on the inventory");
		double scale = context.computeOnClient(c -> (double) c.getWindow().getGuiScale());
		context.getInput().setCursorPos(gui[0] * scale, gui[1] * scale);
		context.waitTicks(2);
	}

	/** A key event with modifier bits; 26.4's constructor has a trailing flag that 26.3's lacks. */
	private static net.minecraft.client.input.KeyEvent keyEvent(int key, int modifiers) {
		try {
			for (var k : net.minecraft.client.input.KeyEvent.class.getConstructors()) {
				Object[] args = k.getParameterCount() == 4 ? new Object[] {key, 0, modifiers, false} : new Object[] {key, 0, modifiers};
				return (net.minecraft.client.input.KeyEvent) k.newInstance(args);
			}
		} catch (ReflectiveOperationException e) { throw new AssertionError(e); }
		throw new AssertionError("no KeyEvent constructor");
	}

	private static double poseYaw(ClientGameTestContext context) {
		return context.computeOnClient(c -> ((dev.caspel.nocten.fabric.NoctenInventoryScreen) c.gui.screen()).poseYaw());
	}

	private static float[] invSlot(ClientGameTestContext context, int menuIndex) {
		return context.computeOnClient(c -> c.gui.screen() instanceof dev.caspel.nocten.fabric.NoctenInventoryScreen s ? s.slotPoint(menuIndex)
			: c.gui.screen() instanceof dev.caspel.nocten.fabric.NoctenCreativeScreen cs ? cs.slotPoint(menuIndex) : null);
	}

	private static void invClick(ClientGameTestContext context, int menuIndex, int button) {
		guiPoint(context, invSlot(context, menuIndex));
		context.getInput().pressMouse(button);
		context.waitTicks(3);
	}

	/** Container slot of the player's inventory (0-8 hotbar, 9-35 storage, 36-39 armour feet..head, 40 offhand). */
	private static String invItem(ClientGameTestContext context, int slot) {
		return context.computeOnClient(c -> {
			var st = c.player.getInventory().getItem(slot);
			return st.isEmpty() ? "empty" : st.getCount() + " " + net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(st.getItem()).getPath();
		});
	}

	private static String carried(ClientGameTestContext context) {
		return context.computeOnClient(c -> {
			var st = c.player.containerMenu.getCarried();
			return st.isEmpty() ? "empty" : st.getCount() + " " + net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(st.getItem()).getPath();
		});
	}

	private static void openInventory(ClientGameTestContext context) {
		context.setScreen(() -> null);
		context.waitTicks(3);
		context.getInput().pressKey(o -> o.keyInventory);
		context.waitTicks(6);
		context.runOnClient(c -> c.gui.toastManager().clear());
		context.runOnClient(c -> c.gui.hud.getChat().clearMessages(false));
	}

	// ---- containers (ContainerSkin): vanilla screens skinned in place ----
	private static net.minecraft.core.BlockPos feet(ClientGameTestContext context) {
		return context.computeOnClient(c -> c.player.blockPosition());
	}

	/** Opens the block at {@code pos} as a player's right click would (the server opens the menu). */
	private static void use(ClientGameTestContext context, net.minecraft.core.BlockPos pos) {
		context.setScreen(() -> null);
		context.waitTicks(2);
		context.runOnClient(c -> c.gameMode.useItemOn(c.player, net.minecraft.world.InteractionHand.MAIN_HAND,
			new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(pos), net.minecraft.core.Direction.UP, pos, false)));
		context.waitTicks(8);
		context.runOnClient(c -> c.gui.toastManager().clear());
	}

	private static String at(net.minecraft.core.BlockPos p) { return p.getX() + " " + p.getY() + " " + p.getZ(); }

	private static void slotClick(ClientGameTestContext context, int menuIndex, int button) {
		guiPoint(context, context.computeOnClient(c -> dev.caspel.nocten.fabric.ContainerSkin.slotPoint(menuIndex)));
		context.getInput().pressMouse(button);
		context.waitTicks(3);
	}

	private static String menuItem(ClientGameTestContext context, int menuIndex) {
		return context.computeOnClient(c -> {
			var st = c.player.containerMenu.getSlot(menuIndex).getItem();
			return st.isEmpty() ? "empty" : st.getCount() + " " + net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(st.getItem()).getPath();
		});
	}

	/**
	 * With a stack hovered, the item tooltip drawn is Nocten's, not vanilla's: ContainerSkin counts each Nocten tooltip
	 * it draws (vanilla's is skipped exactly when it does), and the fallback to vanilla's has not tripped.
	 */
	private static void checkNoctenTooltip(ClientGameTestContext context, String what) {
		long before = context.computeOnClient(c -> dev.caspel.nocten.fabric.ContainerSkin.tooltipDraws());
		context.waitTicks(3);
		long drawn = context.computeOnClient(c -> dev.caspel.nocten.fabric.ContainerSkin.tooltipDraws()) - before;
		check(!context.computeOnClient(c -> dev.caspel.nocten.fabric.ContainerSkin.tooltipFallback()), what + ": the item tooltip fell back to vanilla's");
		check(drawn > 0, what + ": no Nocten item tooltip drawn over the hovered stack");
	}

	private static void hoverSlot(ClientGameTestContext context, int menuIndex) {
		guiPoint(context, context.computeOnClient(c -> dev.caspel.nocten.fabric.ContainerSkin.slotPoint(menuIndex)));
		context.waitTicks(4);
	}

	/**
	 * The container skins: crafting table, single and double chest, furnace (lit, mid-smelt), dispenser, hopper, shulker
	 * box, grindstone and brewing stand at 1920x1080, Paper and High contrast on the crafting table, and 854x480. The
	 * input runs through vanilla's own handlers (nothing is remapped): a recipe is laid by real clicks, a stack is
	 * shift-clicked into the chest.
	 */
	private static void containers(ClientGameTestContext context, TestSingleplayerContext sp) {
		cmd(sp, "gamemode survival @p");
		cmd(sp, "clear @p");
		cmd(sp, "effect clear @p");
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.inventorySkin(true));
		give(sp, 0, "minecraft:iron_axe");
		give(sp, 4, "minecraft:diamond_sword[enchantments={\"minecraft:sharpness\":5,\"minecraft:unbreaking\":3,\"minecraft:mending\":1}]");
		give(sp, 6, "minecraft:bread 24");
		give(sp, 8, "minecraft:torch 48");
		String[] storage = {"oak_planks 32", "oak_log 12", "coal 20", "raw_iron 16", "cobblestone 64", null, null, null, null,
			"iron_ingot 18", null, "diamond 3", null, "apple 7", null, null, null, null, null, null, null, null, null, null, null, null, "stone 64"};
		for (int i = 0; i < storage.length; i++) if (storage[i] != null) cmd(sp, "item replace entity @p inventory." + i + " with minecraft:" + storage[i]);
		context.runOnClient(c -> c.player.getInventory().setSelectedSlot(4));
		net.minecraft.core.BlockPos f = feet(context);
		var table = f.offset(2, 0, 0);
		var chest = f.offset(-2, 0, 0);
		var left = f.offset(0, 0, 2);
		var right = f.offset(1, 0, 2);
		var furnace = f.offset(0, 0, -2);
		var dispenser = f.offset(2, 0, 2);
		var hopper = f.offset(-2, 0, 2);
		var shulker = f.offset(2, 0, -2);
		var grind = f.offset(-2, 0, -2);
		var brew = f.offset(-1, 0, -2);
		cmd(sp, "fill " + at(f.offset(-3, 0, -3)) + " " + at(f.offset(3, 2, 3)) + " minecraft:air"); // room to open chests (nothing solid above them)
		cmd(sp, "fill " + at(f.offset(-3, -1, -3)) + " " + at(f.offset(3, -1, 3)) + " minecraft:stone");
		cmd(sp, "setblock " + at(table) + " minecraft:crafting_table");
		cmd(sp, "setblock " + at(chest) + " minecraft:chest[facing=north]");
		cmd(sp, "setblock " + at(left) + " minecraft:chest[facing=north,type=left]");
		cmd(sp, "setblock " + at(right) + " minecraft:chest[facing=north,type=right]");
		cmd(sp, "setblock " + at(furnace) + " minecraft:furnace[facing=south]");
		cmd(sp, "setblock " + at(dispenser) + " minecraft:dispenser[facing=up]");
		cmd(sp, "setblock " + at(hopper) + " minecraft:hopper");
		cmd(sp, "setblock " + at(shulker) + " minecraft:purple_shulker_box");
		cmd(sp, "setblock " + at(grind) + " minecraft:grindstone[face=floor]");
		cmd(sp, "setblock " + at(brew) + " minecraft:brewing_stand");
		String[] loot = {"gold_ingot 9", "redstone 33", "lapis_lazuli 12", "bone 6", "string 4", "rotten_flesh 17", "gunpowder 5", "name_tag 1", "saddle 1"};
		for (int i = 0; i < loot.length; i++) cmd(sp, "item replace block " + at(chest) + " container." + (i * 3 % 27) + " with minecraft:" + loot[i]);
		for (int i = 0; i < 54; i += 5) cmd(sp, "item replace block " + at(i < 27 ? left : right) + " container." + (i % 27) + " with minecraft:" + loot[i % loot.length]);
		cmd(sp, "item replace block " + at(furnace) + " container.0 with minecraft:raw_gold 8");
		cmd(sp, "item replace block " + at(furnace) + " container.1 with minecraft:coal 4");
		cmd(sp, "item replace block " + at(dispenser) + " container.4 with minecraft:arrow 16");
		cmd(sp, "item replace block " + at(hopper) + " container.2 with minecraft:wheat 10");
		cmd(sp, "item replace block " + at(shulker) + " container.10 with minecraft:ender_pearl 16");
		cmd(sp, "item replace block " + at(brew) + " container.4 with minecraft:blaze_powder 3");
		cmd(sp, "item replace block " + at(brew) + " container.0 with minecraft:potion[potion_contents={potion:\"minecraft:water\"}]");
		cmd(sp, "item replace block " + at(brew) + " container.2 with minecraft:potion[potion_contents={potion:\"minecraft:water\"}]");
		cmd(sp, "item replace block " + at(brew) + " container.3 with minecraft:nether_wart 2");
		context.waitTicks(10);

		// ---- the crafting table: a recipe laid by real clicks (vanilla handles them), the tooltip on the sword ----
		use(context, table);
		check(context.computeOnClient(c -> c.gui.screen() != null && c.gui.screen().getClass() == net.minecraft.client.gui.screens.inventory.CraftingScreen.class),
			"using the table opens vanilla's CraftingScreen, got " + screenName(context));
		check("CRAFTING".equals(context.computeOnClient(c -> dev.caspel.nocten.fabric.ContainerSkin.openKind())), "the crafting table is skinned");
		slotClick(context, 10, InputConstants.MOUSE_BUTTON_LEFT); // pick up the 32 planks (inventory.0 is menu slot 10)
		check("32 oak_planks".equals(carried(context)), "left click picks up the planks, carried " + carried(context));
		for (int g : new int[] {1, 2, 4, 5}) slotClick(context, g, InputConstants.MOUSE_BUTTON_RIGHT);
		slotClick(context, 10, InputConstants.MOUSE_BUTTON_LEFT);
		check("1 crafting_table".equals(menuItem(context, 0)), "four planks in the grid make a crafting table: " + menuItem(context, 0));
		hoverSlot(context, 37 + 4);
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.ContainerSkin.hoveredIndex()) == 41, "hovering the sword's well");
		checkNoctenTooltip(context, "the crafting table");
		context.takeScreenshot("container-crafting");
		prof(context, p -> p.withTheme(dev.caspel.nocten.core.Themes.PAPER));
		context.waitTicks(3);
		context.takeScreenshot("container-crafting-paper");
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.highContrast(true));
		context.waitTicks(3);
		context.takeScreenshot("container-crafting-paper-high-contrast");
		prof(context, p -> p.withTheme(dev.caspel.nocten.core.Themes.LILAC_NIGHTS));
		context.waitTicks(3);
		context.takeScreenshot("container-crafting-high-contrast");
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.highContrast(false));
		// the recipe book, native, tinted to the card
		context.runOnClient(c -> {
			for (var w : c.gui.screen().children()) if (w instanceof net.minecraft.client.gui.components.ImageButton b) { b.onPress(keyEvent(InputConstants.KEY_RETURN, 0)); break; }
		});
		context.waitTicks(4);
		hoverSlot(context, 37 + 4);
		context.takeScreenshot("container-crafting-book");
		context.runOnClient(c -> {
			for (var w : c.gui.screen().children()) if (w instanceof net.minecraft.client.gui.components.ImageButton b) { b.onPress(keyEvent(InputConstants.KEY_RETURN, 0)); break; }
		});
		context.waitTicks(2);
		context.setScreen(() -> null); // the grid's items go back to the player, as in vanilla
		context.waitTicks(4);

		// ---- chests ----
		use(context, chest);
		check("CHEST".equals(context.computeOnClient(c -> dev.caspel.nocten.fabric.ContainerSkin.openKind())), "the chest is skinned, got " + screenName(context));
		hoverSlot(context, 27 + 27 + 4); // the sword in the hotbar row
		checkNoctenTooltip(context, "the chest");
		context.takeScreenshot("container-chest");
		// shift-click the cobblestone (inventory.4 = menu 27 + 4) into the chest: vanilla's quick move
		context.getInput().holdKey(InputConstants.KEY_LSHIFT);
		slotClick(context, 27 + 4, InputConstants.MOUSE_BUTTON_LEFT);
		context.getInput().releaseKey(InputConstants.KEY_LSHIFT);
		context.waitTicks(3);
		check("empty".equals(menuItem(context, 27 + 4)), "shift-click moves the cobblestone into the chest: " + menuItem(context, 27 + 4));
		use(context, left);
		check(context.computeOnClient(c -> c.player.containerMenu.slots.size()) == 54 + 36, "the double chest has 54 slots");
		hoverSlot(context, 0);
		context.takeScreenshot("container-chest-double");

		// ---- furnace: lit and part-way through ----
		use(context, furnace);
		check("FURNACE".equals(context.computeOnClient(c -> dev.caspel.nocten.fabric.ContainerSkin.openKind())), "the furnace is skinned, got " + screenName(context));
		context.waitTicks(70);
		guiPoint(context, new float[] {2, 2});
		context.takeScreenshot("container-furnace");

		// ---- the others ----
		Object[][] rest = {{dispenser, "DISPENSER", "container-dispenser"}, {hopper, "HOPPER", "container-hopper"}, {shulker, "SHULKER", "container-shulker"},
			{grind, "GRINDSTONE", "container-grindstone"}, {brew, "BREWING", "container-brewing"}};
		for (Object[] r : rest) {
			use(context, (net.minecraft.core.BlockPos) r[0]);
			check(r[1].equals(context.computeOnClient(c -> dev.caspel.nocten.fabric.ContainerSkin.openKind())), r[1] + " is skinned, got " + screenName(context));
			guiPoint(context, new float[] {2, 2});
			context.takeScreenshot((String) r[2]);
		}

		// ---- the work stations ----
		stations(context, sp, f);

		// ---- the small window ----
		size(context, 854, 480, 2);
		use(context, table);
		hoverSlot(context, 37 + 4);
		context.takeScreenshot("container-crafting-854x480");
		use(context, left);
		context.takeScreenshot("container-chest-double-854x480");
		use(context, furnace);
		context.takeScreenshot("container-furnace-854x480");
		size(context, 1920, 1080, 3);

		// ---- the setting off: vanilla's own screens ----
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.inventorySkin(false));
		use(context, chest);
		check("none".equals(context.computeOnClient(c -> dev.caspel.nocten.fabric.ContainerSkin.openKind())), "with the setting off the chest is vanilla");
		context.takeScreenshot("container-chest-vanilla");
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.inventorySkin(true));
		context.setScreen(() -> null);
	}

	private static float[] imagePoint(ClientGameTestContext context, float rx, float ry) {
		return context.computeOnClient(c -> dev.caspel.nocten.fabric.ContainerSkin.imagePoint(rx, ry));
	}

	private static void clickAt(ClientGameTestContext context, float[] p) {
		guiPoint(context, p);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(4);
	}

	/** The menu index of the first player-inventory slot holding {@code item}, or -1. */
	private static int slotOf(ClientGameTestContext context, String item) {
		return context.computeOnClient(c -> {
			var slots = c.player.containerMenu.slots;
			for (int i = 0; i < slots.size(); i++) {
				var sl = slots.get(i);
				if (sl.container instanceof net.minecraft.world.entity.player.Inventory && !sl.getItem().isEmpty()
					&& net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(sl.getItem().getItem()).getPath().equals(item)) return i;
			}
			return -1;
		});
	}

	/** Moves {@code item} from the player's inventory into menu slot {@code target} with real clicks; what is left goes back. */
	private static void put(ClientGameTestContext context, String item, int target) {
		int from = slotOf(context, item);
		check(from >= 0, "no " + item + " in the inventory to put into slot " + target);
		slotClick(context, from, InputConstants.MOUSE_BUTTON_LEFT);
		slotClick(context, target, InputConstants.MOUSE_BUTTON_LEFT);
		if (!"empty".equals(carried(context))) slotClick(context, from, InputConstants.MOUSE_BUTTON_LEFT);
	}

	/** Opens a work station as a right click would and checks that the exact vanilla class opened and is skinned. */
	private static void station(ClientGameTestContext context, net.minecraft.core.BlockPos pos, Class<?> cls, String kind) {
		use(context, pos);
		check(context.computeOnClient(c -> c.gui.screen() != null && c.gui.screen().getClass() == cls),
			"the " + kind + " opens vanilla's " + cls.getSimpleName() + ", got " + screenName(context));
		check(kind.equals(context.computeOnClient(c -> dev.caspel.nocten.fabric.ContainerSkin.openKind())), "the " + kind + " is skinned");
	}

	/**
	 * The work stations (ContainerSkin + StationSkin): anvil, enchanting table, smithing table, stonecutter, loom,
	 * cartography table, villager trades, beacon and crafter, each opened as vanilla opens it (a right click, or an
	 * interaction with a summoned villager), filled with real clicks, and captured with a button or tile hovered.
	 */
	private static void stations(ClientGameTestContext context, TestSingleplayerContext sp, net.minecraft.core.BlockPos f) {
		cmd(sp, "xp set @p 30 levels");
		String[] extra = {null, null, null, null, null, "enchanted_book[stored_enchantments={\"minecraft:sharpness\":3}]", "lapis_lazuli 12",
			"white_banner", "red_dye 4", null, "emerald 32", null, "paper 8", null, "netherite_upgrade_smithing_template", "netherite_ingot 2",
			"diamond_chestplate", "book 3"};
		for (int i = 0; i < extra.length; i++) if (extra[i] != null) cmd(sp, "item replace entity @p inventory." + i + " with minecraft:" + extra[i]);
		var anvil = f.offset(3, 0, 0);
		var enchant = f.offset(-3, 0, 0);
		var smith = f.offset(0, 0, 3);
		var stone = f.offset(0, 0, -3);
		var loom = f.offset(3, 0, 3);
		var carto = f.offset(-3, 0, 3);
		var crafter = f.offset(3, 0, -3);
		var beacon = f.offset(-3, 0, -3);
		cmd(sp, "setblock " + at(anvil) + " minecraft:anvil[facing=north]");
		cmd(sp, "setblock " + at(enchant) + " minecraft:enchanting_table");
		cmd(sp, "setblock " + at(smith) + " minecraft:smithing_table");
		cmd(sp, "setblock " + at(stone) + " minecraft:stonecutter[facing=north]");
		cmd(sp, "setblock " + at(loom) + " minecraft:loom[facing=north]");
		cmd(sp, "setblock " + at(carto) + " minecraft:cartography_table");
		cmd(sp, "fill " + at(beacon.offset(-1, -1, -1)) + " " + at(beacon.offset(1, -1, 1)) + " minecraft:iron_block"); // a one-level pyramid
		cmd(sp, "fill " + at(beacon.above()) + " " + at(beacon.above(60)) + " minecraft:air"); // the beam needs the sky
		cmd(sp, "setblock " + at(beacon) + " minecraft:beacon");
		cmd(sp, "setblock " + at(crafter) + " minecraft:crafter[orientation=north_up]");
		cmd(sp, "setblock " + at(crafter.east()) + " minecraft:redstone_block"); // powered before it holds anything: no craft fires
		context.waitTicks(10); // the crafter's craft runs a few ticks after the power comes on; fill it afterwards
		for (int i : new int[] {0, 1, 3, 4}) cmd(sp, "item replace block " + at(crafter) + " container." + i + " with minecraft:oak_planks");
		var vill = f.offset(1, 0, -1);
		cmd(sp, "summon minecraft:villager " + (vill.getX() + 0.5) + " " + vill.getY() + " " + (vill.getZ() + 0.5)
			+ " {NoAI:1b,Silent:1b,Invulnerable:1b,Rotation:[180f,0f],VillagerData:{type:\"minecraft:plains\",profession:\"minecraft:librarian\",level:2},Xp:30,"
			+ "Offers:{Recipes:["
			+ "{buy:{id:\"minecraft:emerald\",count:9},sell:{id:\"minecraft:bookshelf\",count:1},maxUses:12,xp:5},"
			+ "{buy:{id:\"minecraft:paper\",count:24},sell:{id:\"minecraft:emerald\",count:1},maxUses:16,xp:2},"
			+ "{buy:{id:\"minecraft:emerald\",count:12},buyB:{id:\"minecraft:book\",count:1},sell:{id:\"minecraft:enchanted_book\",count:1,components:{\"minecraft:stored_enchantments\":{\"minecraft:mending\":1}}},maxUses:12,xp:10,specialPrice:-4},"
			+ "{buy:{id:\"minecraft:emerald\",count:1},sell:{id:\"minecraft:lantern\",count:1},maxUses:12,uses:12,xp:1},"
			+ "{buy:{id:\"minecraft:book\",count:4},sell:{id:\"minecraft:emerald\",count:1},maxUses:12,xp:2},"
			+ "{buy:{id:\"minecraft:emerald\",count:5},sell:{id:\"minecraft:clock\",count:1},maxUses:12,xp:5},"
			+ "{buy:{id:\"minecraft:emerald\",count:4},sell:{id:\"minecraft:compass\",count:1},maxUses:12,xp:5},"
			+ "{buy:{id:\"minecraft:emerald\",count:20},sell:{id:\"minecraft:name_tag\",count:1},maxUses:12,xp:15}"
			+ "]}}");
		// an explored map for the cartography table: an empty map used in hand
		give(sp, 2, "minecraft:map");
		context.runOnClient(c -> c.player.getInventory().setSelectedSlot(2));
		context.waitTicks(3);
		context.runOnClient(c -> c.gameMode.useItem(c.player, net.minecraft.world.InteractionHand.MAIN_HAND));
		context.waitTicks(10);
		context.runOnClient(c -> c.player.getInventory().setSelectedSlot(4));
		context.waitTicks(80); // the beacon checks its pyramid every 80 ticks

		// ---- anvil: the axe and a book, the name field focused, the cost pill; every theme variant ----
		station(context, anvil, net.minecraft.client.gui.screens.inventory.AnvilScreen.class, "ANVIL");
		put(context, "iron_axe", 0);
		put(context, "enchanted_book", 1);
		context.waitTicks(4);
		check(!"empty".equals(menuItem(context, 2)), "the axe and the book make a result: " + menuItem(context, 2));
		guiPoint(context, imagePoint(context, 113, 55)); // over the arrow
		context.takeScreenshot("container-anvil");
		prof(context, p -> p.withTheme(dev.caspel.nocten.core.Themes.PAPER));
		context.waitTicks(3);
		context.takeScreenshot("container-anvil-paper");
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.highContrast(true));
		context.waitTicks(3);
		context.takeScreenshot("container-anvil-paper-high-contrast");
		prof(context, p -> p.withTheme(dev.caspel.nocten.core.Themes.LILAC_NIGHTS));
		context.waitTicks(3);
		context.takeScreenshot("container-anvil-high-contrast");
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.highContrast(false));
		context.waitTicks(2);

		// ---- enchanting table: the axe and lapis, three options, the second hovered ----
		station(context, enchant, net.minecraft.client.gui.screens.inventory.EnchantmentScreen.class, "ENCHANTING");
		put(context, "iron_axe", 0);
		put(context, "lapis_lazuli", 1);
		context.waitTicks(10);
		cmd(sp, "xp set @p 6 levels"); // some options affordable, others not
		context.waitTicks(6);
		guiPoint(context, new float[] {2, 2});
		context.takeScreenshot("container-enchanting-options");
		guiPoint(context, imagePoint(context, 114, 14 + 19 + 9));
		context.waitTicks(4);
		context.takeScreenshot("container-enchanting");
		prof(context, p -> p.withTheme(dev.caspel.nocten.core.Themes.EMBER));
		context.waitTicks(3);
		context.takeScreenshot("container-enchanting-ember");
		prof(context, p -> p.withTheme(dev.caspel.nocten.core.Themes.PAPER));
		context.waitTicks(3);
		context.takeScreenshot("container-enchanting-paper");
		prof(context, p -> p.withTheme(dev.caspel.nocten.core.Themes.LILAC_NIGHTS));
		cmd(sp, "xp set @p 30 levels");

		// ---- smithing table: a netherite upgrade with the armour stand preview ----
		station(context, smith, net.minecraft.client.gui.screens.inventory.SmithingScreen.class, "SMITHING");
		put(context, "netherite_upgrade_smithing_template", 0);
		put(context, "diamond_chestplate", 1);
		put(context, "netherite_ingot", 2);
		context.waitTicks(4);
		check("1 netherite_chestplate".equals(menuItem(context, 3)), "the upgrade is offered: " + menuItem(context, 3));
		guiPoint(context, new float[] {2, 2});
		prof(context, p -> p.withTheme(dev.caspel.nocten.core.Themes.TIDE));
		context.waitTicks(3);
		context.takeScreenshot("container-smithing");
		prof(context, p -> p.withTheme(dev.caspel.nocten.core.Themes.LILAC_NIGHTS));

		// ---- stonecutter: stone, a recipe chosen by a click, another hovered, the list scrollable ----
		station(context, stone, net.minecraft.client.gui.screens.inventory.StonecutterScreen.class, "STONECUTTER");
		put(context, "stone", 0);
		context.waitTicks(4);
		clickAt(context, imagePoint(context, 52 + 16 + 8, 24));
		check(!"empty".equals(menuItem(context, 1)), "clicking a recipe offers it: " + menuItem(context, 1));
		guiPoint(context, imagePoint(context, 52 + 48 + 8, 24));
		context.waitTicks(3);
		context.takeScreenshot("container-stonecutter");

		// ---- loom: banner and dye, a pattern chosen by a click, the preview ----
		station(context, loom, net.minecraft.client.gui.screens.inventory.LoomScreen.class, "LOOM");
		put(context, "white_banner", 0);
		put(context, "red_dye", 1);
		context.waitTicks(4);
		clickAt(context, imagePoint(context, 60 + 14 + 7, 13 + 7));
		check(!"empty".equals(menuItem(context, 3)), "clicking a pattern offers the banner: " + menuItem(context, 3));
		guiPoint(context, imagePoint(context, 60 + 28 + 7, 13 + 14 + 7));
		context.waitTicks(3);
		prof(context, p -> p.withTheme(dev.caspel.nocten.core.Themes.ORCHARD));
		context.waitTicks(3);
		context.takeScreenshot("container-loom");
		prof(context, p -> p.withTheme(dev.caspel.nocten.core.Themes.LILAC_NIGHTS));

		// ---- cartography table: the explored map and paper (zoom out) ----
		station(context, carto, net.minecraft.client.gui.screens.inventory.CartographyTableScreen.class, "CARTOGRAPHY");
		put(context, "filled_map", 0);
		put(context, "paper", 1);
		context.waitTicks(4);
		guiPoint(context, new float[] {2, 2});
		context.takeScreenshot("container-cartography");

		// ---- villager trades: a librarian with eight offers (scrolls), one discounted, one out of stock ----
		context.setScreen(() -> null);
		context.waitTicks(2);
		context.runOnClient(c -> {
			var v = c.level.getEntitiesOfClass(net.minecraft.world.entity.npc.villager.Villager.class, c.player.getBoundingBox().inflate(4)).stream().findFirst().orElse(null);
			if (v != null) c.gameMode.interact(c.player, v, new net.minecraft.world.phys.EntityHitResult(v), net.minecraft.world.InteractionHand.MAIN_HAND);
		});
		context.waitTicks(10);
		check(context.computeOnClient(c -> c.gui.screen() != null && c.gui.screen().getClass() == net.minecraft.client.gui.screens.inventory.MerchantScreen.class),
			"the villager opens vanilla's MerchantScreen, got " + screenName(context));
		check("MERCHANT".equals(context.computeOnClient(c -> dev.caspel.nocten.fabric.ContainerSkin.openKind())), "the trades are skinned");
		check(context.computeOnClient(c -> ((net.minecraft.world.inventory.MerchantMenu) c.player.containerMenu).getOffers().size()) == 8, "the villager has its eight offers");
		clickAt(context, imagePoint(context, 5 + 44, 18 + 10)); // the first trade: vanilla moves the emeralds in
		check("1 bookshelf".equals(menuItem(context, 2)), "choosing a trade fills the payment and offers the result: " + menuItem(context, 2));
		guiPoint(context, imagePoint(context, 5 + 58, 18 + 20 * 2 + 10)); // the third offer, between its items (no item tooltip)
		context.waitTicks(3);
		context.takeScreenshot("container-merchant");
		prof(context, p -> p.withTheme(dev.caspel.nocten.core.Themes.PAPER));
		context.waitTicks(3);
		context.takeScreenshot("container-merchant-paper");
		prof(context, p -> p.withTheme(dev.caspel.nocten.core.Themes.LILAC_NIGHTS));
		size(context, 854, 480, 2);
		context.waitTicks(3);
		context.takeScreenshot("container-merchant-854x480");
		size(context, 1920, 1080, 3);

		// ---- beacon: a one-level pyramid, an iron ingot paid, a primary power chosen ----
		station(context, beacon, net.minecraft.client.gui.screens.inventory.BeaconScreen.class, "BEACON");
		check(context.computeOnClient(c -> ((net.minecraft.world.inventory.BeaconMenu) c.player.containerMenu).getLevels()) >= 1, "the pyramid powers the beacon");
		put(context, "iron_ingot", 0);
		clickAt(context, imagePoint(context, 64, 33));
		guiPoint(context, imagePoint(context, 88, 33));
		context.waitTicks(3);
		context.takeScreenshot("container-beacon");

		// ---- crafter: powered, four planks, one slot switched off by a click ----
		station(context, crafter, net.minecraft.client.gui.screens.inventory.CrafterScreen.class, "CRAFTER");
		slotClick(context, 8, InputConstants.MOUSE_BUTTON_LEFT);
		check(context.computeOnClient(c -> ((net.minecraft.world.inventory.CrafterMenu) c.player.containerMenu).isSlotDisabled(8)), "a click switches the empty slot off");
		guiPoint(context, new float[] {2, 2});
		context.takeScreenshot("container-crafter");

		// ---- the small window: anvil ----
		size(context, 854, 480, 2);
		station(context, anvil, net.minecraft.client.gui.screens.inventory.AnvilScreen.class, "ANVIL");
		put(context, "iron_axe", 0);
		put(context, "enchanted_book", 1);
		context.waitTicks(4);
		guiPoint(context, new float[] {2, 2});
		context.takeScreenshot("container-anvil-854x480");
		size(context, 1920, 1080, 3);
		context.setScreen(() -> null);
		context.waitTicks(4);
	}

	private static void inventory(ClientGameTestContext context, TestSingleplayerContext sp) {
		cmd(sp, "gamemode survival @p");
		cmd(sp, "clear @p");
		give(sp, 0, "minecraft:iron_axe");
		give(sp, 1, "minecraft:bow");
		give(sp, 3, "minecraft:golden_apple 3");
		give(sp, 4, "minecraft:diamond_sword");
		give(sp, 5, "minecraft:potion[potion_contents={potion:\"minecraft:swiftness\"}]");
		give(sp, 6, "minecraft:bread 24");
		give(sp, 7, "minecraft:shield");
		give(sp, 8, "minecraft:torch 48");
		String[] storage = {"stone 64", "oak_planks 32", "oak_log 12", "dirt 64", "grass_block 6", "sand 16", null, null, null,
			"iron_ingot 18", "coal 44", "diamond 3", "emerald 5", "brick 1", null, null, null, null,
			"apple 7", "oxeye_daisy 8", null, null, null, null, null, null, null};
		for (int i = 0; i < storage.length; i++) if (storage[i] != null) cmd(sp, "item replace entity @p inventory." + i + " with minecraft:" + storage[i]);
		cmd(sp, "item replace entity @p inventory.24 with minecraft:potion[potion_contents={potion:\"minecraft:swiftness\"}]");
		cmd(sp, "item replace entity @p inventory.25 with minecraft:diamond_pickaxe[enchantments={\"minecraft:efficiency\":4,\"minecraft:unbreaking\":3}]");
		cmd(sp, "item replace entity @p armor.chest with minecraft:diamond_chestplate");
		cmd(sp, "item replace entity @p armor.legs with minecraft:diamond_leggings");
		cmd(sp, "item replace entity @p armor.feet with minecraft:diamond_boots");
		cmd(sp, "item replace entity @p weapon.offhand with minecraft:shield");
		cmd(sp, "effect clear @p");
		cmd(sp, "xp set @p 27 levels");
		context.runOnClient(c -> c.player.getInventory().setSelectedSlot(4));
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.inventorySkin(true));
		context.waitTicks(10);

		// E opens the Nocten skin of the vanilla inventory
		openInventory(context);
		check(screen(context, dev.caspel.nocten.fabric.NoctenInventoryScreen.class) != null, "E opens the Nocten inventory, got " + screenName(context));
		check(context.computeOnClient(c -> c.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen), "it is still a vanilla InventoryScreen");
		guiPoint(context, new float[] {2, 2});
		context.waitTicks(6);
		context.takeScreenshot("inventory");
		// the character: dragging in the portal turns it, a release settles it front, a double click does too
		float[] portal = context.computeOnClient(c -> ((dev.caspel.nocten.fabric.NoctenInventoryScreen) c.gui.screen()).controlPoint("portal"));
		guiPoint(context, portal);
		context.waitTicks(4);
		double rest = poseYaw(context);
		context.takeScreenshot("inventory-model-rest");
		context.getInput().holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(2);
		for (int i = 0; i < 6; i++) { context.getInput().moveCursor(14, 0); context.waitTicks(1); }
		check(context.computeOnClient(c -> ((dev.caspel.nocten.fabric.NoctenInventoryScreen) c.gui.screen()).poseDragging()), "pressing the portal starts a turn");
		double turned = poseYaw(context);
		check(Math.abs(turned - rest) > 40, "dragging the portal turns the character: " + rest + " -> " + turned);
		context.takeScreenshot("inventory-model-turned");
		context.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(90);
		check(Math.abs(poseYaw(context)) < 4, "after a release the character faces front again: " + poseYaw(context));
		check("empty".equals(carried(context)), "turning the character picks nothing up");
		context.takeScreenshot("inventory-model-settled");
		guiPoint(context, portal);
		// hover the pickaxe: inspected ring, connector and the Grenze tooltip with its lore
		guiPoint(context, invSlot(context, 9 + 25));
		context.waitTicks(4);
		check(context.computeOnClient(c -> ((dev.caspel.nocten.fabric.NoctenInventoryScreen) c.gui.screen()).hoveredIndex()) == 34, "hovering the pickaxe's well");
		context.takeScreenshot("inventory-tooltip");

		// pick up and place a stack
		invClick(context, 9, InputConstants.MOUSE_BUTTON_LEFT);
		check("64 stone".equals(carried(context)), "left click picks up the stone, carried " + carried(context));
		context.takeScreenshot("inventory-carry");
		invClick(context, 9 + 6, InputConstants.MOUSE_BUTTON_LEFT);
		check("64 stone".equals(invItem(context, 9 + 6)) && "empty".equals(invItem(context, 9)), "and places it in another well: " + invItem(context, 15));
		// right click takes half
		invClick(context, 9 + 3, InputConstants.MOUSE_BUTTON_RIGHT);
		check("32 dirt".equals(carried(context)) && "32 dirt".equals(invItem(context, 12)), "right click splits the dirt, carried " + carried(context));
		invClick(context, 9 + 7, InputConstants.MOUSE_BUTTON_LEFT);
		check("32 dirt".equals(invItem(context, 16)), "the half lands in an empty well");
		// drag-spread 32 planks over three empty wells: 10 each, 2 stay on the cursor
		invClick(context, 9 + 1, InputConstants.MOUSE_BUTTON_LEFT);
		check("32 oak_planks".equals(carried(context)), "planks picked up");
		guiPoint(context, invSlot(context, 9 + 8));
		context.getInput().holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(2);
		context.getInput().moveCursor(2, 1); // a real drag starts with a small move inside the first well
		context.waitTicks(1);
		guiPoint(context, invSlot(context, 9 + 14));
		guiPoint(context, invSlot(context, 9 + 15));
		context.waitTicks(2);
		context.takeScreenshot("inventory-drag");
		context.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(3);
		check("10 oak_planks".equals(invItem(context, 17)) && "10 oak_planks".equals(invItem(context, 23)) && "10 oak_planks".equals(invItem(context, 24)),
			"drag-spread puts 10 planks in each well: " + invItem(context, 17) + ", " + invItem(context, 23) + ", " + invItem(context, 24));
		check("2 oak_planks".equals(carried(context)), "and keeps the remainder on the cursor: " + carried(context));
		invClick(context, 9 + 1, InputConstants.MOUSE_BUTTON_LEFT);
		check("empty".equals(carried(context)), "the remainder goes back");
		// shift-click quick-moves storage to the hotbar's free slot
		context.getInput().holdShift();
		invClick(context, 9 + 9, InputConstants.MOUSE_BUTTON_LEFT);
		context.getInput().releaseShift();
		check("18 iron_ingot".equals(invItem(context, 2)) && "empty".equals(invItem(context, 18)), "shift-click moves the iron to the hotbar: " + invItem(context, 2) + ", carried " + carried(context) + ", storage " + invItem(context, 18));
		// number keys swap the hovered stack with a hotbar slot
		guiPoint(context, invSlot(context, 9 + 10));
		context.getInput().pressKey(o -> o.keyHotbarSlots[2]);
		context.waitTicks(3);
		check("44 coal".equals(invItem(context, 2)) && "18 iron_ingot".equals(invItem(context, 19)), "key 3 swaps coal and iron: " + invItem(context, 2));
		// F swaps the hovered stack into the offhand
		guiPoint(context, invSlot(context, 9 + 11));
		context.getInput().pressKey(o -> o.keySwapOffhand);
		context.waitTicks(3);
		check(context.computeOnClient(c -> c.player.getOffhandItem().is(net.minecraft.world.item.Items.DIAMOND)) && "1 shield".equals(invItem(context, 20)),
			"F swaps the diamonds and the shield: " + invItem(context, 20));
		guiPoint(context, invSlot(context, 9 + 11));
		context.getInput().pressKey(o -> o.keySwapOffhand);
		context.waitTicks(3);
		// shift-click equips armour into its slot
		cmd(sp, "item replace entity @p inventory.4 with minecraft:iron_helmet");
		context.waitTicks(3);
		context.getInput().holdShift();
		invClick(context, 9 + 4, InputConstants.MOUSE_BUTTON_LEFT);
		context.getInput().releaseShift();
		check(context.computeOnClient(c -> c.player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).is(net.minecraft.world.item.Items.IRON_HELMET)),
			"shift-click equips the helmet");
		// craft planks: one log into the 2x2 grid, take the result
		invClick(context, 9 + 2, InputConstants.MOUSE_BUTTON_LEFT);
		invClick(context, 1, InputConstants.MOUSE_BUTTON_RIGHT);
		invClick(context, 9 + 2, InputConstants.MOUSE_BUTTON_LEFT);
		check("11 oak_log".equals(invItem(context, 11)), "one log went into the grid: " + invItem(context, 11));
		context.takeScreenshot("inventory-crafting");
		invClick(context, 0, InputConstants.MOUSE_BUTTON_LEFT);
		check("4 oak_planks".equals(carried(context)), "the result gives 4 planks: " + carried(context));
		invClick(context, 9 + 22, InputConstants.MOUSE_BUTTON_LEFT);
		check("4 oak_planks".equals(invItem(context, 31)), "placed in storage");
		// a true outside drop throws the stack
		invClick(context, 9 + 13, InputConstants.MOUSE_BUTTON_LEFT);
		guiPoint(context, context.computeOnClient(c -> ((dev.caspel.nocten.fabric.NoctenInventoryScreen) c.gui.screen()).controlPoint("outside")));
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(3);
		check("empty".equals(carried(context)) && "empty".equals(invItem(context, 22)), "clicking outside the card drops the brick");
		// clicking between the card and the hotbar is inside: nothing drops
		invClick(context, 9 + 5, InputConstants.MOUSE_BUTTON_LEFT);
		float[] gap = context.computeOnClient(c -> {
			float[] a = ((dev.caspel.nocten.fabric.NoctenInventoryScreen) c.gui.screen()).slotPoint(36 + 4);
			return new float[] {a[0], a[1] - 20 * c.getWindow().getGuiScaledHeight() / 360f};
		});
		guiPoint(context, gap);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(3);
		check("16 sand".equals(carried(context)), "the thread band counts as inside, carried " + carried(context));
		invClick(context, 9 + 5, InputConstants.MOUSE_BUTTON_LEFT);
		// the hotbar row takes clicks on the arc
		invClick(context, 36 + 8, InputConstants.MOUSE_BUTTON_LEFT);
		check("48 torch".equals(carried(context)), "the hotbar arc picks up the torches");
		invClick(context, 36 + 8, InputConstants.MOUSE_BUTTON_LEFT);
		// the recipe book opens and closes from Recipes
		guiPoint(context, context.computeOnClient(c -> ((dev.caspel.nocten.fabric.NoctenInventoryScreen) c.gui.screen()).controlPoint("recipes")));
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(6);
		check(context.computeOnClient(c -> ((dev.caspel.nocten.fabric.NoctenInventoryScreen) c.gui.screen()).bookOpen()), "Recipes opens the recipe book");
		guiPoint(context, invSlot(context, 9 + 25));
		context.takeScreenshot("inventory-recipe-book");
		guiPoint(context, invSlot(context, 36 + 1));
		context.takeScreenshot("inventory-recipe-book-hotbar-tooltip");
		invClick(context, 9 + 10, InputConstants.MOUSE_BUTTON_LEFT); // slots still work beside the book
		check("18 iron_ingot".equals(carried(context)), "a slot beside the open book still picks up, carried " + carried(context));
		invClick(context, 9 + 10, InputConstants.MOUSE_BUTTON_LEFT);
		guiPoint(context, context.computeOnClient(c -> ((dev.caspel.nocten.fabric.NoctenInventoryScreen) c.gui.screen()).controlPoint("recipes")));
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(4);
		check(!context.computeOnClient(c -> ((dev.caspel.nocten.fabric.NoctenInventoryScreen) c.gui.screen()).bookOpen()), "and Recipes closes it");
		// keyboard: Tab reaches the slots, arrows move, Enter picks up
		context.getInput().pressKey(InputConstants.KEY_TAB);
		context.getInput().pressKey(InputConstants.KEY_TAB);
		context.getInput().pressKey(InputConstants.KEY_TAB);
		context.getInput().pressKey(InputConstants.KEY_TAB); // equipment, crafting, Recipes, storage
		context.waitTicks(3);
		int f = context.computeOnClient(c -> ((dev.caspel.nocten.fabric.NoctenInventoryScreen) c.gui.screen()).focusedTarget());
		check(f == 9, "four Tabs reach the first storage well, got " + f);
		context.getInput().pressKey(InputConstants.KEY_RIGHT);
		context.waitTicks(2);
		check(context.computeOnClient(c -> ((dev.caspel.nocten.fabric.NoctenInventoryScreen) c.gui.screen()).focusedTarget()) == 10, "Right moves to the next well");
		context.takeScreenshot("inventory-keyboard-focus");
		context.getInput().pressKey(InputConstants.KEY_RETURN);
		context.waitTicks(3);
		check(!"empty".equals(carried(context)), "Enter picks up the focused stack: " + carried(context));
		context.getInput().pressKey(InputConstants.KEY_RETURN);
		context.waitTicks(3);
		check("empty".equals(carried(context)), "and Enter puts it back: carried " + carried(context) + ", slot " + invItem(context, 10) + ", focus "
			+ context.computeOnClient(c -> ((dev.caspel.nocten.fabric.NoctenInventoryScreen) c.gui.screen()).focusedTarget()));
		inventoryExtras(context);
		inventoryEffectsAndCreativeExtras(context, sp);
		// themes and access
		guiPoint(context, invSlot(context, 9 + 25));
		var theme = context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.settings().active().theme());
		for (var t : dev.caspel.nocten.core.Themes.values()) {
			prof(context, p -> p.withTheme(t));
			context.waitTicks(4);
			context.takeScreenshot("inventory-theme-" + t.name().toLowerCase(java.util.Locale.ROOT));
		}
		prof(context, p -> p.withTheme(theme));
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.highContrast(true));
		context.waitTicks(3);
		context.takeScreenshot("inventory-high-contrast");
		prof(context, p -> p.withTheme(dev.caspel.nocten.core.Themes.PAPER));
		context.waitTicks(3);
		context.takeScreenshot("inventory-paper-high-contrast");
		prof(context, p -> p.withTheme(theme));
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.highContrast(false));
		prof(context, p -> p.withReducedMotion(true));
		openInventory(context);
		context.takeScreenshot("inventory-reduced-motion-first-frames");
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.highContrast(true));
		context.waitTicks(2);
		context.takeScreenshot("inventory-reduced-motion-high-contrast");
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.highContrast(false));
		prof(context, p -> p.withReducedMotion(false));
		// window sizes and GUI scales
		int[][] sizes = {{1280, 720, 2}, {1920, 1080, 2}, {1920, 1080, 3}, {1920, 1080, 4}, {3440, 1440, 3}, {854, 480, 2}, {2560, 1440, 4}};
		for (int[] r : sizes) {
			size(context, r[0], r[1], r[2]);
			openInventory(context);
			guiPoint(context, invSlot(context, 9 + 25));
			context.waitTicks(3);
			check(screen(context, dev.caspel.nocten.fabric.NoctenInventoryScreen.class) != null, "the inventory opens at " + r[0] + "x" + r[1]);
			check(context.computeOnClient(c -> ((dev.caspel.nocten.fabric.NoctenInventoryScreen) c.gui.screen()).hoveredIndex()) == 34,
				"the pointer lands on the pickaxe at " + r[0] + "x" + r[1] + " scale " + r[2]);
			context.takeScreenshot("inventory-" + r[0] + "x" + r[1] + "-s" + r[2]);
		}
		size(context, 1920, 1080, 3);
		// spacing presets widen the grid with the HUD
		for (var sv : dev.caspel.nocten.core.HotbarLayout.Spacing.values()) {
			prof(context, p -> p.withFeatures(p.features().withSpacing(sv)));
			openInventory(context);
			guiPoint(context, invSlot(context, 9 + 25));
			context.takeScreenshot("inventory-spacing-" + sv.name().toLowerCase(java.util.Locale.ROOT));
		}
		prof(context, p -> p.withFeatures(p.features().withSpacing(dev.caspel.nocten.core.HotbarLayout.Spacing.DEFAULT)));

		// the creative inventory
		cmd(sp, "gamemode creative @p");
		context.waitTicks(5);
		openInventory(context);
		check(screen(context, dev.caspel.nocten.fabric.NoctenCreativeScreen.class) != null, "E in creative opens the Nocten creative inventory, got " + screenName(context));
		guiPoint(context, new float[] {2, 2});
		context.waitTicks(4);
		context.takeScreenshot("inventory-creative");
		guiPoint(context, context.computeOnClient(c -> ((dev.caspel.nocten.fabric.NoctenCreativeScreen) c.gui.screen()).controlPoint("tab1")));
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(4);
		String tabName = context.computeOnClient(c -> String.valueOf(((dev.caspel.nocten.fabric.InventoryAccess.Creative) c.gui.screen()).nocten$selectedTab().getDisplayName().getString()));
		context.takeScreenshot("inventory-creative-tab");
		// take an item from the catalogue into hotbar slot 3
		invClick(context, 0, InputConstants.MOUSE_BUTTON_LEFT);
		String took = carried(context);
		check(!"empty".equals(took), "a catalogue item picks up on " + tabName);
		invClick(context, 45 + 2, InputConstants.MOUSE_BUTTON_LEFT);
		check(!"empty".equals(invItem(context, 2)) && took.endsWith(invItem(context, 2).substring(invItem(context, 2).indexOf(' '))), "and lands in hotbar slot 3: " + invItem(context, 2));
		// search: the field enters the native search
		guiPoint(context, context.computeOnClient(c -> ((dev.caspel.nocten.fabric.NoctenCreativeScreen) c.gui.screen()).controlPoint("search")));
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(3);
		context.getInput().typeChars("diamond");
		context.waitTicks(4);
		check(context.computeOnClient(c -> ((dev.caspel.nocten.fabric.InventoryAccess.Creative) c.gui.screen()).nocten$selectedTab().getType() == net.minecraft.world.item.CreativeModeTab.Type.SEARCH),
			"the search field selects the native search tab");
		check(context.computeOnClient(c -> ((dev.caspel.nocten.fabric.InventoryAccess.Creative) c.gui.screen()).nocten$searchBox().getValue()).equals("diamond"), "typing goes to the native search box");
		context.runOnClient(c -> c.gui.toastManager().clear());
		context.takeScreenshot("inventory-creative-search");
		// the Inventory button shows the player tab with the destroy slot
		guiPoint(context, context.computeOnClient(c -> ((dev.caspel.nocten.fabric.NoctenCreativeScreen) c.gui.screen()).controlPoint("inventory")));
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(4);
		check(context.computeOnClient(c -> ((dev.caspel.nocten.fabric.InventoryAccess.Creative) c.gui.screen()).nocten$selectedTab().getType() == net.minecraft.world.item.CreativeModeTab.Type.INVENTORY),
			"Inventory opens the creative player tab");
		context.runOnClient(c -> c.gui.toastManager().clear());
		context.takeScreenshot("inventory-creative-player");
		guiPoint(context, context.computeOnClient(c -> ((dev.caspel.nocten.fabric.NoctenCreativeScreen) c.gui.screen()).controlPoint("back")));
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(4);
		check(context.computeOnClient(c -> ((dev.caspel.nocten.fabric.InventoryAccess.Creative) c.gui.screen()).nocten$selectedTab().getType() == net.minecraft.world.item.CreativeModeTab.Type.CATEGORY),
			"Back to blocks returns to a category");
		context.setScreen(() -> null);
		cmd(sp, "gamemode survival @p");
		context.waitTicks(5);

		// the setting off gives the vanilla screen
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.inventorySkin(false));
		openInventory(context);
		check(context.computeOnClient(c -> c.gui.screen() != null && c.gui.screen().getClass() == net.minecraft.client.gui.screens.inventory.InventoryScreen.class),
			"with Nocten inventory off, E opens the vanilla screen, got " + screenName(context));
		context.takeScreenshot("inventory-setting-off");
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.inventorySkin(true));
		context.setScreen(() -> null);
		context.waitTicks(3);
	}

	/** Double-click gather, Q drop, creative middle-click clone and the creative destroy slot, through the Nocten skin. */
	/** Slots and widgets of other mods on the Nocten inventory, then the close fade. Client-side only: nothing is clicked on the fake slots. */
	private static void inventoryExtras(ClientGameTestContext context) {
		int[] pressed = {0};
		java.util.List<net.minecraft.world.inventory.Slot> added = new java.util.ArrayList<>();
		context.runOnClient(c -> {
			var menu = c.player.inventoryMenu;
			var box = new net.minecraft.world.SimpleContainer(3);
			box.setItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ENDER_PEARL, 3));
			box.setItem(1, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COMPASS));
			try {
				var add = net.minecraft.world.inventory.AbstractContainerMenu.class.getDeclaredMethod("addSlot", net.minecraft.world.inventory.Slot.class);
				add.setAccessible(true);
				var ctor = net.minecraft.world.inventory.Slot.class.getConstructors()[0];
				for (int i = 0; i < 3; i++) {
					Object[] a = ctor.getParameterCount() == 5 ? new Object[] {box, i, 0, 0, java.util.Arrays.stream(ctor.getParameterTypes()[4].getEnumConstants()).filter(e -> e.toString().equals("CONTAINER")).findFirst().orElseThrow()} : new Object[] {box, i, 0, 0};
					added.add((net.minecraft.world.inventory.Slot) add.invoke(menu, ctor.newInstance(a)));
				}
				var screen = c.gui.screen();
				var addW = net.minecraft.client.gui.screens.Screen.class.getDeclaredMethod("addRenderableWidget", net.minecraft.client.gui.components.events.GuiEventListener.class);
				addW.setAccessible(true);
				// a widget of another mod: a class outside net.minecraft
				addW.invoke(screen, net.minecraft.client.gui.components.Button.builder(net.minecraft.network.chat.Component.literal("Mod button"), b -> pressed[0]++)
					.bounds(40, 28, 90, 20).build());
			} catch (ReflectiveOperationException e) { throw new AssertionError(e); }
		});
		context.waitTicks(4);
		int first = context.computeOnClient(c -> c.player.inventoryMenu.slots.indexOf(added.get(0)));
		check(invSlot(context, first) != null, "a slot added by another mod is placed on the Nocten inventory");
		guiPoint(context, invSlot(context, first));
		check(context.computeOnClient(c -> ((dev.caspel.nocten.fabric.NoctenInventoryScreen) c.gui.screen()).hoveredIndex()) == first, "and hovering it finds it");
		context.takeScreenshot("inventory-extra-slots");
		guiPoint(context, new float[] {85, 38});
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(3);
		check(pressed[0] == 1, "a widget of another mod on the screen is still clickable, pressed " + pressed[0]);
		context.takeScreenshot("inventory-mod-widget");
		context.runOnClient(c -> c.player.inventoryMenu.slots.removeAll(added));
		// the close fade: still open half way, closed after, immediate with Reduced motion
		freeze(context);
		context.getInput().pressKey(o -> o.keyInventory);
		context.waitTicks(2);
		check(screen(context, dev.caspel.nocten.fabric.NoctenInventoryScreen.class) != null, "the screen is still open while it fades");
		context.runOnClient(c -> dev.caspel.nocten.fabric.Fx.advance(40));
		context.waitTicks(2);
		context.takeScreenshot("inventory-closing");
		check(screen(context, dev.caspel.nocten.fabric.NoctenInventoryScreen.class) != null, "still fading at 40 ms");
		context.runOnClient(c -> dev.caspel.nocten.fabric.Fx.advance(80));
		context.waitTicks(4);
		check(context.computeOnClient(c -> c.gui.screen() == null), "closed after the fade, got " + screenName(context));
		context.runOnClient(c -> dev.caspel.nocten.fabric.Fx.release());
		prof(context, p -> p.withReducedMotion(true));
		openInventory(context);
		context.getInput().pressKey(o -> o.keyInventory);
		context.waitTicks(3);
		check(context.computeOnClient(c -> c.gui.screen() == null), "with Reduced motion it closes at once, got " + screenName(context));
		prof(context, p -> p.withReducedMotion(false));
		openInventory(context);
	}

	/** Status effects as Nocten pills (survival and creative), then another mod's slots and widget on the creative player tab. */
	private static void inventoryEffectsAndCreativeExtras(ClientGameTestContext context, TestSingleplayerContext sp) {
		cmd(sp, "effect give @p minecraft:speed 120 1 true");
		cmd(sp, "effect give @p minecraft:strength 90 0 true");
		cmd(sp, "effect give @p minecraft:poison 8 0 true");
		openInventory(context);
		context.waitTicks(4);
		check(screen(context, dev.caspel.nocten.fabric.NoctenInventoryScreen.class) != null, "the inventory opens with effects, got " + screenName(context));
		guiPoint(context, new float[] {2, 2});
		context.takeScreenshot("inventory-effects");
		context.setScreen(() -> null);
		java.util.List<net.minecraft.world.inventory.Slot> added = new java.util.ArrayList<>();
		int[] pressed = {0};
		context.runOnClient(c -> {
			var menu = c.player.inventoryMenu;
			var box = new net.minecraft.world.SimpleContainer(3);
			box.setItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ENDER_PEARL, 3));
			box.setItem(1, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COMPASS));
			try {
				var add = net.minecraft.world.inventory.AbstractContainerMenu.class.getDeclaredMethod("addSlot", net.minecraft.world.inventory.Slot.class);
				add.setAccessible(true);
				var ctor = net.minecraft.world.inventory.Slot.class.getConstructors()[0];
				for (int i = 0; i < 3; i++) {
					Object[] a = ctor.getParameterCount() == 5 ? new Object[] {box, i, 0, 0, java.util.Arrays.stream(ctor.getParameterTypes()[4].getEnumConstants()).filter(e -> e.toString().equals("CONTAINER")).findFirst().orElseThrow()} : new Object[] {box, i, 0, 0};
					added.add((net.minecraft.world.inventory.Slot) add.invoke(menu, ctor.newInstance(a)));
				}
			} catch (ReflectiveOperationException e) { throw new AssertionError(e); }
		});
		cmd(sp, "gamemode creative @p");
		context.waitTicks(5);
		openInventory(context);
		check(screen(context, dev.caspel.nocten.fabric.NoctenCreativeScreen.class) != null, "E in creative opens the Nocten creative inventory, got " + screenName(context));
		guiPoint(context, context.computeOnClient(c -> ((dev.caspel.nocten.fabric.NoctenCreativeScreen) c.gui.screen()).controlPoint("inventory")));
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(4);
		context.runOnClient(c -> {
			try {
				var addW = net.minecraft.client.gui.screens.Screen.class.getDeclaredMethod("addRenderableWidget", net.minecraft.client.gui.components.events.GuiEventListener.class);
				addW.setAccessible(true);
				addW.invoke(c.gui.screen(), net.minecraft.client.gui.components.Button.builder(net.minecraft.network.chat.Component.literal("Mod button"), b -> pressed[0]++)
					.bounds(40, 28, 90, 20).build());
			} catch (ReflectiveOperationException e) { throw new AssertionError(e); }
		});
		context.waitTicks(3);
		int first = context.computeOnClient(c -> {
			var slots = ((net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) c.gui.screen()).getMenu().slots;
			for (int i = 0; i < slots.size(); i++) if (slots.get(i).getContainerSlot() == 46) return i; // the wrapper keeps the player menu's index
			return -1;
		});
		check(first >= 0 && invSlot(context, first) != null, "a slot added by another mod is placed on the creative player tab, index " + first);
		guiPoint(context, invSlot(context, first));
		check(context.computeOnClient(c -> ((dev.caspel.nocten.fabric.NoctenCreativeScreen) c.gui.screen()).hoveredIndex()) == first, "and hovering it finds it in creative");
		context.takeScreenshot("inventory-creative-extras");
		guiPoint(context, new float[] {85, 38});
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(3);
		check(pressed[0] == 1, "a widget of another mod is clickable on the creative inventory, pressed " + pressed[0]);
		// the creative screen keeps its selected tab between openings (26.3): go back to the blocks so later steps find the catalogue
		float[] back = context.computeOnClient(c -> ((dev.caspel.nocten.fabric.NoctenCreativeScreen) c.gui.screen()).controlPoint("back"));
		if (back != null) {
			guiPoint(context, back);
			context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
			context.waitTicks(4);
		}
		context.setScreen(() -> null);
		context.runOnClient(c -> c.player.inventoryMenu.slots.removeAll(added));
		cmd(sp, "gamemode survival @p");
		cmd(sp, "effect clear @p");
		context.waitTicks(5);
		openInventory(context);
	}

	private static void inventoryInput(ClientGameTestContext context, TestSingleplayerContext sp) {
		cmd(sp, "gamemode survival @p");
		cmd(sp, "clear @p");
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.inventorySkin(true));
		context.waitTicks(5);
		cmd(sp, "item replace entity @p inventory.0 with minecraft:stone 10");
		cmd(sp, "item replace entity @p inventory.1 with minecraft:stone 20");
		cmd(sp, "item replace entity @p inventory.2 with minecraft:stone 30");
		cmd(sp, "item replace entity @p inventory.3 with minecraft:bread 5");
		context.waitTicks(3);
		openInventory(context);
		// double click: pick the first pile up, then a quick second click on the same well gathers the other piles
		invClick(context, 9, InputConstants.MOUSE_BUTTON_LEFT);
		check("10 stone".equals(carried(context)), "the first pile is picked up: " + carried(context));
		guiPoint(context, invSlot(context, 9));
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(4);
		String gathered = carried(context);
		context.takeScreenshot("inventory-double-click");
		check("60 stone".equals(gathered) && "empty".equals(invItem(context, 10)) && "empty".equals(invItem(context, 11)),
			"a double click gathers every stone pile on the cursor: carried " + gathered + ", wells " + invItem(context, 10) + " / " + invItem(context, 11));
		invClick(context, 9, InputConstants.MOUSE_BUTTON_LEFT); // put it down again
		// Q drops one, Ctrl+Q the whole stack, from the hovered well
		guiPoint(context, invSlot(context, 12));
		context.getInput().pressKey(InputConstants.KEY_Q);
		context.waitTicks(3);
		check("4 bread".equals(invItem(context, 12)), "Q drops one item from the hovered well: " + invItem(context, 12));
		// Ctrl+Q drops the whole stack. The harness's held Control does not reach vanilla's drop handler, so send the event itself (SDL modifier bits: left Control is 64)
		context.runOnClient(c -> c.gui.screen().keyPressed(keyEvent(InputConstants.KEY_Q, 64)));
		context.waitTicks(3);
		check("empty".equals(invItem(context, 12)), "Ctrl+Q drops the whole stack: " + invItem(context, 12));
		context.setScreen(() -> null);

		// creative: the middle click clones a catalogue stack, the destroy slot deletes the carried one
		cmd(sp, "gamemode creative @p");
		context.waitTicks(5);
		openInventory(context);
		check(screen(context, dev.caspel.nocten.fabric.NoctenCreativeScreen.class) != null, "the creative skin opens, got " + screenName(context));
		guiPoint(context, invSlot(context, 0));
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_MIDDLE);
		context.waitTicks(3);
		String cloned = carried(context);
		check(!"empty".equals(cloned) && Integer.parseInt(cloned.split(" ")[0]) > 1, "a middle click clones a full stack onto the cursor: " + cloned);
		guiPoint(context, context.computeOnClient(c -> ((dev.caspel.nocten.fabric.NoctenCreativeScreen) c.gui.screen()).controlPoint("inventory")));
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(4);
		float[] bin = context.computeOnClient(c -> ((dev.caspel.nocten.fabric.NoctenCreativeScreen) c.gui.screen()).destroyPoint());
		check(bin != null, "the player tab shows the destroy slot");
		guiPoint(context, bin);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(3);
		check("empty".equals(carried(context)), "clicking the destroy slot deletes the carried stack: " + carried(context));
		context.takeScreenshot("inventory-creative-delete");
		context.setScreen(() -> null);
		cmd(sp, "gamemode survival @p");
		context.waitTicks(5);
	}

	private static void minimap(ClientGameTestContext context, TestSingleplayerContext sp) {
		context.setScreen(() -> null);
		size(context, 1920, 1080, 3);
		cmd(sp, "gamemode creative @p");
		cmd(sp, "time set 6000");
		cmd(sp, "weather clear");
		cmd(sp, "effect clear @p");
		cmd(sp, "gamerule keep_inventory true");
		cmd(sp, "gamerule send_command_feedback false");
		context.runOnClient(c -> dev.caspel.nocten.fabric.Waypoints.clearWorldForTest());
		context.runOnClient(c -> dev.caspel.nocten.fabric.HudSignals.deathMarker().clear());
		prof(context, p -> p.withFeatures(p.features().withMap(dev.caspel.nocten.core.MapOptions.DEFAULT)));
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.settings().active().features().map().shown()), "the minimap is on by default");
		var start = context.computeOnClient(c -> c.player.blockPosition());
		int x = start.getX() - 200, z = start.getZ() + 40, g = start.getY() - 1;
		cmd(sp, String.format("tp @p %d.5 %d %d.5 0 30", x, g + 12, z)); // the chunks must be loaded before /fill can build there
		context.waitTicks(30);
		sp.getConnection().waitForChunksRender();
		int top = landscape(sp, x, z, g);
		cmd(sp, String.format("tp @p %d.5 %d %d.5 0 30", x, top + 1, z));
		context.waitTicks(20);
		sp.getConnection().waitForChunksRender();
		context.runOnClient(c -> dev.caspel.nocten.fabric.Waypoints.mapStats());
		mapWait(context, x, z, "after building the landscape");
		context.waitTicks(40);
		System.out.println("[nocten-test] minimap " + context.computeOnClient(c -> dev.caspel.nocten.fabric.Waypoints.mapStats()));
		check(!context.computeOnClient(c -> dev.caspel.nocten.fabric.Waypoints.mapFallback()), "the minimap texture works (no fallback grid)");
		context.runOnClient(c -> c.player.getInventory().setSelectedSlot(8));
		shot(context, "default");
		mapLook(sp, context, 90, 30);
		shot(context, "turned-west");
		// zoom: the key, bound for the test (unbound by default)
		context.runOnClient(c -> { dev.caspel.nocten.fabric.NoctenClient.mapZoom.setKey(InputConstants.getKey("key.keyboard.z")); net.minecraft.client.KeyMapping.resetMapping(); });
		mapLook(sp, context, 0, 30);
		context.getInput().pressKey(dev.caspel.nocten.fabric.NoctenClient.mapZoom);
		context.waitTicks(6);
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.settings().active().features().map().zoom()) == 4, "the zoom key steps 2x to 4x");
		shot(context, "zoom-4x");
		context.getInput().pressKey(dev.caspel.nocten.fabric.NoctenClient.mapZoom);
		context.waitTicks(40); // past the zoom label
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.settings().active().features().map().zoom()) == 1, "then 1x");
		shot(context, "zoom-1x");
		context.getInput().pressKey(dev.caspel.nocten.fabric.NoctenClient.mapZoom);
		context.waitTicks(40);
		mapOpt(context, m -> m.withNorthUp(true));
		mapLook(sp, context, 135, 30);
		shot(context, "north-up");
		mapOpt(context, m -> m.withSquare(true));
		shot(context, "square-north-up");
		mapOpt(context, m -> m.withNorthUp(false));
		shot(context, "square");
		mapOpt(context, m -> m.withSquare(false));

		// waypoints by real key input: B opens the prompt with "Waypoint N" selected; typing replaces it; Tab changes the colour
		mapLook(sp, context, 0, 30);
		context.getInput().pressKey(dev.caspel.nocten.fabric.NoctenClient.addWaypoint);
		context.waitTicks(4);
		check(screen(context, dev.caspel.nocten.fabric.WaypointPrompt.class) != null, "B opens the waypoint prompt, got " + screenName(context));
		check(context.computeOnClient(c -> ((dev.caspel.nocten.fabric.WaypointPrompt) c.gui.screen()).name()).equals("Waypoint 1"), "the suggested name");
		shot(context, "prompt-suggested");
		context.getInput().typeChars("Home");
		context.getInput().pressKey(InputConstants.KEY_TAB);
		context.getInput().pressKey(InputConstants.KEY_TAB);
		context.waitTicks(3);
		shot(context, "prompt-typed");
		context.getInput().pressKey(InputConstants.KEY_RETURN);
		context.waitTicks(3);
		check(screen(context, dev.caspel.nocten.fabric.WaypointPrompt.class) == null, "Enter saves and closes the prompt");
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.Waypoints.count()) == 1, "one waypoint saved");
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.Waypoints.last().name()).equals("Home"), "named Home");
		// Esc cancels
		context.getInput().pressKey(dev.caspel.nocten.fabric.NoctenClient.addWaypoint);
		context.waitTicks(3);
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(3);
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.Waypoints.count()) == 1, "Esc cancels");
		// one by the lake shore, one at the top of the hill, and a far tower
		cmd(sp, String.format("tp @p %d.5 %d %d.5 0 30", x + 16, top + 1, z + 1));
		context.waitTicks(5);
		context.getInput().pressKey(dev.caspel.nocten.fabric.NoctenClient.addWaypoint);
		context.waitTicks(3);
		context.getInput().typeChars("Lake");
		context.getInput().pressKey(InputConstants.KEY_DOWN);
		context.getInput().pressKey(InputConstants.KEY_RETURN);
		context.waitTicks(3);
		cmd(sp, String.format("tp @p %d.5 %d %d.5 0 30", x - 18, top + 9, z + 16));
		context.waitTicks(5);
		context.getInput().pressKey(dev.caspel.nocten.fabric.NoctenClient.addWaypoint);
		context.waitTicks(3);
		context.getInput().typeChars("Hilltop");
		context.getInput().pressKey(InputConstants.KEY_TAB);
		context.getInput().pressKey(InputConstants.KEY_RETURN);
		context.waitTicks(3);
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.Waypoints.count()) == 3, "three waypoints");
		context.runOnClient(c -> dev.caspel.nocten.fabric.Waypoints.addForTest("Far tower", x + 260, top + 20, z - 340, "minecraft:overworld", 5));
		// back near the start: the lake and the hill on the map, the tower held on the ring with its tick
		cmd(sp, String.format("tp @p %d.5 %d %d.5 200 20", x + 2, top + 1, z + 6));
		context.waitTicks(10);
		shot(context, "waypoints");
		mapLook(sp, context, 155, 8);
		shot(context, "far-clamped");
		// in the world: facing the lake and the hill from across the plateau
		cmd(sp, String.format("tp @p %d.5 %d %d.5 facing %d %d %d", x + 4, top + 1, z - 14, x + 4, top + 2, z + 14));
		context.waitTicks(8);
		shot(context, "world-markers");
		mapOpt(context, m -> m.withWorldMarkers(false));
		shot(context, "world-markers-off");
		mapOpt(context, m -> m.withWorldMarkers(true));
		// radar: off by default; on, a creeper, a spider, a pig and a cow nearby
		cmd(sp, "difficulty easy");
		cmd(sp, String.format("summon creeper %d %d %d {NoAI:1b,PersistenceRequired:1b}", x + 10, top + 1, z - 6));
		cmd(sp, String.format("summon spider %d %d %d {NoAI:1b,PersistenceRequired:1b}", x - 6, top + 1, z - 2));
		cmd(sp, String.format("summon pig %d %d %d {NoAI:1b}", x + 3, top + 1, z - 20));
		cmd(sp, String.format("summon cow %d %d %d {NoAI:1b}", x - 9, top + 1, z - 16));
		context.waitTicks(10);
		shot(context, "radar-off");
		mapOpt(context, m -> m.withRadar(true));
		shot(context, "radar-on");
		mapOpt(context, m -> m.withRadar(false));
		cmd(sp, "kill @e[type=!player]");
		cmd(sp, "difficulty peaceful");
		// accessibility
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.highContrast(true));
		shot(context, "high-contrast");
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.highContrast(false));
		prof(context, p -> p.withReducedMotion(true));
		shot(context, "reduced-motion");
		prof(context, p -> p.withReducedMotion(false));
		// the list, from the Hub: rename, recolour, hide, delete with Undo
		context.setScreen(() -> new dev.caspel.nocten.fabric.HubScreen(null));
		context.waitTicks(6);
		check(context.computeOnClient(c -> ((dev.caspel.nocten.fabric.HubScreen) c.gui.screen()).labels().contains("Waypoints")), "the Hub has Waypoints");
		click(context, context.computeOnClient(c -> ((dev.caspel.nocten.fabric.HubScreen) c.gui.screen()).point("Waypoints")));
		context.waitTicks(6);
		check(screen(context, dev.caspel.nocten.fabric.WaypointsScreen.class) != null, "Waypoints opens from the Hub, got " + screenName(context));
		shot(context, "list");
		context.getInput().pressKey(InputConstants.KEY_DOWN);
		context.getInput().pressKey(InputConstants.KEY_R);
		context.waitTicks(2);
		check(context.computeOnClient(c -> ((dev.caspel.nocten.fabric.WaypointsScreen) c.gui.screen()).renaming()), "R renames");
		context.getInput().typeChars("Blue lake"); // the name starts selected: typing replaces it
		shot(context, "list-rename");
		context.getInput().pressKey(InputConstants.KEY_RETURN);
		context.getInput().pressKey(InputConstants.KEY_RIGHT);
		context.getInput().pressKey(InputConstants.KEY_DOWN);
		context.getInput().pressKey(InputConstants.KEY_RETURN); // hide Hilltop
		context.waitTicks(3);
		shot(context, "list-edited");
		context.getInput().pressKey(InputConstants.KEY_UP);
		context.getInput().pressKey(InputConstants.KEY_UP);
		context.getInput().pressKey(InputConstants.KEY_DELETE);
		context.waitTicks(4);
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.Waypoints.count()) == 3, "Delete removes one");
		shot(context, "list-deleted");
		ctrl(context, InputConstants.KEY_Z);
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.Waypoints.count()) == 4, "Ctrl+Z brings it back");
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(4);
		context.setScreen(() -> null);
		// the automatic Death waypoint: die, respawn, and the spot is on the map and stored
		cmd(sp, "gamemode survival @p");
		cmd(sp, "gamerule immediate_respawn true");
		cmd(sp, String.format("tp @p %d.5 %d %d.5 0 30", x - 6, top + 1, z + 4));
		context.waitTicks(5);
		cmd(sp, "kill @p");
		until(context, c -> dev.caspel.nocten.fabric.HudSignals.deathMarker().waiting() || (c.player != null && c.player.isDeadOrDying()), 60, "the death");
		for (int i = 0; i < 100 && context.computeOnClient(c -> c.player == null || c.player.isDeadOrDying() || c.gui.screen() != null); i++) {
			context.runOnClient(c -> { if (c.player != null && c.player.isDeadOrDying()) c.player.respawn(); });
			if (context.computeOnClient(c -> c.gui.screen() != null)) context.setScreen(() -> null);
			context.waitTicks(5);
		}
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.Waypoints.deathStored()), "a Death waypoint was stored");
		cmd(sp, "gamerule immediate_respawn false");
		cmd(sp, "gamemode creative @p");
		cmd(sp, String.format("tp @p %d.5 %d %d.5 180 30", x + 2, top + 1, z + 14));
		context.waitTicks(200); // Shift back to Exploration after the death
		shot(context, "death");
		// sizes
		size(context, 1280, 720, 2);
		shot(context, "1280x720");
		size(context, 3440, 1440, 3);
		shot(context, "3440x1440");
		size(context, 1920, 1080, 3);
		// the Nether: read from just above the player's feet, not from the roof; the Overworld position under the map
		cmd(sp, "effect give @p minecraft:fire_resistance 120 0 true");
		cmd(sp, "effect give @p minecraft:slow_falling 30 0 true");
		cmd(sp, "execute in minecraft:the_nether run tp @p 0.5 64 0.5 30 30");
		until(context, c -> c.level != null && c.level.dimension() == net.minecraft.world.level.Level.NETHER, 200, "the Nether");
		context.waitTicks(20);
		// a small room cut into the Nether once its chunks are loaded, with a netherrack floor
		cmd(sp, "execute in minecraft:the_nether run fill -20 58 -20 20 72 20 netherrack");
		cmd(sp, "execute in minecraft:the_nether run fill -6 64 -6 6 69 6 air");
		cmd(sp, "execute in minecraft:the_nether run fill 7 64 -1 19 66 1 air");      // a tunnel east
		cmd(sp, "execute in minecraft:the_nether run fill -1 64 7 1 66 19 air");      // and one south
		cmd(sp, "execute in minecraft:the_nether run fill -3 64 -3 -2 64 -2 lava");
		cmd(sp, "execute in minecraft:the_nether run fill 2 64 3 4 64 4 soul_sand");
		cmd(sp, "execute in minecraft:the_nether run setblock 0 64 -5 glowstone");
		cmd(sp, "execute in minecraft:the_nether run tp @p 0.5 64 0.5 30 30");
		cmd(sp, "effect clear @p minecraft:slow_falling");
		context.waitTicks(60);
		sp.getConnection().waitForChunksRender();
		context.waitTicks(200);
		System.out.println("[nocten-test] minimap nether " + context.computeOnClient(c -> dev.caspel.nocten.fabric.Waypoints.mapStats()));
		shot(context, "nether");
		cmd(sp, String.format("execute in minecraft:overworld run tp @p %d.5 %d %d.5 0 30", x, top + 1, z));
		until(context, c -> c.level != null && c.level.dimension() == net.minecraft.world.level.Level.OVERWORLD, 200, "the Overworld");
		context.waitTicks(40);
		sp.getConnection().waitForChunksRender();
		mapWait(context, x, z, "back from the Nether (the dimension change reset the map)");
		// crowded waypoint labels must not overlap; one that belongs to the Nether must not show here at all
		context.runOnClient(c -> {
			dev.caspel.nocten.fabric.Waypoints.clearWorldForTest();
			dev.caspel.nocten.fabric.Waypoints.addForTest("Camp", x - 1, top + 2, z + 14, "minecraft:overworld", 3);
			dev.caspel.nocten.fabric.Waypoints.addForTest("Farm", x + 1, top + 2, z + 15, "minecraft:overworld", 4);
			dev.caspel.nocten.fabric.Waypoints.addForTest("Mine", x, top + 2, z + 16, "minecraft:overworld", 5);
			dev.caspel.nocten.fabric.Waypoints.addForTest("Portal", x + 2, top + 2, z + 17, "minecraft:overworld", 0);
			dev.caspel.nocten.fabric.Waypoints.addForTest("Nether base", x, top + 2, z + 10, "minecraft:the_nether", 3);
		});
		mapLook(sp, context, 0, 10);
		context.waitTicks(20);
		shot(context, "labels-crowded");
		context.runOnClient(c -> dev.caspel.nocten.fabric.Waypoints.clearWorldForTest());
		// caves: a sealed chamber under a thick roof turns the map to the cave; leaving it turns it back
		int cx = x + 25, cz = z + 25;
		cmd(sp, String.format("fill %d %d %d %d %d %d stone", cx - 8, top + 1, cz - 8, cx + 8, top + 8, cz + 8));
		cmd(sp, String.format("fill %d %d %d %d %d %d air", cx - 4, g + 2, cz - 3, cx + 4, g + 4, cz + 3));
		cmd(sp, String.format("fill %d %d %d %d %d %d air", cx + 5, g + 2, cz - 1, cx + 7, g + 3, cz + 1));
		cmd(sp, String.format("fill %d %d %d %d %d %d lava", cx - 2, g + 1, cz - 2, cx - 1, g + 1, cz - 1));
		cmd(sp, String.format("tp @p %d.5 %d %d.5 60 20", cx, g + 2, cz));
		context.waitTicks(80);
		sp.getConnection().waitForChunksRender();
		context.waitTicks(80);
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.Waypoints.underground()), "the minimap knows it is underground");
		shot(context, "cave");
		cmd(sp, String.format("tp @p %d.5 %d %d.5 0 30", x, top + 1, z));
		context.waitTicks(80);
		check(!context.computeOnClient(c -> dev.caspel.nocten.fabric.Waypoints.underground()), "back on the surface the minimap is not in cave mode");
		mapWait(context, x, z, "back on the surface after the cave");
		// under a canopy of leaves the map stays on the surface (no flicker), a shallow tunnel under 3 blocks of roof is a cave
		cmd(sp, String.format("tp @p %d.5 %d %d.5 90 25", x + 8, top + 1, z + 2));
		context.waitTicks(100);
		check(!context.computeOnClient(c -> dev.caspel.nocten.fabric.Waypoints.underground()), "under trees: still the surface view");
		shot(context, "trees");
		cmd(sp, String.format("fill %d %d %d %d %d %d air", x - 36, top - 5, z + 28, x - 24, top - 3, z + 30));
		for (int i = 0; i < 3; i++) cmd(sp, String.format("fill %d %d %d %d %d %d air", x - 36, top - 5 + i, z + 31 + i, x - 30, top - 3 + i, z + 31 + i)); // a branch that climbs
		cmd(sp, String.format("setblock %d %d %d lava", x - 34, top - 6, z + 29));
		cmd(sp, String.format("fill %d %d %d %d %d %d water", x - 27, top - 6, z + 28, x - 26, top - 6, z + 29));
		cmd(sp, String.format("tp @p %d.5 %d %d.5 90 25", x - 30, top - 5, z + 29));
		context.waitTicks(100);
		sp.getConnection().waitForChunksRender();
		context.waitTicks(80);
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.Waypoints.underground()), "a tunnel under 3 blocks of roof is a cave");
		shot(context, "tunnel");
		cmd(sp, String.format("tp @p %d.5 %d %d.5 0 30", x, top + 1, z));
		context.waitTicks(80);
		check(!context.computeOnClient(c -> dev.caspel.nocten.fabric.Waypoints.underground()), "out of the tunnel: surface again");
		mapWait(context, x, z, "back on the surface after the tunnel");
		// the End: islands over the void, never the cave view
		cmd(sp, "effect give @p minecraft:slow_falling 60 0 true");
		cmd(sp, "execute in minecraft:the_end run tp @p 0.5 70 0.5 30 30");
		until(context, c -> c.level != null && c.level.dimension() == net.minecraft.world.level.Level.END, 200, "the End");
		context.waitTicks(60);
		sp.getConnection().waitForChunksRender();
		context.waitTicks(120);
		check(!context.computeOnClient(c -> dev.caspel.nocten.fabric.Waypoints.underground()), "no cave view in the End");
		System.out.println("[nocten-test] minimap end " + context.computeOnClient(c -> dev.caspel.nocten.fabric.Waypoints.mapStats()));
		shot(context, "end");
		cmd(sp, "execute in minecraft:the_end run tp @p 62.5 70 30.5 90 30");
		context.waitTicks(100);
		shot(context, "end-edge");
		cmd(sp, String.format("execute in minecraft:overworld run tp @p %d.5 %d %d.5 0 30", x, top + 1, z));
		until(context, c -> c.level != null && c.level.dimension() == net.minecraft.world.level.Level.OVERWORLD, 200, "the Overworld after the End");
		context.waitTicks(40);
		sp.getConnection().waitForChunksRender();
		mapWait(context, x, z, "back from the End");
		cmd(sp, "effect clear @p minecraft:slow_falling");
		// a turning sequence and the three zooms, for the contact sheet
		for (int yaw = 0; yaw <= 150; yaw += 30) {
			mapLook(sp, context, yaw, 30);
			context.takeScreenshot(String.format(java.util.Locale.ROOT, "motion-map-turn-%04d", yaw));
		}
		for (int zoom : new int[] {1, 2, 4}) {
			mapOpt(context, m -> m.withZoom(zoom));
			context.waitTicks(40);
			context.takeScreenshot(String.format(java.util.Locale.ROOT, "motion-map-zoom-%04d", zoom));
		}
		mapOpt(context, m -> m.withZoom(2));
		System.out.println("[nocten-test] minimap moving " + context.computeOnClient(c -> dev.caspel.nocten.fabric.Waypoints.mapStats()));
		context.runOnClient(c -> { dev.caspel.nocten.fabric.NoctenClient.mapZoom.setKey(InputConstants.UNKNOWN); net.minecraft.client.KeyMapping.resetMapping(); });
		cmd(sp, "gamemode survival @p");
		cmd(sp, "gamerule send_command_feedback true");
	}


	/**
	 * Third-party resource pack check: the pack named in the marker file (a path) is copied into the test's own
	 * resourcepacks folder (never the player's), selected, and the main screens are captured as pack-*.png. Nothing
	 * from the pack is stored in the repository; the captures stay out of docs/.
	 */
	private static void thirdPartyPack(ClientGameTestContext context, TestSingleplayerContext sp, java.nio.file.Path zip) {
		java.util.List<String> before = context.computeOnClient(c -> {
			try { java.nio.file.Files.copy(zip, c.getResourcePackDirectory().resolve(zip.getFileName()), java.nio.file.StandardCopyOption.REPLACE_EXISTING); }
			catch (java.io.IOException e) { throw new RuntimeException(e); }
			var repo = c.getResourcePackRepository();
			java.util.List<String> was = new java.util.ArrayList<>(repo.getSelectedIds());
			repo.reload();
			java.util.List<String> ids = new java.util.ArrayList<>(was);
			ids.add("file/" + zip.getFileName());
			check(repo.isAvailable("file/" + zip.getFileName()), "the pack is available");
			repo.setSelected(ids);
			return was;
		});
		reloadPacks(context);
		context.setScreen(() -> null);
		context.waitTicks(20);
		context.takeScreenshot("pack-hud");
		lore(context);
		context.takeScreenshot("pack-lore");
		context.getInput().pressKey(c -> c.keyInventory);
		context.waitTicks(30);
		context.takeScreenshot("pack-inventory");
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(10);
		context.setScreen(() -> new net.minecraft.client.gui.screens.PauseScreen(true));
		context.waitTicks(15);
		context.takeScreenshot("pack-pause");
		context.setScreen(() -> new dev.caspel.nocten.fabric.SettingsScreen(null));
		context.waitTicks(15);
		context.takeScreenshot("pack-settings");
		context.setScreen(() -> new dev.caspel.nocten.fabric.ThemeScreen(null));
		context.waitTicks(15);
		context.takeScreenshot("pack-theme");
		context.setScreen(() -> new dev.caspel.nocten.fabric.OnboardingScreen());
		context.waitTicks(45);
		context.takeScreenshot("pack-onboarding");
		context.setScreen(() -> null);
		context.runOnClient(c -> c.getResourcePackRepository().setSelected(before));
		reloadPacks(context);
	}


	/** The server player's remaining damage immunity in ticks, or -1 when the field cannot be read. */
	private static int serverImmunity(TestSingleplayerContext sp) {
		return sp.getServer().computeOnServer(srv -> {
			var pl = srv.getPlayerList().getPlayers().get(0);
			for (Class<?> k = pl.getClass(); k != null; k = k.getSuperclass()) {
				try {
					var f = k.getDeclaredField("invulnerableTime");
					f.setAccessible(true);
					return f.getInt(pl);
				} catch (NoSuchFieldException e) { /* next class up */ } catch (ReflectiveOperationException e) { return -1; }
			}
			return -1;
		});
	}


	// =====================================================================================================
	// death screen and chat (marker nocten-screens-only)
	// =====================================================================================================

	private static dev.caspel.nocten.fabric.NoctenDeathScreen deathScreen(ClientGameTestContext context) {
		return screen(context, dev.caspel.nocten.fabric.NoctenDeathScreen.class);
	}

	/** /kill, then waits for the death screen. */
	private static void die(TestSingleplayerContext sp, ClientGameTestContext context) {
		context.waitTicks(10); // a respawn that just finished settles first
		for (int attempt = 0; attempt < 3; attempt++) {
			cmd(sp, "kill @p");
			for (int i = 0; i < 40 && !context.computeOnClient(c -> c.gui.screen() instanceof net.minecraft.client.gui.screens.DeathScreen); i++) context.waitTicks(2);
			if (context.computeOnClient(c -> c.gui.screen() instanceof net.minecraft.client.gui.screens.DeathScreen)) return;
			System.out.println("[nocten-test] /kill did not open a death screen (attempt " + attempt + "), screen " + screenName(context));
		}
		throw new AssertionError("/kill never opened a death screen, screen " + screenName(context));
	}

	private static boolean alive(ClientGameTestContext context) {
		return context.computeOnClient(c -> c.player != null && c.player.isAlive() && !(c.gui.screen() instanceof net.minecraft.client.gui.screens.DeathScreen));
	}

	private static void respawned(ClientGameTestContext context, String how) {
		for (int i = 0; i < 100 && !context.computeOnClient(c -> c.player != null && c.player.isAlive() && c.gui.screen() == null); i++) context.waitTicks(2);
		check(alive(context), how + " respawns the player, screen " + screenName(context));
	}

	private static void deathSetting(ClientGameTestContext context, dev.caspel.nocten.core.Settings.Skin v) {
		prof(context, p -> p.withFeatures(p.features().withDeathScreen(v)));
	}

	private static void chatSetting(ClientGameTestContext context, dev.caspel.nocten.core.Settings.Skin v) {
		prof(context, p -> p.withFeatures(p.features().withChatStyle(v)));
	}

	/** Every message text in the chat (through the visible-message filter, then the filter is set back to all). */
	private static java.util.List<String> chatTexts(ClientGameTestContext context) {
		return context.computeOnClient(c -> {
			java.util.List<String> out = new java.util.ArrayList<>();
			var chat = c.gui.hud.getChat();
			chat.setVisibleMessageFilter(m -> { out.add(m.content().getString()); return true; });
			chat.setVisibleMessageFilter(m -> true);
			return out;
		});
	}

	/** Esc until the chat is closed (the first Esc only closes an open suggestion list). */
	private static void closeChat(ClientGameTestContext context) {
		for (int i = 0; i < 3 && context.computeOnClient(c -> c.gui.screen() instanceof net.minecraft.client.gui.screens.ChatScreen); i++) {
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitTicks(2);
		}
	}

	/** Opens the chat with T, empties the field (vanilla keeps an unsent draft) and types {@code text}. */
	private static void openChat(ClientGameTestContext context, String text) {
		context.getInput().pressKey(o -> o.keyChat);
		context.waitTicks(3);
		context.runOnClient(c -> {
			if (c.gui.screen() instanceof net.minecraft.client.gui.screens.ChatScreen cs)
				for (var w : cs.children()) if (w instanceof net.minecraft.client.gui.components.EditBox e) e.setValue("");
		});
		if (!text.isEmpty()) context.getInput().typeChars(text);
		context.waitTicks(6);
	}

	/** Guard part id by name. */
	private static int part(String name) { return dev.caspel.nocten.fabric.Guard.part(name); }

	private static boolean guardOn(ClientGameTestContext context, String name) {
		return context.computeOnClient(c -> dev.caspel.nocten.fabric.Guard.on(part(name)));
	}

	/**
	 * Robustness (marker nocten-robust-only, also in the full run): an item whose tooltip a server hid, the crash guard
	 * (failures injected into a container, a widget, the hotbar, the tick and the chat: each part turns off alone and the
	 * game's own drawing comes back), Nexus's Shift command, player-wide Reduced motion across a profile switch, Combat
	 * kept by hand keeping the navigation, the spectator menu, reducedDebugInfo, a ridden horse's jump bar, the
	 * damaged-file notice.
	 */
	private static void robustness(ClientGameTestContext context, TestSingleplayerContext sp) {
		cmd(sp, "gamemode survival @p");
		context.setScreen(() -> null);
		context.runOnClient(c -> dev.caspel.nocten.fabric.Guard.reset());
		// ---- 1. hide_tooltip: vanilla returns no tooltip lines; the pennant model used to call get(0) on them ----
		give(sp, 2, "minecraft:compass[tooltip_display={hide_tooltip:true}]");
		give(sp, 3, "minecraft:gray_stained_glass_pane[tooltip_display={hide_tooltip:true},custom_name={text:\"Filler\"}]");
		context.waitTicks(3);
		context.runOnClient(c -> c.player.getInventory().setSelectedSlot(2));
		context.waitTicks(20);
		check(guardOn(context, "hotbar") && guardOn(context, "item lore"), "a hidden-tooltip item in the hotbar breaks nothing");
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.Guard.failures(part("hotbar")) + dev.caspel.nocten.fabric.Guard.failures(part("item lore"))) == 0,
			"no failure was even caught: the hidden tooltip is handled, not survived");
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.pennantShown()) == 0f, "no pennant for an item without a tooltip, as vanilla shows no name");
		context.takeScreenshot("robust-hidden-tooltip");
		context.setScreen(() -> new dev.caspel.nocten.fabric.ThemeScreen()); // Theme's preview builds the same model for the main hand
		context.waitTicks(12);
		context.setScreen(() -> null);
		context.runOnClient(c -> c.player.getInventory().setSelectedSlot(3));
		context.waitTicks(10);
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.Guard.failures(part("hotbar"))) == 0, "the Theme preview and the pane break nothing");
		// in a skinned chest: no Nocten tooltip box over a filler pane (vanilla draws none either)
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.inventorySkin(true));
		net.minecraft.core.BlockPos f = feet(context);
		var chest = f.offset(-2, 0, 0);
		cmd(sp, "fill " + at(f.offset(-3, 0, -1)) + " " + at(f.offset(-1, 2, 1)) + " minecraft:air");
		cmd(sp, "setblock " + at(f.offset(-2, -1, 0)) + " minecraft:stone");
		cmd(sp, "setblock " + at(chest) + " minecraft:chest[facing=east]");
		cmd(sp, "item replace block " + at(chest) + " container.0 with minecraft:gray_stained_glass_pane[tooltip_display={hide_tooltip:true}]");
		cmd(sp, "item replace block " + at(chest) + " container.1 with minecraft:diamond");
		context.waitTicks(5);
		use(context, chest);
		check("CHEST".equals(context.computeOnClient(c -> dev.caspel.nocten.fabric.ContainerSkin.openKind())), "the chest is skinned, got " + screenName(context));
		hoverSlot(context, 0);
		long before = context.computeOnClient(c -> dev.caspel.nocten.fabric.ContainerSkin.tooltipDraws());
		context.waitTicks(4);
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.ContainerSkin.tooltipDraws()) == before, "no Nocten tooltip over a hidden-tooltip pane");
		context.takeScreenshot("robust-hidden-tooltip-chest");
		hoverSlot(context, 1);
		checkNoctenTooltip(context, "the diamond next to it"); // the fallback was not tripped by the pane
		// ---- 2. the guard: a container skin that keeps failing gives the game's own screen back ----
		context.runOnClient(c -> dev.caspel.nocten.fabric.Guard.inject(part("container skin"), 5));
		context.waitTicks(6);
		check(!guardOn(context, "container skin"), "the container skin turned off after repeated failures");
		check("none".equals(context.computeOnClient(c -> dev.caspel.nocten.fabric.ContainerSkin.openKind())), "the chest is vanilla now");
		check(context.computeOnClient(c -> c.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.ContainerScreen), "and still open");
		context.takeScreenshot("robust-guard-container");
		context.setScreen(() -> null);
		context.runOnClient(c -> dev.caspel.nocten.fabric.Guard.reset());
		// a widget: only the minimap goes
		context.runOnClient(c -> c.player.getInventory().setSelectedSlot(0));
		context.runOnClient(c -> dev.caspel.nocten.fabric.Guard.inject(part("minimap"), 5));
		context.waitTicks(6);
		check(!guardOn(context, "minimap") && guardOn(context, "hotbar") && guardOn(context, "compass"), "a failing minimap turns off alone");
		context.takeScreenshot("robust-guard-minimap");
		// the whole hotbar: the game's own hotbar, hearts and effect icons come back
		context.runOnClient(c -> dev.caspel.nocten.fabric.Guard.inject(part("hotbar"), 5));
		context.waitTicks(6);
		check(!guardOn(context, "hotbar"), "the hotbar turned off after repeated failures");
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.VanillaHud.hotbar() && dev.caspel.nocten.fabric.VanillaHud.statusRows()
			&& dev.caspel.nocten.fabric.VanillaHud.effects()), "the vanilla hotbar, rows and effect icons are back");
		context.takeScreenshot("robust-guard-vanilla-hotbar");
		// the client tick: keys stop, the game and Shift go on
		context.runOnClient(c -> dev.caspel.nocten.fabric.Guard.inject(part("client tick"), 5));
		context.waitTicks(6);
		check(!guardOn(context, "client tick") && guardOn(context, "Shift"), "a failing key step turns off alone");
		// the chat restyle: vanilla bars
		cmd(sp, "say Nocten guard test");
		context.runOnClient(c -> dev.caspel.nocten.fabric.Guard.inject(part("chat style"), 5));
		context.waitTicks(6);
		check(!guardOn(context, "chat style"), "the chat restyle turned off after repeated failures");
		check(!context.computeOnClient(c -> dev.caspel.nocten.fabric.ChatSkin.on()), "the chat is the game's own");
		context.runOnClient(c -> dev.caspel.nocten.fabric.Guard.reset());
		context.waitTicks(3);
		// ---- 3. Nexus > Shift: Automatic -> Exploration kept -> Combat kept -> Automatic, and it stays ----
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.shiftOverride(null));
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.nexusRun(5));
		context.waitTicks(30);
		check("exploration".equals(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.shiftOverride())), "Nexus Shift keeps Exploration");
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.nexusRun(5));
		context.waitTicks(30);
		check("combat".equals(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.settings().activeProfile())), "Nexus Shift keeps Combat, still there 1.5 s later");
		context.takeScreenshot("robust-combat-kept-navigation"); // no fight: the compass and minimap stay
		// ---- 4. Reduced motion is the player's: set in Combat, still on in Exploration ----
		boolean wasReduced = context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.settings().active().reducedMotion());
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.update(dev.caspel.nocten.fabric.NoctenState.saved().active().withReducedMotion(!wasReduced))); // in Combat only
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.nexusRun(5)); // back to Automatic: Exploration
		context.waitTicks(10);
		check("exploration".equals(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.settings().activeProfile())), "Automatic again, in Exploration");
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.settings().active().reducedMotion()) != wasReduced,
			"Reduced motion set in Combat holds in Exploration");
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.settings().profiles().values().stream()
			.allMatch(pr -> pr.reducedMotion() != wasReduced)), "every profile has it");
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.update(null, pr -> pr.withReducedMotion(wasReduced))); // put it back
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.shiftOverride()) == null, "Shift is Automatic again");
		// ---- 5. spectator: no Nocten thread under the game's spectator menu, no Nexus ----
		cmd(sp, "gamemode spectator @p");
		context.waitTicks(10);
		context.takeScreenshot("robust-spectator");
		context.getInput().pressKey(dev.caspel.nocten.fabric.NoctenClient.openNexus);
		context.waitTicks(3);
		check(!context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.nexusOpen()), "Nexus does not open for a spectator");
		context.getInput().pressKey(InputConstants.KEY_1);
		context.waitTicks(6);
		context.takeScreenshot("robust-spectator-menu");
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(3);
		context.setScreen(() -> null);
		cmd(sp, "gamemode survival @p");
		context.waitTicks(5);
		// ---- 6. reducedDebugInfo: the compass hides the coordinates ----
		cmd(sp, "gamerule reduced_debug_info true");
		context.waitTicks(10);
		check(context.computeOnClient(c -> c.showOnlyReducedInfo()), "the game rule reached the client");
		context.takeScreenshot("robust-reduced-debug-compass");
		cmd(sp, "gamerule reduced_debug_info false");
		// ---- 7. a ridden horse: the game's jump bar stays, lifted clear of the thread ----
		cmd(sp, "summon minecraft:horse " + at(f.offset(0, 0, 2)) + " {Tame:1b,NoAI:1b,equipment:{saddle:{id:\"minecraft:saddle\",count:1}}}");
		context.waitTicks(3);
		cmd(sp, "ride @p mount @e[type=minecraft:horse,limit=1,sort=nearest]");
		context.waitTicks(10);
		check(context.computeOnClient(c -> c.player.jumpableVehicle() != null), "riding the horse");
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.VanillaHud.contextBar()), "the jump bar is the game's, kept");
		context.takeScreenshot("robust-horse-jump-bar");
		cmd(sp, "ride @p dismount");
		cmd(sp, "kill @e[type=minecraft:horse]");
		context.waitTicks(5);
		check(!context.computeOnClient(c -> dev.caspel.nocten.fabric.VanillaHud.contextBar()), "off the horse, no vanilla bar");
		// ---- 8. a damaged file's one-time notice, as the game's toast ----
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.testNotice("HUD Studio layout"));
		context.waitTicks(3);
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.pendingNotices()) == 0, "the notice was shown");
		context.waitTicks(10);
		context.takeScreenshot("robust-damaged-file-toast");
		context.runOnClient(c -> dev.caspel.nocten.fabric.Guard.reset());
		cmd(sp, "setblock " + at(chest) + " minecraft:air");
		context.runOnClient(c -> c.player.getInventory().setSelectedSlot(4));
		context.waitTicks(5);
	}

	private static void screens(ClientGameTestContext context, TestSingleplayerContext sp) {
		size(context, 1920, 1080, 3);
		context.setScreen(() -> null);
		cmd(sp, "gamemode survival @p");
		cmd(sp, "gamerule show_death_messages true");
		cmd(sp, "gamerule immediate_respawn false");
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.settings().active().features().deathScreen()) == dev.caspel.nocten.core.Settings.Skin.NOCTEN,
			"the Nocten death screen is the default");
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.settings().active().features().chatStyle()) == dev.caspel.nocten.core.Settings.Skin.NOCTEN,
			"the Nocten chat style is the default");

		// ---- the death screen: /kill, then Respawn with the mouse ----
		die(sp, context);
		var ds = deathScreen(context);
		check(ds != null, "/kill opens the Nocten death screen, got " + screenName(context));
		check(context.computeOnClient(c -> c.gui.screen() instanceof net.minecraft.client.gui.screens.DeathScreen), "it is still a vanilla DeathScreen");
		check(!context.computeOnClient(c -> ds.actionsActive()), "the actions sleep for the first second, as in vanilla");
		check(!context.computeOnClient(c -> ds.causeText()).isEmpty(), "the cause of death is shown");
		context.waitTicks(6);
		context.takeScreenshot("death-screen-entrance");
		// a click during the delay does nothing (vanilla's inactive button)
		click(context, context.computeOnClient(c -> ds.actionPoint(0)));
		check(deathScreen(context) != null, "a click before the delay does not respawn");
		context.waitTicks(30);
		check(context.computeOnClient(c -> ds.actionsActive()), "after a second both actions are awake");
		context.takeScreenshot("death-screen");
		point(context, context.computeOnClient(c -> ds.actionPoint(0)));
		context.waitTicks(4);
		context.takeScreenshot("death-screen-hover");
		click(context, context.computeOnClient(c -> ds.actionPoint(0)));
		respawned(context, "a click on Respawn");

		// ---- the keyboard: Right to Title Screen, Left back, Enter respawns ----
		die(sp, context);
		var ks = deathScreen(context);
		check(ks != null, "a second death opens it again");
		context.waitTicks(28);
		context.getInput().pressKey(InputConstants.KEY_RIGHT);
		context.waitTicks(3);
		check(context.computeOnClient(c -> ks.focusedAction()) == 1, "Right focuses Title Screen");
		context.takeScreenshot("death-screen-keyboard");
		// Title Screen asks first (vanilla's question, with the Nocten veil behind it)
		context.getInput().pressKey(InputConstants.KEY_RETURN);
		context.waitTicks(4);
		check(context.computeOnClient(c -> c.gui.screen() instanceof net.minecraft.client.gui.screens.DeathScreen.TitleConfirmScreen),
			"Title Screen asks to confirm (vanilla), got " + screenName(context));
		context.takeScreenshot("death-screen-confirm");
		// vanilla's question: its own one-second delay, then its "Respawn" answer respawns (and setScreen(null) briefly
		// builds a death screen of its own for the still-dead player: the second way in, also skinned)
		context.waitTicks(26);
		context.runOnClient(c -> {
			for (var w : c.gui.screen().children())
				if (w instanceof net.minecraft.client.gui.components.Button b && b.getMessage().getString().equals(net.minecraft.network.chat.Component.translatable("deathScreen.respawn").getString())) {
					b.onPress(keyEvent(InputConstants.KEY_RETURN, 0));
					break;
				}
		});
		context.waitTicks(1);
		System.out.println("[nocten-test] after the question's Respawn: " + screenName(context));
		respawned(context, "the question's Respawn");
		// Enter on the default action (Respawn) respawns
		die(sp, context);
		context.waitTicks(28);
		check(deathScreen(context) != null, "the death screen again");
		context.getInput().pressKey(InputConstants.KEY_RETURN);
		respawned(context, "Enter on Respawn");

		// ---- themes, contrast and sizes ----
		die(sp, context);
		context.waitTicks(30);
		prof(context, p -> p.withTheme(dev.caspel.nocten.core.Themes.PAPER));
		context.waitTicks(3);
		context.takeScreenshot("death-screen-paper");
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.highContrast(true));
		context.waitTicks(3);
		context.takeScreenshot("death-screen-paper-high-contrast");
		prof(context, p -> p.withTheme(dev.caspel.nocten.core.Themes.LILAC_NIGHTS));
		context.waitTicks(3);
		context.takeScreenshot("death-screen-high-contrast");
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.highContrast(false));
		prof(context, p -> p.withTheme(dev.caspel.nocten.core.Themes.EMBER));
		context.waitTicks(3);
		context.takeScreenshot("death-screen-ember");
		prof(context, p -> p.withTheme(dev.caspel.nocten.core.Themes.LILAC_NIGHTS));
		size(context, 854, 480, 2);
		context.waitTicks(24); // a resize runs vanilla's init again, and with it the one-second delay
		context.takeScreenshot("death-screen-854x480");
		var small = deathScreen(context);
		check(small != null, "the death screen survives a resize");
		click(context, context.computeOnClient(c -> small.actionPoint(0)));
		respawned(context, "a click on Respawn at 854x480");
		size(context, 1920, 1080, 3);

		// ---- hardcore (the screen as a hardcore world builds it) and a long cause that wraps ----
		cmd(sp, "kill @p");
		context.waitFor(c -> c.gui.screen() instanceof net.minecraft.client.gui.screens.DeathScreen, 200);
		context.setScreen(() -> dev.caspel.nocten.fabric.DeathSkin.replace(new net.minecraft.client.gui.screens.DeathScreen(
			net.minecraft.network.chat.Component.literal("Player was doomed to fall by a Zombie wielding a very long and very particularly named Diamond Sword of the Endless Northern Watchtower"),
			true, net.minecraft.client.Minecraft.getInstance().player)));
		context.waitTicks(32);
		var hs = deathScreen(context);
		check(hs != null && context.computeOnClient(c -> hs.hardcoreScreen()), "the hardcore death screen is skinned");
		context.takeScreenshot("death-screen-hardcore");
		click(context, context.computeOnClient(c -> hs.actionPoint(0))); // Spectate World: vanilla respawns (spectator in a real hardcore world)
		respawned(context, "Spectate World");

		// ---- Reduced motion: no entrance ----
		prof(context, p -> p.withReducedMotion(true));
		die(sp, context);
		// the second way in: setScreen(null) for a dead player builds vanilla's death screen inside Gui (no cause)
		context.runOnClient(c -> c.gui.setScreen(null));
		check(deathScreen(context) != null,
			"the death screen Gui builds for a dead player is skinned too, got " + screenName(context));
		check(context.computeOnClient(c -> c.gui.screen() instanceof dev.caspel.nocten.fabric.NoctenDeathScreen n && n.causeText().isEmpty()), "and has no cause, as in vanilla");
		context.waitTicks(2);
		context.takeScreenshot("death-screen-reduced-motion");
		context.waitTicks(28);
		context.getInput().pressKey(InputConstants.KEY_SPACE);
		respawned(context, "Space on Respawn");
		prof(context, p -> p.withReducedMotion(false));

		// ---- Vanilla: the game's own screen ----
		deathSetting(context, dev.caspel.nocten.core.Settings.Skin.VANILLA);
		die(sp, context);
		check(context.computeOnClient(c -> c.gui.screen() != null && c.gui.screen().getClass() == net.minecraft.client.gui.screens.DeathScreen.class),
			"Death screen: Vanilla shows the game's DeathScreen, got " + screenName(context));
		context.waitTicks(28);
		context.takeScreenshot("death-screen-vanilla");
		context.runOnClient(c -> {
			for (var w : c.gui.screen().children()) if (w instanceof net.minecraft.client.gui.components.Button b) { b.onPress(keyEvent(InputConstants.KEY_RETURN, 0)); break; }
		});
		respawned(context, "vanilla's Respawn");
		deathSetting(context, dev.caspel.nocten.core.Settings.Skin.NOCTEN);

		// ---- chat: messages (a long wrapped one, a link, a system message), the open field, suggestions, sending ----
		sp.getConnection().waitForChunksRender(); // the world rebuilt after the last respawn
		context.waitTicks(60); // and its chunks faded in (they fade from the fog colour: pale squares in a capture)
		context.runOnClient(c -> c.gui.hud.getChat().clearMessages(false));
		cmd(sp, "say Good evening from the server");
		cmd(sp, "tellraw @a {\"text\":\"A long message that has to wrap across more than one line of the chat, with \",\"extra\":[{\"text\":\"a coloured link\",\"color\":\"aqua\",\"underlined\":true,\"click_event\":{\"action\":\"open_url\",\"url\":\"https://example.org\"}},{\"text\":\" and some more words after it so that it really wraps twice at this chat width.\"}]}");
		context.runOnClient(c -> c.gui.hud.getChat().addClientSystemMessage(net.minecraft.network.chat.Component.literal("Waypoint saved: Home (system message)")));
		cmd(sp, "tellraw @a {\"text\":\"Night falls in 2 minutes\",\"color\":\"gold\"}");
		context.waitTicks(6);
		context.takeScreenshot("chat-messages");
		context.getInput().pressKey(o -> o.keyChat);
		context.waitTicks(4);
		check(context.computeOnClient(c -> c.gui.screen() instanceof net.minecraft.client.gui.screens.ChatScreen), "T opens the chat, got " + screenName(context));
		context.getInput().typeChars("Hello from Nocten");
		context.waitTicks(3);
		context.takeScreenshot("chat-open");
		context.getInput().pressKey(InputConstants.KEY_RETURN);
		context.waitTicks(10);
		check(context.computeOnClient(c -> c.gui.screen() == null), "Enter sends and closes the chat, got " + screenName(context));
		check(context.computeOnClient(c -> c.gui.hud.getChat().getRecentChat().contains("Hello from Nocten")), "the sent text is in the chat history");
		check(chatTexts(context).stream().anyMatch(t -> t.contains("Hello from Nocten")), "the sent message came back into the chat: " + chatTexts(context));
		// command suggestions (vanilla's list, in Nocten glass)
		openChat(context, "/t"); // commands every player has (teammsg, tell, tm, trigger)
		context.takeScreenshot("chat-suggestions");
		context.getInput().pressKey(InputConstants.KEY_TAB); // vanilla's Tab completes
		context.waitTicks(3);
		String completed = context.computeOnClient(c -> c.gui.screen() instanceof net.minecraft.client.gui.screens.ChatScreen cs ? ((net.minecraft.client.gui.components.EditBox) cs.children().stream()
			.filter(w -> w instanceof net.minecraft.client.gui.components.EditBox).findFirst().orElseThrow()).getValue() : "");
		check(completed.startsWith("/t") && completed.length() > 2, "Tab completes the suggestion, got " + completed);
		context.getInput().pressKey(InputConstants.KEY_ESCAPE); // the first Esc closes the list (vanilla), the second the chat
		context.waitTicks(2);
		if (context.computeOnClient(c -> c.gui.screen() instanceof net.minecraft.client.gui.screens.ChatScreen)) context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(3);
		check(context.computeOnClient(c -> c.gui.screen() == null), "Esc closes the chat, got " + screenName(context));
		size(context, 854, 480, 2);
		context.takeScreenshot("chat-messages-854x480");
		openChat(context, "/t");
		context.takeScreenshot("chat-open-854x480");
		closeChat(context);
		context.waitTicks(3);
		size(context, 1920, 1080, 3);
		// High contrast, Paper, and the vanilla style for comparison
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.highContrast(true));
		openChat(context, "hi");
		context.takeScreenshot("chat-open-high-contrast");
		closeChat(context);
		context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.highContrast(false));
		prof(context, p -> p.withTheme(dev.caspel.nocten.core.Themes.PAPER));
		openChat(context, "Paper");
		context.takeScreenshot("chat-open-paper");
		closeChat(context);
		prof(context, p -> p.withTheme(dev.caspel.nocten.core.Themes.LILAC_NIGHTS));
		chatSetting(context, dev.caspel.nocten.core.Settings.Skin.VANILLA);
		openChat(context, "/t");
		context.takeScreenshot("chat-open-vanilla");
		closeChat(context);
		chatSetting(context, dev.caspel.nocten.core.Settings.Skin.NOCTEN);
		context.setScreen(() -> null);
		cmd(sp, "gamerule keep_inventory false");
		context.waitTicks(3);
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		dev.caspel.nocten.fabric.NoctenState.markOnboarded();
		size(context, 1920, 1080, 3);
		context.waitTicks(12);
		context.takeScreenshot("title");
		context.setScreen(() -> new dev.caspel.nocten.fabric.HubScreen(new net.minecraft.client.gui.screens.TitleScreen()));
		context.waitTicks(5);
		context.takeScreenshot("hub-title");
		context.setScreen(() -> new net.minecraft.client.gui.screens.TitleScreen());
		context.waitTicks(3);
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			size(context, 1920, 1080, 3);
			sp.getConnection().waitForChunksRender();
			// HUD captures without potion swirls at the camera: minimal particles (every effect is also given hidden)
			context.runOnClient(c -> c.options.particles().set(net.minecraft.server.level.ParticleStatus.MINIMAL));
			sp.getServer().runCommand("gamemode survival @p");
			sp.getServer().runCommand("time set day");
			sp.getServer().runCommand("difficulty peaceful");
			sp.getServer().runCommand("gamerule show_advancement_messages false");
			give(sp, 0, "minecraft:iron_axe");
			give(sp, 1, "minecraft:bow");
			give(sp, 3, "minecraft:golden_apple 3");
			// The sample item: a vanilla diamond sword with vanilla enchantments (the pennant shows them as its lines).
			give(sp, 4, "minecraft:diamond_sword[enchantments={\"minecraft:sharpness\":5,\"minecraft:looting\":3,\"minecraft:unbreaking\":3,\"minecraft:fire_aspect\":2,\"minecraft:sweeping_edge\":3,\"minecraft:mending\":1}]");
			give(sp, 5, "minecraft:potion[potion_contents={potion:\"minecraft:swiftness\"}]");
			give(sp, 6, "minecraft:bread 24");
			give(sp, 7, "minecraft:water_bucket");
			give(sp, 8, "minecraft:torch");
			sp.getServer().runCommand("xp set @p 27 levels");
			sp.getServer().runCommand("xp set @p 60 points");
			sp.getServer().runCommand("item replace entity @p armor.feet with minecraft:diamond_boots[damage=380]");
			sp.getServer().runCommand("item replace entity @p armor.chest with minecraft:iron_chestplate");
			sp.getServer().runCommand("item replace entity @p weapon.offhand with minecraft:shield");
			sp.getServer().runCommand("effect give @p minecraft:strength 70 0 true");
			sp.getServer().runCommand("effect give @p minecraft:speed 32 1 true");
			context.runOnClient(c -> c.player.getInventory().setSelectedSlot(4));
			context.waitTicks(320); // let the advancement and recipe toasts pass
			if (java.nio.file.Files.exists(java.nio.file.Path.of("..", "..", "nocten-profile-only"))) { // CPU cost of the HUD
				profile(context);
				return;
			}
			if (java.nio.file.Files.exists(java.nio.file.Path.of("..", "..", "nocten-signals-only"))) { // quick iteration on the signals
				signals(context, sp);
				return;
			}
			if (java.nio.file.Files.exists(java.nio.file.Path.of("..", "..", "nocten-hudfeatures-only"))) { // quick iteration on durability, effects, clock
				hudFeatures(context, sp);
				return;
			}
			if (java.nio.file.Files.exists(java.nio.file.Path.of("..", "..", "nocten-map-only"))) { // quick iteration on the minimap
				minimap(context, sp);
				return;
			}
			if (java.nio.file.Files.exists(java.nio.file.Path.of("..", "..", "nocten-screens-only"))) { // quick iteration on the death screen and chat
				screens(context, sp);
				return;
			}
			if (java.nio.file.Files.exists(java.nio.file.Path.of("..", "..", "nocten-robust-only"))) { // hidden tooltips, the crash guard, Shift, spectator, vehicles
				robustness(context, sp);
				return;
			}
			if (java.nio.file.Files.exists(java.nio.file.Path.of("..", "..", "nocten-containers-only"))) { // quick iteration on the container skins
				containers(context, sp);
				return;
			}
			if (java.nio.file.Files.exists(java.nio.file.Path.of("..", "..", "nocten-inventory-only"))) { // quick iteration on the inventory
				inventory(context, sp);
				inventoryInput(context, sp);
				return;
			}
			if (java.nio.file.Files.exists(java.nio.file.Path.of("..", "..", "nocten-pack-only"))) { // a third-party pack named in the marker file
				try { thirdPartyPack(context, sp, java.nio.file.Path.of(java.nio.file.Files.readString(java.nio.file.Path.of("..", "..", "nocten-pack-only")).trim())); }
				catch (java.io.IOException e) { throw new RuntimeException(e); }
				return;
			}
			if (java.nio.file.Files.exists(java.nio.file.Path.of("..", "..", "nocten-onboarding-only"))) { // quick iteration on the introduction
				onboarding(context, sp);
				return;
			}
			if (java.nio.file.Files.exists(java.nio.file.Path.of("..", "..", "nocten-blocks-only"))) { // the README blocks pair (Prism, packs)
				readmeArmour(context, sp, true);
				prism(context);
				readmeArmour(context, sp, false);
				return;
			}
			if (java.nio.file.Files.exists(java.nio.file.Path.of("..", "..", "nocten-spacing-only"))) { // quick iteration on the hotbar spacing
				spacing(context, sp);
				return;
			}
			if (java.nio.file.Files.exists(java.nio.file.Path.of("..", "..", "nocten-settings-only"))) { // phase B: Settings and the rail (docs/design/menus.md)
				savedServer(context);
				mouse(context);
				settingsInput(context);
				railVanilla(context);
				settingsMore(context);
				settingsPages(context);
				return;
			}
			if (java.nio.file.Files.exists(java.nio.file.Path.of("..", "..", "nocten-phasec-only"))) { // phase C: Theme, Prism, Studio, Nexus, Pulse, Echo, Waypoints, onboarding
				phaseC(context, sp);
				return;
			}
			if (java.nio.file.Files.exists(java.nio.file.Path.of("..", "..", "nocten-menukit-only"))) { // the menu kit (docs/design/menus.md)
				menuKit(context);
				return;
			}
			if (java.nio.file.Files.exists(java.nio.file.Path.of("..", "..", "nocten-motion-only"))) { // quick iteration on the showcase
				motion(context, sp);
				motionSizes(context);
				return;
			}
			// nocten-rest-only: the full run without the scenarios another marker already runs alone (title and hub, day
			// captures, pause rail, Pulse, Settings captures, HUD Studio undo, Theme, Prism, Echo, Studio, Nexus, the health
			// states, the resolution matrix, long lore), for quick iteration on them.
			boolean rest = java.nio.file.Files.exists(java.nio.file.Path.of("..", "..", "nocten-rest-only"));
			context.takeScreenshot("day-slot5-settled");
			if (!rest) profile(context);
			context.runOnClient(c -> c.player.getInventory().setSelectedSlot(4));
			context.waitTicks(10);
			lore(context);
			context.takeScreenshot("day-slot5-lore");
			context.runOnClient(c -> c.player.getInventory().setSelectedSlot(0));
			context.waitTicks(6);
			context.takeScreenshot("day-slot1-switching");
			context.runOnClient(c -> c.player.getInventory().setSelectedSlot(8));
			context.waitTicks(30);
			context.takeScreenshot("day-slot9");
			// Pause rail exactly as ui/02, and its two groups.
			context.setScreen(() -> new net.minecraft.client.gui.screens.PauseScreen(true));
			context.waitTicks(6);
			for (int i = 0; i < 3; i++) context.getInput().pressKey(InputConstants.KEY_DOWN);
			context.waitTicks(10);
			context.takeScreenshot("pause-menu");
			context.getInput().pressKey(InputConstants.KEY_UP);
			context.getInput().pressKey(InputConstants.KEY_UP);
			context.waitTicks(12); // descriptions appear after 350 ms
			context.takeScreenshot("pause-description");
			// the two-column link grid: Down walks the column (Options, Statistics, Social), Right crosses it
			var rail = screen(context, dev.caspel.nocten.fabric.HubScreen.class);
			check(rail != null, "the pause menu is the rail");
			context.runOnClient(c -> rail.select("Options"));
			context.getInput().pressKey(InputConstants.KEY_DOWN);
			context.waitTicks(1);
			check("Statistics".equals(context.computeOnClient(c -> rail.selectedLabel())), "Down from Options goes to Statistics, got " + context.computeOnClient(c -> rail.selectedLabel()));
			context.getInput().pressKey(InputConstants.KEY_RIGHT);
			context.waitTicks(1);
			check("World options".equals(context.computeOnClient(c -> rail.selectedLabel())), "Right from Statistics goes to World options, got " + context.computeOnClient(c -> rail.selectedLabel()));
			// Social and Other mods, opened by label (their place in the grid is not the capture's business)
			context.runOnClient(c -> rail.select("Social"));
			context.getInput().pressKey(InputConstants.KEY_RETURN);
			context.waitTicks(6);
			check(context.computeOnClient(c -> c.gui.screen() instanceof dev.caspel.nocten.fabric.HubScreen h && h.labels().contains("Back") && !h.labels().contains("Social")),
				"Social opens its submenu, got " + screenName(context));
			context.takeScreenshot("pause-social");
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitTicks(4);
			var rail2 = screen(context, dev.caspel.nocten.fabric.HubScreen.class);
			check(rail2 != null, "Esc in Social returns to the rail, got " + screenName(context));
			context.runOnClient(c -> rail2.select("Other mods"));
			context.getInput().pressKey(InputConstants.KEY_RETURN);
			context.waitTicks(6);
			check(context.computeOnClient(c -> c.gui.screen() instanceof dev.caspel.nocten.fabric.HubScreen h && h.labels().contains("Mod list")),
				"Other mods opens its submenu, got " + screenName(context));
			context.takeScreenshot("pause-other-mods");
			context.setScreen(() -> new dev.caspel.nocten.fabric.PulseScreen(null));
			context.waitTicks(40); // the thread draws itself and the lines arrive one by one
			context.takeScreenshot("pulse");
			if (!rest) savedServer(context);
			// Settings: the names of earlier captures kept (Hotbar, Map, Item lore, Keys, Accessibility, Server profiles).
			context.setScreen(() -> new dev.caspel.nocten.fabric.SettingsScreen().focus(1));
			context.waitTicks(16);
			context.takeScreenshot("settings");
			context.setScreen(() -> new dev.caspel.nocten.fabric.SettingsScreen().category("Map"));
			context.waitTicks(14);
			context.takeScreenshot("settings-map");
			context.setScreen(() -> new dev.caspel.nocten.fabric.SettingsScreen().category("Item lore"));
			context.waitTicks(14);
			context.takeScreenshot("settings-lore");
			context.setScreen(() -> new dev.caspel.nocten.fabric.SettingsScreen().category("Keys"));
			context.waitTicks(14);
			context.getInput().pressKey(InputConstants.KEY_RETURN);
			context.waitTicks(3);
			context.takeScreenshot("settings-keys-listening");
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitTicks(3);
			context.takeScreenshot("settings-keys");
			context.setScreen(() -> new dev.caspel.nocten.fabric.SettingsScreen().category("Accessibility"));
			context.waitTicks(14);
			context.takeScreenshot("settings-accessibility");
			context.setScreen(() -> new dev.caspel.nocten.fabric.SettingsScreen().category("Server profiles"));
			context.waitTicks(14);
			context.takeScreenshot("settings-server");
			context.setScreen(() -> new dev.caspel.nocten.fabric.SettingsScreen());
			context.waitTicks(14);
			context.getInput().typeChars("motion");
			context.waitTicks(3);
			context.takeScreenshot("settings-search");
			context.setScreen(() -> new dev.caspel.nocten.fabric.HubScreen(null));
			context.waitTicks(16);
			context.takeScreenshot("hub");
			if (!rest) mouse(context);
			if (!rest) settingsInput(context);
			studioUndo(context);
			if (!rest) railVanilla(context);
			if (!rest) settingsMore(context);
			if (!rest) settingsPages(context);
			theme(context);
			themeMore(context);
			readmeArmour(context, sp, true); // README blocks.jpg comes from the two prism-world captures: the calm Ward
			prism(context);
			readmeArmour(context, sp, false);
			prismMore(context);
			context.runOnClient(c -> {
				dev.caspel.nocten.fabric.NoctenState.echoStart("Singleplayer");
				dev.caspel.nocten.fabric.NoctenState.echoEnd();
				dev.caspel.nocten.fabric.NoctenState.echoStart("play.example.net");
				dev.caspel.nocten.fabric.NoctenState.echoEnd();
			});
			context.setScreen(() -> new dev.caspel.nocten.fabric.EchoScreen());
			context.waitTicks(40);
			context.takeScreenshot("echo");
			if (!rest) onboarding(context, sp);
			context.setScreen(() -> new dev.caspel.nocten.fabric.StudioScreen());
			context.waitTicks(3);
			context.getInput().pressKey(InputConstants.KEY_TAB);
			context.getInput().pressKey(InputConstants.KEY_TAB);
			context.waitTicks(3);
			context.takeScreenshot("studio");
			context.setScreen(() -> null);
			context.waitTicks(5);
			context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.nexusLabels(1)); // names over the slots (as on first use)
			context.getInput().pressKey(dev.caspel.nocten.fabric.NoctenClient.openNexus);
			context.waitTicks(5);
			check(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.nexusOpen()), "V opens Nexus");
			check(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.nexusLabelsShown()), "the command names show");
			int cur = context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.nexusCursor());
			context.getInput().holdKeyFor(InputConstants.KEY_RIGHT, 2);
			context.waitTicks(3);
			check(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.nexusCursor()) == (cur + 1) % 9, "Right moves the Nexus cursor");
			context.takeScreenshot("nexus");
			context.runOnClient(c -> dev.caspel.nocten.fabric.NoctenState.nexusLabels(0));
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitTicks(3);
			check(!context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.nexusOpen()), "Esc closes Nexus");
			check(context.computeOnClient(c -> c.gui.screen() == null), "and does not also open the pause rail, got " + screenName(context));
			// Night, then the states of ui/04: a fight (Shift turns Combat on) and critical health.
			sp.getServer().runCommand("time set midnight");
			lore(context);
			context.takeScreenshot("night-slot5-lore");
			sp.getServer().runCommand("time set day");
			sp.getServer().runCommand("damage @p 3 minecraft:generic");
			context.waitTicks(4);
			lore(context);
			context.takeScreenshot("combat-shift");
			sp.getServer().runCommand("damage @p 15 minecraft:magic");
			context.waitTicks(6);
			context.takeScreenshot("critical-health");
			sp.getServer().runCommand("effect give @p minecraft:instant_health 1 5 true");
			sp.getServer().runCommand("effect give @p minecraft:absorption 30 1 true");
			sp.getServer().runCommand("effect give @p minecraft:poison 5 0 true");
			context.waitTicks(20);
			context.takeScreenshot("absorption-poison");
			sp.getServer().runCommand("effect clear @p minecraft:poison");
			sp.getServer().runCommand("effect clear @p minecraft:absorption");
			sp.getServer().runCommand("attribute @p minecraft:max_health base set 40");
			sp.getServer().runCommand("effect give @p minecraft:instant_health 1 5 true");
			context.waitTicks(6);
			sp.getServer().runCommand("damage @p 9 minecraft:generic");
			context.waitTicks(6);
			context.takeScreenshot("more-than-20hp");
			sp.getServer().runCommand("attribute @p minecraft:max_health base set 20");
			sp.getServer().runCommand("effect give @p minecraft:instant_health 1 5 true");
			context.waitTicks(200); // let Shift return to Exploration (8 s)
			// The motion showcase (impact pass), then the resolutions and aspect ratios.
			if (!rest) motion(context, sp);
			if (!rest) motionSizes(context);
			matrix(context, 1280, 720, 2);
			matrix(context, 1920, 1080, 3);
			matrix(context, 1920, 1080, 2);
			matrix(context, 2560, 1440, 4);
			matrix(context, 2560, 1440, 3);
			matrix(context, 3440, 1440, 3);
			matrix(context, 854, 480, 2);
			if (!rest) menuKit(context);
			if (!rest) spacing(context, sp);
			size(context, 1920, 1080, 3);
			longLore(context, sp);
			if (!rest) signals(context, sp);
			if (!rest) hudFeatures(context, sp);
			if (!rest) minimap(context, sp);
			if (!rest) inventory(context, sp);
			if (!rest) inventoryInput(context, sp);
			if (!rest) containers(context, sp);
			if (!rest) screens(context, sp);
			if (!rest) robustness(context, sp);
			// phase C (Theme, Prism, Studio, Nexus, Pulse, Echo, Waypoints, onboarding): about 70 s; last, because it finishes
			// an introduction and reloads packs, which the scenarios above do not expect
			if (!rest) phaseC(context, sp);
			// Nexus left open when the world closes must not survive into the menus or the next world.
			context.setScreen(() -> null);
			context.waitTicks(3);
			context.getInput().pressKey(dev.caspel.nocten.fabric.NoctenClient.openNexus);
			context.waitTicks(3);
			check(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.nexusOpen()), "Nexus is open before leaving");
		}
		context.waitTicks(10);
		check(!context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.nexusOpen()), "leaving the world closes Nexus");
	}
}
