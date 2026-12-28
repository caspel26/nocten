package dev.caspel.nocten.fabric;

import com.mojang.blaze3d.platform.InputConstants;
import dev.caspel.nocten.core.LoreModel;
import dev.caspel.nocten.core.Settings;
import dev.caspel.nocten.core.Themes;
import java.util.HashMap;
import java.util.Locale;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;

/**
 * The introduction (audit #33): four short steps you do rather than read, on a 260-gu card at the top, so the live HUD
 * stays in view under it.
 * <ol>
 *   <li>Choose a layout: Compact, Balanced or Detailed, previewed on the HUD;</li>
 *   <li>switch slots and hold the full-lore key: the real HUD reacts, the steps tick off;</li>
 *   <li>open Nexus (its real key) and pick a command: a harmless preview that says what it would do;</li>
 *   <li>choose a theme, the HUD size and motion.</li>
 * </ol>
 * Every key named is the player's own binding. Back, Next, Use defaults and Skip are always there; Esc skips. Choices
 * are a draft until Finish; Skip leaves the settings as they were. Settings > Accessibility > Replay introduction opens
 * it again.
 */
public final class OnboardingScreen extends Canvas {
	private static final int STEPS = 4;
	private static final String[] TITLES = {"Choose a layout", "Slots and lore", "Nexus", "Theme, size and motion"};
	private static final String[] LAYOUTS = {"Compact", "Balanced", "Detailed"};
	private static final String[] LAYOUT_HELP = {"Hotbar, hearts and lore. No compass.", "Adds the compass and coordinates. The default.",
		"Adds frames and ping, full lore and a bolder selection."};
	private static final String[] SIZES = {"Auto", "2×", "3×", "4×"};

	private final Settings orig;
	private int step, layout = 1, theme, size, focusRow;
	private boolean reduced;
	private int switches = 0;
	private boolean readLore, nexusOpen, nexusPicked;
	private int nexusCursor = 3, lastSlot = -1;
	private String nexusResult;
	private Ui.Rect nextBox, backBox, skipBox, defaultsBox;
	private final Ui.Rect[] layoutBoxes = new Ui.Rect[3], themeBoxes = new Ui.Rect[Themes.values().length], sizeBoxes = new Ui.Rect[4],
		motionBoxes = new Ui.Rect[2], dotBoxes = new Ui.Rect[STEPS];
	private Ui.Rect nexusBox;
	private boolean finished;

	public OnboardingScreen() { this(null); }

	/** {@code parent}: where Finish and Skip return (Settings when replayed); null returns to the game. */
	public OnboardingScreen(Screen parent) {
		super("Welcome to Nocten", parent);
		NoctenState.cancelDraft();
		orig = NoctenState.saved();
		var p = orig.active();
		theme = p.theme().ordinal();
		size = Math.max(0, p.features().size() - 1);
		reduced = p.reducedMotion();
		var f = p.features();
		layout = !f.compass() ? 0 : f.performance() || p.loreMode() == LoreModel.Mode.EXPANDED ? 2 : 1;
	}

	@Override
	protected boolean crispHud() { return true; }

	@Override
	boolean hudChrome() { return step >= 0; }

	// ---- test hooks ----
	public int step() { return step; }
	public int layout() { return layout; }
	public boolean triedSlots() { return switches >= 2; }
	public boolean triedLore() { return readLore; }
	public boolean triedNexus() { return nexusPicked; }
	public float[] nextPoint() { return center(nextBox); }
	public float[] backPoint() { return center(backBox); }
	public float[] defaultsPoint() { return center(defaultsBox); }
	public float[] layoutPoint(int i) { return center(layoutBoxes[i]); }
	public float[] themePoint(int i) { return center(themeBoxes[i]); }
	private static float[] center(Ui.Rect r) { return r == null ? null : new float[] {r.x() + r.w() / 2, r.y() + r.h() / 2}; }

