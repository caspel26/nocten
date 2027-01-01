package dev.caspel.nocten.fabric;

import dev.caspel.nocten.core.Ease;
import dev.caspel.nocten.core.Settings;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ActiveTextCollector;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.TextAlignment;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;

/**
 * The Nocten death screen (Settings > HUD > Death screen, docs/design/death-and-chat.md). The vanilla DeathScreen stays
 * in charge: the version shims (NoctenDeathScreen) subclass it, so its buttons, their one-second delay, Respawn /
 * Spectate, the quit question, hardcore, the cause-of-death component and the score all run as the game wrote them.
 * This class only draws and routes input:
 *
 * <ul>
 * <li><b>Drawing.</b> The world dims behind a near-neutral veil over the menu blur (the colour drains out of it), a
 *     quiet thread draws across with a hollow knot at its centre, the title sits above in tracked Grenze capitals,
 *     the cause and the score below, then two glass actions: Respawn (or Spectate World) lit as the primary, Title
 *     Screen as the secondary. Focus is the backlight; keyboard focus adds the one ring.</li>
 * <li><b>Input.</b> The two vanilla buttons are moved onto the Nocten actions (invisible, but they are the hit
 *     targets), so a click is vanilla's own click. Arrows and Tab move between the actions, Enter or Space presses the
 *     vanilla button through its own onPress (inactive during the delay, as in the game).</li>
 * </ul>
 *
 * Only the exact vanilla class is replaced, and only when {@link Source} (DeathScreenMixin) applied: a dropped mixin
 * leaves the game's own screen.
 */
public final class DeathSkin {
	/** Implemented by DeathScreenMixin: the vanilla screen's private constructor arguments. */
	public interface Source {
		Component nocten$cause();
		boolean nocten$hardcore();
		LocalPlayer nocten$player();
	}

	/** Implemented by the version shims. */
	interface Host {
		DeathScreen screen();
		/** Screen.clickUrlAction (protected), for a link in the cause of death. */
		boolean openUrl(java.net.URI uri);
		/** Screen.extractBlurredBackground (protected). */
		void blur(GuiGraphicsExtractor g);
		/** Whether a widget another mod added is shown (isVisible on 26.4, the field on 26.3). */
		boolean visible(AbstractWidget w);
	}

	private final Host host;
	private final Minecraft mc = Minecraft.getInstance();
	private final Component cause;
	private final boolean hardcore;
	private final LocalPlayer player;
	private final String title, scoreLabel, scoreValue;
	private final String[] letters;
	private float[] advance;
	/** The title's face, rasterised for its size ({@link Ui#displayFace}). */
	private Style titleFace = Ui.NAMES;

	DeathSkin(Host host, Component cause, boolean hardcore, LocalPlayer player) {
		this.host = host;
		this.cause = cause;
		this.hardcore = hardcore;
		this.player = player;
		this.title = host.screen().getTitle().getString().toUpperCase(Locale.ROOT);
		letters = new String[title.length()];
		for (int i = 0; i < letters.length; i++) letters[i] = title.substring(i, i + 1);
		scoreLabel = scoreLabel();
		scoreValue = Integer.toString(player.getScore());
	}

	/** "Score" in the game's language, from the same string vanilla's score line uses ("Score: %s"). */
	private static String scoreLabel() {
		String v = Component.translatable("deathScreen.score.value", "\u0001").getString();
		int i = v.indexOf('\u0001');
		String label = i > 0 ? v.substring(0, i) : v;
		label = label.replaceAll("[\\s:\u00A0\uFF1A]+$", "").strip();
		if (label.isEmpty() || label.contains("deathScreen")) label = "Score";
		return label.toUpperCase(Locale.ROOT);
	}

	// =====================================================================================================
	// switch and swap
	// =====================================================================================================

	/** Settings > HUD > Death screen (Nocten by default), while Nocten is enabled and the skin has not kept failing (Guard). */
	static boolean enabled() {
		if (!ClientPrefs.skinsAllowed() || !Guard.on(Guard.DEATH)) return false;
		try { return NoctenState.settings().active().features().deathScreen() == Settings.Skin.NOCTEN; }
		catch (RuntimeException e) { return false; }
	}

