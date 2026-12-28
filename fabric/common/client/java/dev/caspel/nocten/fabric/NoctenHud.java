package dev.caspel.nocten.fabric;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Version-independent HUD drawing. Anything that differs between Minecraft releases goes through HudBridge. */
final class NoctenHud {
	static void extract(GuiGraphicsExtractor g) {
		g.fill(0, 0, 4, 4, 0xFFB9A0E7);
	}
}
