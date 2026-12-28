package dev.caspel.nocten.fabric;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.resources.Identifier;


/** Minecraft 26.3: HUD callbacks also receive a DeltaTracker. */
final class HudBridge {
	static void register() {
		HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("nocten", "hud"), (g, delta) -> NoctenHud.extract(g));
	}

	static void hideVanillaHotbar() {
		HudElementRegistry.replaceElement(VanillaHudElements.HOTBAR, prev -> (g, d) -> {});
		HudElementRegistry.replaceElement(VanillaHudElements.HELD_ITEM_TOOLTIP, prev -> (g, d) -> {});
	}
}