	/**
	 * Gui.setScreen (GuiDeathMixin): the exact vanilla DeathScreen becomes the Nocten one while the setting is on. A
	 * subclass of another mod, a missing DeathScreenMixin or any failure keeps the game's screen.
	 */
	public static Screen replace(Screen screen) {
		if (screen == null || screen.getClass() != DeathScreen.class || !(screen instanceof Source src) || !enabled()) return screen;
		try {
			LocalPlayer p = src.nocten$player() != null ? src.nocten$player() : Minecraft.getInstance().player;
			if (p == null) return screen;
			return new NoctenDeathScreen(src.nocten$cause(), src.nocten$hardcore(), p);
		} catch (RuntimeException | LinkageError e) {
			return screen; // never lose the respawn button over the skin
		}
	}

	/** The death screen Gui.setScreen builds itself when the game returns to a dead player (GuiDeathMixin). */
	public static DeathScreen replaceNew(DeathScreen screen) {
		return replace(screen) instanceof DeathScreen d ? d : screen;
	}

	/** True while the Nocten death screen is the open screen. */
	static boolean owning() {
		Minecraft m = Minecraft.getInstance();
		return m != null && m.gui != null && m.gui.screen() instanceof NoctenDeathScreen;
	}

	/** The menu blur while the Nocten death screen is open: the theme's Blur, ramped in with the veil (OptionsBlurMixin). */
	static int blur(int themeBlur) {
		Screen s = Minecraft.getInstance().gui.screen();
		if (!(s instanceof NoctenDeathScreen n)) return themeBlur;
		if (!Fx.travel()) return themeBlur;
		return (int) Math.round(themeBlur * Ease.outCubic(Ease.progress(n.skin.sinceOpen(), 0, VEIL_MS)));
	}

	/** The quit question's backdrop (vanilla's red gradient, DeathScreenMixin): the Nocten veil instead. Returns false when drawn. */
	public static boolean confirmBackdrop(GuiGraphicsExtractor g, int w, int h) {
		if (!enabled()) return true;
		Screen s = Minecraft.getInstance().gui.screen();
		if (!(s instanceof DeathScreen.TitleConfirmScreen)) return true;
		try {
			Ui.sync();
			float k = g.guiHeight() / H, W = g.guiWidth() / k;
			g.pose().pushMatrix();
			g.pose().scale(k, k);
			boolean lit = Ui.light(Ui.paper());
			try { veil(g, W, 1); } finally { Ui.light(lit); g.pose().popMatrix(); }
			return false;
		} catch (RuntimeException e) {
			return true;
		}
	}

	// =====================================================================================================
	// layout (gu: the screen is 360 gu tall, W wide)
	// =====================================================================================================

	static final float H = 360;
	/** Entrance: the veil, then the title, the thread, the cause, the score and the actions (none with Reduced motion). */
	static final int VEIL_MS = 650, TITLE_AT = 120, THREAD_AT = 260, THREAD_MS = 950, CAUSE_AT = 560, SCORE_AT = 680, ACTIONS_AT = 780, PART_MS = 420;
	private static final int N = 64;
	private static final Identifier DRAFT = Identifier.withDefaultNamespace("icon/draft_report");

	private float W = 640, k = 1;
	private float titleK, titleW, titleY, threadY, x0, x1, sag, causeY, causeK, causeLead, scoreY, scoreW;
	private final float[] tx = new float[N + 1], ty = new float[N + 1], ta = new float[N + 1];
	private final Ui.Rect[] act = new Ui.Rect[2];
	private final String[] actLabel = new String[2];
	private final Button[] buttons = new Button[2];
	private List<FormattedCharSequence> causeLines = List.of();
	private float[] causeX = new float[0];
	private int causeColour = -1;
	private Style causeFont;
	private float causeMax;
	private long openedAt = -1;

