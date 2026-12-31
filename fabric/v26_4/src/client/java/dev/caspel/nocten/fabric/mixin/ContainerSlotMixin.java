package dev.caspel.nocten.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caspel.nocten.fabric.ContainerSkin;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 26.4: on a skinned container the slot widgets leave the hover highlight to the Nocten wells, the stack count to the
 * Nocten numerals (vanilla still draws the durability bar and cooldown) and the item tooltip to the Nocten one (bundle
 * and mod tooltip images, and the recipe book's ghost tooltip on empty slots, stay native). Only the widget vanilla
 * would show a tooltip for claims it, and ContainerSkin draws that slot's Nocten tooltip after the carried stack; if the
 * Nocten one throws, or stays undrawn for several claimed frames in a row (another mod cancels the carried-item pass),
 * vanilla's comes back for the rest of the screen.
 */
@Mixin(SlotWidget.class)
public abstract class ContainerSlotMixin {
	@Shadow @Final private Slot slot;

	@Inject(method = "extractSlotHighlight", at = @At("HEAD"), cancellable = true)
	private void nocten$highlight(GuiGraphicsExtractor g, Identifier sprite, CallbackInfo ci) {
		if (ContainerSkin.owning()) ci.cancel();
	}

	/**
	 * Vanilla calls this for every slot widget every frame and shows a tooltip only for the hovered one (or the
	 * keyboard-focused one), so the claim says which: only that widget's tooltip is handed to Nocten.
	 */
	@Inject(method = "extractTooltipForNextRenderPass", at = @At("HEAD"), cancellable = true)
	private void nocten$tooltip(GuiGraphicsExtractor g, CallbackInfo ci) {
		AbstractWidget w = (AbstractWidget) (Object) this;
		boolean focused = w.isFocused() && Minecraft.getInstance().getLastInputType().isKeyboard();
		if (ContainerSkin.claimTooltip(slot, w.isHovered(), focused)) ci.cancel();
	}

	@WrapOperation(method = "extractWidgetRenderState", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;itemDecorations(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V"), require = 0, expect = 0)
	private void nocten$count(GuiGraphicsExtractor g, Font font, ItemStack st, int x, int y, String text, Operation<Void> op) {
		if (text == null && st.getCount() > 1 && ContainerSkin.owning()) {
			op.call(g, font, st, x, y, ""); // durability and cooldown as vanilla's, no count
			ContainerSkin.count(g, st, x, y);
		} else op.call(g, font, st, x, y, text);
	}
}
