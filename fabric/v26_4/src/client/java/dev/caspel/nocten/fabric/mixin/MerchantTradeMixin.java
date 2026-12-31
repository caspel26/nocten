package dev.caspel.nocten.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caspel.nocten.fabric.ContainerSkin;
import dev.caspel.nocten.fabric.StationSkin;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 26.4: a trade offer is a plain vanilla button; while one draws, StationSkin swaps the generic button sprites for the
 * Nocten trade row (and only then: every other button keeps vanilla's).
 */
@Mixin(targets = "net.minecraft.client.gui.screens.inventory.MerchantScreen$TradeOfferButton")
public abstract class MerchantTradeMixin implements ContainerSkin.StationHooked {
	@Inject(method = "extractContents", at = @At("HEAD"))
	private void nocten$begin(GuiGraphicsExtractor g, CallbackInfo ci) { StationSkin.tradeButton(true); }

	@Inject(method = "extractContents", at = @At("TAIL"))
	private void nocten$end(GuiGraphicsExtractor g, CallbackInfo ci) { StationSkin.tradeButton(false); }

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
