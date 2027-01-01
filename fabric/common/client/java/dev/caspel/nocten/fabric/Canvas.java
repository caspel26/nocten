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
import dev.caspel.nocten.core.MenuMetrics;
import dev.caspel.nocten.core.MenuMotion;

/**
 * A Nocten screen drawn in menu units (MenuSpace, docs/design/menus.md): a unit is a fixed number of physical pixels set
 * by the GUI scale and the Menu size preference, so the screen is W x H units and a taller window shows more, not bigger.
 * Mouse input arrives in the same units. Screens read {@link #W} and {@link #H} every frame and lay out to them; the
 * responsive helpers ({@link #tier}, {@link #isShort}, {@link #margin}) carry the spec's rules.
 */
abstract class Canvas extends NoctenScreen {
	protected final Screen parent;
	/** The screen's size in menu units this frame, and the current mouse position in units. */
	protected float W = 640, H = 360;
	protected double mx = -1, my = -1;
	private long lastNanos;
	/** Seconds since the previous frame, capped (for springs). */
	protected double dt;

	protected Canvas(String title, Screen parent) {
		super(Component.literal(title));
		this.parent = parent;
	}

	/** GUI units per unit of this screen: menu units (MenuSpace), unless the screen edits the HUD in its own space. */
	protected float k() { return MenuSpace.guiPerUnit(); }

	/** Sets {@link #W} and {@link #H} for this frame and returns the pose scale (GUI units per unit). */
	private float measure(GuiGraphicsExtractor g) {
		float s = k();
		W = g.guiWidth() / s;
		H = g.guiHeight() / s;
		return s;
	}

	/** The spec's width bands (navigation and preview, navigation, a dropdown in place of navigation). */
	protected MenuMetrics.Tier tier() { return MenuMetrics.tier(W); }

	/** Below 310 u: pin the header and footer, shrink the margins, scroll the body. */
	protected boolean isShort() { return MenuMetrics.isShort(H); }

