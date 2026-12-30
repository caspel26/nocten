package dev.caspel.nocten.fabric;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import dev.caspel.nocten.core.Ease;

/**
 * A Nocten screen drawn on the design grid: the screen is always 360 gu tall and W gu wide, whatever the GUI scale,
 * so every screen keeps the proportions of ui/*.png. Mouse input arrives in the same gu coordinates.
 */
abstract class Canvas extends NoctenScreen {
	protected final Screen parent;
	/** Virtual width in gu, and the current mouse position in gu. */
	protected float W = 640;
	protected static final float H = 360;
	protected double mx = -1, my = -1;
	private long lastNanos;
	/** Seconds since the previous frame, capped (for springs). */
	protected double dt;

	protected Canvas(String title, Screen parent) {
		super(Component.literal(title));
		this.parent = parent;
	}

	protected float k() { return height / H; }

	/**
	 * Whether the HUD's top chrome (compass, effects, minimap) stays visible under this screen. Full-width screens hide it
	 * (ui/08, ui/09), so it never sits on their headers; the rail, Studio and the waypoint prompt keep it.
	 */
	boolean hudChrome() { return false; }

	/** {fadeStart, fadeEnd} in GUI units where the blurred world turns sharp again, or null for a full blur. */
	float[] sharpWorld() { return null; }

	/** Panels ({x, y, w, h} in gu) that stay frosted while the rest of the world is sharp (ui/09), or null. */
	java.util.List<float[]> frosted() { return null; }

	/** The menu blur radius this screen asks for, given the theme's Blur (Prism asks for more, audit #02). */
	int blur(int themeBlur) { return themeBlur; }

	/**
	 * Whether this screen draws on Ui's light surface: in Paper every Nocten menu is a pale sheet with ink on it (the
	 * light mapping the inventory and the introduction card use). Screens that light only a part of themselves (the
	 * introduction's card) override this and switch {@link Ui#light(boolean)} around that part.
	 */
	protected boolean lightSurface() { return Ui.paper(); }

	/** Drawn under the HUD, right after the blur (Backdrop), in gu. Returns true if it drew; see {@link #backdropDrawn}. */
	protected void backdrop(GuiGraphicsExtractor g) {}

	/** True when {@link #backdrop} fades itself in (the rail). */
	protected boolean fadesOwnBackdrop() { return false; }

	/** True when this frame's backdrop already ran under the HUD; screens then skip drawing it themselves. */
	boolean backdropDrawn;

	void drawBackdrop(GuiGraphicsExtractor g) {
		Ui.sync();
		float s = g.guiHeight() / H;
		W = g.guiWidth() / s;
		g.pose().pushMatrix();
		g.pose().scale(s, s);
		// the veil arrives with the blur (160 ms), unless the screen fades its own backdrop
		float prev = Fx.fade(fadesOwnBackdrop() ? 1 : (float) Ease.outCubic(Ease.progress(sinceOpen(), 0, BLUR_MS)));
		boolean lit = Ui.light(lightSurface());
		try { backdrop(g); } finally { Fx.restore(prev); Ui.light(lit); }
		g.pose().popMatrix();
		backdropDrawn = true;
	}

	/** The exit, in gu, under the HUD (Backdrop). */
	void drawExit(GuiGraphicsExtractor g, float p) {
		Ui.sync();
		float s = g.guiHeight() / H;
		W = g.guiWidth() / s;
		g.pose().pushMatrix();
		g.pose().scale(s, s);
		boolean lit = Ui.light(lightSurface());
		try { paintExit(g, p); } finally { g.pose().popMatrix(); Ui.light(lit); }
	}

