package dev.caspel.nocten.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.caspel.nocten.fabric.DeathSkin;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Settings > HUD > Death screen: the exact vanilla DeathScreen becomes the Nocten one (a subclass, so its behaviour is
 * the game's). Two ways in: the screen the combat-kill packet hands to setScreen, and the one setScreen(null) builds
 * itself for a dead player. Both hooks are optional (require = 0, expect = 0): if either misses, that death screen
 * simply stays vanilla.
 */
@Mixin(Gui.class)
public abstract class GuiDeathMixin {
	@ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true, require = 0, expect = 0)
	private Screen nocten$deathScreen(Screen screen) {
		return DeathSkin.replace(screen);
	}

	@ModifyExpressionValue(method = "setScreen", at = @At(value = "NEW", target = "net/minecraft/client/gui/screens/DeathScreen"), require = 0, expect = 0)
	private DeathScreen nocten$builtDeathScreen(DeathScreen screen) {
		return DeathSkin.replaceNew(screen);
	}
}
