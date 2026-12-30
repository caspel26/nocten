package dev.caspel.nocten.fabric;

import net.minecraft.client.gui.screens.Screen;

/** "Other mods" > Mod list: opens Mod Menu's list when Mod Menu is installed (looked up by name, no hard dependency). */
final class ModList {
	private ModList() {}

	static Screen screen(Screen parent) {
		if (!NoctenClient.loader().isModLoaded("modmenu")) return null;
		try {
			Class<?> c = Class.forName("com.terraformersmc.modmenu.gui.ModsScreen");
			return (Screen) c.getConstructor(Screen.class).newInstance(parent);
		} catch (ReflectiveOperationException | RuntimeException e) {
			return null;
		}
	}
}