	@Override
	protected final void draw(GuiGraphicsExtractor g) {
		float s = g.guiHeight() / H;
		W = g.guiWidth() / s;
		Minecraft mc = Minecraft.getInstance();
		double nx = mc.mouseHandler.getScaledXPos(mc.getWindow()) / s, ny = mc.mouseHandler.getScaledYPos(mc.getWindow()) / s;
		// The pointer moving hands the focus look back to the mouse (no focus rings until the keyboard is used again).
		if (mx >= 0 && (Math.abs(nx - mx) > 0.5 || Math.abs(ny - my) > 0.5)) keyboard = false;
		mx = nx;
		my = ny;
		long now = Fx.nanos();
		dt = lastNanos == 0 ? 0 : Math.clamp((now - lastNanos) / 1e9, 0, 0.1);
		lastNanos = now;
		opened();
		Ui.sync();
		g.pose().pushMatrix();
		g.pose().scale(s, s);
		// The entrance (impact pass): unless the screen choreographs its own, everything fades in and slides in from the left.
		float e = ownEntrance() ? 1 : (float) Ease.outCubic(Ease.progress(sinceOpen(), 0, ENTER_MS));
		float prev = Fx.fade(e);
		if (e < 1 && Fx.travel()) g.pose().translate((e - 1) * 10, 0);
		boolean lit = Ui.light(lightSurface());
		try {
			paint(g);
			paintToast(g);
			paintModal(g);
		} finally {
			Ui.light(lit);
			Fx.restore(prev);
			g.pose().popMatrix();
		}
	}

	// ---- choreography (impact pass): entrance, exit, blur ramp, aurora ----
	/** Entrance length for screens without their own choreography; the blur ramps in over {@link #BLUR_MS}. */
	static final int ENTER_MS = 220, BLUR_MS = 160, EXIT_MS = 150;
	private long openedAt = -1;
	private int openedW = -1, openedH = -1;

	/** Starts the entrance on the first frame after the screen was shown (not after a resize). */
	private boolean shownBefore;

	private void opened() {
		if (openedAt >= 0) return;
		openedAt = Fx.millis();
		if (shownBefore) { openedAt -= 90; return; } // coming back from a child screen: a shorter, quieter entrance
		shownBefore = true;
		if (openSound()) Fx.sound(Fx.Sound.OPEN);
	}

	@Override
	protected void init() {
		super.init();
		if (width != openedW || height != openedH) { boolean resize = openedW >= 0; openedW = width; openedH = height; if (resize) return; }
		openedAt = -1;
	}

	private ServerCards cards;

	protected ServerCards serverCards() {
		if (cards == null) cards = new ServerCards();
		return cards;
	}

	protected float enterFrame(GuiGraphicsExtractor g) {
		return enter(g, reveal(0, 0, 0, ENTER_MS), -10, 0);
	}

	/** Milliseconds since this screen was shown. */
	protected double sinceOpen() { return openedAt < 0 ? 0 : Fx.millis() - openedAt; }

	/** True when the screen staggers its own parts ({@link #reveal}); otherwise the whole screen fades and slides. */
	protected boolean ownEntrance() { return false; }

	/** Whether opening this screen plays the soft whoosh (the rail and the hub do; screens opened from them do not). */
	protected boolean openSound() { return parent == null || parent instanceof net.minecraft.client.gui.screens.TitleScreen; }

	/**
	 * Entrance progress (eased, 0..1) of part {@code i} of a staggered screen: parts start {@code firstMs} after opening
	 * and {@code stepMs} apart, each taking {@code durMs}.
	 */
	protected float reveal(int i, double firstMs, double stepMs, double durMs) {
		return (float) Ease.outQuint(Ease.stagger(sinceOpen(), i, firstMs, stepMs, durMs));
	}

	/** Begins a staggered part: fades it to {@code a} and offsets it by (1 - a) × (dx, dy) gu. Pair with {@link #leave}. */
	protected float enter(GuiGraphicsExtractor g, float a, float dx, float dy) {
		float prev = Fx.fade(a);
		g.pose().pushMatrix();
		if (a < 1 && Fx.travel()) g.pose().translate((1 - a) * dx, (1 - a) * dy);
		return prev;
	}

	protected void leave(GuiGraphicsExtractor g, float prev) {
		g.pose().popMatrix();
		Fx.restore(prev);
	}

