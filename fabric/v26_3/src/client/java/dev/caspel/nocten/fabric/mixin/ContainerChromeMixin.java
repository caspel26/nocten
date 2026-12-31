package dev.caspel.nocten.fabric.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.caspel.nocten.fabric.ContainerSkin;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 26.3: on a skinned container the Nocten title and section label stand in for vanilla's labels, and the Nocten tooltip for vanilla's. */
@Mixin(AbstractContainerScreen.class)
public abstract class ContainerChromeMixin implements ContainerSkin.ChromeHooked {
	/**
	 * Only vanilla's two label texts are skipped (the Nocten title and section label are drawn with the card); the
	 * method still runs, so other mods' labels and buttons drawn in it stay.
	 */
	@WrapWithCondition(method = "extractLabels", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;IIIZ)V"))
	private boolean nocten$labels(GuiGraphicsExtractor g, Font font, Component text, int x, int y, int color, boolean shadow) {
		return !ContainerSkin.owns(this);
	}

	/** Cancels vanilla's tooltip only once the Nocten one has drawn: whenever it cannot (bundles, mod tooltip images, an error), vanilla's shows. */
	@Inject(method = "extractTooltip", at = @At("HEAD"), cancellable = true)
	private void nocten$tooltip(GuiGraphicsExtractor g, int mouseX, int mouseY, CallbackInfo ci) {
		if (ContainerSkin.owns(this) && ContainerSkin.foreground((AbstractContainerScreen<?>) (Object) this, g, mouseX, mouseY, null)) ci.cancel();
	}
}
