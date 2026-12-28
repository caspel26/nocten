package dev.caspel.nocten.fabric;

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
		g.pose().pushMatrix();
		g.pose().scale(s, s);
		paint(g);
		g.pose().popMatrix();
	}

	protected abstract void paint(GuiGraphicsExtractor g);

	protected boolean click(double x, double y, int button) { return false; }
	protected boolean drag(double x, double y, int button) { return false; }
	protected void release(double x, double y) {}
	protected boolean scroll(double x, double y, double amount) { return false; }
	/** Key codes are GLFW/SDL numbers (265 up, 264 down, 263 left, 262 right, 257 enter, 258 tab, 259 backspace). */
	protected boolean key(int key, int mods) { return false; }
	protected boolean typed(String s) { return false; }

	protected static boolean shift(int mods) { return (mods & 1) != 0; }
	protected static boolean ctrl(int mods) { return (mods & 2) != 0; }
	protected static boolean activate(int key) { return key == 257 || key == 335 || key == 32; }

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
		return click(e.x() / k(), e.y() / k(), e.button()) || super.mouseClicked(e, doubleClick);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
		return drag(e.x() / k(), e.y() / k(), e.button()) || super.mouseDragged(e, dx, dy);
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
		return key(e.key(), e.modifiers()) || super.keyPressed(e);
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
		double a = x - to, b = v + omega * a, e = Math.exp(-omega * dt);
		return new double[] {to + (a + b * dt) * e, (v - omega * b * dt) * e};
	}
}