	/** After Screen.init (also after a resize): finds the vanilla buttons and moves them onto the Nocten actions. */
	void layout() {
		Screen s = host.screen();
		k = s.height / H;
		W = s.width / k;
		buttons[0] = buttons[1] = null;
		int n = 0;
		for (GuiEventListener c : s.children()) if (c instanceof Button b && n < 2) buttons[n++] = b;
		float cx = W / 2;
		// title: Grenze capitals, tracked, at most the window less a margin
		advance = new float[letters.length];
		float raw = 0;
		for (int i = 0; i < letters.length; i++) raw += advance[i] = Ui.width(letters[i], Ui.NAMES) + TRACK;
		raw -= TRACK;
		titleK = Math.min(2.5f, (W - 48) / Math.max(1, raw));
		titleFace = Ui.displayFace("names", titleK);
		raw = 0;
		for (int i = 0; i < letters.length; i++) raw += advance[i] = Ui.width(letters[i], titleFace) + TRACK;
		raw -= TRACK;
		titleW = raw * titleK;
		titleY = 100;
		// the thread: a calm arc across most of the window, dipping a few gu at its knot
		threadY = 146;
		float span = Math.min(W * 0.42f, 250);
		x0 = cx - span;
		x1 = cx + span;
		sag = 3.5f;
		for (int i = 0; i <= N; i++) {
			float u = i / (float) N, m = 2 * u - 1;
			tx[i] = x0 + (x1 - x0) * u;
			ty[i] = threadY + sag * (1 - m * m);
			ta[i] = (float) Math.pow(Math.sin(Math.PI * u), 0.7); // fades out at both ends
		}
		// the cause, wrapped
		causeK = Ui.legible(Ui.BODY * 1.04f);
		causeLead = 11.5f * causeK / Ui.BODY;
		causeMax = Math.min(W - 48, 360);
		causeY = threadY + sag + 15;
		causeColour = -1; // rebuilt on the next frame
		buildCause();
		scoreY = causeY + causeLines.size() * causeLead + (causeLines.isEmpty() ? 0 : 6);
		scoreW = Ui.width(scoreLabel, Ui.STRONG, Ui.SMALL) + 6 + Ui.width(scoreValue, Ui.NAMES, Ui.H1);
		// two glass actions
		float actY = scoreY + 28, bh = 20, gap = 12;
		for (int i = 0; i < 2; i++) actLabel[i] = buttons[i] == null ? "" : buttons[i].getMessage().getString();
		float bw = Math.max(112, Math.max(Ui.width(actLabel[0], Ui.STRONG, Ui.BODY), Ui.width(actLabel[1], Ui.STRONG, Ui.BODY)) + 40);
		if (2 * bw + gap <= W - 32) {
			act[0] = new Ui.Rect(cx - gap / 2 - bw, actY, bw, bh);
			act[1] = new Ui.Rect(cx + gap / 2, actY, bw, bh);
		} else {
			bw = Math.min(bw, W - 24);
			act[0] = new Ui.Rect(cx - bw / 2, actY, bw, bh);
			act[1] = new Ui.Rect(cx - bw / 2, actY + bh + 8, bw, bh);
		}
		// the vanilla buttons are the hit targets: exactly under the Nocten actions
		for (int i = 0; i < 2; i++) {
			Button b = buttons[i];
			if (b == null) continue;
			Ui.Rect r = act[i];
			int bx = Math.round(r.x() * k), by = Math.round(r.y() * k);
			b.setRectangle(Math.max(1, Math.round((r.x() + r.w()) * k) - bx), Math.max(1, Math.round((r.y() + r.h()) * k) - by), bx, by);
		}
	}

	private static final float TRACK = 2.4f;

	/** The cause in the Nocten text face and the secondary colour (the component's own colours, links and hovers kept). */
	private void buildCause() {
		int colour = Ui.dim() & 0xFFFFFF;
		if (cause == null) { causeLines = List.of(); causeX = new float[0]; return; }
		if (colour == causeColour && causeFont == Ui.STRONG) return;
		causeColour = colour;
		causeFont = Ui.STRONG;
		Component styled = Component.empty().withStyle(Ui.STRONG.withColor(TextColor.fromRgb(colour))).append(cause);
		Font f = mc.font;
		causeLines = f.split(styled, Math.max(40, Math.round(causeMax / causeK)));
		causeX = new float[causeLines.size()];
		for (int i = 0; i < causeX.length; i++) causeX[i] = W / 2 - f.width(causeLines.get(i)) * causeK / 2;
	}

