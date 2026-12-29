package dev.caspel.nocten.labymod.v26_3.mixins;

import dev.caspel.nocten.labymod.v26_3.client.PrismRuntime;
import java.util.List;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.repository.PackRepository;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Prism on LabyMod: the same hook as the Fabric build's PackRepositoryMixin. The list handed to the resource manager is
 * passed through the active Prism mix; the repository's selection, options.txt and the pack files are never touched.
 */
@Mixin(PackRepository.class)
public abstract class MixinPackRepository {
  @Inject(method = "openAllSelected", at = @At("RETURN"), cancellable = true)
  private void nocten$prism(CallbackInfoReturnable<List<PackResources>> cir) {
    List<PackResources> mixed = PrismRuntime.apply((PackRepository) (Object) this, cir.getReturnValue());
    if (mixed != cir.getReturnValue()) cir.setReturnValue(mixed);
  }
}