	/** The menu blur, ramped in over 160 ms (never below 1, so the crisp-HUD path stays on). */
	int rampedBlur(int themeBlur) {
		int b = blur(themeBlur);
		if (b <= 1 || !Fx.travel()) return b;
		double t = Ease.outCubic(Ease.progress(sinceOpen(), 0, BLUR_MS));
		return Math.max(1, (int) Math.round(b * t));
	}

	/**
	 * A slow lilac aurora behind the content: three large soft lights drifting on long sine paths (still with Reduced
	 * motion, absent with High contrast). Cheap: three tinted sprites.
	 */
	protected void aurora(GuiGraphicsExtractor g, float x, float y, float w, float h, float strength) {
		if (!Fx.lights() || strength <= 0) return;
		var c = Ui.colors();
		double t = Fx.travel() ? Fx.millis() / 1000.0 : 0;
		float a = 0.16f * strength;
		// Follow the world: the aurora leans with the HUD accent (the tint is off in the Theme editor and with High contrast)
		boolean world = !(this instanceof ThemeScreen);
		int sec = world ? HudSignals.accent(c.secondary(), c.background()) : c.secondary();
		int str = world ? HudSignals.accent(c.structure(), c.background()) : c.structure();
		int hil = world ? HudSignals.accent(c.highlight(), c.background()) : c.highlight();
		Fx.glow(g, x + w * (0.25f + 0.10f * (float) Math.sin(t * 0.21)), y + h * (0.30f + 0.08f * (float) Math.sin(t * 0.17 + 1)),
			w * 0.9f, h * 0.75f, Ui.alpha(a, sec));
		Fx.glow(g, x + w * (0.65f + 0.12f * (float) Math.sin(t * 0.13 + 2)), y + h * (0.62f + 0.10f * (float) Math.cos(t * 0.19)),
			w * 0.8f, h * 0.7f, Ui.alpha(a * 0.8f, str));
		Fx.glow(g, x + w * (0.45f + 0.15f * (float) Math.cos(t * 0.11 + 4)), y + h * (0.85f + 0.05f * (float) Math.sin(t * 0.23)),
			w * 0.7f, h * 0.45f, Ui.alpha(a * 0.6f, hil));
	}

	/** Remembers this screen for the exit when it is replaced; the HUD then plays {@link #paintExit} if the game shows. */
	@Override
	public void removed() {
		if (cards != null) cards.close();
		super.removed();
		Exit.closing(this);
	}

	/**
	 * The exit, drawn under the HUD after the screen closed to the game: by default the screen's backdrop fades out
	 * over 150 ms while the blur ramps down. {@code p} runs 0..1.
	 */
	protected void paintExit(GuiGraphicsExtractor g, float p) {
		float prev = Fx.fade(1 - (float) Ease.outCubic(p));
		try { backdrop(g); } finally { Fx.restore(prev); }
	}

	/** The screen that just closed to the game, played out by the HUD layer for {@link #EXIT_MS}. */
	static final class Exit {
		private static Canvas last;
		private static long at;

		static void closing(Canvas c) { last = c; at = Fx.millis(); }

		/** The closing screen while its exit runs and the game is showing, else null. */
		static Canvas active() {
			if (last == null) return null;
			if (Minecraft.getInstance().gui.screen() != null || Fx.millis() - at >= EXIT_MS) { last = null; return null; }
			return last;
		}

		static float progress() { return (float) Ease.progress(Fx.millis() - at, 0, EXIT_MS); }
	}

	// ---- shared interaction model (audit #09, #11, #38) ----

	/**
	 * True after a key moved the focus and until the mouse moves: focus outlines are drawn only then, like a browser's
	 * focus-visible, so pointing never leaves rings behind.
	 */
	protected boolean keyboard;
	/** True while handling the second click of a double click (sliders reset to their default on it). */
	protected boolean doubleClicked;
	private final java.util.Map<String, float[]> anims = new java.util.HashMap<>();

	/**
	 * A named 0..1 animation value moving toward {@code target} over {@code ms} (Ui timings). {@code travel} marks
	 * movement and scale, which jump with Reduced motion; opacity changes keep their short fade.
	 */
	protected float anim(String key, float target, int ms, boolean travel) {
		float[] v = anims.computeIfAbsent(key, k -> new float[] {target});
		v[0] = Ui.approach(v[0], target, dt, ms, travel);
		return v[0];
	}