	double sinceOpen() { return openedAt < 0 ? 0 : Fx.millis() - openedAt; }

	/** Entrance progress of a part starting {@code at} ms after the screen opened (1 at once with Reduced motion). */
	private float part(int at, int ms) {
		if (!Fx.travel()) return 1;
		return (float) Ease.outCubic(Ease.progress(sinceOpen(), at, ms));
	}

	// =====================================================================================================
	// drawing
	// =====================================================================================================

	/** extractBackground: the menu blur (ramped in by {@link #blur}). LabyMod's theme may skip it; the veil is drawn either way. */
	void background(GuiGraphicsExtractor g) {
		if (mc.options.getMenuBackgroundBlurriness() >= 1) host.blur(g);
	}

	private double mx = -1, my = -1;
	private boolean keyboard;
	private int focus, lit = -1;
	private final float[] hot = new float[2];
	private float ring;
	private long lastNanos;

	/**
	 * Draws the screen, guarded: a failure is logged and counted (Guard); when the skin keeps failing it is off for the
	 * session and this screen gives way to the game's own death screen (same cause, same Respawn).
	 */
	void render(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		if (swapped) return;
		int depth = Guard.depth(g);
		float op = Fx.opacity;
		try { Guard.probe(Guard.DEATH); render0(g, mouseX, mouseY); }
		catch (RuntimeException | LinkageError e) {
			Guard.unwind(g, depth);
			Fx.restore(op);
			Guard.fail(Guard.DEATH, e);
			if (!Guard.on(Guard.DEATH)) {
				swapped = true;
				Screen own = host.screen();
				mc.execute(() -> { if (mc.gui.screen() == own) HudBridge.show(mc, new DeathScreen(cause, hardcore, player)); });
			}
		}
	}

	private boolean swapped;

	private void render0(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		if (openedAt < 0) openedAt = Fx.millis();
		long now = Fx.nanos();
		double dt = lastNanos == 0 ? 0 : Math.clamp((now - lastNanos) / 1e9, 0, 0.1);
		lastNanos = now;
		Ui.sync();
		Screen s = host.screen();
		if (Math.abs(s.height / H - k) > 1e-4f || Math.abs(s.width / (s.height / H) - W) > 0.01f) layout();
		double nx = mouseX / k, ny = mouseY / k;
		if (mx >= 0 && (Math.abs(nx - mx) > 0.5 || Math.abs(ny - my) > 0.5)) keyboard = false;
		mx = nx;
		my = ny;
		int hover = -1;
		for (int i = 0; i < 2; i++) if (act[i] != null && buttons[i] != null && act[i].hit(mx, my)) hover = i;
		int want = keyboard ? focus : hover;
		if (want != lit && want >= 0) Fx.sound(Fx.Sound.HOVER);
		lit = want;
		for (int i = 0; i < 2; i++) hot[i] = Ui.approach(hot[i], i == lit ? 1 : 0, dt, Ui.HOVER_MS, false);
		ring = Ui.approach(ring, keyboard ? 1 : 0, dt, Ui.FOCUS_MS, false);

		g.pose().pushMatrix();
		g.pose().scale(k, k);
		boolean light = Ui.light(Ui.paper());
		try {
			buildCause(); // in the surface's colours (Paper's ink, or the night's secondary text)
			veil(g, W, part(0, VEIL_MS));
			paintTitle(g);
			paintThread(g);
			paintCause(g, mouseX, mouseY);
			paintScore(g);
			paintActions(g);
		} finally {
			Ui.light(light);
			g.pose().popMatrix();
		}
		// widgets other mods added keep their own look, where they put them
		var children = s.children(); // indexed: no iterator per frame
		for (int i = 0; i < children.size(); i++)
			if (children.get(i) instanceof AbstractWidget w && w != buttons[0] && w != buttons[1] && host.visible(w)) HudBridge.widget(w, g, mouseX, mouseY);
	}

