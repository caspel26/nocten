package dev.caspel.nocten.fabric.mixin;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** 26.3: the tinted texture-view blit is private; Nocten needs it to fade the sharp world copy in (SharpWorld). */
@Mixin(GuiGraphicsExtractor.class)
public interface GuiBlitInvoker {
	@Invoker("innerBlit")
	void nocten$innerBlit(RenderPipeline pipeline, GpuTextureView view, GpuSampler sampler, int x0, int y0, int x1, int y1,
		float u0, float u1, float v0, float v1, int color);
}
