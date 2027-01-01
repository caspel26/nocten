package dev.caspel.nocten.fabric;

import com.mojang.blaze3d.platform.InputConstants;
import dev.caspel.nocten.core.HotbarLayout;
import dev.caspel.nocten.core.LoreModel;
import dev.caspel.nocten.core.Nexus;
import dev.caspel.nocten.core.Themes;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Nexus (ui/03-nexus.png): while open, the hotbar shows nine module icons instead of items, the selection node
 * moves over them (scroll wheel, the hotbar keys, or Left / Right), and a glass panel above the hotbar names the command
 * under the node. Enter runs it, the hotbar keys run a command directly, the Nexus key or Esc closes. The real
 * selected slot is restored while Nexus is open.
 *
 * <p>Learnability (audit #32): every icon has its slot number under it; the first five times Nexus opens (or always,
 * Settings > Keys > Nexus command names) each command's name sits above its icon; the hints name the player's real key bindings; which
 * command sits on which slot is chosen in Settings > Keys > Arrange Nexus commands.
 */
final class NexusController {
	private static final Nexus NEXUS = new Nexus();
	private static final Runnable[] ACTIONS = new Runnable[9];
	/** The same icon and name as the entry in the Nocten menu wherever there is one (Settings is the gear, Shift is Shift). */
	/**
	 * Command 8 was "Motion" (a Reduced motion switch on the hotbar) until 0.1.0; it is Waypoints now (spec 6.9: Reduced
	 * motion stays a setting). The order file keeps command numbers, so a player who moved Motion finds Waypoints there.
	 */
	private static final String[] ICONS = {"settings", "item_lore", "studio", "theme", "menu", "shift", "prism", "echo", "waypoints"};
	private static final String[] NAMES = {"Settings", "Item lore", "HUD Studio", "Theme", "Menu", "Shift", "Prism", "Echo", "Waypoints"};
	private static final String[] HELP = {
		"Every Nocten setting", "Cycles Compact, Expanded, Original, Structured, Off", "Move HUD widgets on the world",
		"Colours and material, previewed on your HUD", "The Nocten menu", "Automatic, then Exploration or Combat kept", "Which pack wins for blocks, items, sounds",
		"Your recent sessions, kept on this computer", "Places you marked in this world"};
	@SuppressWarnings("unchecked")
	private static final Supplier<String>[] VALUES = new Supplier[9];
	private static int restore = -1, cursor = 4;
	private static final boolean[] down = new boolean[9];
	private static boolean enterDown, leftDown, rightDown;
	/** Names over the icons this time (first uses, or always). */
	private static boolean labels;

	static {
		for (int i = 0; i < 9; i++) NEXUS.bind(i + 1, new Nexus.Command("nexus." + i, NAMES[i]));
		Minecraft mc = Minecraft.getInstance();
		ACTIONS[0] = () -> HudBridge.show(mc, new SettingsScreen(null));
		// Like Settings' default scope (All profiles): a command never changes only the profile Shift happens to be on.
		ACTIONS[1] = () -> { LoreModel.Mode[] m = LoreModel.Mode.values(); LoreModel.Mode next = m[(NoctenState.settings().active().loreMode().ordinal() + 1) % m.length];
			NoctenState.update(null, p -> p.withLoreMode(next)); };
		ACTIONS[2] = () -> HudBridge.show(mc, new StudioScreen(null));
		ACTIONS[3] = () -> HudBridge.show(mc, new ThemeScreen(null));
		ACTIONS[4] = () -> HudBridge.show(mc, new HubScreen(null));
		ACTIONS[5] = ShiftController::cycle; // Automatic, Exploration kept, Combat kept, as the pause rail's Shift entry
		ACTIONS[6] = () -> HudBridge.show(mc, new PrismScreen(null));
		ACTIONS[7] = () -> HudBridge.show(mc, new EchoScreen(null));
		ACTIONS[8] = () -> HudBridge.show(mc, new WaypointsScreen(null));
		VALUES[0] = () -> null;
		VALUES[1] = () -> SettingsScreen.cap(NoctenState.settings().active().loreMode() == LoreModel.Mode.DISABLED ? "off" : NoctenState.settings().active().loreMode().name());
		VALUES[2] = () -> null;
		VALUES[3] = () -> NoctenState.themeName();
		VALUES[4] = () -> null;
		VALUES[5] = () -> ShiftController.manual() ? ShiftController.hint() : "Automatic · " + SettingsScreen.cap(NoctenState.settings().activeProfile());
		VALUES[6] = () -> null;
		VALUES[7] = () -> null;
		VALUES[8] = () -> { int n = Waypoints.count(); return n == 0 ? "None yet" : n == 1 ? "1 here" : n + " here"; };
	}