	/** The outer margin: 24 u, 8 u on short windows. */
	protected float margin() { return MenuMetrics.margin(H); }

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
		Ui.menuDensity();
		float s = measure(g);
		g.pose().pushMatrix();
		g.pose().scale(s, s);
		// the veil arrives with the blur (160 ms), unless the screen fades its own backdrop
		float prev = Fx.fade(fadesOwnBackdrop() ? 1 : veilIn());
		boolean lit = Ui.light(lightSurface());
		try { backdrop(g); } finally { Fx.restore(prev); Ui.light(lit); }
		g.pose().popMatrix();
		backdropDrawn = true;
	}

	/** The exit, in gu, under the HUD (Backdrop). */
	void drawExit(GuiGraphicsExtractor g, float p) {
		Ui.sync();
		Ui.menuDensity();
		float s = measure(g);
		g.pose().pushMatrix();
		g.pose().scale(s, s);
		boolean lit = Ui.light(lightSurface());
		try { paintExit(g, p); } finally { g.pose().popMatrix(); Ui.light(lit); }
	}

	@Override
	protected final void draw(GuiGraphicsExtractor g) {
		Ui.sync();
		Ui.menuDensity();
		float s = measure(g);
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
		g.pose().pushMatrix();
		g.pose().scale(s, s);
		// The entrance (MenuMotion): unless the screen groups its own parts, everything arrives as one group from the thread side.
		float e = ownEntrance() ? 1 : group(0);
		float prev = Fx.fade(e);
		if (e < 1) g.pose().translate(-MenuMotion.entranceOffset(e, !Fx.travel()), 0);
		boolean lit = Ui.light(lightSurface());
		try {
			paint(g);
			endScrolls();
			paintToast(g);
			paintModal(g);
		} finally {
			Ui.light(lit);
			Fx.restore(prev);
			g.pose().popMatrix();
		}
	}

	// ---- choreography (MenuMotion): entrance groups, exit, veil and blur ramp ----
	/** The veil and blur ramp, and the exit (Reduced motion: shorter fades). */
	static int blurMs() { return Fx.travel() ? MenuMotion.VEIL : MenuMotion.VEIL_REDUCED; }
	static int exitMs() { return MenuMotion.exit(!Fx.travel()); }
	private long openedAt = -1;
	private int openedW = -1, openedH = -1;

	private void opened() {
		if (openedAt >= 0) return;
		openedAt = Fx.millis();
		if (shownBefore) return; // back from a child screen: the same short entrance, no second sound
		shownBefore = true;
		if (openSound()) Fx.sound(Fx.Sound.OPEN);
	}

	/** Set once the screen has shown (a child screen returning to it does not replay the open sound). */
	private boolean shownBefore;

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

	/** Milliseconds since this screen was shown. */
	protected double sinceOpen() { return openedAt < 0 ? 0 : Fx.millis() - openedAt; }

	/** The veil's opacity while it arrives. */
	protected float veilIn() { return (float) Ease.outCubic(Ease.progress(sinceOpen(), 0, blurMs())); }

	/** True when the screen reveals its own groups ({@link #group}); otherwise the whole screen arrives as one. */
	protected boolean ownEntrance() { return false; }

	/** Whether opening this screen plays the soft whoosh (the rail and the hub do; screens opened from them do not). */
	protected boolean openSound() { return parent == null || parent instanceof net.minecraft.client.gui.screens.TitleScreen; }

	/** Entrance groups: the header first, the navigation 30 ms later, the content 30 ms after that (spec 3). */
	protected static final int GROUP_HEADER = 0, GROUP_NAV = 1, GROUP_CONTENT = 2;

	/**
	 * Entrance progress (eased, 0..1) of {@code group}: 200 ms outCubic each, 30 ms apart, settled by 260 ms; one
	 * simultaneous 120 ms fade with Reduced motion. No row staggers.
	 */
	protected float group(int group) { return (float) MenuMotion.entrance(sinceOpen(), group, !Fx.travel()); }

	/** Begins an entrance group: fades it and moves it the rest of its 6-u travel from the thread side (the left). Pair with {@link #leave}. */
	protected float enterGroup(GuiGraphicsExtractor g, int group) {
		float a = group(group);
		float prev = Fx.fade(a);
		g.pose().pushMatrix();
		if (a < 1) g.pose().translate(-MenuMotion.entranceOffset(a, !Fx.travel()), 0);
		return prev;
	}

	/** Begins a part with its own opacity {@code a} and offset (1 - a) x (dx, dy) (travel only without Reduced motion). Pair with {@link #leave}. */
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

	/** The menu blur, ramped in with the veil (never below 1, so the crisp-HUD path stays on). */
	int rampedBlur(int themeBlur) {
		int b = blur(themeBlur);
		if (b <= 1 || !Fx.travel()) return b;
		double t = Ease.outCubic(Ease.progress(sinceOpen(), 0, blurMs()));
		return Math.max(1, (int) Math.round(b * t));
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
	 * (120 ms inCubic) while the blur ramps down. {@code p} runs 0..1.
	 */
	protected void paintExit(GuiGraphicsExtractor g, float p) {
		float prev = Fx.fade(1 - (float) Ease.inCubic(p));
		try { backdrop(g); } finally { Fx.restore(prev); }
	}

	/** The screen that just closed to the game, played out by the HUD layer for {@link #exitMs}. */
	static final class Exit {
		private static Canvas last;
		private static long at;

		static void closing(Canvas c) { last = c; at = Fx.millis(); }

		/** The closing screen while its exit runs and the game is showing, else null. */
		static Canvas active() {
			if (last == null) return null;
			if (Minecraft.getInstance().gui.screen() != null || Fx.millis() - at >= exitMs()) { last = null; return null; }
			return last;
		}

		static float progress() { return (float) Ease.progress(Fx.millis() - at, 0, exitMs()); }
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

	/** Focus ring for a control: immediate (spec 3, keyboard focus), drawn only in keyboard mode. {@code key} is kept for callers. */
	protected void ring(GuiGraphicsExtractor g, String key, Ui.Rect r, boolean focused) {
		if (r != null && focused && keyboard) Ui.focusRing(g, r.x(), r.y(), r.w(), r.h(), 1);
	}

	// ---- pressed state (spec 2.5): the control under a held left button darkens ----
	private boolean mouseDown;
	private double downX, downY;

	/** True while the left button that went down inside {@code r} is held there. */
	protected boolean pressed(Ui.Rect r) { return mouseDown && r != null && r.hit(downX, downY) && r.hit(mx, my); }

	/** Whether a Shift key is down (the wheel's page step). */
	protected static boolean shiftDown() { return down(InputConstants.KEY_LSHIFT) || down(InputConstants.KEY_RSHIFT); }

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

	// ---- toast (spec 4): one at a time, bottom centre above the HUD; 2.5 s, 6 s with Undo (paused while hovered) ----
	private String toastText;
	private Runnable toastUndo;
	private long toastAt, toastLife, toastPausedAt = -1;
	private Ui.Rect toastUndoBox, toastBox;

	/** Shows a confirmation, or one with Undo when {@code undo} is not null (replacing the toast on screen). */
	protected void toast(String text, Runnable undo) {
		boolean same = toastText != null && toastText.equals(text) && visibleToast();
		toastText = text;
		toastUndo = undo;
		toastLife = undo == null ? MenuMotion.TOAST_LIFE : MenuMotion.TOAST_UNDO_LIFE;
		long now = Fx.millis();
		// successive changes to the same setting coalesce: the toast stays up instead of fading in again
		toastAt = same ? now - (Fx.travel() ? MenuMotion.TOAST_IN : MenuMotion.TOAST_IN_REDUCED) : now;
		toastPausedAt = -1;
	}

	private boolean visibleToast() { return toastText != null && Fx.millis() - toastAt < toastLife; }

	/** Where the toast is centred, in units: {cx, bottom}. By default above the HUD's status rows (24 u over the hotbar thread's band). */
	protected float[] toastAnchor() { return new float[] {W / 2, H - MenuSpace.fromHud(66) - 8}; }

	/**
	 * Menu units per unit of this screen for the shared chrome (toast, modal). 1 for menus; HUD Studio, which works in
	 * the HUD's space, returns its menu scale so its toast and modal are the same size as everywhere else.
	 */
	protected float chromeScale() { return 1; }

	private void paintToast(GuiGraphicsExtractor g) {
		toastUndoBox = null;
		toastBox = null;
		if (toastText == null) return;
		float cs = chromeScale();
		if (cs != 1) {
			g.pose().pushMatrix();
			g.pose().scale(cs, cs);
			float w0 = W, h0 = H; double mx0 = mx, my0 = my;
			W /= cs; H /= cs; mx /= cs; my /= cs;
			try { drawToast(g); } finally { W = w0; H = h0; mx = mx0; my = my0; g.pose().popMatrix(); }
			return;
		}
		drawToast(g);
	}

	private void drawToast(GuiGraphicsExtractor g) {
		long now = Fx.millis();
		// hovering the toast (or its Undo) holds it
		if (toastBox != null || lastToastBox != null && lastToastBox.hit(mx, my)) { if (toastPausedAt < 0) toastPausedAt = now; }
		else if (toastPausedAt >= 0) { toastAt += now - toastPausedAt; toastPausedAt = -1; }
		long t = (toastPausedAt >= 0 ? toastPausedAt : now) - toastAt;
		if (t >= toastLife) { toastText = null; toastUndo = null; lastToastBox = null; return; }
		float a = (float) MenuMotion.toastOpacity(t, toastLife, !Fx.travel());
		float[] at = toastAnchor();
		String undo = toastUndo == null ? null : "Undo";
		float k = Ui.BODY;
		float tw = Ui.width(toastText, Ui.STRONG, k), uw = undo == null ? 0 : Ui.width(undo, Ui.STRONG, k) + 4 + Ui.keycapWidth("Ctrl+Z") + 12;
		float h = 18, w = tw + uw + 20, x = at[0] - w / 2;
		float lift = Fx.travel() && t < MenuMotion.TOAST_IN ? (1 - a) * MenuMotion.TOAST_TRAVEL : 0;
		float y = at[1] - h + lift;
		float prev = Fx.fade(a);
		try {
			Ui.popover(g, x, y, w, h);
			Ui.text(g, toastText, x + 10, Ui.capTop(y + h / 2, k), k, Ui.ink(), Ui.STRONG);
			if (undo != null) {
				float ux = x + 10 + tw + 12;
				Ui.Rect ub = new Ui.Rect(ux - 4, y + 2, uw - 4, h - 4);
				Ui.quietFill(g, ub, ub.hit(mx, my), pressed(ub));
				float lw = Ui.text(g, undo, ux, Ui.capTop(y + h / 2, k), k, Ui.link(), Ui.STRONG);
				Ui.keycap(g, ux + lw + 4, Ui.capTop(y + h / 2, Ui.SMALL), "Ctrl+Z", null);
				toastUndoBox = ub;
			}
		} finally { Fx.restore(prev); }
		lastToastBox = new Ui.Rect(x, y, w, h);
	}

	private Ui.Rect lastToastBox;

	/** Test hooks: the toast on screen (null when none), whether it offers Undo, and the centre of its Undo. */
	public String toastText() { return visibleToast() ? toastText : null; }
	public boolean toastHasUndo() { return visibleToast() && toastUndo != null; }
	public float[] toastUndoPoint() { float cs = chromeScale(); return toastUndoBox == null ? null : new float[] {(toastUndoBox.x() + toastUndoBox.w() / 2) * cs, (toastUndoBox.y() + toastUndoBox.h() / 2) * cs}; }

	/** Runs the toast's Undo (Ctrl+Z or a click). Returns false when there is nothing to undo. */
	protected boolean undoToast() {
		if (toastUndo == null || toastText == null) return false;
		Runnable r = toastUndo;
		toastText = null;
		toastUndo = null;
		r.run();
		return true;
	}

	// ---- modal (spec 4): one decision, Continue editing / Discard / Save, input trapped ----
	private String modalTitle, modalBody;
	private String[] modalButtons;
	private java.util.function.IntConsumer modalPick;
	private int modalFocus, modalPrimary, modalDanger;
	private long modalAt;
	private final java.util.List<Ui.Rect> modalBoxes = new java.util.ArrayList<>();

	/**
	 * Opens a modal. Buttons read left to right; the first is the safe way back (Continue editing): it is focused
	 * initially and Esc picks it. {@code primary} is drawn as the one primary button, {@code danger} in danger text (-1:
	 * none). Pointer, wheel and keys stay inside the modal until a button is picked.
	 */
	protected void modal(String title, String body, String[] buttons, int primary, int danger, java.util.function.IntConsumer pick) {
		modalTitle = title;
		modalBody = body;
		modalButtons = buttons;
		modalPick = pick;
		modalFocus = 0;
		modalPrimary = primary;
		modalDanger = danger;
		modalAt = Fx.millis();
		narrate(title + ". " + body + " " + String.join(", ", buttons));
	}

	protected boolean modalOpen() { return modalButtons != null; }

	private void pickModal(int i) {
		var p = modalPick;
		modalButtons = null;
		modalPick = null;
		if (p != null) p.accept(i);
	}

	/** Test hook: the unit centre of a modal button after the first frame. */
	public float[] modalPoint(int i) {
		if (i >= modalBoxes.size()) return null;
		Ui.Rect b = modalBoxes.get(i);
		float cs = chromeScale();
		return new float[] {(b.x() + b.w() / 2) * cs, (b.y() + b.h() / 2) * cs};
	}

	public boolean modalShown() { return modalOpen(); }

	/** Test hook: the modal's button labels, left to right (null when none is open). */
	public java.util.List<String> modalButtons() { return modalButtons == null ? null : java.util.List.of(modalButtons); }

	private void paintModal(GuiGraphicsExtractor g) {
		modalBoxes.clear();
		if (modalButtons == null) return;
		float cs = chromeScale();
		if (cs != 1) {
			g.pose().pushMatrix();
			g.pose().scale(cs, cs);
			float w0 = W, h0 = H; double mx0 = mx, my0 = my;
			W /= cs; H /= cs; mx /= cs; my /= cs;
			try { drawModal(g); } finally { W = w0; H = h0; mx = mx0; my = my0; g.pose().popMatrix(); }
			return;
		}
		drawModal(g);
	}

	private void drawModal(GuiGraphicsExtractor g) {
		boolean reduced = !Fx.travel();
		double t = Fx.millis() - modalAt;
		float scrim = (float) (reduced ? Ease.progress(t, 0, MenuMotion.MODAL_REDUCED) : Ease.outCubic(Ease.progress(t, 0, MenuMotion.MODAL_SCRIM)));
		float a = (float) (reduced ? Ease.progress(t, 0, MenuMotion.MODAL_REDUCED) : Ease.outCubic(Ease.progress(t, 0, MenuMotion.MODAL)));
		// the world and the panel behind dim; the modal itself is opaque, so nothing shows through it
		Ui.rect(g, 0, 0, W, H, Ui.alpha(0.55f * scrim, Ui.light() ? Ui.lightPalette().screenVeil() : Ui.colors().background()));
		float k = Ui.BODY, pad = 12;
		float need = 0;
		for (String b : modalButtons) need += Ui.width(b, Ui.STRONG, k) + 16 + 8;
		float w = Math.clamp(Math.max(260, need - 8 + 2 * pad), 220, Math.min(300, W - 16));
		if (need - 8 + 2 * pad > w) w = Math.min(W - 16, need - 8 + 2 * pad);
		float x = W / 2 - w / 2;
		var lines = Ui.wrap(modalBody, Ui.STRONG, k, w - 2 * pad);
		float lead = 11;
		float h = pad + 15 + 4 + lines.size() * lead + 12 + 16 + pad;
		float y = H / 2 - h / 2 + (reduced ? 0 : (1 - a) * MenuMotion.MODAL_TRAVEL);
		float prev = Fx.fade(a);
		try {
			Ui.modalSurface(g, x, y, w, h);
			Ui.text(g, modalTitle, x + pad, y + pad, Ui.H2, Ui.ink(), Ui.TITLE);
			float ty = y + pad + 19;
			for (String l : lines) { Ui.text(g, l, x + pad, ty, k, Ui.dim(), Ui.STRONG); ty += lead; }
			// buttons left to right, right-aligned: Continue editing, Discard, Save
			float total = -8;
			for (String b : modalButtons) total += Ui.width(b, Ui.STRONG, k) + 16 + 8;
			float bx = x + w - pad - total, by = y + h - pad - 16;
			for (int i = 0; i < modalButtons.length; i++) {
				float bw = Ui.width(modalButtons[i], Ui.STRONG, k) + 16;
				Ui.Rect r = new Ui.Rect(bx, by, bw, 16);
				boolean primary = i == modalPrimary;
				Ui.button(g, r, modalButtons[i], primary, i == modalDanger, r.hit(mx, my), pressed(r), k);
				if (i == modalFocus && keyboard) Ui.focusRing(g, r);
				modalBoxes.add(r);
				bx += bw + 8;
			}
		} finally { Fx.restore(prev); }
	}

	private boolean modalKey(int key, int mods) {
		int n = modalButtons.length;
		keyboard = true;
		switch (key) {
			case 263, 265 -> modalFocus = Math.floorMod(modalFocus - 1, n);
			case 262, 264 -> modalFocus = Math.floorMod(modalFocus + 1, n);
			case 258 -> modalFocus = Math.floorMod(modalFocus + (shift(mods) ? -1 : 1), n);
			case 256 -> pickModal(0);
			default -> { if (activate(key)) pickModal(modalFocus); }
		}
		if (modalButtons != null) narrateFocus(modalButtons[modalFocus]);
		return true;
	}

	// ---- scrolling (spec 4): every list is a Scroll area; Canvas routes the wheel, the thumb and "n more" to it ----
	private final java.util.Map<String, Scroll> scrolls = new java.util.HashMap<>();
	private final java.util.List<Scroll> drawnScrolls = new java.util.ArrayList<>();

	/** The scroll area called {@code key} (one per list and page: each keeps its position while the player is elsewhere). */
	protected Scroll scrollArea(String key) { return scrolls.computeIfAbsent(key, k -> new Scroll()); }

	/** Called by {@link Scroll#begin}: the area takes part in this frame's input. */
	void drawnScroll(Scroll s) { if (!drawnScrolls.contains(s)) drawnScrolls.add(s); }

	private final java.util.List<Scroll> activeScrolls = new java.util.ArrayList<>();

	private void endScrolls() {
		activeScrolls.clear();
		activeScrolls.addAll(drawnScrolls);
		drawnScrolls.clear();
	}

	private Scroll dragScroll;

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
		if (button(e.button()) == LEFT) { mouseDown = true; downX = x; downY = y; }
		if (modalButtons != null) {
			float cs = chromeScale();
			for (int i = 0; i < modalBoxes.size(); i++) if (modalBoxes.get(i).hit(x / cs, y / cs)) { pickModal(i); return true; }
			return true; // a modal keeps the clicks
		}
		if (toastUndoBox != null && toastUndoBox.hit(x / chromeScale(), y / chromeScale()) && button(e.button()) == LEFT) { undoToast(); return true; }
		if (button(e.button()) == LEFT && !popoverOpen())
			for (Scroll sc : activeScrolls) if (sc.click(x, y, Fx.millis())) { if (sc.dragging()) dragScroll = sc; return true; }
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
		if (dragScroll != null) { dragScroll.drag(e.y() / k()); return true; }
		return drag(e.x() / k(), e.y() / k(), button(e.button())) || super.mouseDragged(e, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent e) {
		if (button(e.button()) == LEFT) mouseDown = false;
		if (dragScroll != null) { dragScroll.release(); dragScroll = null; return true; }
		release(e.x() / k(), e.y() / k());
		return super.mouseReleased(e);
	}

	/**
	 * The wheel: a modal keeps it; otherwise the screen's own {@link #scroll} (a popover's list, Prism's matrix) first,
	 * then the list under the pointer (one row per notch, a page with Shift).
	 */
	@Override
	public boolean mouseScrolled(double x, double y, double h, double v) {
		if (modalButtons != null) return true;
		double ux = x / k(), uy = y / k();
		if (scroll(ux, uy, v)) return true;
		if (!popoverOpen()) for (Scroll sc : activeScrolls) if (sc.wheel(ux, uy, v, shiftDown(), Fx.millis())) return true;
		return super.mouseScrolled(x, y, h, v);
	}

	/** True while a dropdown, drawer or other popover holds the input (lists under it do not take the wheel). */
	protected boolean popoverOpen() { return false; }

	@Override
	public boolean keyPressed(KeyEvent e) {
		rawKey = e.key();
		keyEvent = e;
		int key = legacy(e.key()), mods = legacyMods(e);
		if (key == 258 || (key >= 262 && key <= 269)) keyboard = true;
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
