package dev.caspel.nocten.fabric.mixin;

import dev.caspel.nocten.fabric.MapUpdates;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A block changed on the client (placed, broken, updated by the server): the minimap reads that chunk again soon
 * instead of waiting for its next pass. Read only; the update goes on unchanged. The same in 26.3 and 26.4.
 */
@Mixin(ClientLevel.class)
public abstract class ClientLevelMixin {
	@Inject(method = "sendBlockUpdated", at = @At("HEAD"))
	private void nocten$minimapDirty(BlockPos pos, BlockState old, BlockState now, int flags, CallbackInfo ci) {
		if (old != now) MapUpdates.changed(pos.getX(), pos.getZ());
	}
}
