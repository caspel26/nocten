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

/** 26.4: on a skinned container the Nocten title and section label stand in for vanilla's labels, and the Nocten tooltip of the slot handed over this frame follows the carried stack. */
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

	@Inject(method = "extractCarriedItem", at = @At("TAIL"))
	private void nocten$tooltip(GuiGraphicsExtractor g, CallbackInfo ci) {
		if (ContainerSkin.owns(this)) ContainerSkin.claimedTooltip((AbstractContainerScreen<?>) (Object) this, g, g.mouseX(), g.mouseY());
	}
}
