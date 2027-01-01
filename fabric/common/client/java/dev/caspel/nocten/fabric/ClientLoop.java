package dev.caspel.nocten.fabric;

import net.minecraft.client.Minecraft;

/**
 * The client tick both loaders run (Fabric's END_CLIENT_TICK, LabyMod's tick listener): Nocten's keys, then the HUD
 * signals, Nexus and Shift. Each step is guarded on its own ({@link Guard}): a failure is logged, and a step that keeps
 * failing stops for the session while the game and the other steps go on.
 */
public final class ClientLoop {
	private ClientLoop() {}

	public static void tick(Minecraft mc) {
		if (Guard.on(Guard.TICK)) {
			try {
				Guard.probe(Guard.TICK);
				KeyDefaults.check(mc); // once: Nocten keys off defaults another mod also uses
				while (NoctenClient.openSettings.consumeClick()) if (mc.gui.screen() == null) HudBridge.show(mc, new HubScreen(null));
				while (NoctenClient.openNexus.consumeClick()) if (mc.gui.screen() == null && mc.player != null) NexusController.toggle(mc);
				while (NoctenClient.shiftProfile.consumeClick()) ShiftController.cycle();
				while (NoctenClient.recordHud.consumeClick()) if (mc.gui.screen() == null) HudSignals.toggleRecording();
				while (NoctenClient.addWaypoint.consumeClick()) Waypoints.create(mc);
				while (NoctenClient.mapZoom.consumeClick()) if (mc.gui.screen() == null) Minimap.zoomKey();
				NoctenState.showNotices(mc); // a damaged file's one-time notice, as the game's own toast
			} catch (RuntimeException | LinkageError e) { Guard.fail(Guard.TICK, e); }
		}
		if (Guard.on(Guard.SIGNALS)) {
			try { HudSignals.tick(mc); } catch (RuntimeException | LinkageError e) { Guard.fail(Guard.SIGNALS, e); }
		}
		if (Guard.on(Guard.NEXUS)) {
			try { NexusController.tick(mc); } catch (RuntimeException | LinkageError e) { NexusController.close(); Guard.fail(Guard.NEXUS, e); }
		} else if (NexusController.open()) NexusController.close();
		if (Guard.on(Guard.SHIFT)) {
			try { Guard.probe(Guard.SHIFT); ShiftController.tick(mc); } catch (RuntimeException | LinkageError e) { Guard.fail(Guard.SHIFT, e); }
		}
	}

	/** Runs a one-off hook (join, leave, shutdown) without letting it end the session. */
	public static void safely(Runnable hook) {
		try { hook.run(); } catch (RuntimeException | LinkageError e) { Guard.fail(Guard.TICK, e); }
	}
}
