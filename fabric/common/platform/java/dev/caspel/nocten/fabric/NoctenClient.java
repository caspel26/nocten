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
	static net.fabricmc.loader.api.FabricLoader loader() { return net.fabricmc.loader.api.FabricLoader.getInstance(); }

	public static KeyMapping openSettings, openNexus, expandLore, shiftProfile, recordHud, addWaypoint, mapZoom;

	@Override
	public void onInitializeClient() {
		NoctenState.load();
		HudBridge.register();
		HudBridge.hideVanillaHotbar();
		HudBridge.liftStatusRows();
		HudBridge.effectsWrapper();
		openSettings = KeyMappingHelper.registerKeyMapping(
			new KeyMapping("key.nocten.settings", InputConstants.Type.KEYBOARD, InputConstants.KEY_N, KeyMapping.Category.MISC));
		openNexus = KeyMappingHelper.registerKeyMapping(
			new KeyMapping("key.nocten.nexus", InputConstants.Type.KEYBOARD, InputConstants.KEY_V, KeyMapping.Category.MISC));
		expandLore = KeyMappingHelper.registerKeyMapping(
			new KeyMapping("key.nocten.expand", InputConstants.Type.KEYBOARD, InputConstants.KEY_LALT, KeyMapping.Category.MISC));
		shiftProfile = KeyMappingHelper.registerKeyMapping(
			new KeyMapping("key.nocten.shift", InputConstants.Type.KEYBOARD, InputConstants.UNKNOWN.getValue(), KeyMapping.Category.MISC));
		recordHud = KeyMappingHelper.registerKeyMapping(
			new KeyMapping("key.nocten.record", InputConstants.Type.KEYBOARD, InputConstants.UNKNOWN.getValue(), KeyMapping.Category.MISC));
		addWaypoint = KeyMappingHelper.registerKeyMapping(
			new KeyMapping("key.nocten.waypoint", InputConstants.Type.KEYBOARD, InputConstants.KEY_B, KeyMapping.Category.MISC));
		mapZoom = KeyMappingHelper.registerKeyMapping(
			new KeyMapping("key.nocten.mapzoom", InputConstants.Type.KEYBOARD, InputConstants.UNKNOWN.getValue(), KeyMapping.Category.MISC));
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			while (openSettings.consumeClick()) if (mc.gui.screen() == null) HudBridge.show(mc, new HubScreen(null));
			while (openNexus.consumeClick()) if (mc.gui.screen() == null && mc.player != null) NexusController.toggle(mc);
			while (shiftProfile.consumeClick()) ShiftController.cycle();
			while (recordHud.consumeClick()) if (mc.gui.screen() == null) HudSignals.toggleRecording();
			while (addWaypoint.consumeClick()) Waypoints.create(mc);
			while (mapZoom.consumeClick()) if (mc.gui.screen() == null) Minimap.zoomKey();
			HudSignals.tick(mc);
			NexusController.tick(mc);
			ShiftController.tick(mc);
		});
		net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> NoctenState.saveSeen());
		// First world: a one-time welcome.
		ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> {
			NexusController.close(); // never carry Nexus (or its slot to restore) into another world
			NoctenState.echoStart(mc.getCurrentServer() != null ? mc.getCurrentServer().name : "Singleplayer",
					mc.getCurrentServer() == null ? null : mc.getCurrentServer().ip);
			ShiftController.joined(mc.getCurrentServer() != null ? mc.getCurrentServer().ip : null);
			if (!NoctenState.onboarded()) mc.execute(() -> HudBridge.show(mc, new OnboardingScreen()));
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> { NexusController.close(); NoctenState.echoEnd(); NoctenState.saveSeen(); ShiftController.left(); MapTerrain.release(); });
		// Branded entry on the title screen. In game, the pause menu itself becomes the Nocten rail (GuiMixin).
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (screen instanceof TitleScreen)
				Screens.getWidgets(screen).add(HudBridge.entry(6, 6, 66, 18, () -> HudBridge.show(mc, new HubScreen(screen))));
		});
	}
}