	/** The world dims and loses its colour: a neutral grey wash, the theme's veil, and darker edges. */
	private static void veil(GuiGraphicsExtractor g, float W, float e) {
		if (e <= 0.001f) return;
		var c = Ui.colors();
		if (!Ui.light() && !Ui.highContrast()) Ui.rect(g, 0, 0, W, H, Ui.alpha(Math.round(0x3A * e), 0x8A8A90)); // drains the colour
		Ui.veil(g, W, H, Math.round((Ui.light() ? Ui.VEIL : 0xA6) * e), 96, 56);
		if (Ui.highContrast() || Ui.light()) return;
		Ui.fadeDown(g, 0, 0, W, 110, Ui.alpha(0.55f * e, c.shadow()));
		g.pose().pushMatrix();
		g.pose().translate(0, H);
		g.pose().scale(1, -1);
		Ui.fadeDown(g, 0, 0, W, 120, Ui.alpha(0.6f * e, c.shadow()));
		g.pose().popMatrix();
	}

	private void paintTitle(GuiGraphicsExtractor g) {
		float e = part(TITLE_AT, 560);
		if (e <= 0.001f) return;
		var c = Ui.colors();
		float x = W / 2 - titleW / 2, y = titleY + (1 - e) * 6;
		if (Fx.lights()) Fx.glow(g, W / 2, y + 12 * titleK / 2.5f, titleW * 1.5f + 40, 70, Ui.alpha((Ui.light() ? 0.10f : 0.13f) * e, hardcore ? c.danger() : Ui.lightTone()));
		int ink = hardcore ? Ui.dangerText() : Ui.ink();
		if (!Ui.light() && !Ui.highContrast()) letters(g, x + 0.7f, y + 1.1f, Ui.alpha(0.55f * e, c.shadow()));
		letters(g, x, y, Ui.alpha(e * ((ink >>> 24) / 255f), ink));
	}

	private void letters(GuiGraphicsExtractor g, float x, float y, int argb) {
		for (int i = 0; i < letters.length; i++) {
			if (!" ".equals(letters[i])) Ui.textFixed(g, letters[i], x, y, titleK, argb, titleFace, false);
			x += advance[i] * titleK;
		}
	}

	private void paintThread(GuiGraphicsExtractor g) {
		var c = Ui.colors();
		float p = part(THREAD_AT, THREAD_MS);
		if (p <= 0.001f) return;
		int tone = hardcore ? (Ui.light() ? Ui.dangerText() & 0xFFFFFF : c.danger()) : Ui.accent();
		float th = Ui.highContrast() ? 1.2f : 0.9f;
		float head = x0 + (x1 - x0) * p;
		for (int i = 1; i <= N; i++) {
			if (tx[i - 1] >= head) break;
			float xe = Math.min(tx[i], head), f = (xe - tx[i - 1]) / (tx[i] - tx[i - 1]);
			float ye = ty[i - 1] + (ty[i] - ty[i - 1]) * f;
			float a = (ta[i - 1] + ta[i]) / 2;
			if (Fx.lights()) Fx.glowLine(g, tx[i - 1], ty[i - 1], xe, ye, 5, Ui.alpha(0.16f * a, tone));
			Ui.bar(g, tx[i - 1], ty[i - 1], xe, ye, th, Ui.alpha(Ui.highContrast() ? 1f : 0.85f * a, tone));
		}
		// the light at the drawing end, while it draws
		if (p < 1 && Fx.lights()) {
			int i = Math.clamp(Math.round((head - x0) / (x1 - x0) * N), 0, N);
			Fx.glow(g, head, ty[i], 26, 12, Ui.alpha(0.5f * ta[i], Ui.lightTone()));
		}
		// the knot: hollow, its light gone out (solid danger in hardcore); it appears as the thread reaches it
		float kp = Fx.travel() ? (float) Ease.outCubic(Ease.progress(p, 0.46, 0.16)) : 1;
		if (kp <= 0.001f) return;
		float kx = W / 2, ky = threadY + sag, size = 9 * (0.7f + 0.3f * kp);
		if (Fx.lights()) Fx.glowDiamond(g, kx, ky, 30, Ui.alpha(0.22f * kp, hardcore ? c.danger() : Ui.lightTone()));
		Ui.diamond(g, kx, ky, size, Ui.alpha(kp, Ui.ground()));
		Ui.diamondRing(g, kx, ky, size, Ui.alpha(kp * (Ui.highContrast() ? 1f : 0.9f), Ui.highContrast() ? Ui.fg() : tone));
		Ui.diamond(g, kx, ky, 3, Ui.alpha(kp * 0.8f, hardcore ? (Ui.light() ? Ui.dangerText() & 0xFFFFFF : c.danger()) : Ui.fg()));
	}

