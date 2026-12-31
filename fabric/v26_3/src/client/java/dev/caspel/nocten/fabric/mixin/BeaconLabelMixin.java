package dev.caspel.nocten.fabric.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.caspel.nocten.fabric.ContainerSkin;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.BeaconScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 26.3: on a skinned beacon the two power labels are the Nocten ones (StationSkin), legible on every theme. */
@Mixin(BeaconScreen.class)
public abstract class BeaconLabelMixin implements ContainerSkin.StationHooked {
	@WrapWithCondition(method = "extractLabels", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;centeredText(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)V"))
	private boolean nocten$labels(GuiGraphicsExtractor g, Font font, Component text, int x, int y, int color) {
		return !ContainerSkin.owns(this);
	}
}
