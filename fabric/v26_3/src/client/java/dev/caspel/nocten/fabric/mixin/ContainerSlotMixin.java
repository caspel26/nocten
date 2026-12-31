package dev.caspel.nocten.fabric.mixin;

import dev.caspel.nocten.fabric.ContainerSkin;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 26.3: on a skinned container vanilla's slot highlight gives way to the Nocten wells (26.4 does this in its slot widgets). */
@Mixin(AbstractContainerScreen.class)
public abstract class ContainerSlotMixin {
	@Inject(method = "extractSlotHighlightBack", at = @At("HEAD"), cancellable = true)
	private void nocten$back(GuiGraphicsExtractor g, CallbackInfo ci) {
		if (ContainerSkin.owns(this)) ci.cancel();
	}

	@Inject(method = "extractSlotHighlightFront", at = @At("HEAD"), cancellable = true)
	private void nocten$front(GuiGraphicsExtractor g, CallbackInfo ci) {
		if (ContainerSkin.owns(this)) ci.cancel();
	}
}
