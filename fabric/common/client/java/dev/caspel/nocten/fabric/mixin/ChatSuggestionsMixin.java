package dev.caspel.nocten.fabric.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.caspel.nocten.fabric.ChatSkin;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Settings > HUD > Chat style: the dark rows behind command suggestions and command usage in the chat take the chat's
 * glass. Only fills in the list's dark fill colour are taken (the dotted "more" marks stay white) and only while the
 * chat screen is open (command blocks keep theirs). Selection, scrolling, Tab, tooltips and text stay vanilla. Optional.
 */
@Mixin(targets = {"net.minecraft.client.gui.components.CommandSuggestions$SuggestionsList", "net.minecraft.client.gui.components.CommandSuggestions"})
public abstract class ChatSuggestionsMixin {
	@WrapWithCondition(method = {"extractRenderState", "extractUsage"}, at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V"), require = 0, expect = 0)
	private boolean nocten$row(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int color) {
		return ChatSkin.suggestion(g, x0, y0, x1, y1, color);
	}
}
