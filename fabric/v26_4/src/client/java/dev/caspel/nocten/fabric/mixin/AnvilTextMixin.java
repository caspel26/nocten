package dev.caspel.nocten.fabric.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.caspel.nocten.fabric.ContainerSkin;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AnvilScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 26.4: on a skinned anvil the cost line's dark strip and text give way to the Nocten cost pill (StationSkin.anvilCost). */
@Mixin(AnvilScreen.class)
public abstract class AnvilTextMixin implements ContainerSkin.StationHooked {
	@WrapWithCondition(method = "extractLabels", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V"))
	private boolean nocten$strip(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int color) {
		return !ContainerSkin.owns(this);
	}

	@WrapWithCondition(method = "extractLabels", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)V"))
	private boolean nocten$cost(GuiGraphicsExtractor g, Font font, Component text, int x, int y, int color) {
		return !ContainerSkin.owns(this);
	}
}
