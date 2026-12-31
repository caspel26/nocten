package dev.caspel.nocten.fabric.mixin;

import dev.caspel.nocten.fabric.ContainerSkin;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 26.3: the native recipe book of a skinned crafting table or furnace takes the card colour (NoctenTint), as in the inventory. */
@Mixin(AbstractRecipeBookScreen.class)
public abstract class RecipeBookTintMixin {
	@Inject(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/recipebook/RecipeBookComponent;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V"))
	private void nocten$tint(GuiGraphicsExtractor g, int mx, int my, float a, CallbackInfo ci) { ContainerSkin.tintBook(this, true); }

	@Inject(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/recipebook/RecipeBookComponent;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V", shift = At.Shift.AFTER))
	private void nocten$untint(GuiGraphicsExtractor g, int mx, int my, float a, CallbackInfo ci) { ContainerSkin.tintBook(this, false); }
}
