package dev.caspel.nocten.fabric.mixin;

import dev.caspel.nocten.fabric.ContainerSkin;
import dev.caspel.nocten.fabric.StationSkin;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 26.3: the work stations' sprite swap. Every blitSprite by id reaches one of these two overloads; StationSkin.sprite
 * returns at once unless a skinned work station is open and the id is one of its known vanilla sprites, which it then
 * draws in the Nocten language in the same rectangle (vanilla's blit is skipped for that call only). The marker is
 * there only when both injections applied, and ContainerSkin.owns requires it for the work stations.
 */
@Mixin(GuiGraphicsExtractor.class)
public abstract class StationSpriteMixin implements ContainerSkin.SpriteHooked {
	@Inject(method = "blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIII)V", at = @At("HEAD"), cancellable = true)
	private void nocten$sprite(RenderPipeline p, Identifier id, int x, int y, int w, int h, int color, CallbackInfo ci) {
		if (StationSkin.sprite((GuiGraphicsExtractor) (Object) this, id, x, y, w, h)) ci.cancel();
	}

	@Inject(method = "blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIIIIIII)V", at = @At("HEAD"), cancellable = true)
	private void nocten$region(RenderPipeline p, Identifier id, int sw, int sh, int u, int v, int x, int y, int w, int h, int color, CallbackInfo ci) {
		if (StationSkin.spriteRegion((GuiGraphicsExtractor) (Object) this, id, sw, sh, u, v, x, y, w, h)) ci.cancel();
	}
}
