package dev.caspel.nocten.fabric.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.caspel.nocten.fabric.ContainerSkin;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ComponentPath;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 26.4: Screen.extractBackground, reached by every skinned container through its super call, draws the Nocten card in
 * place of the in-game dim (the HUD layer already blurred the world once: a second blur would throw). Only that one
 * call is replaced for skinned containers; the deferred subtitles and everything else in the method run as usual, and
 * every other screen is untouched.
 */
@Mixin(Screen.class)
public abstract class ContainerVeilMixin implements ContainerSkin.VeilHooked {
	@WrapWithCondition(method = "extractBackground", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/gui/screens/Screen;extractTransparentBackground(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V"))
	private boolean nocten$card(Screen self, GuiGraphicsExtractor g) {
		if (!ContainerSkin.owns(this)) return true;
		ContainerSkin.background((AbstractContainerScreen<?>) (Object) this, g, g.mouseX(), g.mouseY(), nocten$focusedSlot((Screen) (Object) this));
		return false;
	}

	/** The keyboard-focused slot (26.4 focuses SlotWidgets), or null. */
	private static Slot nocten$focusedSlot(Screen s) {
		if (!Minecraft.getInstance().getLastInputType().isKeyboard()) return null;
		ComponentPath p = s.getCurrentFocusPath();
		return p != null && p.leafComponent() instanceof SlotWidget w ? w.slot() : null;
	}
}
