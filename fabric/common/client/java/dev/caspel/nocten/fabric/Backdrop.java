package dev.caspel.nocten.fabric;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * The design keeps the HUD sharp over the blurred world while a Nocten screen is open (ui/07, ui/08).
 * Vanilla blurs everything drawn before the screen, the HUD included. So, as the first HUD layer, Nocten
 * asks for the blur itself: the world (and vignette/overlays) blur, the HUD draws crisp on top, and the
 * screen then skips its own blur for that frame.
 */
final class Backdrop {
	private static boolean blurred;

	private Backdrop() {}

	/** Called by the HUD layer registered right after vanilla's misc overlays. */
	static void hud(GuiGraphicsExtractor g) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.gui.screen() instanceof NoctenScreen s && s.blurWorld() && s.crispHud() && mc.options.getMenuBackgroundBlurriness() >= 1) {
			g.nextStratum();
			g.blurBeforeThisStratum();
			blurred = true;
		}
	}

	/** True once per frame if the HUD layer already blurred the world. */
	static boolean consume() {
		boolean b = blurred;
		blurred = false;
		return b;
	}
}
