package dev.caspel.nocten.fabric.mixin;

import dev.caspel.nocten.fabric.NoctenTint;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Every textured GUI quad goes through innerBlit: the colour is where NoctenTint multiplies (only while a tint is set). */
@Mixin(GuiGraphicsExtractor.class)
public abstract class GuiTintMixin {
	@ModifyVariable(method = "innerBlit", at = @At("HEAD"), argsOnly = true, ordinal = 4)
	private int nocten$tint(int color) { return NoctenTint.apply(color); }
}
