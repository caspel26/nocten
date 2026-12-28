package dev.caspel.nocten.fabric;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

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

	/** Whether the HUD's top chrome (compass, effects) stays visible under this screen. ui/08 and ui/09 hide it. */
	boolean hudChrome() { return true; }

	/** {fadeStart, fadeEnd} in GUI units where the blurred world turns sharp again, or null for a full blur. */
	float[] sharpWorld() { return null; }

	/** Panels ({x, y, w, h} in gu) that stay frosted while the rest of the world is sharp (ui/09), or null. */
	java.util.List<float[]> frosted() { return null; }

	/** Drawn under the HUD, right after the blur (Backdrop), in gu. Returns true if it drew; see {@link #backdropDrawn}. */
	protected void backdrop(GuiGraphicsExtractor g) {}

	/** True when this frame's backdrop already ran under the HUD; screens then skip drawing it themselves. */
	boolean backdropDrawn;

	void drawBackdrop(GuiGraphicsExtractor g) {
		Ui.sync();
		float s = g.guiHeight() / H;
		W = g.guiWidth() / s;
		g.pose().pushMatrix();
		g.pose().scale(s, s);
		backdrop(g);
		g.pose().popMatrix();
		backdropDrawn = true;
	}

	@Override
	protected final void draw(GuiGraphicsExtractor g) {
		float s = g.guiHeight() / H;
		W = g.guiWidth() / s;
		Minecraft mc = Minecraft.getInstance();
		mx = mc.mouseHandler.getScaledXPos(mc.getWindow()) / s;
		my = mc.mouseHandler.getScaledYPos(mc.getWindow()) / s;
		long now = System.nanoTime();
		dt = lastNanos == 0 ? 0 : Math.min(0.1, (now - lastNanos) / 1e9);
		lastNanos = now;
		Ui.sync();
		g.pose().pushMatrix();
		g.pose().scale(s, s);
		paint(g);
		g.pose().popMatrix();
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
	 * 259 backspace, 261 delete, 256 escape, 32 space, 'A'..'Z' and '0'..'9' as ASCII. Minecraft 26.x reports SDL
	 * scancodes (Down = 81, Esc = 41), which {@link #legacy(int)} translates. {@link #rawKey} keeps the real code.
	 */
	protected boolean key(int key, int mods) { return false; }

	/** The scancode of the key being handled (for rebinding). */
	protected int rawKey;

	static int legacy(int sdl) {
		return switch (sdl) {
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
				: sdl >= InputConstants.KEY_1 && sdl <= InputConstants.KEY_9 ? '1' + (sdl - InputConstants.KEY_1) : sdl;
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
		return click(e.x() / k(), e.y() / k(), button(e.button())) || super.mouseClicked(e, doubleClick);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
		return drag(e.x() / k(), e.y() / k(), button(e.button())) || super.mouseDragged(e, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent e) {
		release(e.x() / k(), e.y() / k());
		return super.mouseReleased(e);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double h, double v) {
		return scroll(x / k(), y / k(), v) || super.mouseScrolled(x, y, h, v);
	}

	@Override
	public boolean keyPressed(KeyEvent e) {
		rawKey = e.key();
		return key(legacy(e.key()), legacyMods(e)) || super.keyPressed(e);
	}

	@Override
	public boolean charTyped(CharacterEvent e) {
		return typed(e.codepointAsString()) || super.charTyped(e);
	}

	/** Esc returns to the screen that opened this one (the pause menu, the hub, or the game). */
	@Override
	public void onClose() { HudBridge.show(Minecraft.getInstance(), parent); }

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