	/** Focus ring for a control, faded in over the focus timing; drawn only in keyboard mode. */
	protected void ring(GuiGraphicsExtractor g, String key, Ui.Rect r, boolean focused) {
		float a = anim("ring:" + key, focused && keyboard ? 1 : 0, Ui.FOCUS_MS, false);
		if (r != null) Ui.focusRing(g, r.x(), r.y(), r.w(), r.h(), a);
	}

	/** Says {@code s} through Minecraft's narrator when it is on (focus changes, values). */
	protected static void narrate(String s) {
		try {
			var n = Minecraft.getInstance().getNarrator();
			if (n.isActive()) n.saySystemNow(Component.literal(s));
		} catch (RuntimeException ignored) { /* narration is best effort */ }
	}

	private String lastNarrated;

	/** Narrates the focused control's label, value and state once each time it changes. */
	protected void narrateFocus(String s) {
		if (s == null || s.equals(lastNarrated)) return;
		lastNarrated = s;
		narrate(s);
	}

	// Toast: a short notice with an Undo action (Settings keeps simple toggles immediate, with this to take them back).
	private String toastText;
	private Runnable toastUndo;
	private long toastUntil, toastAt;
	private Ui.Rect toastUndoBox;

	protected void toast(String text, Runnable undo) {
		toastText = text;
		toastUndo = undo;
		toastUntil = System.currentTimeMillis() + 4000;
		toastAt = Fx.millis();
	}

	/** Where the toast is centred, in gu: {cx, top}. */
	protected float[] toastAnchor() { return new float[] {W / 2, H - 150}; }

	private void paintToast(GuiGraphicsExtractor g) {
		toastUndoBox = null;
		long left = toastUntil - System.currentTimeMillis();
		if (toastText == null || left <= 0) { toastText = null; return; }
		float a = Math.min(1, left / 300f) * (float) Ease.outCubic(Ease.progress(Fx.millis() - toastAt, 0, Ui.PANEL_MS));
		float[] at = toastAnchor();
		String undo = toastUndo == null ? null : "Undo";
		float tw = Ui.width(toastText, Ui.STRONG, Ui.BODY), uw = undo == null ? 0 : Ui.width(undo, Ui.STRONG, Ui.BODY) + Ui.keycapsWidth("Ctrl+Z", "") + 10;
		float w = tw + uw + 16, h = 17, x = at[0] - w / 2, y = at[1] + (1 - a) * (Ui.reducedMotion() ? 0 : 4);
		Ui.panel(g, x, y, w, h);
		Ui.text(g, toastText, x + 8, y + 4.6f, Ui.BODY, Ui.alpha(a, 0xFFFFFF), Ui.STRONG);
		if (undo != null) {
			float ux = x + 8 + tw + 10;
			float lw = Ui.text(g, undo, ux, y + 4.6f, Ui.BODY, Ui.link(), Ui.STRONG);
			Ui.rect(g, ux, y + 13.2f, lw, 0.8f, Ui.solid(Ui.colors().structure()));
			Ui.keycap(g, ux + lw + 4, y + 5.2f, "Ctrl+Z", null);
			toastUndoBox = new Ui.Rect(ux - 3, y, uw + 3, h);
		}
	}

	/** Runs the toast's Undo (Ctrl+Z or a click). Returns false when there is nothing to undo. */
	protected boolean undoToast() {
		if (toastUndo == null || toastText == null) return false;
		Runnable r = toastUndo;
		toastText = null;
		toastUndo = null;
		r.run();
		return true;
	}

	// Modal choice (audit #09): "Save, Discard, Continue editing" when leaving an editor with changes.
	private String modalTitle, modalBody;
	private String[] modalButtons;
	private java.util.function.IntConsumer modalPick;
	private int modalFocus;
	private final java.util.List<Ui.Rect> modalBoxes = new java.util.ArrayList<>();

