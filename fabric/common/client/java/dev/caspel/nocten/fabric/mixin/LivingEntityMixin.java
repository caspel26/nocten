package dev.caspel.nocten.fabric.mixin;

import dev.caspel.nocten.fabric.HudSignals;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The client's damage event carries where the damage came from (the attacker, the arrow's shooter, an explosion):
 * the HUD's damage direction arc points there. Read only; the event goes on unchanged.
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
	@Inject(method = "handleDamageEvent", at = @At("HEAD"))
	private void nocten$damageDirection(DamageSource source, CallbackInfo ci) {
		HudSignals.damaged((LivingEntity) (Object) this, source);
	}
}
