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
		context.setScreen(() -> new dev.caspel.nocten.fabric.SettingsScreen().focus(5));
		context.waitTicks(4);
		context.takeScreenshot("res-" + tag + "-settings");
		context.setScreen(() -> new dev.caspel.nocten.fabric.HubScreen(null));
		context.waitTicks(4);
		context.takeScreenshot("res-" + tag + "-hub");
		context.setScreen(() -> null);
	}

	/** Window pixels per gu (Nocten screens are 360 gu tall). */
	private static void click(ClientGameTestContext context, float[] gu) {
		if (gu == null) throw new AssertionError("nothing to click");
		double k = context.computeOnClient(c -> c.getWindow().getScreenHeight() / 360.0);
		context.getInput().setCursorPos(gu[0] * k, gu[1] * k);
		context.waitTicks(2);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(3);
	}

	private static void point(ClientGameTestContext context, float[] gu) {
		double k = context.computeOnClient(c -> c.getWindow().getScreenHeight() / 360.0);
		context.getInput().setCursorPos(gu[0] * k, gu[1] * k);
		context.waitTicks(3);
	}

	private static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }

	/** Real left clicks (SDL button numbering on 26.x): a pause-rail entry, a Settings toggle, a Theme slider. */
	private static void mouse(ClientGameTestContext context) {
		context.setScreen(() -> new net.minecraft.client.gui.screens.PauseScreen(true));
		context.waitTicks(6);
		click(context, context.computeOnClient(c -> c.gui.screen() instanceof dev.caspel.nocten.fabric.HubScreen h ? h.point("Settings") : null));
		check(context.computeOnClient(c -> c.gui.screen() instanceof dev.caspel.nocten.fabric.SettingsScreen), "a left click on the rail opens Settings");
		boolean compass = context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.settings().active().features().compass());
		click(context, context.computeOnClient(c -> ((dev.caspel.nocten.fabric.SettingsScreen) c.gui.screen()).controlPoint(0)));
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.settings().active().features().compass()) != compass, "a left click flips the Compass toggle");
		context.takeScreenshot("mouse-settings-toggle");
		click(context, context.computeOnClient(c -> ((dev.caspel.nocten.fabric.SettingsScreen) c.gui.screen()).controlPoint(0)));
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.settings().active().features().compass()) == compass, "and back");
		context.setScreen(() -> new dev.caspel.nocten.fabric.ThemeScreen());
		context.waitTicks(4);
		click(context, dev.caspel.nocten.fabric.ThemeScreen.sliderPoint(0, 0.8));
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.style().material().tint()) == 160, "a left click on the Tint slider sets 160%");
		context.takeScreenshot("mouse-theme-slider");
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(3);
		check(context.computeOnClient(c -> dev.caspel.nocten.fabric.NoctenState.style().material().tint()) == 100, "Esc reverts the draft");
	}

	/** ui/09: each tab, a custom colour by mouse, "Match others", and the custom theme saved on the live HUD. */
	private static void theme(ClientGameTestContext context) {
		context.runOnClient(c -> c.player.getInventory().setSelectedSlot(4)); // the Haunted Scythe, as in ui/09
		context.waitTicks(4);
		String[] tabs = {"theme", "theme-shape", "theme-type", "theme-motion"};
		for (int i = 0; i < tabs.length; i++) {
			int t = i;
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
		context.getInput().pressKey(InputConstants.KEY_TAB);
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
		context.waitTicks(6);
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
			sp.getServer().runCommand("gamemode survival @p");
			sp.getServer().runCommand("time set day");
			sp.getServer().runCommand("difficulty peaceful");
			sp.getServer().runCommand("gamerule show_advancement_messages false");
			give(sp, 0, "minecraft:iron_axe");
			give(sp, 1, "minecraft:bow");
			give(sp, 3, "minecraft:golden_apple 3");
			// The sample item of ui/01, ui/04 and ui/09: name and lore in the server's pink, an arrow on each effect line.
			give(sp, 4, "minecraft:diamond_sword[custom_name={text:\"Haunted Scythe\",color:\"#F28FA5\",italic:false},"
				+ "lore=[{text:\"➡ +20% Extra Damage to Monsters\",color:\"#F28FA5\",italic:false},"
				+ "{text:\"➡ Gain Speed V for 10s on Kill\",color:\"#F28FA5\",italic:false},"
				+ "{text:\"➡ Gain Strength II for 10s on Kill\",color:\"#F28FA5\",italic:false},"
				+ "[{text:\"Cooldown: \",color:\"white\",italic:false},{text:\"None\",color:\"aqua\",italic:false}],"
				+ "{text:\"\"},"
				+ "{text:\"Souls: 1,204\",color:\"gray\",italic:false},"
				+ "{text:\"Soulbound\",color:\"dark_gray\",italic:false},"
				+ "{text:\"Requires Level 15\",color:\"yellow\",italic:false},"
				+ "{text:\"Ability: Reap\",color:\"gold\",italic:false},"
				+ "{text:\"Slash in a wide arc.\",color:\"gray\",italic:false},"
				+ "{text:\"Cooldown 8s\",color:\"green\",italic:false},"
				+ "{text:\"EPIC SWORD\",color:\"dark_purple\",bold:true,italic:false}]]");
			give(sp, 5, "minecraft:potion[potion_contents={potion:\"minecraft:swiftness\"}]");
			give(sp, 6, "minecraft:bread 24");
			give(sp, 7, "minecraft:water_bucket");
			give(sp, 8, "minecraft:torch");
			sp.getServer().runCommand("xp set @p 27 levels");
			sp.getServer().runCommand("xp set @p 60 points");
			sp.getServer().runCommand("item replace entity @p armor.feet with minecraft:diamond_boots[damage=380]");
			sp.getServer().runCommand("item replace entity @p armor.chest with minecraft:iron_chestplate");
			sp.getServer().runCommand("item replace entity @p weapon.offhand with minecraft:shield");
			sp.getServer().runCommand("effect give @p minecraft:strength 70 0");
			sp.getServer().runCommand("effect give @p minecraft:speed 32 1");
			context.runOnClient(c -> c.player.getInventory().setSelectedSlot(4));
			context.waitTicks(320); // let the advancement and recipe toasts pass
			context.takeScreenshot("day-slot5-settled");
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
			for (int i = 0; i < 8; i++) context.getInput().pressKey(InputConstants.KEY_DOWN);
			context.getInput().pressKey(InputConstants.KEY_RETURN);
			context.waitTicks(6);
			context.takeScreenshot("pause-social");
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitTicks(4);
			context.getInput().pressKey(InputConstants.KEY_DOWN);
			context.getInput().pressKey(InputConstants.KEY_RETURN);
			context.waitTicks(6);
			context.takeScreenshot("pause-other-mods");
			context.setScreen(() -> new dev.caspel.nocten.fabric.PulseScreen(null));
			context.waitTicks(5);
			context.takeScreenshot("pulse");
			// A saved server, so Settings > Server has something to fix a profile for.
			context.runOnClient(c -> {
				var list = new net.minecraft.client.multiplayer.ServerList(c);
				list.load();
				if (list.get("play.example.net") == null) {
					list.add(new net.minecraft.client.multiplayer.ServerData("Example SMP", "play.example.net",
						net.minecraft.client.multiplayer.ServerData.Type.OTHER), false);
					list.save();
				}
			});
			// Settings, every category of ui/08.
			context.setScreen(() -> new dev.caspel.nocten.fabric.SettingsScreen().focus(5));
			context.waitTicks(5);
			context.takeScreenshot("settings");
			context.setScreen(() -> new dev.caspel.nocten.fabric.SettingsScreen().category(1));
			context.waitTicks(3);
			context.takeScreenshot("settings-lore");
			context.setScreen(() -> new dev.caspel.nocten.fabric.SettingsScreen().category(2));
			context.waitTicks(3);
			context.getInput().pressKey(InputConstants.KEY_RETURN);
			context.waitTicks(3);
			context.takeScreenshot("settings-keys-listening");
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitTicks(3);
			context.takeScreenshot("settings-keys");
			context.setScreen(() -> new dev.caspel.nocten.fabric.SettingsScreen().category(3));
			context.waitTicks(3);
			context.takeScreenshot("settings-accessibility");
			context.setScreen(() -> new dev.caspel.nocten.fabric.SettingsScreen().category(4));
			context.waitTicks(3);
			context.takeScreenshot("settings-server");
			context.setScreen(() -> new dev.caspel.nocten.fabric.SettingsScreen());
			context.waitTicks(3);
			context.getInput().typeChars("motion");
			context.waitTicks(3);
			context.takeScreenshot("settings-search");
			context.setScreen(() -> new dev.caspel.nocten.fabric.HubScreen(null));
			context.waitTicks(5);
			context.takeScreenshot("hub");
			mouse(context);
			theme(context);
			prism(context);
			context.runOnClient(c -> {
				dev.caspel.nocten.fabric.NoctenState.echoStart("Singleplayer");
				dev.caspel.nocten.fabric.NoctenState.echoEnd();
				dev.caspel.nocten.fabric.NoctenState.echoStart("play.example.net");
				dev.caspel.nocten.fabric.NoctenState.echoEnd();
			});
			context.setScreen(() -> new dev.caspel.nocten.fabric.EchoScreen());
			context.waitTicks(5);
			context.takeScreenshot("echo");
			context.setScreen(() -> new dev.caspel.nocten.fabric.OnboardingScreen());
			context.waitTicks(5);
			context.takeScreenshot("onboarding");
			context.getInput().pressKey(InputConstants.KEY_RIGHT);
			context.waitTicks(3);
			context.takeScreenshot("onboarding-step2");
			context.getInput().pressKey(InputConstants.KEY_RIGHT);
			context.getInput().pressKey(InputConstants.KEY_RIGHT);
			context.waitTicks(3);
			context.takeScreenshot("onboarding-theme");
			context.setScreen(() -> new dev.caspel.nocten.fabric.StudioScreen());
			context.waitTicks(3);
			context.getInput().pressKey(InputConstants.KEY_TAB);
			context.getInput().pressKey(InputConstants.KEY_TAB);
			context.waitTicks(3);
			context.takeScreenshot("studio");
			context.setScreen(() -> null);
			context.waitTicks(5);
			context.getInput().pressKey(dev.caspel.nocten.fabric.NoctenClient.openNexus);
			context.waitTicks(5);
			context.takeScreenshot("nexus");
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitTicks(3);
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
			sp.getServer().runCommand("effect give @p minecraft:instant_health 1 5");
			sp.getServer().runCommand("effect give @p minecraft:absorption 30 1");
			sp.getServer().runCommand("effect give @p minecraft:poison 5 0");
			context.waitTicks(20);
			context.takeScreenshot("absorption-poison");
			sp.getServer().runCommand("effect clear @p minecraft:poison");
			sp.getServer().runCommand("effect clear @p minecraft:absorption");
			sp.getServer().runCommand("attribute @p minecraft:max_health base set 40");
			sp.getServer().runCommand("effect give @p minecraft:instant_health 1 5");
			context.waitTicks(6);
			sp.getServer().runCommand("damage @p 9 minecraft:generic");
			context.waitTicks(6);
			context.takeScreenshot("more-than-20hp");
			sp.getServer().runCommand("attribute @p minecraft:max_health base set 20");
			sp.getServer().runCommand("effect give @p minecraft:instant_health 1 5");
			context.waitTicks(200); // let Shift return to Exploration (8 s)
			// Resolutions and aspect ratios.
			matrix(context, 1280, 720, 2);
			matrix(context, 1920, 1080, 3);
			matrix(context, 1920, 1080, 2);
			matrix(context, 2560, 1440, 4);
			matrix(context, 2560, 1440, 3);
			matrix(context, 3440, 1440, 3);
			matrix(context, 854, 480, 2);
			size(context, 1920, 1080, 3);
		}
	}
}
