package dev.caspel.nocten.labymod.v26_3.mixins;

import dev.caspel.nocten.labymod.v26_3.client.NoctenLaby;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Shows the Nocten inventory skin (Settings > HUD > Nocten inventory) and the Nocten rail (ui/02-pause.png) wherever the game opens its pause menu, as the Fabric GuiMixin does. */
@Mixin(Gui.class)
public abstract class MixinGui {

  @ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
  private Screen nocten$pauseRail(Screen screen) {
    return NoctenLaby.pauseRail(dev.caspel.nocten.labymod.v26_3.client.NoctenState.inventoryScreen(screen));
  }
}
