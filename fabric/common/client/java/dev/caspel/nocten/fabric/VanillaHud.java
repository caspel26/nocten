package dev.caspel.nocten.fabric;

import net.minecraft.client.Minecraft;

/**
 * Which of the game's own HUD parts Nocten leaves on screen this frame. Both loaders' HUD hooks (Fabric's HudBridge,
 * LabyMod's MixinHud) ask here, so the rules are the same everywhere:
 * <ul>
 *   <li>a part Nocten stopped drawing after repeated failures ({@link Guard}) gets the game's own back;</li>
 *   <li>the contextual bar (a horse's, camel's or llama's jump charge, and the 1.21.6+ locator bar of other players) is
 *       not something Nocten draws, so while one is active the game's bar stays, lifted clear of the thread.</li>
 * </ul>
 */
public final class VanillaHud {
	private VanillaHud() {}

	/** The game's hotbar, experience bar and level: only when the Nocten hotbar is off for this session. */
	public static boolean hotbar() { return !Guard.on(Guard.HOTBAR); }

	/** The game's hearts, armour and food rows. */
	public static boolean statusRows() { return hotbar() || !Guard.on(Guard.STATUS); }

	/** The game's held item name above the hotbar (Nocten's item lore replaces it). */
	public static boolean heldItemName() { return hotbar() || !Guard.on(Guard.LORE); }

	/** The game's status effect icons: Settings > HUD > Status effects off, or Nocten's pills off for the session. */
	public static boolean effects() {
		return hotbar() || !Guard.on(Guard.EFFECTS) || !NoctenState.settings().active().features().effects();
	}

	/**
	 * True while the game would show its jump bar (riding something that jumps) or its locator bar (waypoints of other
	 * players): Nocten then keeps the game's contextual bar, lifted ({@link #lift}). Reads two fields, no allocation.
	 */
	public static boolean contextBar() {
		if (hotbar()) return false; // drawn where the game puts it, with its own hotbar
		var mc = Minecraft.getInstance();
		var p = mc.player;
		if (p == null) return false;
		if (p.jumpableVehicle() != null) return true;
		return p.connection != null && p.connection.getWaypointManager().hasWaypoints();
	}

	/** GUI units the lifted vanilla rows (air bubbles, a mount's health) move by; 0 with the vanilla hotbar. */
	public static float lift(int guiHeight) { return hotbar() ? 0 : NoctenHud.statusLift(guiHeight); }

	/**
	 * GUI units the contextual bar moves by: up over the status rows (10 GUI units a row, as vanilla stacks them), clear of
	 * the thread, its items and the hearts. Riding, the rows are the mount's health (up to three rows for 30 hearts);
	 * otherwise the bar takes the row over the hearts, where the air bubbles would be.
	 */
	public static float contextLift(int guiHeight) {
		if (hotbar()) return 0;
		int rows = 1;
		var p = Minecraft.getInstance().player;
		if (p != null && p.getVehicle() instanceof net.minecraft.world.entity.LivingEntity v) {
			int hearts = Math.min(30, (int) (v.getMaxHealth() + 0.5f) / 2);
			rows = Math.max(1, (hearts + 9) / 10);
		}
		return NoctenHud.statusLift(guiHeight) - 10 - 10 * rows;
	}
}
