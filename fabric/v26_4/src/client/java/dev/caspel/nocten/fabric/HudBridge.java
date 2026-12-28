package dev.caspel.nocten.fabric;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.resources.Identifier;


/** Minecraft 26.4.x: HUD callbacks receive only the GuiGraphicsExtractor. */
final class HudBridge {
	static void register() {
		HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("nocten", "hud"), NoctenHud::extract);
	}

	static void hideVanillaHotbar() {
		HudElementRegistry.replaceElement(VanillaHudElements.HOTBAR, prev -> (g) -> {});
		HudElementRegistry.replaceElement(VanillaHudElements.HELD_ITEM_TOOLTIP, prev -> (g) -> {});
	}
}