	/** The choices of this introduction, applied to every profile. */
	private Settings chosen() {
		var profiles = new HashMap<>(orig.profiles());
		Themes t = Themes.values()[theme];
		profiles.replaceAll((id, p) -> {
			var f = p.features();
			f = switch (layout) {
				case 0 -> f.withCompass(false).withPerformance(false).withStrongSelection(false);
				case 2 -> f.withCompass(true).withPerformance(true).withStrongSelection(true);
				default -> f.withCompass(true).withPerformance(false).withStrongSelection(false);
			};
			f = f.withSize(size == 0 ? 0 : size + 1);
			Settings.Profile q = p.withFeatures(f).withReducedMotion(reduced);
			if (p.theme() != t) q = q.withTheme(t);
			LoreModel.Mode m = layout == 2 ? LoreModel.Mode.EXPANDED : LoreModel.Mode.COMPACT;
			if (p.loreMode() == LoreModel.Mode.COMPACT || p.loreMode() == LoreModel.Mode.EXPANDED) q = q.withLoreMode(m);
			return q;
		});
		return new Settings(orig.activeProfile(), profiles);
	}

	private void preview() { NoctenState.draft(chosen()); }

	private void go(int s) {
		step = Math.clamp(s, 0, STEPS - 1);
		focusRow = 0;
		narrate("Step " + (step + 1) + " of " + STEPS + ": " + TITLES[step]);
	}

	private void next() { if (step == STEPS - 1) finish(true); else go(step + 1); }

	/** Finish (apply the choices) or Skip (leave everything as it was). Both mark the introduction as seen. */
	private void finish(boolean apply) {
		finished = true;
		if (apply) { preview(); NoctenState.commitDraft(); } else NoctenState.cancelDraft();
		release();
		NoctenState.markOnboarded();
		HudBridge.show(Minecraft.getInstance(), parent);
	}

	private void useDefaults() {
		layout = 1;
		theme = Themes.DEFAULT.ordinal();
		size = 0;
		reduced = false;
		finish(true);
	}

	private static KeyMapping expand() { return NoctenClient.expandLore; }

	// ---- drawing ----
	@Override
	protected void paint(GuiGraphicsExtractor g) {
		var c = Ui.colors();
		// Only the upper part is veiled: the HUD below stays as you will see it.
		Ui.rect(g, 0, 0, W, H, Ui.alpha(Ui.highContrast() ? 0x90 : 0x50, c.background()));
		Ui.fadeDown(g, 0, 0, W, 230, Ui.alpha(Ui.highContrast() ? 0xE0 : 0xA8, c.background()));
		trackSlots();
		float cw = 260, cx = W / 2, x = cx - cw / 2, y = 30;
		float p0 = 14;
		java.util.List<String> lines = Ui.wrap(body(), Ui.STRONG, Ui.BODY, cw - 2 * p0);
		float bodyH = lines.size() * 10.5f; // at most three lines (audit #33)
		float h = p0 + 29 + bodyH + new float[] {58, 36, 56, 66}[step] + p0;
		float a = anim("card" + step, 1, Ui.PANEL_MS, false);
		float slide = Ui.reducedMotion() ? 0 : (1 - Ui.ease(a)) * 6;
		Ui.panel(g, x, y + slide, cw, h);
		float p = 14, ty = y + slide + p;
		Ui.text(g, (step + 1) + " of " + STEPS + (step == 0 ? " · Welcome to Nocten" : ""), x + p, ty, Ui.SMALL, Ui.link(), Ui.STRONG);
		Ui.mark(g, x + cw - p - 12, ty - 2, 12);
		Ui.text(g, TITLES[step], x + p, ty + 10, 1.36f, Ui.WHITE, Ui.TITLE);
		float by = ty + 29;
		for (String l : lines) { Ui.text(g, l, x + p, by, Ui.BODY, Ui.dim(), Ui.STRONG); by += 10.5f; }
		by += 4;
		switch (step) {
			case 0 -> layoutStep(g, c, x + p, by, cw - 2 * p);
			case 1 -> tryStep(g, c, x + p, by, cw - 2 * p);
			case 2 -> nexusStep(g, c, x + p, by, cw - 2 * p);
			default -> lookStep(g, c, x + p, by, cw - 2 * p);
		}
		controls(g, c, x, y + h + 12, cw);
	}

	/** The step's explanation, with the player's real key names. */
	private String body() {
		String key = NexusController.keyName(NoctenClient.openNexus);
		return switch (step) {
			case 0 -> "How much should the HUD show? The HUD below changes as you choose; everything can change later in Settings.";
			case 1 -> "The diamond is your slot. Press " + NexusController.slotKeys() + " or scroll to switch, and its lore rises above it. Try it now.";
			case 2 -> key + " turns the hotbar into nine commands. Press " + key + " here, pick one with ← → and press Enter. Nothing runs yet.";
			default -> "Every theme keeps text, selection and danger readable.";
		};
	}

