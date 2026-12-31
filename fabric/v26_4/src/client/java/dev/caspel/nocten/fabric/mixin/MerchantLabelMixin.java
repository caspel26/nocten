package dev.caspel.nocten.fabric.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.caspel.nocten.fabric.ContainerSkin;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 26.4: on a skinned merchant screen vanilla's three labels (title with level, Trades, Inventory) give way to the Nocten ones. */
@Mixin(MerchantScreen.class)
public abstract class MerchantLabelMixin implements ContainerSkin.StationHooked {
	@WrapWithCondition(method = "extractLabels", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;IIIZ)V"))
	private boolean nocten$labels(GuiGraphicsExtractor g, Font font, Component text, int x, int y, int color, boolean shadow) {
		return !ContainerSkin.owns(this);
	}
}
