package dev.caspel.nocten.labymod.v26_3.mixins;

import dev.caspel.nocten.labymod.v26_3.client.NoctenState;
import net.minecraft.client.Options;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Theme > Material > Blur on LabyMod: the blur radius read while a Nocten screen is open (same as the Fabric build). */
@Mixin(Options.class)
public abstract class MixinOptionsBlur {
  @Inject(method = "getMenuBackgroundBlurriness", at = @At("RETURN"), cancellable = true)
  private void nocten$themeBlur(CallbackInfoReturnable<Integer> cir) {
    int v = cir.getReturnValueI();
    int n = NoctenState.menuBlur(v);
    if (n != v) cir.setReturnValue(n);
  }
}
