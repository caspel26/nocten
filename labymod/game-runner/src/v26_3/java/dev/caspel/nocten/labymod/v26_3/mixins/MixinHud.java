package dev.caspel.nocten.labymod.v26_3.mixins;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.caspel.nocten.labymod.v26_3.client.NoctenLaby;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.contextualbar.ContextualBar;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Minecraft 26.3: the same HUD changes the Fabric build makes through Fabric's HudElementRegistry
 * (fabric/v26_3 HudBridge). LabyMod 4's version-independent API has no way to hide the vanilla hotbar,
 * so this is done with a version mixin, as documented for LabyMod addons.
 */
@Mixin(Hud.class)
public abstract class MixinHud {

  // HOTBAR: replaced by the Nocten thread, slots and node.
  @Inject(method = "extractItemHotbar", at = @At("HEAD"), cancellable = true)
  private void nocten$hotbar(GuiGraphicsExtractor g, DeltaTracker delta, CallbackInfo ci) {
    if (NoctenLaby.active() && !NoctenLaby.vanillaHotbar()) ci.cancel();
  }

  // HELD_ITEM_TOOLTIP: replaced by the lore pennant.
  @Inject(method = "extractSelectedItemName", at = @At("HEAD"), cancellable = true)
  private void nocten$heldItemName(GuiGraphicsExtractor g, CallbackInfo ci) {
    if (NoctenLaby.active() && !NoctenLaby.vanillaHeldItemName()) ci.cancel();
  }

  // INFO_BAR (experience / locator / jump bar) and EXPERIENCE_LEVEL: experience is drawn on the thread. The jump
  // charge and the locator bar are not Nocten's: while one shows, the game's bar stays, lifted clear of the thread.
  @WrapOperation(method = "extractHotbarAndDecorations", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/client/gui/contextualbar/ContextualBar;extractBackground(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V"))
  private void nocten$infoBarBackground(ContextualBar bar, GuiGraphicsExtractor g, DeltaTracker delta, Operation<Void> original) {
    nocten$contextBar(bar, g, delta, original);
  }

  @WrapOperation(method = "extractHotbarAndDecorations", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/client/gui/contextualbar/ContextualBar;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V"))
  private void nocten$infoBar(ContextualBar bar, GuiGraphicsExtractor g, DeltaTracker delta, Operation<Void> original) {
    nocten$contextBar(bar, g, delta, original);
  }

  private static void nocten$contextBar(ContextualBar bar, GuiGraphicsExtractor g, DeltaTracker delta, Operation<Void> original) {
    if (!NoctenLaby.active() || NoctenLaby.vanillaHotbar()) {
      original.call(bar, g, delta);
      return;
    }
    if (!NoctenLaby.contextBar()) return;
    g.pose().pushMatrix();
    g.pose().translate(0f, NoctenLaby.contextLift(g));
    original.call(bar, g, delta);
    g.pose().popMatrix();
  }

  @WrapWithCondition(method = "extractHotbarAndDecorations", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/client/gui/contextualbar/ContextualBar;extractExperienceLevel(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;I)V"))
  private boolean nocten$experienceLevel(GuiGraphicsExtractor g, Font font, int level) {
    return !NoctenLaby.active() || NoctenLaby.vanillaHotbar();
  }

  // HEALTH / ARMOR / FOOD: drawn by Nocten (StatusRows), so the vanilla rows are removed.
  @WrapWithCondition(method = "extractPlayerHealth", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/client/gui/Hud;extractArmor(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/world/entity/player/Player;IIII)V"))
  private static boolean nocten$armor(GuiGraphicsExtractor g, Player player, int a, int b, int c, int d) {
    return !NoctenLaby.active() || NoctenLaby.vanillaStatusRows();
  }

  @WrapWithCondition(method = "extractPlayerHealth", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/client/gui/Hud;extractHearts(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/world/entity/player/Player;IIIIFIIIZ)V"))
  private boolean nocten$hearts(Hud hud, GuiGraphicsExtractor g, Player player, int a, int b, int c, int d, float e, int f, int h, int i, boolean j) {
    return !NoctenLaby.active() || NoctenLaby.vanillaStatusRows();
  }

  @WrapWithCondition(method = "extractPlayerHealth", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/client/gui/Hud;extractFood(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/world/entity/player/Player;II)V"))
  private boolean nocten$food(Hud hud, GuiGraphicsExtractor g, Player player, int a, int b) {
    return !NoctenLaby.active() || NoctenLaby.vanillaStatusRows();
  }

  // AIR / MOUNT_HEALTH: stay vanilla, moved up to the design's row height above the thread.
  @WrapOperation(method = "extractPlayerHealth", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/client/gui/Hud;extractAirBubbles(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/world/entity/player/Player;III)V"))
  private void nocten$liftAir(Hud hud, GuiGraphicsExtractor g, Player player, int a, int b, int c, Operation<Void> original) {
    if (!NoctenLaby.active()) {
      original.call(hud, g, player, a, b, c);
      return;
    }
    g.pose().pushMatrix();
    g.pose().translate(0f, NoctenLaby.statusLift(g));
    original.call(hud, g, player, a, b, c);
    g.pose().popMatrix();
  }

  @WrapOperation(method = "extractHotbarAndDecorations", at = @At(value = "INVOKE",
      target = "Lnet/minecraft/client/gui/Hud;extractVehicleHealth(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V"))
  private void nocten$liftVehicleRow(Hud hud, GuiGraphicsExtractor g, Operation<Void> original) {
    if (!NoctenLaby.active()) {
      original.call(hud, g);
      return;
    }
    g.pose().pushMatrix();
    g.pose().translate(0f, NoctenLaby.statusLift(g));
    original.call(hud, g);
    g.pose().popMatrix();
  }

  // MOB_EFFECTS: Nocten draws its own effect list when the effects module is on.
  @Inject(method = "extractEffects", at = @At("HEAD"), cancellable = true)
  private void nocten$effects(GuiGraphicsExtractor g, DeltaTracker delta, CallbackInfo ci) {
    if (NoctenLaby.effectsReplaced()) ci.cancel();
  }

  // CROSSHAIR: hidden under menus.
  @Inject(method = "extractCrosshair", at = @At("HEAD"), cancellable = true)
  private void nocten$crosshair(GuiGraphicsExtractor g, DeltaTracker delta, CallbackInfo ci) {
    if (NoctenLaby.hideCrosshair()) ci.cancel();
  }

  // Backdrop layer, right after vanilla's camera overlays (Fabric: after MISC_OVERLAYS).
  @Inject(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V",
      at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Hud;extractCrosshair(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V"))
  private void nocten$backdrop(GuiGraphicsExtractor g, DeltaTracker delta, CallbackInfo ci) {
    NoctenLaby.backdrop(g);
  }

  // The Nocten HUD layer, right before chat (Fabric: attachElementBefore(CHAT)).
  @Inject(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V",
      at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Hud;extractChat(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V"))
  private void nocten$hud(GuiGraphicsExtractor g, DeltaTracker delta, CallbackInfo ci) {
    NoctenLaby.hud(g);
  }
}
