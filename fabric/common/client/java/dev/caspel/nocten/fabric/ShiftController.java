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
 * within 6 blocks) selects Combat and stays 8 s after the last sign of a fight; otherwise Exploration. A manual choice
 * from the pause rail, or a profile fixed for the current server in Settings > Server, overrides the rules
 * (core {@link Shift}: the override wins until cleared). Switching does not rewrite the settings file.
 */
final class ShiftController {
	record Context(boolean fighting) {}

	private static final Shift<Context> SHIFT = new Shift<>(Settings.EXPLORATION,
		List.of(new Shift.Rule<>(Settings.COMBAT, 10, Context::fighting)));
	private static final CombatWindow FIGHT = new CombatWindow(CombatWindow.DEFAULT_HOLD_MS);
	private static String server;

	private ShiftController() {}

	static void joined(String address) { server = address; FIGHT.reset(); }
	static void left() { server = null; FIGHT.reset(); }

	/** The manual override, or the server's fixed profile, or null when automatic. */
	static String override() {
		String o = ClientPrefs.shiftOverride();
		if (o != null && NoctenState.settings().profiles().containsKey(o)) return o;
		String s = ClientPrefs.serverProfile(server);
		return s != null && NoctenState.settings().profiles().containsKey(s) ? s : null;
	}

	static boolean manual() { return ClientPrefs.shiftOverride() != null; }

	static void tick(Minecraft mc) {
		Player p = mc.player;
		if (p == null) return;
		long now = System.currentTimeMillis();
		boolean signal = p.hurtTime > 0
			|| p.getLastHurtMob() != null && p.tickCount - p.getLastHurtMobTimestamp() < 3
			|| !mc.level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, p.getBoundingBox().inflate(6),
				e -> e instanceof Enemy && e.isAlive()).isEmpty();
		if (signal) FIGHT.signal(now);
		SHIFT.setOverride(override());
		String want = SHIFT.resolve(new Context(FIGHT.active(now)));
		if (!want.equals(NoctenState.settings().activeProfile())) NoctenState.activate(want);
	}

	/** Pause rail: Automatic, then each profile fixed, then Automatic again. */
	static void cycle() {
		var ids = NoctenState.settings().profiles().keySet().stream().sorted(
			java.util.Comparator.comparing((String id) -> !Settings.EXPLORATION.equals(id)).thenComparing(id -> id)).toList();
		String cur = ClientPrefs.shiftOverride();
		int i = cur == null ? -1 : ids.indexOf(cur);
		ClientPrefs.shiftOverride(i + 1 >= ids.size() ? null : ids.get(i + 1));
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null) tick(mc);
		else if (ClientPrefs.shiftOverride() != null) NoctenState.activate(ClientPrefs.shiftOverride());
	}

	static String hint() {
		String name = SettingsScreen.cap(NoctenState.settings().activeProfile());
		return manual() ? name + " · kept" : name;
	}
}
