package dev.caspel.nocten.fabric.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.caspel.nocten.fabric.ContainerSkin;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.screens.inventory.AbstractFurnaceScreen;
import net.minecraft.client.gui.screens.inventory.BrewingStandScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.client.gui.screens.inventory.DispenserScreen;
import net.minecraft.client.gui.screens.inventory.GrindstoneScreen;
import net.minecraft.client.gui.screens.inventory.HopperScreen;
import net.minecraft.client.gui.screens.inventory.ShulkerBoxScreen;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 26.4: on a skinned container only vanilla's texture draws inside extractBackground are skipped (the background image,
 * and the flame, progress, fuel, bubbles and error sprites that ContainerSkin redraws as threads). The method itself
 * always runs, so other mods' injections into it (overlays, buttons drawn in the background pass) still work; the
 * Nocten card is drawn earlier, in place of Screen's dim (ContainerVeilMixin). ContainerSkin.owns checks the exact
 * class, so modded subclasses keep their own background. Chosen over cancelling the method at HEAD (the first version),
 * which silently disabled every other mod's hooks in it.
 */
@Mixin({CraftingScreen.class, ContainerScreen.class, ShulkerBoxScreen.class, AbstractFurnaceScreen.class, DispenserScreen.class,
	HopperScreen.class, GrindstoneScreen.class, BrewingStandScreen.class})
public abstract class ContainerBackgroundMixin implements ContainerSkin.BackgroundHooked {
	@WrapWithCondition(method = "extractBackground", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blit(Lnet/minecraft/client/gui/GuiPipeline;Lnet/minecraft/resources/Identifier;IIFFIIII)V"))
	private boolean nocten$texture(GuiGraphicsExtractor g, GuiPipeline p, Identifier id, int x, int y, float u, float v, int w, int h, int tw, int th) {
		return !ContainerSkin.owns(this);
	}

	// Not every target draws sprites (the crafting table, for one, draws none), so the two sprite hooks may miss: require = 0 and
	// expect = 0 (LabyMod's dev client runs with mixin.debug.countInjections, which turns a missed expect into a failed
	// mixin).
	@WrapWithCondition(method = "extractBackground", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lnet/minecraft/client/gui/GuiPipeline;Lnet/minecraft/resources/Identifier;IIIIIIII)V"), require = 0, expect = 0)
	private boolean nocten$gauge(GuiGraphicsExtractor g, GuiPipeline p, Identifier id, int a, int b, int c, int d, int x, int y, int w, int h) {
		return !ContainerSkin.owns(this);
	}

	@WrapWithCondition(method = "extractBackground", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lnet/minecraft/client/gui/GuiPipeline;Lnet/minecraft/resources/Identifier;IIII)V"), require = 0, expect = 0)
	private boolean nocten$sprite(GuiGraphicsExtractor g, GuiPipeline p, Identifier id, int x, int y, int w, int h) {
		return !ContainerSkin.owns(this);
	}
}
