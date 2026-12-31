package dev.caspel.nocten.fabric.mixin;

import dev.caspel.nocten.fabric.SharpWorld;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import dev.caspel.nocten.fabric.NoctenState;

/** Copies the finished world frame (hand included) before the GUI draws and blurs over it. See {@link SharpWorld}. */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
	@Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/render/GuiRenderer;render()V"))
	private void nocten$captureSharpWorld(CallbackInfo ci) {
		SharpWorld.capture();
	}

	/** The Nocten inventory hides the first-person hand while it is open (the portal shows the player instead). */
	@Inject(method = "renderItemInHand", at = @At("HEAD"), cancellable = true, require = 0, expect = 0)
	private void nocten$hideHand(CallbackInfo ci) {
		if (NoctenState.inventoryOpen()) ci.cancel();
	}
}