	private void paintCause(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		if (causeLines.isEmpty()) return;
		float e = part(CAUSE_AT, PART_MS);
		if (e <= 0.001f) return;
		float lift = (1 - e) * 4;
		Font f = mc.font;
		boolean probe = e >= 1 && my >= causeY - 2 && my < causeY + causeLines.size() * causeLead + 2;
		for (int i = 0; i < causeLines.size(); i++) {
			g.pose().pushMatrix();
			g.pose().translate(causeX[i], causeY + lift + i * causeLead);
			g.pose().scale(causeK, causeK);
			int col = Fx.apply(Ui.alpha(e, 0xFFFFFF));
			if ((col >>> 24) != 0) g.text(f, causeLines.get(i), 0, 0, col, !Ui.light() && !Ui.highContrast());
			// vanilla's hover tooltips and pointer on the cause (an invisible pass: opacity 0 is never drawn, only scanned)
			if (probe) {
				ActiveTextCollector t = g.textRenderer(GuiGraphicsExtractor.HoveredTextEffects.TOOLTIP_AND_CURSOR);
				t.accept(TextAlignment.LEFT, 0, 0, t.defaultParameters().withOpacity(0f), causeLines.get(i));
			}
			g.pose().popMatrix();
		}
	}

	private void paintScore(GuiGraphicsExtractor g) {
		float e = part(SCORE_AT, PART_MS);
		if (e <= 0.001f) return;
		float x = W / 2 - scoreW / 2, y = scoreY + (1 - e) * 4;
		float lw = Ui.text(g, scoreLabel, x, y + 2.6f, Ui.SMALL, Ui.alpha(e, Ui.dim() & 0xFFFFFF), Ui.STRONG);
		Ui.text(g, scoreValue, x + lw + 6, y - 1.2f, Ui.H1, Ui.alpha(e, Ui.ink() & 0xFFFFFF), Ui.NAMES);
	}

	private void paintActions(GuiGraphicsExtractor g) {
		float e = part(ACTIONS_AT, PART_MS);
		if (e <= 0.001f) return;
		var c = Ui.colors();
		float prev = Fx.fade(e);
		try {
			for (int i = 0; i < 2; i++) {
				Ui.Rect r = act[i];
				Button b = buttons[i];
				if (r == null || b == null) continue;
				boolean on = b.active;
				float y = r.y() + (1 - e) * 5, cy = y + r.h() / 2, h = hot[i];
				float dim = Fx.fade(on ? 1 : 0.5f);
				try {
					if (on && h > 0.01f) Ui.backlight(g, r.x(), cy, r.w(), r.h() + 8, h);
					if (i == 0) Ui.litFace(g, r.x(), y, r.w(), r.h(), on ? 0.55f + 0.45f * h : 0.25f);
					else {
						Ui.card(g, r.x(), y, r.w(), r.h(), false);
						if (h > 0.01f) Ui.glassShape(g, r.x(), y, r.w(), r.h(), 0, Ui.alpha(Math.round(0x40 * h), Ui.fg()));
					}
					int ink = on ? (i == 0 || h > 0.5f ? Ui.ink() : Ui.solid(Ui.mix(Ui.dim() & 0xFFFFFF, Ui.ink() & 0xFFFFFF, h))) : Ui.dim();
					Ui.textCenter(g, actLabel[i], r.x() + r.w() / 2, cy - 4.6f * Ui.legible(Ui.BODY), Ui.BODY, ink, Ui.STRONG);
					// the one-second wait before the buttons wake: a thin thread fills under the primary
					if (i == 0 && !on && Fx.travel()) {
						float t = (float) Math.clamp(sinceOpen() / 1000.0, 0, 1);
						Ui.rect(g, r.x() + 8, y + r.h() - 3, (r.w() - 16) * t, Ui.hair(g, 0.7f), Ui.alpha(0x90, Ui.accent()));
					}
					if (i == 1 && mc.getReportingContext().hasDraftReport()) { // the unsent report's mark, as vanilla's button shows it
						g.pose().pushMatrix();
						g.pose().translate(r.x() + r.w() - 14, cy - 5);
						g.pose().scale(10 / 15f, 10 / 15f);
						HudBridge.blit(g, DRAFT, 0, 0, 15, 15, Fx.apply(0xFFFFFFFF));
						g.pose().popMatrix();
					}
					if (i == focus && ring > 0.01f) Ui.focusRing(g, r.x(), y, r.w(), r.h(), ring);
				} finally {
					Fx.restore(dim);
				}
			}
		} finally {
			Fx.restore(prev);
		}
	}

