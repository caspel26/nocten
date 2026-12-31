package dev.caspel.nocten.fabric.mixin;

import dev.caspel.nocten.fabric.ContainerSkin;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 26.4: on a skinned container the slot widgets leave the hover highlight to the Nocten wells and the item tooltip to
 * the Nocten one (bundle and mod tooltip images, and the recipe book's ghost tooltip on empty slots, stay native).
 */
@Mixin(SlotWidget.class)
public abstract class ContainerSlotMixin {
	@Shadow @Final private Slot slot;

	@Inject(method = "extractSlotHighlight", at = @At("HEAD"), cancellable = true)
	private void nocten$highlight(GuiGraphicsExtractor g, Identifier sprite, CallbackInfo ci) {
		if (ContainerSkin.owning()) ci.cancel();
	}

	@Inject(method = "extractTooltipForNextRenderPass", at = @At("HEAD"), cancellable = true)
	private void nocten$tooltip(GuiGraphicsExtractor g, CallbackInfo ci) {
		if (ContainerSkin.ownTooltip(slot)) ci.cancel();
	}
}
