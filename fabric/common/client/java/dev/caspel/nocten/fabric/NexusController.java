package dev.caspel.nocten.fabric;

import com.mojang.blaze3d.platform.InputConstants;
import dev.caspel.nocten.core.HotbarLayout;
import dev.caspel.nocten.core.LoreModel;
import dev.caspel.nocten.core.Nexus;
import dev.caspel.nocten.core.Settings;
import dev.caspel.nocten.core.Themes;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Nexus (ui/03-nexus.png): while open, the hotbar shows nine module icons instead of items, the selection node
 * moves over them (scroll wheel or the usual slot keys), and a glass panel above the hotbar names the command
 * under the node. Enter runs it, number keys 1 to 9 run a command directly, V or Esc closes. The real
 * selected slot is restored while Nexus is open.
 */
final class NexusController {
	private static final Nexus NEXUS = new Nexus();
	private static final Runnable[] ACTIONS = new Runnable[9];
	private static final String[] ICONS = {"hud", "item_lore", "studio", "theme", "nexus", "shift", "prism", "echo", "pulse"};
	private static final String[] HELP = {
		"HUD, item lore and accessibility", "Cycles Compact, Expanded, Original, Structured, Off", "Move HUD widgets on the world",
		"Five themes, previewed on your HUD", "The Nocten menu", "Exploration or Combat settings", "Which pack wins for blocks, items, sounds",
		"Your recent sessions, kept on this computer", "Full motion or reduced motion"};
	@SuppressWarnings("unchecked")
	private static final Supplier<String>[] VALUES = new Supplier[9];
	private static int restore = -1, cursor = 4;
	private static final boolean[] down = new boolean[9];
	private static boolean enterDown;

	static {
		String[] labels = {"Settings", "Item lore", "HUD Studio", "Theme", "Menu", "Profile", "Prism", "Echo", "Motion"};
		for (int i = 0; i < 9; i++) NEXUS.bind(i + 1, new Nexus.Command("nexus." + i, labels[i]));
		Minecraft mc = Minecraft.getInstance();
		ACTIONS[0] = () -> HudBridge.show(mc, new SettingsScreen(null));
		ACTIONS[1] = () -> { Settings.Profile p = NoctenState.settings().active(); LoreModel.Mode[] m = LoreModel.Mode.values(); NoctenState.update(p.withLoreMode(m[(p.loreMode().ordinal() + 1) % m.length])); };
		ACTIONS[2] = () -> HudBridge.show(mc, new StudioScreen(null));
		ACTIONS[3] = () -> HudBridge.show(mc, new ThemeScreen(null));
		ACTIONS[4] = () -> HudBridge.show(mc, new HubScreen(null));
		ACTIONS[5] = () -> SettingsScreen.cycleProfile(1);
		ACTIONS[6] = () -> HudBridge.show(mc, new PrismScreen(null));
		ACTIONS[7] = () -> HudBridge.show(mc, new EchoScreen(null));
		ACTIONS[8] = () -> { Settings.Profile p = NoctenState.settings().active(); NoctenState.update(p.withReducedMotion(!p.reducedMotion())); };
		VALUES[0] = () -> null;
		VALUES[1] = () -> SettingsScreen.cap(NoctenState.settings().active().loreMode() == LoreModel.Mode.DISABLED ? "off" : NoctenState.settings().active().loreMode().name());
		VALUES[2] = () -> null;
		VALUES[3] = () -> NoctenState.themeName();
		VALUES[4] = () -> null;
		VALUES[5] = () -> SettingsScreen.cap(NoctenState.settings().activeProfile());
		VALUES[6] = () -> null;
		VALUES[7] = () -> null;
		VALUES[8] = () -> NoctenState.settings().active().reducedMotion() ? "Reduced" : "Full";
	}

	private NexusController() {}

	static boolean open() { return NEXUS.isOpen(); }

	/** Closes Nexus and forgets the slot to restore and the cursor (leaving a world, dying, a screen opening). */
	static void close() {
		NEXUS.setOpen(false);
		restore = -1;
		cursor = 4;
	}

