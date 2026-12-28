package dev.caspel.nocten.fabric.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

/** Real in-game captures. Output: build/run/clientGameTest/screenshots (see docs/screenshots.md). */
@SuppressWarnings("UnstableApiUsage")
public class NoctenClientGameTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			sp.getConnection().waitForChunksRender();
			context.waitTicks(40);
			context.takeScreenshot("hud-default");
			for (int slot = 0; slot < 9; slot += 4) {
				final int s = slot;
				context.runOnClient(c -> c.player.getInventory().setSelectedSlot(s));
				context.waitTicks(8);
				context.takeScreenshot("hud-slot" + (s + 1) + "-switching");
				context.waitTicks(40);
				context.takeScreenshot("hud-slot" + (s + 1));
			}
		}
	}
}
