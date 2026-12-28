package dev.caspel.nocten.fabric;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.TitleScreen;

public final class NoctenClient implements ClientModInitializer {
	public static KeyMapping openSettings, openNexus;

	@Override
	public void onInitializeClient() {
		NoctenState.load();
		HudBridge.register();
		HudBridge.hideVanillaHotbar();
		HudBridge.liftStatusRows();
		HudBridge.effectsWrapper();
		openSettings = KeyMappingHelper.registerKeyMapping(
			new KeyMapping("key.nocten.settings", InputConstants.Type.KEYBOARD, 78 /* N */, KeyMapping.Category.MISC));
		openNexus = KeyMappingHelper.registerKeyMapping(
			new KeyMapping("key.nocten.nexus", InputConstants.Type.KEYBOARD, 86 /* V */, KeyMapping.Category.MISC));
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			while (openSettings.consumeClick()) if (mc.gui.screen() == null) HudBridge.show(mc, new HubScreen(null));
			while (openNexus.consumeClick()) if (mc.gui.screen() == null && mc.player != null) NexusController.toggle(mc);
			NexusController.tick(mc);
		});
		// First world: a one-time welcome.
		ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> {
			NoctenState.echoStart(mc.getCurrentServer() != null ? mc.getCurrentServer().name : "Singleplayer");
			if (!NoctenState.onboarded()) mc.execute(() -> HudBridge.show(mc, new OnboardingScreen()));
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> NoctenState.echoEnd());
		// Branded entry on the title screen. In game, the pause menu itself becomes the Nocten rail (GuiMixin).
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (screen instanceof TitleScreen)
				Screens.getWidgets(screen).add(HudBridge.entry(6, 6, 66, 18, () -> HudBridge.show(mc, new HubScreen(screen))));
		});
	}
}