	private void layoutStep(GuiGraphicsExtractor g, Themes.Colors c, float x, float y, float w) {
		float cy = y, cardW = (w - 12) / 3;
		for (int i = 0; i < 3; i++) {
			float bx = x + i * (cardW + 6);
			boolean on = i == layout;
			Ui.Rect r = new Ui.Rect(bx, cy, cardW, 50);
			Ui.glassShape(g, r.x(), r.y(), r.w(), r.h(), Ui.alpha(on ? 0x50 : 0x22, on ? c.structure() : 0xFFFFFF), Ui.alpha(on ? 0xD0 : 0x40, 0xFFFFFF));
			Ui.text(g, LAYOUTS[i], bx + 6, cy + 6, Ui.BODY, Ui.WHITE, Ui.TITLE);
			if (on) Ui.icon2(g, "check", bx + cardW - 13, cy + 5, 8, Ui.solid(c.selection()));
			Ui.paragraph(g, LAYOUT_HELP[i], bx + 6, cy + 19, Ui.SMALL, cardW - 10, 8.6f, Ui.dim(), Ui.STRONG);
			layoutBoxes[i] = r;
			ring(g, "layout" + i, r, on);
		}
	}

	private void tryStep(GuiGraphicsExtractor g, Themes.Colors c, float x, float y, float w) {
		String slots = NexusController.slotKeys(), alt = NexusController.keyName(expand());

		check(g, c, x, y + 2, "Switch slots", switches >= 2, Math.min(2, switches) + " of 2");
		check(g, c, x, y + 18, "Hold " + alt + " to read the full lore", readLore, null);
	}

	private void check(GuiGraphicsExtractor g, Themes.Colors c, float x, float y, String label, boolean done, String note) {
		float a = anim("check:" + label, done ? 1 : 0, Ui.TOGGLE_MS, false);
		Ui.diamondRing(g, x + 5, y + 4, 9, Ui.alpha(0xC0, 0xFFFFFF));
		if (a > 0.01f) {
			Ui.diamond(g, x + 5, y + 4, 9, Ui.alpha(a, c.structure()));
			Ui.icon2(g, "check", x + 1.5f, y + 0.5f, 7, Ui.alpha(a, c.background()));
		}
		float tw = Ui.text(g, label, x + 14, y, Ui.BODY, done ? Ui.WHITE : Ui.dim(), Ui.STRONG);
		if (note != null && !done) Ui.text(g, note, x + 14 + tw + 6, y + 0.8f, Ui.SMALL, Ui.faint(), Ui.STRONG);
	}

	private void nexusStep(GuiGraphicsExtractor g, Themes.Colors c, float x, float y, float w) {
		String key = NexusController.keyName(NoctenClient.openNexus);

		float iy = y + 2, pitch = w / 9;
		nexusBox = new Ui.Rect(x, iy - 4, w, 26);
		float open = anim("nexusOpen", nexusOpen ? 1 : 0, Ui.PANEL_MS, false);
		for (int i = 0; i < 9; i++) {
			float ix = x + pitch * i + pitch / 2;
			boolean on = nexusOpen && i == nexusCursor;
			if (on) {
				Ui.diamond(g, ix, iy + 7, 20, Ui.alpha(0xC0, c.deep()));
				Ui.diamondRing(g, ix, iy + 7, 20, Ui.solid(c.selection()));
			}
			if (open > 0.01f) Ui.icon(g, NexusController.commandIcon(ClientPrefs.nexusCommand(i)), ix - 6, iy + 1, 12,
				Ui.alpha(open, on ? c.selection() : Ui.mix(0xFFFFFF, c.structure(), 0.35f)));
			else Ui.diamond(g, ix, iy + 7, 4, Ui.alpha(0x90, 0xFFFFFF));
			Ui.textCenter(g, NexusController.keyName(Minecraft.getInstance().options.keyHotbarSlots[i]), ix, iy + 18.5f, 0.62f, Ui.faint(), Ui.STRONG);
		}
		String line = nexusResult != null ? nexusResult : nexusOpen ? NexusController.commandName(ClientPrefs.nexusCommand(nexusCursor)) + ": "
			+ NexusController.commandHelp(ClientPrefs.nexusCommand(nexusCursor)) : "Press " + key + " to open it.";
		Ui.text(g, line, x, iy + 28, Ui.SMALL, nexusResult != null ? Ui.link() : Ui.WHITE, Ui.STRONG);
		check(g, c, x, iy + 40, "Open Nexus and pick a command", nexusPicked, null);
	}

