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
		Backdrop.deferVeil(true);
		loaded = true;
	}

	/**
	 * LabyMod's "Enabled" switch. Off gives the whole game back: the vanilla hotbar and HUD, and the vanilla inventory,
	 * containers, chat and death screen (the skins ask {@link #active()} through ClientPrefs.skinsAllowed). Turning it
	 * off inside a world also ends the Echo session and saves the seen items, as leaving would.
	 */
	public static void setEnabled(boolean on) {
		if (enabled == on) return;
		enabled = on;
		ClientPrefs.skinsAllowed(on);
		if (!on && loaded && inWorld) { inWorld = false; leave(); }
	}

	/** True while Nocten replaces the vanilla hotbar. */
	public static boolean active() { return loaded && enabled; }

	// ---- HUD (called from MixinHud) ----
	public static void hud(GuiGraphicsExtractor g) { if (active()) NoctenHud.extract(g); }

	public static void backdrop(GuiGraphicsExtractor g) { if (active()) Backdrop.hud(g); }

	/** The end of the HUD pass, after LabyMod's widgets: the menu's veil goes over them. */
	public static void lateBackdrop(GuiGraphicsExtractor g) { Backdrop.late(g); }

	public static float statusLift(GuiGraphicsExtractor g) { return VanillaHud.lift(g.guiHeight()); }

	/** The shared rules (VanillaHud) for which vanilla HUD parts stay: parts Nocten turned off after failures, the jump and locator bar. */
	public static boolean vanillaHotbar() { return VanillaHud.hotbar(); }
	public static boolean vanillaHeldItemName() { return VanillaHud.heldItemName(); }
	public static boolean vanillaStatusRows() { return VanillaHud.statusRows(); }
	public static boolean contextBar() { return VanillaHud.contextBar(); }
	public static float contextLift(GuiGraphicsExtractor g) { return VanillaHud.contextLift(g.guiHeight()); }

	public static boolean effectsReplaced() { return active() && !VanillaHud.effects(); }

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
			// the same join and leave steps as the Fabric build's connection events, each guarded
			if (now) ClientLoop.safely(() -> {
				NexusController.close(); // never carry Nexus (or its slot to restore) into another world
				NoctenState.echoStart(mc.getCurrentServer() != null ? mc.getCurrentServer().name : "Singleplayer",
					mc.getCurrentServer() == null ? null : mc.getCurrentServer().ip);
				ShiftController.joined(mc.getCurrentServer() != null ? mc.getCurrentServer().ip : null);
				if (!NoctenState.onboarded()) mc.execute(() -> HudBridge.show(mc, new OnboardingScreen()));
			});
			else leave();
		}
		ClientLoop.tick(mc);
	}

	/** Leaving a world (or turning Nocten off in one): the session ends in Echo, seen items are saved, the map lets go. */
	private static void leave() {
		ClientLoop.safely(() -> { NexusController.close(); NoctenState.echoEnd(); NoctenState.saveSeen(); ShiftController.left(); MapTerrain.release(); });
	}

	public static void shutdown() { if (loaded) NoctenState.saveSeen(); }

	/** From LabyMod's addon settings: opens the Nocten menu on top of the current screen. */
	public static void openHubFromSettings() {
		Minecraft mc = Minecraft.getInstance();
		if (loaded) mc.execute(() -> HudBridge.show(mc, new HubScreen(mc.gui.screen())));
	}
}
