package dev.caspel.nocten.fabric;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;

/**
 * Minecraft 26.3 shim of the Nocten death screen: the vanilla DeathScreen (its buttons, delay, respawn, quit question,
 * hardcore and reporting logic untouched) with its drawing handed to {@link DeathSkin}. 26.3 passes the pointer to
 * every render call.
 */
public class NoctenDeathScreen extends DeathScreen implements DeathSkin.Host {
	final DeathSkin skin;

	public NoctenDeathScreen(Component cause, boolean hardcore, LocalPlayer player) {
		super(cause, hardcore, player);
		skin = new DeathSkin(this, cause, hardcore, player);
	}

	// ---- Host ----
	@Override public DeathScreen screen() { return this; }
	@Override public boolean openUrl(java.net.URI uri) { return clickUrlAction(minecraft, this, uri); }
	@Override public void blur(GuiGraphicsExtractor g) { extractBlurredBackground(g); }
	@Override public boolean visible(AbstractWidget w) { return w.visible; }

	@Override protected void init() { super.init(); skin.layout(); }

	// ---- drawing ----
	@Override public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float a) { skin.background(g); }
	@Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float a) { skin.render(g, mx, my); }

	// ---- input ----
	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
		int r = skin.click(e.x(), e.y(), e.button() == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
		return r < 0 ? super.mouseClicked(e, dbl) : r > 0;
	}

	@Override public boolean keyPressed(KeyEvent e) { return skin.key(e) || super.keyPressed(e); }

	/** Test hooks. */
	public float[] actionPoint(int i) { return skin.actionPoint(i); }
	public boolean actionsActive() { return skin.actionsActive(); }
	public int focusedAction() { return skin.focused(); }
	public String causeText() { return skin.causeText(); }
	public boolean hardcoreScreen() { return skin.hardcore(); }
}
