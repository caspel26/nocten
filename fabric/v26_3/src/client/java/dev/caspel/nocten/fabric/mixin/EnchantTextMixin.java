package dev.caspel.nocten.fabric.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caspel.nocten.fabric.ContainerSkin;
import dev.caspel.nocten.fabric.StationSkin;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.EnchantmentScreen;
import net.minecraft.network.chat.FormattedText;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 26.3: the enchanting options (drawn inside EnchantmentScreen.extractBackground) keep vanilla's glyph line (its font
 * and random names) in the card's colours, and show the level cost in Nocten numerals. The option sprites are redrawn
 * by StationSpriteMixin; clicks, tooltips and the affordability rule stay vanilla's.
 */
@Mixin(EnchantmentScreen.class)
public abstract class EnchantTextMixin implements ContainerSkin.StationHooked {
	@WrapOperation(method = "extractBackground", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;textWithWordWrap(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/FormattedText;IIIIZ)I"))
	private int nocten$glyphs(GuiGraphicsExtractor g, Font font, FormattedText text, int x, int y, int w, int color, boolean shadow, Operation<Integer> op) {
		return op.call(g, font, text, x, y, w, ContainerSkin.owning() ? StationSkin.glyphColor(color) : color, shadow);
	}

	@WrapWithCondition(method = "extractBackground", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Ljava/lang/String;III)V"))
	private boolean nocten$cost(GuiGraphicsExtractor g, Font font, String text, int x, int y, int color) {
		if (!ContainerSkin.owning()) return true;
		StationSkin.cost(g, text, x + Minecraft.getInstance().font.width(text), y, color);
		return false;
	}
}
