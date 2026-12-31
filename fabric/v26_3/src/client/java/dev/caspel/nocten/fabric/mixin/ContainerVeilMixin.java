package dev.caspel.nocten.fabric.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Local;
import dev.caspel.nocten.fabric.ContainerSkin;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 26.3: Screen.extractBackground, reached by every skinned container through its super call, draws the Nocten card in
 * place of the in-game dim (the HUD layer already blurred the world once: a second blur would throw). Only that one
 * call is replaced for skinned containers; the deferred subtitles and everything else in the method run as usual, and
 * every other screen is untouched.
 */
@Mixin(Screen.class)
public abstract class ContainerVeilMixin implements ContainerSkin.VeilHooked {
	@WrapWithCondition(method = "extractBackground", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/gui/screens/Screen;extractTransparentBackground(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V"))
	private boolean nocten$card(Screen self, GuiGraphicsExtractor g, @Local(argsOnly = true, ordinal = 0) int mouseX, @Local(argsOnly = true, ordinal = 1) int mouseY) {
		if (!ContainerSkin.owns(this)) return true;
		ContainerSkin.background((AbstractContainerScreen<?>) (Object) this, g, mouseX, mouseY, null); // 26.3 has no slot focus
		return false;
	}
}
