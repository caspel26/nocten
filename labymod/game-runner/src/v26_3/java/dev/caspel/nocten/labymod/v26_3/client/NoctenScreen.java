package dev.caspel.nocten.labymod.v26_3.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * The Fabric build's 26.3 screen shim (synced as {@link NoctenScreenBase}) plus one LabyMod fix: in game, LabyMod's
 * theme draws its own dark gradient behind every screen and skips vanilla's background (MixinScreen in LabyMod),
 * which greys out the whole world and the HUD. Nocten screens keep vanilla's sequence instead, so the world stays
 * blurred only where the design wants it (ui/02, ui/07, ui/08) and the screen's own veil does the rest.
 */
public abstract class NoctenScreen extends NoctenScreenBase {
	protected NoctenScreen(Component title) { super(title); }

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		if (this.minecraft.level == null) this.extractPanorama(g, delta);
		this.extractBlurredBackground(g);
		this.extractMenuBackground(g);
		this.minecraft.gui.hud.extractDeferredSubtitles();
	}
}
