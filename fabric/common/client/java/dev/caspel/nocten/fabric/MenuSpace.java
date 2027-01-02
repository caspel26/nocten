package dev.caspel.nocten.fabric;

import dev.caspel.nocten.core.MenuMetrics;
import net.minecraft.client.Minecraft;

/**
 * The menus' coordinate space (core {@link MenuMetrics}): menu units follow the effective GUI scale (Auto resolved) and
 * Settings > Accessibility > Menu size, never the window height. Canvas screens draw in it; the HUD keeps its own space
 * ({@link NoctenHud#unit}), and {@link #fromHud} converts between the two (the pause rail meets the hotbar thread, the
 * waypoint prompt sits under the minimap). Public for the game test, which points the mouse in these units.
 */
public final class MenuSpace {
	private MenuSpace() {}

	/** The effective GUI scale (Minecraft resolves Auto), at least 1. */
	static int guiScale() {
		try { return Math.max(1, Minecraft.getInstance().getWindow().getGuiScale()); } catch (RuntimeException e) { return 2; }
	}

	/** Physical (framebuffer) pixels per menu unit. */
	public static double ppu() { return MenuMetrics.ppu(guiScale(), MenuMetrics.Size.of(ClientPrefs.menuSize())); }

	/** GUI units per menu unit: the scale a Canvas pose applies. */
	public static float guiPerUnit() { return (float) (ppu() / guiScale()); }

	/**
	 * Window (screen-coordinate) pixels per menu unit: what mouse positions are measured in. Equal to {@link #ppu} unless
	 * the framebuffer and the window differ (HiDPI).
	 */
	public static double windowPerUnit() {
		try {
			var w = Minecraft.getInstance().getWindow();
			double ratio = w.getHeight() <= 0 ? 1 : w.getScreenHeight() / (double) w.getHeight();
			return ppu() * ratio;
		} catch (RuntimeException e) { return ppu(); }
	}

	/**
	 * Window pixels per unit of {@code screen}: a Canvas's own units (menu units, or HUD Studio's HUD space), else menu
	 * units. The game test points the mouse with it.
	 */
	public static double windowPerUnit(Object screen) {
		// The death screen is not a Canvas: it draws in its own 360-unit-high space (DeathSkin.H), like the HUD.
		if (screen instanceof net.minecraft.client.gui.screens.DeathScreen) {
			try { return Minecraft.getInstance().getWindow().getScreenHeight() / 360.0; } catch (RuntimeException e) { return windowPerUnit(); }
		}
		if (!(screen instanceof Canvas c)) return windowPerUnit();
		return windowPerUnit() / ppu() * c.k() * guiScale();
	}

	/** Test hooks: Settings > Accessibility > Menu size (0 Small, 1 Medium, 2 Large). */
	public static final int DEFAULT_SIZE = ClientPrefs.DEFAULT_MENU_SIZE;

	public static int menuSize() { return ClientPrefs.menuSize(); }

	public static void menuSize(int size) { ClientPrefs.menuSize(size); }

	/** GUI units per HUD gu, as the HUD draws this frame (its Size preference included). */
	static double hudUnit() {
		try { return NoctenHud.unit(Minecraft.getInstance().getWindow().getGuiScaledHeight()); } catch (RuntimeException e) { return 1; }
	}

	/** A length in HUD gu, expressed in menu units. */
	static float fromHud(double hudGu) { return (float) (hudGu * hudUnit() / guiPerUnit()); }

	/** A length in menu units, expressed in HUD gu. */
	static float toHud(double units) { return (float) (units / fromHud(1)); }
}
