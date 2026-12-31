package dev.caspel.nocten.fabric.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.caspel.nocten.fabric.ChatSkin;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Settings > HUD > Chat style: the black bars behind chat lines become soft tinted glass with a hairline thread. Only
 * the fill call inside the two drawing back-ends of ChatComponent (the HUD chat and the open chat) is wrapped; layout,
 * text, fading, scrolling, click and hover capture (a third back-end that never fills), the trust markers (their own
 * handleTag fill) and the chat lift are untouched. Only pure black fills are taken (backgrounds); the scroll bar keeps
 * its colours. Optional: a miss leaves vanilla's bars.
 */
@Mixin(targets = {"net.minecraft.client.gui.components.ChatComponent$DrawingBackgroundGraphicsAccess",
	"net.minecraft.client.gui.components.ChatComponent$DrawingFocusedGraphicsAccess"})
public abstract class ChatStripMixin {
	@WrapWithCondition(method = "fill(IIIII)V", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V"), require = 0, expect = 0)
	private boolean nocten$strip(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int color) {
		return ChatSkin.strip(g, x0, y0, x1, y1, color);
	}
}
