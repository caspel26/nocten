package dev.caspel.nocten.fabric.mixin;

import dev.caspel.nocten.fabric.HudSignals;
import net.minecraft.client.gui.components.ChatComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Lifts the vanilla chat above the Nocten hearts row. The thread hotbar is taller than vanilla's, so chat anchored at
 * vanilla's "screen height - 40" covered the hearts. Every chat layout (the HUD chat, the open chat screen and the
 * click capture that finds the component under the pointer) goes through this one private method with the screen
 * height as its first int, so lowering that height moves drawing and clicking together. Only an argument changes:
 * no method is cancelled, and the lift is 0 whenever the Nocten HUD did not draw this frame.
 */
@Mixin(ChatComponent.class)
public abstract class ChatLiftMixin {
	@ModifyVariable(method = "extractRenderState(Lnet/minecraft/client/gui/components/ChatComponent$ChatGraphicsAccess;IILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;)V",
			at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0, expect = 0)
	private int nocten$lift(int guiHeight) {
		return guiHeight - HudSignals.chatLift();
	}
}
