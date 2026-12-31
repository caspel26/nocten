package dev.caspel.nocten.fabric.mixin;

import dev.caspel.nocten.fabric.HudSignals;
import net.minecraft.client.gui.components.BossHealthOverlay;
import net.minecraft.client.gui.components.LerpingBossEvent;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Counts the boss bars on screen so the compass can move below them (it used to be drawn through the Ender Dragon's
 * bar, or hidden with the fight). Reads only: nothing of the overlay is changed or cancelled. A plain mixin with a
 * shadow field, not an accessor interface, so LabyMod takes it as it is.
 */
@Mixin(BossHealthOverlay.class)
public abstract class BossOverlayMixin {
	@Shadow @Final private java.util.Map<java.util.UUID, LerpingBossEvent> events;

	@Inject(method = "update", at = @At("TAIL"), require = 0, expect = 0)
	private void nocten$countOnUpdate(CallbackInfo ci) {
		HudSignals.bossBars = events.size();
	}

	@Inject(method = "reset", at = @At("TAIL"), require = 0, expect = 0)
	private void nocten$countOnReset(CallbackInfo ci) {
		HudSignals.bossBars = events.size();
	}
}
