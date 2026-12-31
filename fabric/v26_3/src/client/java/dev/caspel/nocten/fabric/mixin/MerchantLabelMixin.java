package dev.caspel.nocten.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.caspel.nocten.fabric.ContainerSkin;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 26.3: on a skinned merchant screen vanilla's three labels (title with level, Trades, Inventory) give way to the Nocten ones. */
@Mixin(MerchantScreen.class)
public abstract class MerchantLabelMixin implements ContainerSkin.StationHooked {
	@WrapWithCondition(method = "extractLabels", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;IIIZ)V"))
	private boolean nocten$labels(GuiGraphicsExtractor g, Font font, Component text, int x, int y, int color, boolean shadow) {
		return !ContainerSkin.owns(this);
	}

	// The trade rows' stack counts in Nocten numerals (white on a dark keyline, legible on Paper too); optional, as the
	// slot counts: require = 0 and expect = 0 (LabyMod's dev client counts injections).
	@WrapOperation(method = {"extractContents", "extractAndDecorateCostA"}, at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;itemDecorations(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;II)V"), require = 0, expect = 0)
	private void nocten$count(GuiGraphicsExtractor g, Font font, ItemStack st, int x, int y, Operation<Void> op) {
		if (st.getCount() > 1 && ContainerSkin.owning()) {
			g.itemDecorations(font, st, x, y, "");
			ContainerSkin.count(g, st, x, y);
		} else op.call(g, font, st, x, y);
	}

	@WrapOperation(method = {"extractContents", "extractAndDecorateCostA"}, at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;itemDecorations(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V"), require = 0, expect = 0)
	private void nocten$countText(GuiGraphicsExtractor g, Font font, ItemStack st, int x, int y, String text, Operation<Void> op) {
		if (text == null && st.getCount() > 1 && ContainerSkin.owning()) {
			op.call(g, font, st, x, y, "");
			ContainerSkin.count(g, st, x, y);
		} else op.call(g, font, st, x, y, text);
	}
}