	static void toggle(Minecraft mc) {
		NEXUS.setOpen(!NEXUS.isOpen());
		restore = NEXUS.isOpen() && mc.player != null ? mc.player.getInventory().getSelectedSlot() : -1;
		cursor = restore >= 0 ? restore : 4;
		java.util.Arrays.fill(down, true); // ignore keys held while opening
		enterDown = true;
	}

	private static void run(int i) {
		close();
		ACTIONS[i].run();
	}

	/** Called every client tick. The slot keys and the wheel move the cursor; the real slot is put back. */
	static void tick(Minecraft mc) {
		if (!NEXUS.isOpen()) return;
		if (mc.player == null || mc.level == null || !mc.player.isAlive() || mc.gui.screen() != null) { close(); return; }
		int sel = mc.player.getInventory().getSelectedSlot();
		if (restore >= 0 && sel != restore) {
			cursor = sel;
			mc.player.getInventory().setSelectedSlot(restore);
		}
		for (int i = 0; i < 9; i++) {
			boolean k = InputConstants.isKeyDown(InputConstants.KEY_1 + i);
			if (k && !down[i]) { down[i] = true; run(i); return; }
			if (!k) down[i] = false;
		}
		boolean enter = InputConstants.isKeyDown(InputConstants.KEY_RETURN) || InputConstants.isKeyDown(InputConstants.KEY_NUMPADENTER);
		if (enter && !enterDown) { enterDown = true; run(cursor); return; }
		if (!enter) enterDown = false;
		if (InputConstants.isKeyDown(InputConstants.KEY_ESCAPE)) close();
	}

	static int cursor() { return cursor; }

	/** Module icon in place of the hotbar item (centre in GUI units). */
	static void slotIcon(GuiGraphicsExtractor g, int slot, double cx, double cy, double u, Themes.Colors c) {
		boolean on = slot - 1 == cursor;
		g.pose().pushMatrix();
		g.pose().scale((float) u, (float) u);
		float x = (float) (cx / u), y = (float) (cy / u), s = on ? 13 : 12;
		Ui.icon(g, ICONS[slot - 1], x - s / 2 + 0.5f, y - s / 2 + 0.5f, s, Ui.alpha(0x80, c.shadow()));
		Ui.icon(g, ICONS[slot - 1], x - s / 2, y - s / 2, s, on ? Ui.solid(c.selection()) : Ui.solid(Ui.mix(0xFFFFFF, c.structure(), 0.35f)));
		g.pose().popMatrix();
	}

	static void draw(GuiGraphicsExtractor g, Minecraft mc, HotbarLayout lay, Themes.Colors c, int cx, double u) {
		if (!NEXUS.isOpen()) return;
		g.pose().pushMatrix();
		g.pose().scale((float) u, (float) u);
		float w = 231, h = 38, x = (float) (cx / u) - w / 2, y = (float) (lay.base(0) - 46 - 5) - h;
		Ui.glass(g, x, y, w, h, 0xE0);
		String label = NEXUS.binding(cursor + 1).label(), value = VALUES[cursor].get();
		Ui.diamond(g, x + 12, y + 11.5f, 8, Ui.solid(c.structure()));
		Ui.diamond(g, x + 12, y + 11.5f, 5.4f, Ui.solid(Ui.mix(c.deep(), c.background(), 0.4f)));
		Ui.diamond(g, x + 12, y + 11.5f, 2.6f, Ui.solid(c.structure()));
		float tw = Ui.text(g, label, x + 22, y + 5.8f, Ui.H2, Ui.WHITE, Ui.TITLE);
		if (value != null) Ui.text(g, value, x + 22 + tw + 5, y + 7.2f, Ui.BODY, Ui.link(), Ui.STRONG);
		float kw = Ui.keycapsWidth("Enter", "open");
		Ui.keycap(g, x + w - 8 - kw, y + 7.2f, "Enter", "open");
		Ui.text(g, HELP[cursor], x + 8, y + 23.5f, Ui.BODY, Ui.dim(), Ui.STRONG);
		String keys = "1 to 9   ·   V close";
		Ui.textRight(g, keys, x + w - 8, y + 23.5f, Ui.BODY, Ui.faint(), Ui.STRONG);
		Ui.rect(g, x + w / 2 - 6.5f, y + h - 1.3f, 13, 1.3f, Ui.solid(c.structure()));
		g.pose().popMatrix();
	}
}
