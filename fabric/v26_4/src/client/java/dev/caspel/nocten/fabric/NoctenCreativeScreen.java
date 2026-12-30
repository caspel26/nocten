package dev.caspel.nocten.fabric;

import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.components.inventory.SlotGroup;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.EffectsInInventory;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Minecraft 26.4.x shim of the Nocten creative inventory (see {@link NoctenInventoryScreen}). */
public class NoctenCreativeScreen extends CreativeModeInventoryScreen implements InventorySkin.Host {
	final InventorySkin skin = new InventorySkin(this, true);
	private final EffectsInInventory sideEffects = new EffectsInInventory(this);

	public NoctenCreativeScreen(LocalPlayer player, FeatureFlagSet features, boolean operatorTab) { super(player, features, operatorTab); }

	@Override public AbstractContainerScreen<?> screen() { return this; }
	@Override public int leftPos() { return leftPos; }
	@Override public int topPos() { return topPos; }
	@Override public int imageWidth() { return imageWidth; }

	@Override
	public boolean drawEffects(GuiGraphicsExtractor g, int mx, int my, int left, int top) {
		int ol = leftPos, ot = topPos;
		leftPos = left;
		topPos = top;
		try {
			if (!sideEffects.canSeeEffects()) return false;
			sideEffects.extractRenderState(g);
			return true;
		} finally {
			leftPos = ol;
			topPos = ot;
		}
	}

	@Override public void drawBook(GuiGraphicsExtractor g, int mx, int my) { }
	@Override public void drawGhosts(GuiGraphicsExtractor g) { }
	@Override public List<Component> tooltip(Slot slot, ItemStack stack) { return getTooltipFromItem(minecraft, stack); }
	@Override public void finishClose() { super.onClose(); }
	@Override public void onClose() { if (!skin.requestClose()) super.onClose(); }
	@Override public void hovered(Slot slot) { }

	@Override
	protected SlotWidget getHoveredSlot() {
		Slot s = skin.hoveredSlot();
		if (s == null) return null;
		for (GuiEventListener c : children())
			if (c instanceof SlotGroup group) for (SlotWidget w : group.children()) if (w.slot() == s) return w;
		return null;
	}

	@Override public void extractBackground(GuiGraphicsExtractor g) { skin.background(g); }
	@Override public void extractRenderState(GuiGraphicsExtractor g) { skin.render(g, g.mouseX(), g.mouseY()); }

	@Override public boolean mouseClicked(MouseButtonEvent e, boolean dbl) { return skin.click(e, dbl) || super.mouseClicked(skin.mapped(e), dbl); }
	@Override public boolean mouseReleased(MouseButtonEvent e) { return skin.release(e) || super.mouseReleased(skin.mapped(e)); }
	@Override public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) { return skin.drag(e, dx, dy) || super.mouseDragged(skin.mapped(e), dx, dy); }
	@Override public boolean mouseScrolled(double x, double y, double sx, double sy) { double[] m = skin.mapPoint(x, y); return super.mouseScrolled(m[0], m[1], sx, sy); }
	@Override public void mouseMoved(double x, double y) { double[] m = skin.mapPoint(x, y); super.mouseMoved(m[0], m[1]); }
	@Override public boolean keyPressed(KeyEvent e) { return skin.key(e) || super.keyPressed(e); }
	@Override public boolean keyReleased(KeyEvent e) { return skin.keyUp(e) || super.keyReleased(e); }

	/** Test hooks. */
	public float[] slotPoint(int menuIndex) { return skin.slotPoint(menuIndex); }
	public float[] controlPoint(String name) { return skin.controlPoint(name); }
	public float[] destroyPoint() { return skin.destroyPoint(); }
	public int hoveredIndex() { return skin.hoveredIndex(); }
	public int focusedTarget() { return skin.focusedTarget(); }
	public int page() { return skin.page(); }
}