	// =====================================================================================================
	// input
	// =====================================================================================================

	/**
	 * A click: 1 when it opened a link in the cause (consumed), -1 when it is over a widget (vanilla handles it), 0 when
	 * it hit nothing (ignored, so vanilla's invisible text positions are never clicked).
	 */
	int click(double guiX, double guiY, boolean left) {
		keyboard = false;
		double x = guiX / k, y = guiY / k;
		if (left && !causeLines.isEmpty() && y >= causeY - 2 && y < causeY + causeLines.size() * causeLead + 2) {
			var finder = new ActiveTextCollector.ClickableStyleFinder(mc.font, (int) guiX, (int) guiY);
			for (int i = 0; i < causeLines.size(); i++) {
				var m = new org.joml.Matrix3x2f().scale(k).translate(causeX[i], causeY + i * causeLead).scale(causeK);
				finder.accept(TextAlignment.LEFT, 0, 0, new ActiveTextCollector.Parameters(m), causeLines.get(i));
			}
			Style st = finder.result();
			if (st != null && st.getClickEvent() instanceof ClickEvent.OpenUrl url) { host.openUrl(url.uri()); return 1; }
		}
		for (GuiEventListener c : host.screen().children()) if (c.isMouseOver(guiX, guiY)) return -1;
		return 0;
	}

	/** Arrows and Tab move between the two actions, Enter or Space presses one (vanilla's own onPress). */
	boolean key(KeyEvent e) {
		int key = Canvas.legacy(e.key()), mods = Canvas.legacyMods(e);
		int was = focus;
		switch (key) {
			case 263, 265 -> focus = 0;
			case 262, 264 -> focus = 1;
			case 258 -> focus = Math.floorMod(focus + ((mods & 1) != 0 ? -1 : 1), 2);
			case 257, 335, 32 -> {
				Button b = buttons[focus];
				if (b == null || !b.active || !host.visible(b)) return true; // asleep for the first second, as in the game
				Fx.sound(Fx.Sound.CLICK);
				HudBridge.press(b);
				return true;
			}
			default -> { return false; }
		}
		keyboard = true;
		if (buttons[focus] == null) focus = was;
		if (focus != was || buttons[focus] != null) narrate(actLabel[focus]);
		return true;
	}

	private static void narrate(String s) {
		try {
			var n = Minecraft.getInstance().getNarrator();
			if (n.isActive()) n.saySystemNow(Component.literal(s));
		} catch (RuntimeException ignored) { /* best effort */ }
	}

	// ---- test hooks ----
	float[] actionPoint(int i) {
		Ui.Rect r = act[i];
		return r == null ? null : new float[] {r.x() + r.w() / 2, r.y() + r.h() / 2};
	}

	boolean actionsActive() { return buttons[0] != null && buttons[0].active && (buttons[1] == null || buttons[1].active); }
	int focused() { return focus; }
	String causeText() { return cause == null ? "" : cause.getString(); }
	boolean hardcore() { return hardcore; }
}
