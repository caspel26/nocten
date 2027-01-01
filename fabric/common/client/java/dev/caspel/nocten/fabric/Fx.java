package dev.caspel.nocten.fabric;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

/**
 * Nocten's signature effects, shared by the HUD and every screen ("Impact pass"): one animation clock, a global
 * opacity for fades, soft light drawn as layered tinted sprites (no shader pipeline), and quiet interface sounds.
 *
 * <p>Rules every effect follows: Reduced motion replaces travel and scale with short fades ({@link #travel()} false);
 * High contrast drops soft light and keeps crisp strokes ({@link #lights()} false); nothing here allocates per frame.
 */
public final class Fx {
	private Fx() {}

	// ---- clock: one time source for every animation, so the game test can step motion frame by frame ----
	private static long frozen = -1;

	/** Animation time in nanoseconds (System.nanoTime, unless the game test froze it). */
	public static long nanos() { return frozen >= 0 ? frozen : System.nanoTime(); }

	/** Animation time in milliseconds. */
	public static long millis() { return nanos() / 1_000_000L; }

	/** Test hook: stops animation time where it is; {@link #advance} then moves it by exact steps. */
	public static void freeze() { if (frozen < 0) frozen = System.nanoTime(); }

	/** Test hook: moves frozen animation time forward. */
	public static void advance(long ms) { if (frozen >= 0) frozen += ms * 1_000_000L; }

	/** Test hook: animation time runs with the real clock again. */
	public static void release() { frozen = -1; }

	public static boolean frozen() { return frozen >= 0; }

	// ---- accessibility gates ----
	/** Travel, scale and moving light are allowed (Reduced motion off). */
	static boolean travel() { return !Ui.reducedMotion(); }

	/** Soft glows and shimmer are drawn (High contrast off). */
	static boolean lights() { return !Ui.highContrast(); }

	// ---- global opacity: Ui's rectangles, sprites and text multiply their alpha by it ----
	static float opacity = 1f;

	/** Multiplies the current opacity by {@code a} and returns the previous value for {@link #restore}. */
	static float fade(float a) {
		float prev = opacity;
		opacity = prev * Math.clamp(a, 0f, 1f);
		return prev;
	}

	static void restore(float prev) { opacity = prev; }

	/** Applies the global opacity to an ARGB colour. */
	static int apply(int argb) {
		if (opacity >= 1f) return argb;
		int a = Math.round((argb >>> 24) * opacity);
		return (a << 24) | (argb & 0xFFFFFF);
	}

	// ---- light ----
	/** A soft round light centred on (cx, cy), {@code w} x {@code h} gu. */
	static void glow(GuiGraphicsExtractor g, float cx, float cy, float w, float h, int argb) {
		if ((argb >>> 24) == 0 || w <= 0 || h <= 0) return;
		Ui.spriteF(g, "glow", cx - w / 2, cy - h / 2, w, h, argb);
	}

	/** A soft diamond halo centred on (cx, cy); {@code size} is the halo's full width in gu. */
	static void glowDiamond(GuiGraphicsExtractor g, float cx, float cy, float size, int argb) {
		if ((argb >>> 24) == 0 || size <= 0) return;
		Ui.spriteF(g, "glow_diamond", cx - size / 2, cy - size / 2, size, size, argb);
	}

	/** A soft band of light along the segment (x0, y0) → (x1, y1), {@code width} gu across. */
	static void glowLine(GuiGraphicsExtractor g, float x0, float y0, float x1, float y1, float width, int argb) {
		float dx = x1 - x0, dy = y1 - y0, len = (float) Math.sqrt(dx * dx + dy * dy);
		if (len < 1e-3f || (argb >>> 24) == 0) return;
		g.pose().pushMatrix();
		g.pose().translate(x0, y0);
		g.pose().rotate((float) Math.atan2(dy, dx));
		Ui.spriteF(g, "glow_line", -0.25f, -width / 2, len + 0.5f, width, argb);
		g.pose().popMatrix();
	}

	/** A soft streak of light along (x0, y0) → (x1, y1), fading at both ends, {@code width} gu across (shimmer, sweeps). */
	static void streak(GuiGraphicsExtractor g, float x0, float y0, float x1, float y1, float width, int argb) {
		float dx = x1 - x0, dy = y1 - y0, len = (float) Math.sqrt(dx * dx + dy * dy);
		if (len < 1e-3f || (argb >>> 24) == 0) return;
		g.pose().pushMatrix();
		g.pose().translate(x0, y0);
		g.pose().rotate((float) Math.atan2(dy, dx));
		Ui.spriteF(g, "glow", 0, -width / 2, len, width, argb);
		g.pose().popMatrix();
	}

