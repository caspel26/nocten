package dev.caspel.nocten.fabric;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Version shim: the Screen render signature differs between 26.3 and 26.4. */
public abstract class NoctenScreen extends Screen {
	protected NoctenScreen(Component title) { super(title); }

	protected abstract void draw(GuiGraphicsExtractor g);

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		draw(g);
	}

	/** Screens that must show the live HUD (Studio) return false to skip the vanilla blur. */
	protected boolean blurWorld() { return true; }

	/** Keep the HUD sharp above the blurred world (see Backdrop). */
	protected boolean crispHud() { return true; }

	@Override
	protected void extractBlurredBackground(GuiGraphicsExtractor g) {
		if (Backdrop.consume()) return;
		if (blurWorld()) super.extractBlurredBackground(g);
	}

	/** Nocten screens draw their own veil; vanilla's darkening texture would grey out the world. */
	@Override
	protected void extractMenuBackground(GuiGraphicsExtractor g) {}
}
