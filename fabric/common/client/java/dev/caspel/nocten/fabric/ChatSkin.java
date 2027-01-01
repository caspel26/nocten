package dev.caspel.nocten.fabric;

import dev.caspel.nocten.core.Settings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;

/**
 * Settings > HUD > Chat style (docs/design/death-and-chat.md). Nocten restyles only three kinds of fill the game
 * already makes, through tiny wrap-the-call mixins, and never touches the chat's layout, text or input:
 *
 * <ul>
 * <li><b>Message strips</b> (ChatStripMixin): each line's black bar becomes the theme's dark glass at the same opacity
 *     (the player's Text Background Opacity and the HUD fade still decide it), a soft right end instead of a hard
 *     edge, and a hairline thread down the left edge. Trust markers draw over it as before.</li>
 * <li><b>The input field</b> (ChatInputMixin): the flat bar becomes a rounded glass field with the Nocten focus ring
 *     (the input always has the focus while chat is open), faded in over 120 ms (at once with Reduced motion).</li>
 * <li><b>Command suggestions and usage</b> (ChatSuggestionsMixin): the same glass rows with the thread.</li>
 * </ul>
 *
 * The chat stays dark in every theme, Paper included (it is part of the HUD drawn over the world, and vanilla's white
 * chat text needs a dark ground); High contrast makes the glass nearly opaque and the edges white.
 */
public final class ChatSkin {
	private ChatSkin() {}

	/**
	 * Settings > HUD > Chat style (Nocten by default), while Nocten is enabled (LabyMod's switch) and the restyle has not
	 * failed repeatedly this session (Guard: then the game's own bars for the rest of it).
	 */
	public static boolean on() {
		if (!ClientPrefs.skinsAllowed() || !Guard.on(Guard.CHAT)) return false;
		try { return NoctenState.settings().active().features().chatStyle() == Settings.Skin.NOCTEN; }
		catch (RuntimeException e) { return false; }
	}

	private static int glass() {
		var c = Ui.colors();
		return Ui.mix(c.background(), c.deep(), 0.55f);
	}

	private static int thread() { return Ui.highContrast() ? 0xFFFFFF : Ui.mix(Ui.colors().structure(), 0xFFFFFF, 0.15f); }

	/** A chat line's background (chat-local units). Returns false when Nocten drew it, true to keep vanilla's fill. */
	public static boolean strip(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int color) {
		if ((color & 0xFFFFFF) != 0 || (color >>> 24) == 0 || x1 <= x0 || y1 <= y0 || !on()) return true;
		try {
			Guard.probe(Guard.CHAT);
			int a = color >>> 24;
			if (Ui.highContrast()) a = Math.min(255, Math.round(a * 1.7f) + 40);
			float w = x1 - x0, h = y1 - y0, fade = Math.min(10, w * 0.25f);
			int col = Ui.alpha(a, glass());
			Ui.rect(g, x0, y0, w - fade, h, col);
			Ui.fadeRight(g, x1 - fade, y0, fade, h, col);
			// the thread: a hairline just inside the left edge (trust markers draw over the edge itself)
			Ui.rect(g, x0 + 2.4f, y0, Ui.hair(g, 0.6f), h, Ui.alpha(Math.min(255, Math.round(a * 1.6f)), thread()));
			return false;
		} catch (RuntimeException | LinkageError e) {
			Guard.fail(Guard.CHAT, e);
			return true;
		}
	}

	private static int lastChat;
	private static long chatAt;

	/** The chat input's background (GUI units). Returns false when Nocten drew it. */
	public static boolean input(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int color) {
		if (x1 <= x0 || y1 <= y0 || !on()) return true;
		int depth = Guard.depth(g);
		try {
			var mc = Minecraft.getInstance();
			int id = System.identityHashCode(mc.gui.screen());
			long now = Fx.millis();
			if (id != lastChat) { lastChat = id; chatAt = now; }
			float t = Fx.travel() ? (float) Math.clamp((now - chatAt) / 120.0, 0, 1) : 1;
			boolean hc = Ui.highContrast();
			var c = Ui.colors();
			int fill = Ui.alpha(hc ? 0xFF : 0xC8, glass());
			int ring = Ui.alpha(t * ((Ui.focusColor() >>> 24) / 255f), Ui.focusColor());
			// at half scale, so the glass's 7-unit corners fit a 12-unit field and edges land on half units
			g.pose().pushMatrix();
			g.pose().scale(0.5f, 0.5f);
			float x = x0 * 2, y = y0 * 2, w = (x1 - x0) * 2, h = (y1 - y0) * 2;
			if (!hc && Fx.lights()) Fx.glow(g, x + w * 0.12f, y + h / 2, w * 0.35f, h * 2.4f, Ui.alpha(0.10f * t, c.selection()));
			Ui.glassShape(g, x, y, w, h, fill, ring);
			if (!hc) Ui.spriteN(g, "glass_ring", x - 2, y - 2, w + 4, h + 4, Ui.alpha(0.3f * t * ((Ui.focusColor() >>> 24) / 255f), Ui.focusColor()));
			// the thread's light along the top edge
			if (!hc) Ui.rect(g, x + 6, y + 0.6f, w * 0.3f, 0.8f, Ui.alpha(0x50 * t / 255f, 0xFFFFFF));
			g.pose().popMatrix();
			return false;
		} catch (RuntimeException | LinkageError e) {
			Guard.unwind(g, depth);
			Guard.fail(Guard.CHAT, e);
			return true;
		}
	}

	/** A command-suggestion or usage row (GUI units). Returns false when Nocten drew it. */
	public static boolean suggestion(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int color) {
		if ((color & 0xFFFFFF) != 0 || (color >>> 24) < 0x80 || x1 <= x0 || y1 <= y0 || !on()) return true;
		var mc = Minecraft.getInstance();
		if (!(mc.gui.screen() instanceof ChatScreen)) return true;
		try {
			int a = Ui.highContrast() ? 0xFF : Math.max(color >>> 24, 0xE0);
			Ui.rect(g, x0, y0, x1 - x0, y1 - y0, Ui.alpha(a, glass()));
			if (y1 - y0 > 2) Ui.rect(g, x0, y0, Ui.hair(g, 0.5f), y1 - y0, Ui.alpha(Ui.highContrast() ? 0xFF : 0xB0, thread()));
			return false;
		} catch (RuntimeException | LinkageError e) {
			Guard.fail(Guard.CHAT, e);
			return true;
		}
	}
}
