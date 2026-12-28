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

	/** Walks styled text runs. Renamed to visitUnbounded in 26.4. */
	static void visitStyled(net.minecraft.network.chat.Component c, net.minecraft.network.chat.FormattedText.StyledContentConsumer<net.minecraft.util.Unit> sink) {
		c.visit(sink, net.minecraft.network.chat.Style.EMPTY);
	}
}