	/** Opens a modal with buttons; Esc picks the last one. The first button is focused. */
	protected void modal(String title, String body, String[] buttons, java.util.function.IntConsumer pick) {
		modalTitle = title;
		modalBody = body;
		modalButtons = buttons;
		modalPick = pick;
		modalFocus = 0;
		narrate(title + ". " + body + " " + String.join(", ", buttons));
	}

	protected boolean modalOpen() { return modalButtons != null; }

	private void pickModal(int i) {
		var p = modalPick;
		modalButtons = null;
		modalPick = null;
		if (p != null) p.accept(i);
	}

	/** Test hook: the gu centre of a modal button after the first frame. */
	public float[] modalPoint(int i) {
		if (i >= modalBoxes.size()) return null;
		Ui.Rect b = modalBoxes.get(i);
		return new float[] {b.x() + b.w() / 2, b.y() + b.h() / 2};
	}

	public boolean modalShown() { return modalOpen(); }

	private void paintModal(GuiGraphicsExtractor g) {
		modalBoxes.clear();
		if (modalButtons == null) return;
		float a = anim("modal", 1, Ui.PANEL_MS, false);
		Ui.rect(g, 0, 0, W, H, Ui.alpha(0.55f * a, Ui.colors().background()));
		float w = 220, x = W / 2 - w / 2;
		var lines = Ui.wrap(modalBody, Ui.STRONG, Ui.BODY, w - 24);
		float h = 40 + lines.size() * 10.5f + 20, y = H / 2 - h / 2 - 30 + (1 - a) * (Ui.reducedMotion() ? 0 : 6);
		Ui.panel(g, x, y, w, h);
		Ui.section(g, modalTitle, x + 12, y + 11);
		float ty = y + 27;
		for (String l : lines) { Ui.text(g, l, x + 12, ty, Ui.BODY, Ui.dim(), Ui.STRONG); ty += 10.5f; }
		float bx = x + w - 12;
		for (int i = modalButtons.length - 1; i >= 0; i--) {
			float bw = Ui.width(modalButtons[i], Ui.STRONG, Ui.BODY) + 14;
			bx -= bw;
			Ui.Rect r = new Ui.Rect(bx, y + h - 22, bw, 15);
			// hover lifts the edge; the focused button has the one ring
			Ui.buttonSurface(g, r, i == 0, i != modalFocus && r.hit(mx, my));
			Ui.text(g, modalButtons[i], bx + 7, r.y() + 3.8f, Ui.BODY, i == 0 ? Ui.solid(Ui.colors().background()) : Ui.WHITE, Ui.STRONG);
			if (i == modalFocus) Ui.focusRing(g, r.x(), r.y(), r.w(), r.h(), 1);
			modalBoxes.add(0, r);
			bx -= 6;
		}
	}

	private boolean modalKey(int key, int mods) {
		int n = modalButtons.length;
		switch (key) {
			case 263, 265 -> modalFocus = Math.floorMod(modalFocus - 1, n);
			case 262, 264 -> modalFocus = Math.floorMod(modalFocus + 1, n);
			case 258 -> modalFocus = Math.floorMod(modalFocus + (shift(mods) ? -1 : 1), n);
			case 256 -> pickModal(n - 1);
			default -> { if (activate(key)) pickModal(modalFocus); }
		}
		if (modalButtons != null) narrateFocus(modalButtons[modalFocus]);
		return true;
	}

	protected abstract void paint(GuiGraphicsExtractor g);

	/**
	 * Stable mouse buttons for {@link #click} and {@link #drag}: {@link #LEFT} 0, {@link #RIGHT} 1, {@link #MIDDLE} 2.
	 * Minecraft 26.x numbers buttons the SDL way (InputConstants.MOUSE_BUTTON_LEFT = 1, RIGHT = 3), so a raw
	 * {@code button == 0} test never sees a real left click; {@link #button(int)} translates.
	 */
	protected static final int LEFT = 0, RIGHT = 1, MIDDLE = 2;

	static int button(int raw) {
		if (raw == InputConstants.MOUSE_BUTTON_LEFT) return LEFT;
		if (raw == InputConstants.MOUSE_BUTTON_RIGHT) return RIGHT;
		if (raw == InputConstants.MOUSE_BUTTON_MIDDLE) return MIDDLE;
		return 10 + raw;
	}

