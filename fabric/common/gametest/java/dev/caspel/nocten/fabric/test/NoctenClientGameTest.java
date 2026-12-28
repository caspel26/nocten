package dev.caspel.nocten.fabric.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

/** Real in-game captures. Output: build/run/clientGameTest/screenshots (see docs/screenshots.md). */
@SuppressWarnings("UnstableApiUsage")
public class NoctenClientGameTest implements FabricClientGameTest {
	private static void give(TestSingleplayerContext sp, int slot, String item) {
		sp.getServer().runCommand("item replace entity @p hotbar." + slot + " with " + item);
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		dev.caspel.nocten.fabric.NoctenState.markOnboarded();
		context.runOnClient(c -> { c.getWindow().setWindowed(1920, 1080); c.options.guiScale().set(3); c.resizeGui(); });
		context.waitTicks(20);
		context.takeScreenshot("title");
		context.setScreen(() -> new dev.caspel.nocten.fabric.HubScreen(new net.minecraft.client.gui.screens.TitleScreen()));
		context.waitTicks(5);
		context.takeScreenshot("hub-title");
		context.setScreen(() -> new net.minecraft.client.gui.screens.TitleScreen());
		context.waitTicks(3);
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			context.runOnClient(c -> { c.getWindow().setWindowed(1920, 1080); c.options.guiScale().set(3); c.resizeGui(); });
			context.waitTicks(10);
			sp.getConnection().waitForChunksRender();
			sp.getServer().runCommand("gamemode survival @p");
			sp.getServer().runCommand("time set day");
			give(sp, 0, "minecraft:iron_axe");
			give(sp, 1, "minecraft:bow");
			give(sp, 2, "minecraft:golden_apple 3");
			give(sp, 4, "minecraft:diamond_sword[custom_name={text:\"Haunted Scythe\",color:\"light_purple\",italic:false},"
				+ "lore=[{text:\"+20% Extra Damage to Monsters\",color:\"aqua\",italic:false},"
				+ "{text:\"Soulbound\",color:\"dark_gray\",italic:false},"
				+ "{text:\"Level: 27\",color:\"gray\",italic:false},"
				+ "{text:\"Mythic\",color:\"gold\",bold:true,italic:false}]]");
			give(sp, 5, "minecraft:potion");
			give(sp, 6, "minecraft:bread 24");
			give(sp, 7, "minecraft:water_bucket");
			give(sp, 8, "minecraft:torch 64");
			sp.getServer().runCommand("xp set @p 27 levels");
			sp.getServer().runCommand("item replace entity @p armor.feet with minecraft:diamond_boots[damage=400]");
			sp.getServer().runCommand("item replace entity @p armor.chest with minecraft:iron_chestplate");
			sp.getServer().runCommand("item replace entity @p weapon.offhand with minecraft:shield");
			sp.getServer().runCommand("effect give @p minecraft:speed 90 1");
			sp.getServer().runCommand("effect give @p minecraft:night_vision 40 0");
			context.runOnClient(c -> c.player.getInventory().setSelectedSlot(4));
			context.waitTicks(100);
			context.takeScreenshot("day-slot5-settled");
			context.waitTicks(100);
			context.takeScreenshot("day-full-hud");
			context.runOnClient(c -> c.player.getInventory().setSelectedSlot(0));
			context.waitTicks(6);
			context.takeScreenshot("day-slot1-switching");
			context.waitTicks(30);
			context.takeScreenshot("day-slot1");
			context.runOnClient(c -> c.player.getInventory().setSelectedSlot(4));
			context.waitTicks(30);
			context.takeScreenshot("day-slot5-lore");
			context.runOnClient(c -> c.player.getInventory().setSelectedSlot(8));
			context.waitTicks(30);
			context.takeScreenshot("day-slot9");
			sp.getServer().runCommand("time set midnight");
			context.runOnClient(c -> c.player.getInventory().setSelectedSlot(4));
			context.waitTicks(30);
			context.takeScreenshot("night-slot5-lore");
			sp.getServer().runCommand("damage @p 15 minecraft:generic");
			context.waitTicks(10);
			context.takeScreenshot("critical-health");
			context.runOnClient(c -> c.player.getInventory().setSelectedSlot(4));
			sp.getServer().runCommand("effect give @p minecraft:instant_health 1 5");
			context.waitTicks(20);
			context.setScreen(() -> new net.minecraft.client.gui.screens.PauseScreen(true));
			context.waitTicks(10);
			context.takeScreenshot("pause-menu");
			context.getInput().pressKey(264);
			context.getInput().pressKey(264);
			context.getInput().pressKey(264);
			context.waitTicks(10);
			context.takeScreenshot("pause-menu-theme");
			context.setScreen(() -> new dev.caspel.nocten.fabric.SettingsScreen());
			context.waitTicks(5);
			context.takeScreenshot("settings");
			for (int i = 0; i < 6; i++) context.getInput().pressKey(264);
			context.waitTicks(3);
			context.takeScreenshot("settings-curve");
			context.getInput().pressKey(258);
			context.getInput().pressKey(262);
			context.waitTicks(3);
			context.takeScreenshot("settings-lore");
			context.getInput().typeChars("motion");
			context.waitTicks(3);
			context.takeScreenshot("settings-search");
			context.setScreen(() -> new dev.caspel.nocten.fabric.HubScreen(null));
			context.waitTicks(5);
			context.takeScreenshot("hub");
			context.setScreen(() -> new dev.caspel.nocten.fabric.ThemeScreen());
			context.waitTicks(5);
			context.takeScreenshot("theme");
			context.getInput().pressKey(264);
			context.getInput().pressKey(264);
			context.getInput().pressKey(262);
			context.waitTicks(5);
			context.takeScreenshot("theme-tide-preview");
			context.getInput().pressKey(258);
			context.waitTicks(3);
			context.takeScreenshot("theme-shape");
			context.setScreen(() -> new dev.caspel.nocten.fabric.PrismScreen());
			context.waitTicks(5);
			context.takeScreenshot("prism");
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
			context.getInput().pressKey(262);
			context.waitTicks(3);
			context.takeScreenshot("onboarding-ember");
			context.setScreen(() -> new dev.caspel.nocten.fabric.StudioScreen());
			context.waitTicks(3);
			context.getInput().pressKey(262);
			for (int i = 0; i < 3; i++) context.getInput().pressKey(264);
			context.getInput().pressKey(258);
			context.getInput().pressKey(263);
			context.waitTicks(3);
			context.takeScreenshot("studio");
			context.setScreen(() -> null);
			context.waitTicks(5);
			context.getInput().pressKey(dev.caspel.nocten.fabric.NoctenClient.openNexus);
			context.waitTicks(5);
			context.takeScreenshot("nexus");
			context.getInput().scroll(-1);
			context.waitTicks(5);
			context.takeScreenshot("nexus-scrolled");
		}
	}
}
