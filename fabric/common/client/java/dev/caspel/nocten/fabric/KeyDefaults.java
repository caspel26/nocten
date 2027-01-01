package dev.caspel.nocten.fabric;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/**
 * Nocten's default keys (N menu, V Nexus, Left Alt full lore, B add a waypoint) are common picks: Simple Voice Chat
 * uses V and N, Xaero's Minimap and JourneyMap use B for their own waypoints. Once per game start, right after every
 * mod has registered its keys, a Nocten key that is still on its default and shares that key with another action is
 * moved to the first key nobody uses (G, H, Y, U, I, J, K, O, Z), or left unbound when none is free, so one press
 * never does two things. Each Nocten action is moved at most once ever (ClientPrefs remembers it): a player who binds
 * it back to its default keeps that choice. What moved is said once, in a toast, and Settings > Keys shows the keys.
 * Like any change made in Settings > Keys, this is saved to the game's options.txt (vanilla's key bindings file).
 */
final class KeyDefaults {
	private static final int[] FREE = {InputConstants.KEY_G, InputConstants.KEY_H, InputConstants.KEY_Y, InputConstants.KEY_U,
		InputConstants.KEY_I, InputConstants.KEY_J, InputConstants.KEY_K, InputConstants.KEY_O, InputConstants.KEY_Z};
	private static boolean done;

	private KeyDefaults() {}

	private static KeyMapping[] ours() {
		return new KeyMapping[] {NoctenClient.openSettings, NoctenClient.openNexus, NoctenClient.expandLore, NoctenClient.addWaypoint,
			NoctenClient.shiftProfile, NoctenClient.recordHud, NoctenClient.mapZoom};
	}

	private static boolean isOurs(KeyMapping k) {
		for (KeyMapping o : ours()) if (o == k) return true;
		return false;
	}

	/** Called from the client tick until it ran once (the options and every mod's key mappings exist by then). */
	static void check(Minecraft mc) {
		// wait for the first resource load: before it the key names are not translated yet (the toast named "key.nocten.settings")
		if (done || mc.options == null || mc.gui == null || mc.gui.overlay() != null) return;
		done = true;
		List<String> moved = new ArrayList<>();
		for (KeyMapping k : ours()) {
			if (k == null || k.isUnbound() || !k.isDefault() || ClientPrefs.keyMoved(k.getName())) continue;
			String clash = clash(mc, k);
			if (clash == null) continue;
			String was = k.getTranslatedKeyMessage().getString();
			int free = freeKey(mc);
			k.setKey(free < 0 ? InputConstants.UNKNOWN : InputConstants.Type.KEYBOARD.getOrCreate(free));
			ClientPrefs.keyMoved(k.getName(), true);
			String name = net.minecraft.network.chat.Component.translatable(k.getName()).getString();
			moved.add(name + " " + was + " → " + (free < 0 ? "unbound" : k.getTranslatedKeyMessage().getString()) + " (" + clash + ")");
		}
		if (moved.isEmpty()) return;
		KeyMapping.resetMapping();
		mc.options.save();
		NoctenState.keysMoved(String.join("; ", moved));
	}

	/**
	 * The game's debug keys (26.4: F3 + B, F3 + N, F3 + V...) are key mappings too, but they act only while F3 is held:
	 * sharing their letter is no conflict (Nocten's N, V and B were moved for them).
	 */
	private static boolean debug(KeyMapping k) { return k.getName().startsWith("key.debug."); }

	/** The name of another action on the same key, or null. */
	private static String clash(Minecraft mc, KeyMapping k) {
		for (KeyMapping o : mc.options.keyMappings)
			if (o != k && !isOurs(o) && !debug(o) && !o.isUnbound() && o.same(k))
				return net.minecraft.network.chat.Component.translatable(o.getName()).getString();
		return null;
	}

	private static int freeKey(Minecraft mc) {
		outer:
		for (int code : FREE) {
			InputConstants.Key key = InputConstants.Type.KEYBOARD.getOrCreate(code);
			for (KeyMapping o : mc.options.keyMappings) if (!o.isUnbound() && !debug(o) && o.matches(key)) continue outer;
			return code;
		}
		return -1;
	}

	/** Test hook: runs the check again on the next tick. */
	static void recheck() { done = false; }
}
