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
	/** Measured short names for the one row of labels over the slots (spec 6.9). */
	private static final String[] SHORT = {"Settings", "Lore", "Studio", "Theme", "Menu", "Shift", "Prism", "Echo", "Waypoints"};
	private static final String[] HELP = {
		"Opens Settings.", "Enter steps to the next lore style; Nexus stays open.", "Move, show and hide HUD widgets on the world.",
		"Edit colours and material, previewed on your HUD.", "Opens the Nocten menu.", "Enter steps through Automatic and each profile kept; Nexus stays open.",
		"Choose a resource pack for each kind of asset.", "Your recent sessions on this computer.", "The places you marked in this world."};
	/** Commands that change a value in place: they step and keep Nexus open, so the change is seen (no hidden toggles). */
	private static boolean stepsInPlace(int command) { return command == 1 || command == 5; }
	@SuppressWarnings("unchecked")
	private static final Supplier<String>[] VALUES = new Supplier[9];
	private static int restore = -1, cursor = 4;
	private static final boolean[] down = new boolean[9];
	private static boolean enterDown, leftDown, rightDown, tabDown;
	/** The shortcut hint: for the first five opens (spec 6.9). */
	private static boolean hint;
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
		enterDown = leftDown = rightDown = tabDown = true;
		if (NEXUS.isOpen()) {
			int mode = ClientPrefs.nexusLabels();
			hint = ClientPrefs.nexusUses() < 5;
			labels = mode == 1 || (mode == 0 && hint);
			ClientPrefs.countNexusUse();
		}
	}

	/** Test hook: runs command {@code command} (0..8) directly. */
	static void runCommand(int command) { ACTIONS[Math.clamp(command, 0, 8)].run(); }

	private static void run(int slot) {
		int command = cmd(slot);
		if (stepsInPlace(command)) { cursor = slot; ACTIONS[command].run(); Fx.sound(Fx.Sound.TICK); return; }
		close();
		ACTIONS[command].run();
	}

	/** Tab: Settings › Keys › Nexus commands, where the slots are arranged (and the default order restored, with Undo). */
	private static void arrange() {
		close();
		HudBridge.show(Minecraft.getInstance(), new SettingsScreen(null).category("Nexus commands"));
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
		boolean tab = InputConstants.isKeyDown(InputConstants.KEY_TAB);
		if (tab && !tabDown) { tabDown = true; arrange(); return; }
		tabDown = tab;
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
		Ui.textCenter(g, num, x, y + 7.4f, Ui.CAPTION, on ? Ui.WHITE : Ui.dim(), Ui.STRONG); // a caption: opaque (Ui's minimum-size rule)
		g.pose().popMatrix();
	}

	/** The values a command steps through, for the commands that step in place (null otherwise). */
	private static String[] steps(int command) {
		if (command == 1) return LORE_STEPS;
		if (command == 5) {
			var ids = ShiftController.profiles();
			if (shiftSteps == null || shiftSteps.length != ids.size() + 1) {
				shiftSteps = new String[ids.size() + 1];
				shiftSteps[0] = "Automatic";
				for (int i = 0; i < ids.size(); i++) shiftSteps[i + 1] = SettingsScreen.cap(ids.get(i));
			}
			return shiftSteps;
		}
		return null;
	}

	private static final String[] LORE_STEPS = {"Compact", "Expanded", "Original", "Structured", "Off"};
	private static String[] shiftSteps;

	private static int stepIndex(int command) {
		if (command == 1) return NoctenState.settings().active().loreMode().ordinal();
		return ShiftController.mode();
	}

	/** Whether the short names of slots {@code a} and {@code b} (1..9) fit side by side at size {@code k}. */
	private static boolean fits(HotbarLayout lay, int a, int b, float k) {
		float room = (float) (lay.slotX(b) - lay.slotX(a));
		return (Ui.width(SHORT[cmd(a - 1)], Ui.STRONG, k) + Ui.width(SHORT[cmd(b - 1)], Ui.STRONG, k)) / 2 <= room - 6;
	}

	static void draw(GuiGraphicsExtractor g, Minecraft mc, HotbarLayout lay, Themes.Colors c, int cx, double u) {
		if (!NEXUS.isOpen()) return;
		int command = cmd(cursor);
		g.pose().pushMatrix();
		g.pose().scale((float) u, (float) u);
		float w = 231 + 2 * (float) lay.spread(), inner = w - 2 * Ui.PAD;
		float k = Ui.CAPTION;
		String[] steps = steps(command);
		// The names over the slots: one aligned row of short names when they fit the pitch; otherwise two staggered
		// lines (odd slots below, even slots above), so each name has two pitches of room and every name stays readable.
		// Only when even that does not fit (a very narrow hotbar) the focused name stands alone.
		int rows = 0;
		if (labels) {
			rows = 1;
			for (int s = 1; s < 9 && rows == 1; s++) if (!fits(lay, s, s + 1, k)) rows = 2;
			// one row also needs the outer names centred over their slots inside the panel (pushed in, they would crowd)
			for (int s : new int[] {1, 9}) if (rows == 1 && Math.abs(lay.slotX(s)) + Ui.width(SHORT[cmd(s - 1)], Ui.STRONG, k) / 2 > w / 2 - Ui.PAD) rows = 2;
			for (int s = 1; s < 8 && rows == 2; s++) if (!fits(lay, s, s + 2, k)) rows = 0;
		}
		boolean row = rows > 0;
		float names = labels ? (rows == 2 ? 23 : 14) : 0, hintH = hint ? 11 : 0, stepH = steps != null ? 12 : 0;
		float h = 34 + stepH + hintH + names, x = (float) (cx / u) - w / 2, y = (float) (lay.base(0) - 46 - 5) - h;
		Ui.panel(g, x, y, w, h);
		String label = NAMES[command], value = VALUES[command].get();
		Ui.diamond(g, x + 12, y + 11.5f, 8, Ui.solid(c.structure()));
		Ui.diamond(g, x + 12, y + 11.5f, 5.4f, Ui.solid(Ui.mix(c.deep(), c.background(), 0.4f)));
		Ui.diamond(g, x + 12, y + 11.5f, 2.6f, Ui.solid(c.structure()));
		float tw = Ui.text(g, label, x + 22, Ui.capTop(y + 11.5f, Ui.HEADING), Ui.HEADING, Ui.ink(), Ui.TITLE);
		if (value != null && steps == null) Ui.text(g, value, x + 22 + tw + 6, Ui.capTop(y + 11.5f, Ui.TEXT_BODY), Ui.TEXT_BODY, Ui.link(), Ui.STRONG);
		float kw = Ui.keycapsWidth("Enter", stepsInPlace(command) ? "step" : "open");
		Ui.keycap(g, x + w - 8 - kw, y + 7.2f, "Enter", stepsInPlace(command) ? "step" : "open");
		Ui.text(g, Ui.fitLabel(HELP[command], Ui.STRONG, Ui.TEXT_BODY, inner), x + Ui.PAD, Ui.capTop(y + 25, Ui.TEXT_BODY), Ui.TEXT_BODY, Ui.dim(), Ui.STRONG);
		float ly = y + 34;
		if (steps != null) { // the value in place: every step, the current one underlined
			float sx = x + Ui.PAD;
			int cur = stepIndex(command);
			for (int i = 0; i < steps.length; i++) {
				float sw = Ui.width(steps[i], Ui.STRONG, Ui.CAPTION);
				Ui.text(g, steps[i], sx, ly, Ui.CAPTION, i == cur ? Ui.ink() : Ui.dim(), Ui.STRONG);
				if (i == cur) Ui.underline(g, sx, ly + 8, sw, 1);
				sx += sw + 9;
			}
			ly += stepH;
		}
		if (hint) { // the keys, for the first five opens: the player's own bindings
			String keys = slotKeys() + " run · ← → move · " + keyName(NoctenClient.openNexus) + " close · Tab arrange";
			Ui.text(g, Ui.fitLabel(keys, Ui.STRONG, Ui.CAPTION, inner), x + Ui.PAD, ly, Ui.CAPTION, Ui.dim(), Ui.STRONG);
			ly += hintH;
		}
		if (labels) {
			Ui.hairline(g, x + Ui.PAD, ly + 1, inner);
			float cxg = (float) (cx / u), ny = ly + 4;
			for (int s = 1; s <= 9; s++) {
				boolean on = s - 1 == cursor;
				if (!row && !on) continue;
				String n = row ? SHORT[cmd(s - 1)] : NAMES[cmd(s - 1)];
				float lineY = rows == 2 && s % 2 == 0 ? ny : rows == 2 ? ny + 9 : ny;
				// kept inside the panel: the outer names are centred over their slots unless that would cross its edge
				float half = Ui.width(n, Ui.STRONG, k) / 2, nx = Math.clamp(cxg + (float) lay.slotX(s), x + Ui.PAD + half, x + w - Ui.PAD - half);
				Ui.textCenter(g, n, nx, lineY, k, on ? Ui.ink() : Ui.dim(), Ui.STRONG);
			}
		}
		// the stem points at the command under the cursor, like the pennant's stem over its slot
		Ui.rect(g, (float) (cx / u + lay.slotX(cursor + 1)) - 6.5f, y + h - 1.3f, 13, 1.3f, Ui.solid(c.structure()));
		g.pose().popMatrix();
	}
}