	protected boolean click(double x, double y, int button) { return false; }
	protected boolean drag(double x, double y, int button) { return false; }
	protected void release(double x, double y) {}
	protected boolean scroll(double x, double y, double amount) { return false; }
	/**
	 * Screens receive stable key numbers: 265 up, 264 down, 263 left, 262 right, 257 enter, 335 keypad enter, 258 tab,
	 * 259 backspace, 261 delete, 256 escape, 32 space, 268 home, 269 end, 266 page up, 267 page down, 'A'..'Z' and '0'..'9' as ASCII. Minecraft 26.x reports SDL
	 * scancodes (Down = 81, Esc = 41), which {@link #legacy(int)} translates. {@link #rawKey} keeps the real code.
	 */
	protected boolean key(int key, int mods) { return false; }

	/** The scancode of the key being handled (for rebinding). */
	protected int rawKey;
	/** The key or mouse event being handled, for KeyMapping.matches (keyboard and mouse bindings alike). */
	protected KeyEvent keyEvent;
	protected MouseButtonEvent mouseEvent;

	static int legacy(int sdl) {
		return switch (sdl) {
			case InputConstants.KEY_HOME -> 268;
			case InputConstants.KEY_END -> 269;
			case InputConstants.KEY_PAGEUP -> 266;
			case InputConstants.KEY_PAGEDOWN -> 267;
			case InputConstants.KEY_UP -> 265;
			case InputConstants.KEY_DOWN -> 264;
			case InputConstants.KEY_LEFT -> 263;
			case InputConstants.KEY_RIGHT -> 262;
			case InputConstants.KEY_RETURN -> 257;
			case InputConstants.KEY_NUMPADENTER -> 335;
			case InputConstants.KEY_TAB -> 258;
			case InputConstants.KEY_BACKSPACE -> 259;
			case InputConstants.KEY_DELETE -> 261;
			case InputConstants.KEY_ESCAPE -> 256;
			case InputConstants.KEY_SPACE -> 32;
			case InputConstants.KEY_0 -> 48;
			default -> sdl >= InputConstants.KEY_A && sdl <= InputConstants.KEY_A + 25 ? 'A' + (sdl - InputConstants.KEY_A)
				: sdl >= InputConstants.KEY_1 && sdl <= InputConstants.KEY_9 ? '1' + (sdl - InputConstants.KEY_1)
				: sdl >= 32 && sdl <= 127 || sdl >= 256 && sdl <= 270 ? sdl | 0x10000 : sdl; // unmapped keys must not collide with letters or arrows
		};
	}
	protected boolean typed(String s) { return false; }

	/**
	 * Modifiers as {@link #key} receives them: 1 Shift, 2 Control (Cmd on macOS), 4 Alt. Minecraft 26.x reports SDL
	 * modifier bits (Shift 0x3, Control 0xC0, Alt 0x300), which {@link #legacyMods} translates; a raw {@code mods & 2}
	 * test would see the right Shift key, not Control.
	 */
	protected static boolean shift(int mods) { return (mods & 1) != 0; }
	protected static boolean ctrl(int mods) { return (mods & 2) != 0; }

	static int legacyMods(net.minecraft.client.input.InputWithModifiers e) {
		boolean shift = e.hasShiftDown() || down(InputConstants.KEY_LSHIFT) || down(InputConstants.KEY_RSHIFT);
		boolean ctrl = e.hasControlDownWithQuirk() || down(InputConstants.KEY_LCONTROL) || down(InputConstants.KEY_RCONTROL);
		boolean alt = e.hasAltDown() || down(InputConstants.KEY_LALT) || down(InputConstants.KEY_RALT);
		return (shift ? 1 : 0) | (ctrl ? 2 : 0) | (alt ? 4 : 0);
	}

