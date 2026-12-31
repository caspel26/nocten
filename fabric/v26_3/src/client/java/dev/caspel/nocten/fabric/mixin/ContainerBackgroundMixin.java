package dev.caspel.nocten.fabric.mixin;

import dev.caspel.nocten.fabric.ContainerSkin;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.AbstractFurnaceScreen;
import net.minecraft.client.gui.screens.inventory.BrewingStandScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.client.gui.screens.inventory.DispenserScreen;
import net.minecraft.client.gui.screens.inventory.GrindstoneScreen;
import net.minecraft.client.gui.screens.inventory.HopperScreen;
import net.minecraft.client.gui.screens.inventory.ShulkerBoxScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 26.3: the container skins (ContainerSkin) paint the Nocten card instead of the vanilla background texture. Only the
 * texture pass is replaced; the screen, its slots, widgets and input stay vanilla. ContainerSkin.owns checks the exact
 * class, so modded subclasses keep their own background.
 */
@Mixin({CraftingScreen.class, ContainerScreen.class, ShulkerBoxScreen.class, AbstractFurnaceScreen.class, DispenserScreen.class,
	HopperScreen.class, GrindstoneScreen.class, BrewingStandScreen.class})
public abstract class ContainerBackgroundMixin {
	@Inject(method = "extractBackground", at = @At("HEAD"), cancellable = true)
	private void nocten$skin(GuiGraphicsExtractor g, int mouseX, int mouseY, float a, CallbackInfo ci) {
		if (!ContainerSkin.owns(this)) return;
		ContainerSkin.background((AbstractContainerScreen<?>) (Object) this, g, mouseX, mouseY, null); // 26.3 has no slot focus
		Minecraft.getInstance().gui.hud.extractDeferredSubtitles(); // what Screen.extractBackground does besides the dim
		ci.cancel();
	}
}
