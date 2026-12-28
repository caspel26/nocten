package dev.caspel.nocten.fabric;

import net.fabricmc.api.ClientModInitializer;

public final class NoctenClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		HudBridge.register();
		HudBridge.hideVanillaHotbar();
	}
}
