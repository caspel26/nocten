package dev.caspel.nocten.fabric.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.caspel.nocten.fabric.DeathSkin;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The Nocten death screen reads the vanilla screen's constructor arguments (cause of death, hardcore, player) through
 * this duck interface; DeathSkin.replace swaps a screen only when it implements it, so if this mixin is dropped the
 * game's own death screen stays. The quit question (DeathScreen.TitleConfirmScreen, vanilla) shares the red backdrop
 * method: while the Nocten death screen is on it gets the Nocten veil instead (optional hook).
 */
@Mixin(DeathScreen.class)
public abstract class DeathScreenMixin implements DeathSkin.Source {
	@Shadow @Final private Component causeOfDeath;
	@Shadow @Final private boolean hardcore;
	@Shadow @Final private LocalPlayer player;

	@Override public Component nocten$cause() { return causeOfDeath; }
	@Override public boolean nocten$hardcore() { return hardcore; }
	@Override public LocalPlayer nocten$player() { return player; }

	@WrapWithCondition(method = "extractDeathBackground", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fillGradient(IIIIII)V"), require = 0, expect = 0)
	private static boolean nocten$confirmBackdrop(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int top, int bottom) {
		return DeathSkin.confirmBackdrop(g, x1 - x0, y1 - y0);
	}
}
