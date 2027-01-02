package dev.caspel.nocten.labymod.v26_3.mixins;

import dev.caspel.nocten.labymod.v26_3.client.NoctenLaby;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The end of the HUD pass. LabyMod draws its widgets (Keystrokes, FPS, coordinates...) at the end of
 * {@code extractRenderState}; a Nocten menu's veil must go over them, so it is drawn here, after LabyMod's own
 * injection (higher priority number: applied later). If this hook never runs the screen draws its veil itself.
 */
@Mixin(value = Hud.class, priority = 3000)
public abstract class MixinHudLate {
  @Inject(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V",
      at = @At("RETURN"), require = 0, expect = 0)
  private void nocten$lateBackdrop(GuiGraphicsExtractor g, DeltaTracker delta, CallbackInfo ci) {
    NoctenLaby.lateBackdrop(g);
  }
}