	/**
	 * A clip rectangle in gu with sub-unit precision (scissor rectangles are whole units of the current pose, so the
	 * pose is scaled down by 8 first). Pair with {@link #unclip}.
	 */
	static void clip(GuiGraphicsExtractor g, float x0, float y0, float x1, float y1) {
		g.pose().pushMatrix();
		g.pose().scale(1 / 8f, 1 / 8f);
		g.enableScissor(Math.round(x0 * 8), Math.round(y0 * 8), Math.round(Math.max(x0, x1) * 8), Math.round(Math.max(y0, y1) * 8));
		g.pose().popMatrix();
	}

	static void unclip(GuiGraphicsExtractor g) { g.disableScissor(); }

	// ---- interface sounds (Settings > Accessibility > Interface sounds, on by default, quiet) ----
	enum Sound {
		/** The selection moved (keyboard or pointer onto another entry). */
		HOVER,
		/** A choice, a link, a button. */
		CLICK,
		/** A switch turned on, or off. */
		ON, OFF,
		/** A slider stepped. */
		TICK,
		/** A Nocten menu opened. */
		OPEN,
		/** Back, close. */
		BACK,
		/** Changes applied (theme saved, mix applied, introduction finished). */
		APPLY
	}

	private static long lastHover, lastTick;
	private static int seed = 0x9E3779B9;

	/** Plays an interface sound at low volume with a small pitch variation, unless the player turned them off. */
	static void sound(Sound s) {
		if (!ClientPrefs.interfaceSounds()) return;
		if (s == Sound.HOVER) return; // hover is silent (spec 3): sweeping a list must not tick twenty times a second
		long now = millis();
		switch (s) {
			case HOVER -> { if (now - lastHover < 45) return; lastHover = now; }
			case TICK -> { if (now - lastTick < 35) return; lastTick = now; }
			default -> { }
		}
		seed = seed * 1103515245 + 12345;
		float jitter = ((seed >>> 16) & 0xFF) / 255f - 0.5f; // -0.5 .. 0.5
		switch (s) {
			// Balanced on measured levels (docs/sounds.md, computed, not heard): every sound plays between about -45 and
			// -54 dBFS RMS. The toasts' samples are about 20 dB quieter than the click (and the game's sounds.json takes
			// them to 0.4), so they play at full event volume; the clicks come down a little. Event volumes stay <= 1.
			case HOVER -> play(CLICK_EV, 2.0f + jitter * 0.08f, 0.035f);
			case CLICK -> play(CLICK_EV, 1.55f + jitter * 0.1f, 0.10f);
			case ON -> play(CLICK_EV, 1.85f, 0.09f);
			case OFF -> play(CLICK_EV, 1.45f, 0.09f);
			case TICK -> play(HAT_EV, 1.6f + jitter * 0.1f, 0.06f);
			case OPEN -> play(TOAST_IN_EV, 1.25f + jitter * 0.06f, 1.0f);
			case BACK -> play(TOAST_OUT_EV, 1.35f + jitter * 0.06f, 1.0f);
			case APPLY -> { play(CHIME_EV, 1.2f, 1.0f); play(BELL_EV, 1.5f, 0.12f); }
		}
	}

	/** Vanilla sound events by name, so the field types (Holder or SoundEvent, which differ by version) do not matter. */
	private static final SoundEvent CLICK_EV = ev("ui.button.click"), HAT_EV = ev("block.note_block.hat"),
		TOAST_IN_EV = ev("ui.toast.in"), TOAST_OUT_EV = ev("ui.toast.out"), CHIME_EV = ev("block.amethyst_block.chime"),
		BELL_EV = ev("block.note_block.chime");

	private static SoundEvent ev(String id) { return SoundEvent.createVariableRangeEvent(Identifier.withDefaultNamespace(id)); }

	private static void play(SoundEvent e, float pitch, float volume) {
		try {
			Minecraft mc = Minecraft.getInstance();
			if (mc != null && mc.getSoundManager() != null) HudBridge.uiSound(mc, e, pitch, volume);
		} catch (RuntimeException ignored) { /* sound is a nicety */ }
	}
}
