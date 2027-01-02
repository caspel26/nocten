package dev.caspel.nocten.fabric;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * The design keeps the HUD sharp over the blurred world while a Nocten screen is open (ui/07, ui/08).
 * Vanilla blurs everything drawn before the screen, the HUD included. So, as the first HUD layer, Nocten
 * asks for the blur itself: the world (and vignette/overlays) blur, the HUD draws crisp on top, and the
 * screen then skips its own blur for that frame.
 */
final class Backdrop {
	private static boolean blurred;
	/** LabyMod draws its own HUD widgets after the backdrop; it asks for the veil to follow them (see {@link #late}). */
	private static boolean deferVeil;
	private static Canvas pendingVeil;

	private Backdrop() {}

	/** Called by the HUD layer registered right after vanilla's misc overlays. */
	/** The backdrop layer, guarded (Guard): a failure is logged, and a backdrop that keeps failing stops for the session. */
	static void hud(GuiGraphicsExtractor g) {
		if (!Guard.on(Guard.BACKDROP)) return;
		int depth = Guard.depth(g);
		try { Guard.probe(Guard.BACKDROP); hud0(g); }
		catch (RuntimeException | LinkageError e) { Guard.unwind(g, depth); Guard.fail(Guard.BACKDROP, e); }
	}

	private static void hud0(GuiGraphicsExtractor g) {
		Minecraft mc = Minecraft.getInstance();
		InventorySkin inv = InventorySkin.of(mc.gui.screen());
		if (inv != null) {
			// The Nocten inventory: the world blurs once, the veil follows, and the HUD's lifted thread stays crisp above.
			g.nextStratum();
			if (mc.options.getMenuBackgroundBlurriness() >= 1) g.blurBeforeThisStratum();
			blurred = true;
			inv.backdrop(g);
			return;
		}
		if (ContainerSkin.owning()) {
			// A skinned container (crafting table, chest, furnace...): the same blur and veil, the HUD crisp above them.
			g.nextStratum();
			if (mc.options.getMenuBackgroundBlurriness() >= 1) g.blurBeforeThisStratum();
			blurred = true;
			ContainerSkin.backdrop(g);
			return;
		}
		if (mc.gui.screen() instanceof NoctenScreen s && s.blurWorld() && s.crispHud() && mc.options.getMenuBackgroundBlurriness() >= 1) {
			g.nextStratum();
			g.blurBeforeThisStratum();
			blurred = true;
			// ui/02: the blur covers only the menu side; the world comes back sharp towards the right.
			if (s instanceof Canvas cv && cv.frosted() != null) {
				g.nextStratum();
				float k = MenuSpace.guiPerUnit();
				java.util.List<float[]> gui = new java.util.ArrayList<>();
				for (float[] f : cv.frosted()) gui.add(new float[] {f[0] * k, f[1] * k, f[2] * k, f[3] * k});
				SharpWorld.drawExcept(g, gui);
			} else if (s instanceof Canvas cv && cv.sharpWorld() != null) {
				float[] f = cv.sharpWorld();
				g.nextStratum();
				SharpWorld.draw(g, f[0], f[1]);
			}
			if (s instanceof Canvas cv) {
				if (deferVeil) pendingVeil = cv; // drawn by late(), above the widgets other mods drew meanwhile
				else cv.drawBackdrop(g);
			}
		} else if (mc.gui.screen() == null && Canvas.Exit.active() != null && mc.options.getMenuBackgroundBlurriness() >= 1) {
			// A menu just closed: its blur ramps down and its backdrop fades out under the crisp HUD (impact pass).
			Canvas cv = Canvas.Exit.active();
			// Full-screen blurs ramp down; a partial blur (the rail's sharp world) cannot follow a closed screen, so
			// there only the veil and the rail fade.
			if (cv.blurWorld() && cv.crispHud() && cv.sharpWorld() == null && cv.frosted() == null) {
				g.nextStratum();
				g.blurBeforeThisStratum();
			}
			cv.drawExit(g, Canvas.Exit.progress());
		}
	}

	/** LabyMod only: the menu's veil goes after the widgets LabyMod draws, so a menu is always in front of them. */
	static void deferVeil(boolean on) { deferVeil = on; if (!on) pendingVeil = null; }

	/** Draws the veil {@link #hud} held back; called at the very end of the HUD pass. A failure is guarded like hud(). */
	static void late(GuiGraphicsExtractor g) {
		Canvas cv = pendingVeil;
		pendingVeil = null;
		if (cv == null || !Guard.on(Guard.BACKDROP)) return;
		int depth = Guard.depth(g);
		try {
			Guard.probe(Guard.BACKDROP);
			g.nextStratum();
			// Twice: one veil leaves a third of a widget's brightness, enough to run through the menu's text.
			cv.drawBackdrop(g);
			cv.drawBackdrop(g);
		}
		catch (RuntimeException | LinkageError e) { Guard.unwind(g, depth); Guard.fail(Guard.BACKDROP, e); }
	}

	/** True once per frame if the HUD layer already blurred the world. */
	static boolean consume() {
		boolean b = blurred;
		blurred = false;
		return b;
	}
}
