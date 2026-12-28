package dev.caspel.nocten.fabric;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;

public final class NoctenClient implements ClientModInitializer {
	static KeyMapping openSettings;

	@Override
	public void onInitializeClient() {
		NoctenState.load();
		HudBridge.register();
		HudBridge.hideVanillaHotbar();
		HudBridge.liftStatusRows();
		HudBridge.effectsWrapper();
		openSettings = KeyMappingHelper.registerKeyMapping(
			new KeyMapping("key.nocten.settings", InputConstants.Type.KEYBOARD, 78 /* N */, KeyMapping.Category.MISC));
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			while (openSettings.consumeClick()) if (mc.gui.screen() == null) SettingsScreen.open();
		});
	}
}
