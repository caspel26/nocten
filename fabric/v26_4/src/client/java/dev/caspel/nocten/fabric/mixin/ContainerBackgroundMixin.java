package dev.caspel.nocten.fabric.mixin;

import dev.caspel.nocten.fabric.ContainerSkin;
import net.minecraft.client.gui.ComponentPath;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.AbstractFurnaceScreen;
import net.minecraft.client.gui.screens.inventory.BrewingStandScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.client.gui.screens.inventory.DispenserScreen;
import net.minecraft.client.gui.screens.inventory.GrindstoneScreen;
import net.minecraft.client.gui.screens.inventory.HopperScreen;
import net.minecraft.client.gui.screens.inventory.ShulkerBoxScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 26.4: the container skins (ContainerSkin) paint the Nocten card instead of the vanilla background texture. Only the
 * texture pass is replaced; the screen, its slots, widgets and input stay vanilla. ContainerSkin.owns checks the exact
 * class, so modded subclasses keep their own background.
 */
@Mixin({CraftingScreen.class, ContainerScreen.class, ShulkerBoxScreen.class, AbstractFurnaceScreen.class, DispenserScreen.class,
	HopperScreen.class, GrindstoneScreen.class, BrewingStandScreen.class})
public abstract class ContainerBackgroundMixin {
	@Inject(method = "extractBackground", at = @At("HEAD"), cancellable = true)
	private void nocten$skin(GuiGraphicsExtractor g, CallbackInfo ci) {
		if (!ContainerSkin.owns(this)) return;
		ContainerSkin.background((AbstractContainerScreen<?>) (Object) this, g, g.mouseX(), g.mouseY(), nocten$focusedSlot((Screen) (Object) this));
		Minecraft.getInstance().gui.hud.extractDeferredSubtitles(); // what Screen.extractBackground does besides the dim
		ci.cancel();
	}

	/** The keyboard-focused slot (26.4 focuses SlotWidgets), or null. */
	private static Slot nocten$focusedSlot(Screen s) {
		if (!Minecraft.getInstance().getLastInputType().isKeyboard()) return null;
		ComponentPath p = s.getCurrentFocusPath();
		return p != null && p.leafComponent() instanceof SlotWidget w ? w.slot() : null;
	}
}
