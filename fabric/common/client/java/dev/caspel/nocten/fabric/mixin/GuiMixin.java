package dev.caspel.nocten.fabric.mixin;

import dev.caspel.nocten.fabric.HubScreen;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Shows the Nocten rail (ui/02-pause.png) wherever the game opens its pause menu. The vanilla screen is kept inside it. */
@Mixin(Gui.class)
public abstract class GuiMixin {
	@ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
	private Screen nocten$pauseRail(Screen screen) {
		if (screen instanceof PauseScreen && HubScreen.escapeClosesNexus()) return null; // Esc closes Nexus, not the game
		screen = dev.caspel.nocten.fabric.NoctenState.inventoryScreen(screen);
		return screen instanceof PauseScreen p && p.showsPauseMenu() ? new HubScreen(p) : screen;
	}
}