	/** Live key state as well as the event's modifier bits (synthetic key events, such as the game test's, carry none). */
	private static boolean down(int key) {
		try { return InputConstants.isKeyDown(key); } catch (RuntimeException e) { return false; }
	}
	protected static boolean activate(int key) { return key == 257 || key == 335 || key == 32; }

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
		double x = e.x() / k(), y = e.y() / k();
		mouseEvent = e;
		keyboard = false;
		if (modalButtons != null) {
			for (int i = 0; i < modalBoxes.size(); i++) if (modalBoxes.get(i).hit(x, y)) { pickModal(i); return true; }
			return true; // a modal keeps the clicks
		}
		if (toastUndoBox != null && toastUndoBox.hit(x, y) && button(e.button()) == LEFT) { undoToast(); return true; }
		doubleClicked = doubleClick;
		try {
			return click(x, y, button(e.button())) || super.mouseClicked(e, doubleClick);
		} finally {
			doubleClicked = false;
		}
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
		if (modalButtons != null) return true;
		return drag(e.x() / k(), e.y() / k(), button(e.button())) || super.mouseDragged(e, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent e) {
		release(e.x() / k(), e.y() / k());
		return super.mouseReleased(e);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double h, double v) {
		if (modalButtons != null) return true;
		return scroll(x / k(), y / k(), v) || super.mouseScrolled(x, y, h, v);
	}

	@Override
	public boolean keyPressed(KeyEvent e) {
		rawKey = e.key();
		keyEvent = e;
		int key = legacy(e.key()), mods = legacyMods(e);
		if (key == 258 || (key >= 262 && key <= 265)) keyboard = true;
		if (modalButtons != null) return modalKey(key, mods);
		return key(key, mods) || super.keyPressed(e);
	}

	@Override
	public boolean charTyped(CharacterEvent e) {
		if (modalButtons != null) return true;
		return typed(e.codepointAsString()) || super.charTyped(e);
	}

	/** Esc returns to the screen that opened this one (the pause menu, the hub, or the game). */
	@Override
	public void onClose() { Fx.sound(Fx.Sound.BACK); HudBridge.show(Minecraft.getInstance(), parent); }

	/**
	 * A value label that counts to its new number instead of jumping ("100%" → "60%" runs through the numbers in about
	 * 200 ms). The text's first number is animated; its decimals and the rest of the text are kept. Allocates only while
	 * a count runs.
	 */
	protected String counted(String key, String text) {
		int i = 0, n = text.length();
		while (i < n && !Character.isDigit(text.charAt(i)) && text.charAt(i) != '-') i++;
		int j = i;
		if (j < n && text.charAt(j) == '-') j++;
		while (j < n && (Character.isDigit(text.charAt(j)) || text.charAt(j) == '.')) j++;
		if (j == i) return text;
		double target;
		try { target = Double.parseDouble(text.substring(i, j)); } catch (NumberFormatException e) { return text; }
		float[] v = anims.computeIfAbsent("count:" + key, k -> new float[] {(float) target});
		v[0] = Fx.travel() ? (float) Ease.approach(v[0], target, 16, dt, 0.004) : (float) target;
		if (v[0] == (float) target) return text;
		int dot = text.substring(i, j).indexOf('.');
		int decimals = dot < 0 ? 0 : j - i - dot - 1;
		String num = decimals == 0 ? Long.toString(Math.round(v[0])) : String.format(java.util.Locale.ROOT, "%." + decimals + "f", v[0]);
		return text.substring(0, i) + num + text.substring(j);
	}

	protected void open(Screen s) { HudBridge.show(Minecraft.getInstance(), s); }

	@Override
	public boolean isPauseScreen() { return parent != null && parent.isPauseScreen(); }

	/** Critically damped spring step (MOTION.md), or a jump with reduced motion. Returns {x, v}. */
	protected static double[] spring(double x, double v, double to, double omega, double dt) {
		if (NoctenState.settings().active().reducedMotion() || dt <= 0) return new double[] {to, 0};
		omega *= NoctenState.style().motion().scale();
		double a = x - to, b = v + omega * a, e = Math.exp(-omega * dt);
		return new double[] {to + (a + b * dt) * e, (v - omega * b * dt) * e};
	}
}
