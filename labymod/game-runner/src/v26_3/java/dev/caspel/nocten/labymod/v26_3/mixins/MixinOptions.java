package dev.caspel.nocten.labymod.v26_3.mixins;

import dev.caspel.nocten.labymod.v26_3.client.NoctenClient;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Options;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Registers Nocten's key mappings with vanilla's Options, as Fabric API's KeyMappingHelper does on Fabric. */
@Mixin(Options.class)
public abstract class MixinOptions {

  @Shadow @Final @Mutable
  public KeyMapping[] keyMappings;

  @Inject(method = "load", at = @At("HEAD"))
  private void nocten$keyMappings(CallbackInfo ci) {
    this.keyMappings = NoctenClient.withNocten(this.keyMappings);
  }
}
