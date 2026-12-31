package dev.caspel.nocten.fabric.mixin;

import dev.caspel.nocten.fabric.ContainerSkin;
import net.minecraft.client.gui.ComponentPath;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 26.4: on a skinned container the Nocten title and section label stand in for vanilla's labels, and the Nocten tooltip follows the carried stack. */
@Mixin(AbstractContainerScreen.class)
public abstract class ContainerChromeMixin {
	@Inject(method = "extractLabels", at = @At("HEAD"), cancellable = true)
	private void nocten$labels(GuiGraphicsExtractor g, CallbackInfo ci) {
		if (ContainerSkin.owns(this)) ci.cancel();
	}

	@Inject(method = "extractCarriedItem", at = @At("TAIL"))
	private void nocten$tooltip(GuiGraphicsExtractor g, CallbackInfo ci) {
		if (!ContainerSkin.owns(this)) return;
		Slot focused = null;
		if (Minecraft.getInstance().getLastInputType().isKeyboard()) {
			ComponentPath p = ((Screen) (Object) this).getCurrentFocusPath();
			if (p != null && p.leafComponent() instanceof SlotWidget w) focused = w.slot();
		}
		ContainerSkin.foreground((AbstractContainerScreen<?>) (Object) this, g, g.mouseX(), g.mouseY(), focused);
	}
}
