package dev.caspel.nocten.fabric.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Local;
import dev.caspel.nocten.fabric.ContainerSkin;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.BeaconScreen;
import net.minecraft.client.gui.screens.inventory.CartographyTableScreen;
import net.minecraft.client.gui.screens.inventory.CrafterScreen;
import net.minecraft.client.gui.screens.inventory.EnchantmentScreen;
import net.minecraft.client.gui.screens.inventory.ItemCombinerScreen;
import net.minecraft.client.gui.screens.inventory.LoomScreen;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.client.gui.screens.inventory.StonecutterScreen;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 26.3: the work stations' background texture (ItemCombinerScreen draws the anvil's and the smithing table's) is
 * skipped on a skinned screen; everything else in extractBackground runs (the book, the banner and armour-stand
 * previews, the map, the beacon's payment items, the slot hints, and vanilla's sprites, which StationSpriteMixin
 * redraws). Kept apart from ContainerBackgroundMixin so that a failure here only leaves these screens vanilla.
 */
@Mixin({ItemCombinerScreen.class, EnchantmentScreen.class, StonecutterScreen.class, LoomScreen.class, CartographyTableScreen.class,
	MerchantScreen.class, BeaconScreen.class, CrafterScreen.class})
public abstract class StationBackgroundMixin implements ContainerSkin.BackgroundHooked {
	@WrapWithCondition(method = "extractBackground", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blit(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIFFIIII)V"))
	private boolean nocten$texture(GuiGraphicsExtractor g, RenderPipeline p, Identifier id, int x, int y, float u, float v, int w, int h, int tw, int th,
			@Local(argsOnly = true, ordinal = 0) int mouseX, @Local(argsOnly = true, ordinal = 1) int mouseY) {
		if (!ContainerSkin.owns(this)) return true;
		// as ContainerBackgroundMixin: where LabyMod's theme skipped Screen's dim, the card is drawn here instead
		ContainerSkin.backgroundIfMissing((AbstractContainerScreen<?>) (Object) this, g, mouseX, mouseY);
		return false;
	}
}
