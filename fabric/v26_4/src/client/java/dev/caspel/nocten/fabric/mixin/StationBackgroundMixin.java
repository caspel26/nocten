package dev.caspel.nocten.fabric.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.caspel.nocten.fabric.ContainerSkin;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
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
 * 26.4: the work stations' background texture (ItemCombinerScreen draws the anvil's and the smithing table's) is
 * skipped on a skinned screen; everything else in extractBackground runs (the book, the banner and armour-stand
 * previews, the map, the beacon's payment items, the slot hints, and vanilla's sprites, which StationSpriteMixin
 * redraws). Kept apart from ContainerBackgroundMixin so that a failure here only leaves these screens vanilla.
 */
@Mixin({ItemCombinerScreen.class, EnchantmentScreen.class, StonecutterScreen.class, LoomScreen.class, CartographyTableScreen.class,
	MerchantScreen.class, BeaconScreen.class, CrafterScreen.class})
public abstract class StationBackgroundMixin implements ContainerSkin.BackgroundHooked {
	@WrapWithCondition(method = "extractBackground", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blit(Lnet/minecraft/client/gui/GuiPipeline;Lnet/minecraft/resources/Identifier;IIFFIIII)V"))
	private boolean nocten$texture(GuiGraphicsExtractor g, GuiPipeline p, Identifier id, int x, int y, float u, float v, int w, int h, int tw, int th) {
		return !ContainerSkin.owns(this);
	}
}
