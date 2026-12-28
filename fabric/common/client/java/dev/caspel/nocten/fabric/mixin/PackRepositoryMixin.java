package dev.caspel.nocten.fabric.mixin;

import dev.caspel.nocten.fabric.PrismRuntime;
import java.util.List;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.repository.PackRepository;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Prism: when the client opens its selected resource packs for a reload (startup, F3+T, the Resource Packs screen,
 * Prism's "Reload to apply"), the list is passed through the active Prism mix. Only the in-memory list handed to the
 * resource manager changes; the repository's selection, options.txt and the pack files are never touched. Data pack
 * repositories (the integrated server) are left alone.
 */
@Mixin(PackRepository.class)
public abstract class PackRepositoryMixin {
	@Inject(method = "openAllSelected", at = @At("RETURN"), cancellable = true)
	private void nocten$prism(CallbackInfoReturnable<List<PackResources>> cir) {
		List<PackResources> mixed = PrismRuntime.apply((PackRepository) (Object) this, cir.getReturnValue());
		if (mixed != cir.getReturnValue()) cir.setReturnValue(mixed);
	}
}
