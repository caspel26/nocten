package dev.caspel.nocten.fabric.mixin;

import dev.caspel.nocten.fabric.ContainerSkin;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 26.3: on a skinned container the Nocten title and section label stand in for vanilla's labels, and the Nocten tooltip for vanilla's. */
@Mixin(AbstractContainerScreen.class)
public abstract class ContainerChromeMixin {
	@Inject(method = "extractLabels", at = @At("HEAD"), cancellable = true)
	private void nocten$labels(GuiGraphicsExtractor g, int xm, int ym, CallbackInfo ci) {
		if (ContainerSkin.owns(this)) ci.cancel();
	}

	@Inject(method = "extractTooltip", at = @At("HEAD"), cancellable = true)
	private void nocten$tooltip(GuiGraphicsExtractor g, int mouseX, int mouseY, CallbackInfo ci) {
		if (ContainerSkin.owns(this) && ContainerSkin.foreground((AbstractContainerScreen<?>) (Object) this, g, mouseX, mouseY, null)) ci.cancel();
	}
}