	private void lookStep(GuiGraphicsExtractor g, Themes.Colors c, float x, float y, float w) {
		float ry = y + 4;
		label(g, "Theme", x, ry, focusRow == 0);
		Themes[] all = Themes.values();
		float tx = x + 46;
		for (int i = 0; i < all.length; i++) {
			boolean on = i == theme;
			Themes.Colors tc = all[i].colors();
			Ui.diamond(g, tx + 5, ry + 4, on ? 11 : 9, Ui.alpha(0xA0, c.shadow()));
			Ui.diamond(g, tx + 5, ry + 4, on ? 9.5f : 7.5f, Ui.solid(tc.structure()));
			if (on) Ui.diamondRing(g, tx + 5, ry + 4, 9.5f, Ui.WHITE);
			themeBoxes[i] = new Ui.Rect(tx - 2, ry - 4, 14, 16);
			tx += 16;
		}
		Ui.text(g, all[theme].displayName(), tx + 4, ry, Ui.BODY, Ui.WHITE, Ui.STRONG);
		ring(g, "row0", new Ui.Rect(x - 2, ry - 4, w + 4, 16), focusRow == 0);
		// Size
		ry += 20;
		label(g, "HUD size", x, ry, focusRow == 1);
		segmented(g, c, x + 46, ry, SIZES, size, sizeBoxes);
		ring(g, "row1", new Ui.Rect(x - 2, ry - 4, w + 4, 16), focusRow == 1);
		// Motion
		ry += 20;
		label(g, "Motion", x, ry, focusRow == 2);
		segmented(g, c, x + 46, ry, new String[] {"Full", "Reduced"}, reduced ? 1 : 0, motionBoxes);
		ring(g, "row2", new Ui.Rect(x - 2, ry - 4, w + 4, 16), focusRow == 2);
	}

	private static void label(GuiGraphicsExtractor g, String s, float x, float y, boolean focus) {
		Ui.text(g, s, x, y, Ui.BODY, focus ? Ui.WHITE : Ui.dim(), Ui.STRONG);
	}

	private void segmented(GuiGraphicsExtractor g, Themes.Colors c, float x, float y, String[] opts, int chosen, Ui.Rect[] boxes) {
		for (int i = 0; i < opts.length; i++) {
			float w = Ui.width(opts[i], Ui.STRONG, Ui.BODY) + 10;
			boolean on = i == chosen;
			Ui.glassShape(g, x, y - 3, w, 13, Ui.alpha(on ? 0xA6 : 0x20, on ? c.structure() : 0xFFFFFF), Ui.alpha(on ? 0x90 : 0x40, 0xFFFFFF));
			Ui.text(g, opts[i], x + 5, y, Ui.BODY, on ? Ui.solid(c.background()) : Ui.WHITE, Ui.STRONG);
			boxes[i] = new Ui.Rect(x, y - 3, w, 13);
			x += w + 4;
		}
	}

