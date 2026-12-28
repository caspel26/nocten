package dev.caspel.nocten.fabric.mixin;

import dev.caspel.nocten.fabric.NoctenState;
import net.minecraft.client.Options;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Theme > Material > Blur: the blur radius while a Nocten screen is open. Only the value read for rendering changes;
 * the vanilla option, and options.txt, are untouched. A vanilla setting of 0 (blur off) always wins.
 */
@Mixin(Options.class)
public abstract class OptionsBlurMixin {
	@Inject(method = "getMenuBackgroundBlurriness", at = @At("RETURN"), cancellable = true)
	private void nocten$themeBlur(CallbackInfoReturnable<Integer> cir) {
		int v = cir.getReturnValueI();
		int n = NoctenState.menuBlur(v);
		if (n != v) cir.setReturnValue(n);
	}
}
