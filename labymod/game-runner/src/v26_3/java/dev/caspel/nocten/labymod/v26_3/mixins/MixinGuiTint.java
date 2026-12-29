package dev.caspel.nocten.labymod.v26_3.mixins;

import dev.caspel.nocten.labymod.v26_3.client.NoctenTint;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** The recipe book's theme tint on LabyMod: every textured GUI quad goes through innerBlit (same as the Fabric build). */
@Mixin(GuiGraphicsExtractor.class)
public abstract class MixinGuiTint {
  @ModifyVariable(method = "innerBlit", at = @At("HEAD"), argsOnly = true, ordinal = 4)
  private int nocten$tint(int color) { return NoctenTint.apply(color); }
}
