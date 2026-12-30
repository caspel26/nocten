package dev.caspel.nocten.labymod.v26_3.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;

/**
 * LabyMod entry point of the shared Nocten client on Minecraft 26.3: what the Fabric build does in NoctenClient
 * (tick, keys, first-join welcome, Echo sessions) and in its HUD registrations, called from the addon and mixins.
 */
public final class NoctenLaby {
	private static boolean loaded, enabled = true, inWorld;

	private NoctenLaby() {}

	public static void init() {
		if (loaded) return;
		NoctenState.load();
		loaded = true;
	}

	public static void setEnabled(boolean on) { enabled = on; }

	/** True while Nocten replaces the vanilla hotbar. */
	public static boolean active() { return loaded && enabled; }

	// ---- HUD (called from MixinHud) ----
	public static void hud(GuiGraphicsExtractor g) { if (active()) NoctenHud.extract(g); }

	public static void backdrop(GuiGraphicsExtractor g) { if (active()) Backdrop.hud(g); }

	public static float statusLift(GuiGraphicsExtractor g) { return NoctenHud.statusLift(g.guiHeight()); }

	public static boolean effectsReplaced() { return active() && NoctenState.settings().active().features().effects(); }

	/** The design shows no crosshair under menus (ui/02, ui/07, ui/08). */
	public static boolean hideCrosshair() { return active() && Minecraft.getInstance().gui.screen() != null; }

	/** Shows the Nocten rail (ui/02-pause.png) wherever the game opens its pause menu. */
	public static Screen pauseRail(Screen screen) {
		if (active() && screen instanceof PauseScreen && HubScreen.escapeClosesNexus()) return null;
		return active() && screen instanceof PauseScreen p && p.showsPauseMenu() ? new HubScreen(p) : screen;
	}

	// ---- client loop (called from the addon's listeners) ----
	public static void tick() {
		if (!active()) return;
		Minecraft mc = Minecraft.getInstance();
		boolean now = mc.level != null && mc.player != null;
		if (now != inWorld) {
			inWorld = now;
			if (now) {
				NoctenState.echoStart(mc.getCurrentServer() != null ? mc.getCurrentServer().name : "Singleplayer",
					mc.getCurrentServer() == null ? null : mc.getCurrentServer().ip);
				ShiftController.joined(mc.getCurrentServer() != null ? mc.getCurrentServer().ip : null);
				if (!NoctenState.onboarded()) mc.execute(() -> HudBridge.show(mc, new OnboardingScreen()));
			} else {
				NoctenState.echoEnd();
				NoctenState.saveSeen();
				ShiftController.left();
			}
		}
		while (NoctenClient.openSettings.consumeClick()) if (mc.gui.screen() == null) HudBridge.show(mc, new HubScreen(null));
		while (NoctenClient.openNexus.consumeClick()) if (mc.gui.screen() == null && mc.player != null) NexusController.toggle(mc);
		while (NoctenClient.shiftProfile.consumeClick()) ShiftController.cycle();
		while (NoctenClient.recordHud.consumeClick()) if (mc.gui.screen() == null) HudSignals.toggleRecording();
		while (NoctenClient.addWaypoint.consumeClick()) Waypoints.create(mc);
		while (NoctenClient.mapZoom.consumeClick()) if (mc.gui.screen() == null) Minimap.zoomKey();
		HudSignals.tick(mc);
		NexusController.tick(mc);
		ShiftController.tick(mc);
	}

	public static void shutdown() { if (loaded) NoctenState.saveSeen(); }

	/** From LabyMod's addon settings: opens the Nocten menu on top of the current screen. */
	public static void openHubFromSettings() {
		Minecraft mc = Minecraft.getInstance();
		if (loaded) mc.execute(() -> HudBridge.show(mc, new HubScreen(mc.gui.screen())));
	}
}
