package dev.caspel.nocten.fabric.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.caspel.nocten.fabric.ChatSkin;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Settings > HUD > Chat style: the flat bar behind the chat input becomes a glass field with the Nocten focus ring.
 * Only that one fill (the first in ChatScreen's render) is wrapped; the EditBox (text, caret, formatting, IME), the
 * command suggestions and the screen's input handling stay vanilla. Optional: a miss leaves vanilla's bar.
 */
@Mixin(ChatScreen.class)
public abstract class ChatInputMixin {
	@WrapWithCondition(method = "extractRenderState", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V", ordinal = 0), require = 0, expect = 0)
	private boolean nocten$field(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int color) {
		return ChatSkin.input(g, x0, y0, x1, y1, color);
	}
}