	private void controls(GuiGraphicsExtractor g, Themes.Colors c, float x, float y, float w) {
		// Back on the left, progress in the middle, Use defaults, Skip and Next on the right.
		backBox = null;
		if (step > 0) {
			Ui.text(g, "← Back", x, y + 3, Ui.BODY, Ui.dim(), Ui.STRONG);
			backBox = new Ui.Rect(x - 2, y, 36, 15);
		}
		float tl = x + 52, tw = 46;
		Ui.line(g, tl - 6, y + 7.5f, tl + tw + 6, y + 7.5f, 0.8f, Ui.alpha(0xB0, c.structure()));
		for (int i = 0; i < STEPS; i++) {
			float dx = tl + tw * i / (STEPS - 1);
			boolean on = i == step;
			Ui.diamond(g, dx, y + 7.5f, on ? 9 : 6, Ui.alpha(0xA0, c.shadow()));
			Ui.diamond(g, dx, y + 7.5f, on ? 7.5f : 5, i <= step ? Ui.solid(c.structure()) : Ui.solid(Ui.mix(c.deep(), c.background(), 0.4f)));
			Ui.diamondRing(g, dx, y + 7.5f, on ? 7.5f : 5, on ? Ui.WHITE : Ui.solid(c.structure()));
			dotBoxes[i] = new Ui.Rect(dx - 6, y, 12, 15);
		}
		String next = step == STEPS - 1 ? "Finish" : "Next";
		float lw = Ui.width(next, Ui.TITLE, Ui.BODY), bw = lw + 40, bx = x + w - bw;
		Ui.glassShape(g, bx, y, bw, 15, Ui.alpha(0xF0, c.highlight()), Ui.alpha(0x60, 0xFFFFFF));
		Ui.text(g, next, bx + 7, y + 3.8f, Ui.BODY, Ui.solid(c.background()), Ui.TITLE);
		Ui.text(g, "Enter", bx + bw - 26, y + 4.6f, Ui.SMALL, Ui.alpha(0xB0, c.background()), Ui.STRONG);
		nextBox = new Ui.Rect(bx, y, bw, 15);
		float sw = Ui.width("Skip", Ui.STRONG, Ui.BODY);
		float sx = bx - 10 - sw;
		Ui.text(g, "Skip", sx, y + 3.8f, Ui.BODY, Ui.dim(), Ui.STRONG);
		skipBox = new Ui.Rect(sx - 3, y, sw + 6, 15);
		float dw = Ui.width("Use defaults", Ui.STRONG, Ui.BODY);
		float dx = sx - 10 - dw;
		Ui.text(g, "Use defaults", dx, y + 3.8f, Ui.BODY, Ui.link(), Ui.STRONG);
		defaultsBox = new Ui.Rect(dx - 3, y, dw + 6, 15);
		if (step == 0) Ui.textCenter(g, "Nocten collects nothing. Your settings stay in the config folder.", x + w / 2, y + 21, Ui.SMALL, Ui.faint(), Ui.STRONG);
	}

	/** Slot switches made from this screen (keys, wheel) count for step 2. */
	private void trackSlots() {
		var pl = Minecraft.getInstance().player;
		if (pl == null) return;
		int s = pl.getInventory().getSelectedSlot();
		if (lastSlot >= 0 && s != lastSlot && step == 1) switches++;
		lastSlot = s;
	}

	private void selectSlot(int i) {
		var pl = Minecraft.getInstance().player;
		if (pl != null) pl.getInventory().setSelectedSlot(Math.clamp(i, 0, 8));
	}

	// ---- input ----
	private static boolean matches(KeyMapping k, int raw) {
		return k != null && !k.isUnbound() && k.saveString().equals(InputConstants.Type.KEYBOARD.getOrCreate(raw).getName());
	}

