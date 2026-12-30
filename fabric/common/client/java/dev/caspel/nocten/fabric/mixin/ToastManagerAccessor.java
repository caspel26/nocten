package dev.caspel.nocten.fabric.mixin;

import java.util.BitSet;
import net.minecraft.client.gui.components.toasts.ToastManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Which of the vanilla toast slots (32 GUI units each, from the top right) are in use, so the minimap can make room. */
@Mixin(ToastManager.class)
public interface ToastManagerAccessor {
	@Accessor("occupiedSlots")
	BitSet nocten$occupiedSlots();
}