	private NexusController() {}

	/** The name, icon and one-line help of a command (0..8). */
	static String commandName(int cmd) { return NAMES[Math.clamp(cmd, 0, 8)]; }
	static String commandIcon(int cmd) { return ICONS[Math.clamp(cmd, 0, 8)]; }
	static String commandHelp(int cmd) { return HELP[Math.clamp(cmd, 0, 8)]; }

	/** The command on a slot (0..8), as arranged in Settings > Keys > Arrange Nexus commands. */
	private static int cmd(int slot) { return ClientPrefs.nexusCommand(slot); }

	static boolean open() { return NEXUS.isOpen(); }

	/** Closes Nexus and forgets the slot to restore and the cursor (leaving a world, dying, a screen opening). */
	static void close() {
		NEXUS.setOpen(false);
		restore = -1;
		cursor = 4;
	}

	/**
	 * Opens or closes Nexus. It does not open for a spectator (the hotbar keys belong to the game's spectator menu there)
	 * or once its drawing failed this session (Guard).
	 */
	static void toggle(Minecraft mc) {
		if (!NEXUS.isOpen() && (!Guard.on(Guard.NEXUS) || mc.player == null || mc.player.isSpectator())) return;
		NEXUS.setOpen(!NEXUS.isOpen());
		restore = NEXUS.isOpen() && mc.player != null ? mc.player.getInventory().getSelectedSlot() : -1;
		cursor = restore >= 0 ? restore : 4;
		java.util.Arrays.fill(down, true); // ignore keys held while opening
		enterDown = leftDown = rightDown = true;
		if (NEXUS.isOpen()) {
			int mode = ClientPrefs.nexusLabels();
			labels = mode == 1 || (mode == 0 && ClientPrefs.nexusUses() < 5);
			ClientPrefs.countNexusUse();
		}
	}

	/** Test hook: runs command {@code command} (0..8) directly. */
	static void runCommand(int command) { ACTIONS[Math.clamp(command, 0, 8)].run(); }

	private static void run(int slot) {
		close();
		ACTIONS[cmd(slot)].run();
	}

	/** Called every client tick. The slot keys and the wheel move the cursor; the real slot is put back. */
	static void tick(Minecraft mc) {
		if (!NEXUS.isOpen()) return;
		if (mc.player == null || mc.level == null || !mc.player.isAlive() || mc.player.isSpectator() || mc.gui.screen() != null) { close(); return; }
		int sel = mc.player.getInventory().getSelectedSlot();
		if (restore >= 0 && sel != restore) {
			cursor = sel;
			mc.player.getInventory().setSelectedSlot(restore);
		}
		// The player's own hotbar bindings (audit #32), not the physical 1 to 9.
		for (int i = 0; i < 9; i++) {
			var km = mc.options.keyHotbarSlots[i];
			boolean k = km.isDown() || (keyIsDefault(km) && InputConstants.isKeyDown(InputConstants.KEY_1 + i));
			if (k && !down[i]) { down[i] = true; run(i); return; }
			if (!k) down[i] = false;
		}
		boolean left = InputConstants.isKeyDown(InputConstants.KEY_LEFT), right = InputConstants.isKeyDown(InputConstants.KEY_RIGHT);
		if (left && !leftDown) cursor = Math.floorMod(cursor - 1, 9);
		if (right && !rightDown) cursor = Math.floorMod(cursor + 1, 9);
		leftDown = left;
		rightDown = right;
		boolean enter = InputConstants.isKeyDown(InputConstants.KEY_RETURN) || InputConstants.isKeyDown(InputConstants.KEY_NUMPADENTER);
		if (enter && !enterDown) { enterDown = true; run(cursor); return; }
		if (!enter) enterDown = false;
		if (InputConstants.isKeyDown(InputConstants.KEY_ESCAPE)) close();
	}

	private static boolean keyIsDefault(net.minecraft.client.KeyMapping k) { return k.saveString().equals(k.getDefaultKey().getName()); }

	static int cursor() { return cursor; }

	/** Test hook: the command names are shown over the slots now. */
	static boolean labelsShown() { return labels; }

	/** A key mapping's key as the player sees it ("V", "Left Alt"), or "unbound". */
	static String keyName(net.minecraft.client.KeyMapping k) {
		if (k == null || k.isUnbound()) return "unbound";
		return k.getTranslatedKeyMessage().getString();
	}

	/** "1 to 9" from the real hotbar bindings, or "hotbar keys" when they are not a plain run. */
	static String slotKeys() {
		var keys = Minecraft.getInstance().options.keyHotbarSlots;
		return keyName(keys[0]) + " to " + keyName(keys[8]);
	}

