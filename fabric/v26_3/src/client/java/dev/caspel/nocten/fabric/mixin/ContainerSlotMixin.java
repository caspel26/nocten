package dev.caspel.nocten.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caspel.nocten.fabric.ContainerSkin;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 26.3: on a skinned container vanilla's slot highlight gives way to the Nocten wells, and the stack count to the
 * Nocten numerals (vanilla still draws the durability bar, the cooldown and the quick-craft counts).
 */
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

	@WrapOperation(method = "extractSlot", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;itemDecorations(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V"), require = 0, expect = 0)
	private void nocten$count(GuiGraphicsExtractor g, Font font, ItemStack st, int x, int y, String text, Operation<Void> op) {
		if (text == null && st.getCount() > 1 && ContainerSkin.owns(this)) {
			op.call(g, font, st, x, y, ""); // durability and cooldown as vanilla's, no count
			ContainerSkin.count(g, st, x, y);
		} else op.call(g, font, st, x, y, text);
	}
}
