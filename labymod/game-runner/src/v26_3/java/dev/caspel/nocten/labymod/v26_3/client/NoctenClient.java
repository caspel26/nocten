package dev.caspel.nocten.labymod.v26_3.client;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.Arrays;
import net.minecraft.client.KeyMapping;

/**
 * LabyMod counterpart of the Fabric build's NoctenClient: the same seven vanilla key mappings (same ids, defaults and
 * category), so they show in Controls, are saved in options.txt, and can be rebound in Nocten's Settings screen.
 * Fabric adds them to Options through Fabric API; here {@code mixins.MixinOptions} does it.
 * Minecraft 26.3 reads keys through SDL, so the defaults use vanilla's InputConstants (SDL scancodes) rather than
 * GLFW numbers, and "unbound" is InputConstants.UNKNOWN (0): -1 would crash KeyMapping.setAll.
 */
public final class NoctenClient {
	static LabyLoader loader() { return LabyLoader.getInstance(); }

	public static final KeyMapping openSettings =
		new KeyMapping("key.nocten.settings", InputConstants.Type.KEYBOARD, InputConstants.KEY_N, KeyMapping.Category.MISC);
	public static final KeyMapping openNexus =
		new KeyMapping("key.nocten.nexus", InputConstants.Type.KEYBOARD, InputConstants.KEY_V, KeyMapping.Category.MISC);
	public static final KeyMapping expandLore =
		new KeyMapping("key.nocten.expand", InputConstants.Type.KEYBOARD, InputConstants.KEY_LALT, KeyMapping.Category.MISC);
	public static final KeyMapping shiftProfile =
		new KeyMapping("key.nocten.shift", InputConstants.Type.KEYBOARD, InputConstants.UNKNOWN.getValue(), KeyMapping.Category.MISC);

	public static final KeyMapping recordHud =
		new KeyMapping("key.nocten.record", InputConstants.Type.KEYBOARD, InputConstants.UNKNOWN.getValue(), KeyMapping.Category.MISC);

	public static final KeyMapping addWaypoint =
		new KeyMapping("key.nocten.waypoint", InputConstants.Type.KEYBOARD, InputConstants.KEY_B, KeyMapping.Category.MISC);

	public static final KeyMapping mapZoom =
		new KeyMapping("key.nocten.mapzoom", InputConstants.Type.KEYBOARD, InputConstants.UNKNOWN.getValue(), KeyMapping.Category.MISC);

	private NoctenClient() {}

	/** Vanilla's key mappings plus Nocten's, once. */
	public static KeyMapping[] withNocten(KeyMapping[] vanilla) {
		KeyMapping[] ours = {openSettings, openNexus, expandLore, shiftProfile, recordHud, addWaypoint, mapZoom};
		for (KeyMapping k : vanilla) if (k == openSettings) return vanilla;
		KeyMapping[] out = Arrays.copyOf(vanilla, vanilla.length + ours.length);
		System.arraycopy(ours, 0, out, vanilla.length, ours.length);
		return out;
	}
}