	/** Module icon in place of the hotbar item (centre in GUI units), its slot number under it, its name over it. */
	static void slotIcon(GuiGraphicsExtractor g, int slot, double cx, double cy, double u, Themes.Colors c) {
		boolean on = slot - 1 == cursor;
		int command = cmd(slot - 1);
		g.pose().pushMatrix();
		g.pose().scale((float) u, (float) u);
		float x = (float) (cx / u), y = (float) (cy / u), s = on ? 13 : 12;
		Ui.icon(g, ICONS[command], x - s / 2 + 0.5f, y - s / 2 + 0.5f, s, Ui.alpha(0x80, c.shadow()));
		Ui.icon(g, ICONS[command], x - s / 2, y - s / 2, s, on ? Ui.solid(c.selection()) : Ui.solid(Ui.mix(0xFFFFFF, c.structure(), 0.35f)));
		String num = keyName(Minecraft.getInstance().options.keyHotbarSlots[slot - 1]);
		if (num.length() > 3) num = Integer.toString(slot);
		Ui.textCenter(g, num, x, y + 7.4f, 0.62f, on ? Ui.WHITE : Ui.dim(), Ui.STRONG); // a caption: opaque (Ui's minimum-size rule)
		g.pose().popMatrix();
	}

	static void draw(GuiGraphicsExtractor g, Minecraft mc, HotbarLayout lay, Themes.Colors c, int cx, double u) {
		if (!NEXUS.isOpen()) return;
		int command = cmd(cursor);
		g.pose().pushMatrix();
		g.pose().scale((float) u, (float) u);
		float w = 231 + 2 * (float) lay.spread(), inner = w - 2 * Ui.PAD;
		String keys = slotKeys() + " · ← → · " + keyName(NoctenClient.openNexus) + " close";
		// Grow upward when help and the player's bindings need separate lines. Keep slot labels anchored.
		var help = Ui.wrap(HELP[command], Ui.STRONG, Ui.BODY, inner);
		boolean stack = help.size() > 1 || Ui.width(HELP[command], Ui.STRONG, Ui.BODY)
			+ Ui.PAD + Ui.width(keys, Ui.STRONG, Ui.SMALL) > inner;
		float extra = (help.size() - 1 + (stack ? 1 : 0)) * Ui.GUTTER;
		float h = (labels ? 56 : 38) + extra, x = (float) (cx / u) - w / 2, y = (float) (lay.base(0) - 46 - 5) - h;
		Ui.panel(g, x, y, w, h);
		if (labels) { // every command's name, over its own slot (first uses, or always: Settings > Keys)
			float cxg = (float) (cx / u);
			Ui.hairline(g, x + Ui.PAD, y + extra + 35, inner);
			for (int s = 1; s <= 9; s++) {
				int cs = cmd(s - 1);
				boolean on = s - 1 == cursor;
				float lx = cxg + (float) lay.slotX(s), ly = y + extra + 38.5f + (s % 2 == 0 ? 8 : 0);
				Ui.textCenter(g, NAMES[cs], lx, ly, 0.62f, on ? Ui.WHITE : Ui.dim(), Ui.STRONG);
			}
		}
		String label = NAMES[command], value = VALUES[command].get();
		Ui.diamond(g, x + 12, y + 11.5f, 8, Ui.solid(c.structure()));
		Ui.diamond(g, x + 12, y + 11.5f, 5.4f, Ui.solid(Ui.mix(c.deep(), c.background(), 0.4f)));
		Ui.diamond(g, x + 12, y + 11.5f, 2.6f, Ui.solid(c.structure()));
		float tw = Ui.section(g, label, x + 22, y + 5.8f);
		if (value != null) Ui.text(g, value, x + 22 + tw + 5, y + 7.2f, Ui.BODY, Ui.link(), Ui.STRONG);
		float kw = Ui.keycapsWidth("Enter", "open");
		Ui.keycap(g, x + w - 8 - kw, y + 7.2f, "Enter", "open");
		for (int i = 0; i < help.size(); i++)
			Ui.text(g, help.get(i), x + Ui.PAD, y + 23.5f + i * Ui.GUTTER, Ui.BODY, Ui.dim(), Ui.STRONG);
		Ui.textRight(g, keys, x + w - Ui.PAD, y + 23.5f + extra, Ui.SMALL, Ui.dim(), Ui.STRONG);
		// the stem points at the command under the cursor, like the pennant's stem over its slot
		Ui.rect(g, (float) (cx / u + lay.slotX(cursor + 1)) - 6.5f, y + h - 1.3f, 13, 1.3f, Ui.solid(c.structure()));
		g.pose().popMatrix();
	}
}
