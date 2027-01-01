package dev.caspel.nocten.fabric;

import dev.caspel.nocten.core.CombatWindow;
import dev.caspel.nocten.core.Settings;
import dev.caspel.nocten.core.Shift;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;

/**
 * Shift (ui/05): picks the HUD profile from what is happening. "Fighting" (taking or dealing damage, or a hostile mob
 * within 6 blocks) selects Combat and stays 8 s (Settings > Profiles > Return delay) after the last sign of a fight; otherwise Exploration.
 *
 * <p>Precedence, the most recent explicit choice first:
 * <ol>
 *   <li>a profile kept by hand (the pause rail's Shift entry, the Switch profile key or the Nexus Shift command), kept
 *       across worlds and restarts until changed back to Automatic;</li>
 *   <li>the profile fixed for this server in Settings > Profiles > Server profiles: joining that server applies it and clears a profile
 *       kept by hand, so the server's choice is never silently ignored;</li>
 *   <li>otherwise the rules above (Automatic).</li>
 * </ol>
 * Whatever profile is active, the HUD hides the navigation (compass, minimap, clock) only during an actual fight
 * ({@link #fighting()}), never just because Combat is kept. Switching does not rewrite the settings file.
 */
final class ShiftController {
	record Context(boolean fighting) {}

	private static final Shift<Context> SHIFT = new Shift<>(Settings.EXPLORATION,
		List.of(new Shift.Rule<>(Settings.COMBAT, 10, Context::fighting)));
	private static final CombatWindow FIGHT = new CombatWindow(CombatWindow.DEFAULT_HOLD_MS);
	private static String server;

	private ShiftController() {}

	static void joined(String address) {
		server = address;
		FIGHT.reset();
		// the server's own profile (Settings > Profiles > Server profiles) wins over a profile kept by hand elsewhere
		if (ClientPrefs.serverProfile(address) != null && ClientPrefs.shiftOverride() != null) ClientPrefs.shiftOverride(null);
	}
	static void left() { server = null; FIGHT.reset(); }

	/** The manual override, or the server's fixed profile, or null when automatic. */
	static String override() {
		String o = ClientPrefs.shiftOverride();
		if (o != null && NoctenState.settings().profiles().containsKey(o)) return o;
		String s = ClientPrefs.serverProfile(server);
		return s != null && NoctenState.settings().profiles().containsKey(s) ? s : null;
	}

	static boolean manual() { return ClientPrefs.shiftOverride() != null; }

	/** True during a fight (hurt, hitting, or a hostile mob close), the 8 s hold included, whichever profile is active. */
	static boolean fighting() { return FIGHT.active(System.currentTimeMillis()); }

	/** The server the player is on (its address), or null. */
	static String server() { return server; }

	static void tick(Minecraft mc) {
		Player p = mc.player;
		if (p == null) return;
		long now = System.currentTimeMillis();
		long hold = ClientPrefs.returnDelay() * 1000L; // Settings > Profiles > Return delay
		if (FIGHT.holdMs() != hold) FIGHT.hold(hold);
		boolean signal = p.hurtTime > 0
			|| p.getLastHurtMob() != null && p.tickCount - p.getLastHurtMobTimestamp() < 3
			|| !mc.level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, p.getBoundingBox().inflate(6),
				e -> e instanceof Enemy && e.isAlive()).isEmpty();
		if (signal) FIGHT.signal(now);
		SHIFT.setOverride(override());
		String want = SHIFT.resolve(new Context(FIGHT.active(now)));
		if (!want.equals(NoctenState.settings().activeProfile())) NoctenState.activate(want);
	}

	/** The profiles in Shift's order: Exploration first, then the others by id. */
	static List<String> profiles() {
		return NoctenState.settings().profiles().keySet().stream().sorted(
			java.util.Comparator.comparing((String id) -> !Settings.EXPLORATION.equals(id)).thenComparing(id -> id)).toList();
	}

	/** Pause rail: Automatic, then each profile fixed, then Automatic again. */
	static void cycle() { step(1); }

	/** Steps the mode by {@code d} through Automatic and each profile kept (the rail's Shift control, Left / Right). */
	static void step(int d) {
		var ids = profiles();
		String cur = ClientPrefs.shiftOverride();
		int i = cur == null ? 0 : ids.indexOf(cur) + 1;
		int to = Math.floorMod(i + d, ids.size() + 1);
		keep(to == 0 ? null : ids.get(to - 1));
	}

	/** The mode as an index: 0 Automatic, then 1 + the index of the profile kept in {@link #profiles()}. */
	static int mode() {
		String cur = ClientPrefs.shiftOverride();
		return cur == null ? 0 : Math.max(0, profiles().indexOf(cur) + 1);
	}

	/** Keeps {@code profile} by hand (null: Automatic) and applies it now, as the Shift mode row and the rail do. */
	static void keep(String profile) {
		ClientPrefs.shiftOverride(profile);
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null) tick(mc);
		else if (profile != null) NoctenState.activate(profile);
	}

	/** Why the active profile is the active one: kept by hand, fixed for this server, or chosen by Shift. */
	static String source() {
		if (manual()) return "Kept by hand";
		if (ClientPrefs.serverProfile(server) != null) return "Set for this server";
		return fighting() ? "Chosen by Shift: fighting" : "Chosen by Shift";
	}

	static String hint() {
		String name = SettingsScreen.cap(NoctenState.settings().activeProfile());
		return manual() ? name + " · kept" : name;
	}
}
