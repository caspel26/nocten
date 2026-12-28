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
}