	@Override
	protected boolean key(int key, int mods) {
		if (key == 256) { finish(false); return true; }
		if (key == 257 || key == 335) {
			if (step == 2 && nexusOpen && nexusResult == null) { pickNexus(); return true; } // first Enter picks, the next goes on
			next();
			return true;
		}
		switch (step) {
			case 0 -> {
				if (key == 263 || key == 262) { layout = Math.floorMod(layout + (key == 262 ? 1 : -1), 3); preview(); narrate(LAYOUTS[layout]); return true; }
				if (key == 32) { next(); return true; }
			}
			case 1 -> {
				if (matches(expand(), rawKey)) { expand().setDown(true); readLore = true; return true; }
				var slots = Minecraft.getInstance().options.keyHotbarSlots;
				for (int i = 0; i < 9; i++) if (matches(slots[i], rawKey)) { selectSlot(i); return true; }
				if (key == 263 || key == 262) { var pl = Minecraft.getInstance().player; if (pl != null) selectSlot(Math.floorMod(pl.getInventory().getSelectedSlot() + (key == 262 ? 1 : -1), 9)); return true; }
			}
			case 2 -> {
				if (matches(NoctenClient.openNexus, rawKey)) { nexusOpen = !nexusOpen; nexusResult = null; return true; }
				if (nexusOpen && (key == 263 || key == 262)) { nexusCursor = Math.floorMod(nexusCursor + (key == 262 ? 1 : -1), 9); nexusResult = null; narrate(NexusController.commandName(ClientPrefs.nexusCommand(nexusCursor))); return true; }
				var slots = Minecraft.getInstance().options.keyHotbarSlots;
				if (nexusOpen) for (int i = 0; i < 9; i++) if (matches(slots[i], rawKey)) { nexusCursor = i; pickNexus(); return true; }
			}
			default -> {
				switch (key) {
					case 265 -> { focusRow = Math.floorMod(focusRow - 1, 3); return true; }
					case 264, 258 -> { focusRow = Math.floorMod(focusRow + (key == 258 && shift(mods) ? -1 : 1), 3); return true; }
					case 263, 262 -> {
						int d = key == 262 ? 1 : -1;
						if (focusRow == 0) theme = Math.floorMod(theme + d, Themes.values().length);
						else if (focusRow == 1) size = Math.floorMod(size + d, 4);
						else reduced = !reduced;
						preview();
						narrate(focusRow == 0 ? Themes.values()[theme].displayName() : focusRow == 1 ? SIZES[size] : reduced ? "Reduced motion" : "Full motion");
						return true;
					}
					default -> { }
				}
			}
		}
		if (key == 258) { go(step + (shift(mods) ? -1 : 1)); return true; }
		return false;
	}

	private void pickNexus() {
		nexusPicked = true;
		nexusResult = NexusController.commandName(ClientPrefs.nexusCommand(nexusCursor)) + " would open now. In the game it does.";
	}

	@Override
	public boolean keyReleased(KeyEvent e) {
		if (matches(expand(), e.key())) expand().setDown(false);
		return super.keyReleased(e);
	}

	@Override
	protected boolean scroll(double x, double y, double amount) {
		if (step != 1) return false;
		var pl = Minecraft.getInstance().player;
		if (pl != null) selectSlot(Math.floorMod(pl.getInventory().getSelectedSlot() + (amount < 0 ? 1 : -1), 9));
		return true;
	}

	@Override
	protected boolean click(double x, double y, int button) {
		if (button != LEFT) return false;
		if (nextBox != null && nextBox.hit(x, y)) { next(); return true; }
		if (backBox != null && backBox.hit(x, y)) { go(step - 1); return true; }
		if (skipBox != null && skipBox.hit(x, y)) { finish(false); return true; }
		if (defaultsBox != null && defaultsBox.hit(x, y)) { useDefaults(); return true; }
		for (int i = 0; i < STEPS; i++) if (dotBoxes[i] != null && dotBoxes[i].hit(x, y)) { go(i); return true; }
		if (step == 0) for (int i = 0; i < 3; i++) if (layoutBoxes[i] != null && layoutBoxes[i].hit(x, y)) { layout = i; preview(); return true; }
		if (step == 2 && nexusBox != null && nexusBox.hit(x, y)) {
			if (!nexusOpen) { nexusOpen = true; return true; }
			nexusCursor = Math.clamp((int) ((x - nexusBox.x()) / (nexusBox.w() / 9)), 0, 8);
			pickNexus();
			return true;
		}
		if (step == 3) {
			for (int i = 0; i < themeBoxes.length; i++) if (themeBoxes[i] != null && themeBoxes[i].hit(x, y)) { theme = i; focusRow = 0; preview(); return true; }
			for (int i = 0; i < 4; i++) if (sizeBoxes[i] != null && sizeBoxes[i].hit(x, y)) { size = i; focusRow = 1; preview(); return true; }
			for (int i = 0; i < 2; i++) if (motionBoxes[i] != null && motionBoxes[i].hit(x, y)) { reduced = i == 1; focusRow = 2; preview(); return true; }
		}
		return false;
	}

	private void release() { if (expand() != null) expand().setDown(false); }

	@Override
	public void onClose() { finish(false); }

	@Override
	public boolean isPauseScreen() { return false; }

	@Override
	public void removed() {
		if (!finished) NoctenState.cancelDraft();
		release();
		super.removed();
	}

	@Override
	public String toString() { return "Onboarding step " + (step + 1) + " " + TITLES[step].toLowerCase(Locale.ROOT); }
}
