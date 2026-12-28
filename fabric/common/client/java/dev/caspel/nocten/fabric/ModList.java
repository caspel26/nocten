package dev.caspel.nocten.fabric;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.Screen;

/** "Other mods" > Mod list: opens Mod Menu's list when Mod Menu is installed (looked up by name, no hard dependency). */
final class ModList {
	private ModList() {}

	static Screen screen(Screen parent) {
		if (!FabricLoader.getInstance().isModLoaded("modmenu")) return null;
		try {
			Class<?> c = Class.forName("com.terraformersmc.modmenu.gui.ModsScreen");
			return (Screen) c.getConstructor(Screen.class).newInstance(parent);
		} catch (ReflectiveOperationException | RuntimeException e) {
			return null;
		}
	}
}
