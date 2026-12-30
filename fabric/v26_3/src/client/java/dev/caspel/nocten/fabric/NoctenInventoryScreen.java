package dev.caspel.nocten.fabric;

import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.EffectsInInventory;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Minecraft 26.3 shim of the Nocten inventory: the vanilla InventoryScreen with its render pass handed to
 * {@link InventorySkin} and every pointer event mapped onto the native slot positions first. 26.3 passes the pointer to
 * every render call and keeps the hovered slot in a field, which the skin sets each frame.
 */
public class NoctenInventoryScreen extends InventoryScreen implements InventorySkin.Host {
	final InventorySkin skin = new InventorySkin(this, false);
	private final EffectsInInventory sideEffects = new EffectsInInventory(this);

	public NoctenInventoryScreen(Player player) { super(player); }

	// ---- Host ----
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
			sideEffects.extractRenderState(g, mx, my);
			return true;
		} finally {
			leftPos = ol;
			topPos = ot;
		}
	}

	@Override public void drawBook(GuiGraphicsExtractor g, int mx, int my) {
		var book = ((InventoryAccess.Book) this).nocten$recipeBook();
		book.extractRenderState(g, mx, my, 0);
		book.extractTooltip(g, mx, my, hoveredSlot);
	}
	@Override public void drawGhosts(GuiGraphicsExtractor g) { ((InventoryAccess.Book) this).nocten$recipeBook().extractGhostRecipe(g, false); }
	@Override public List<Component> tooltip(Slot slot, ItemStack stack) { return getTooltipFromContainerItem(stack); }
	@Override public void finishClose() { super.onClose(); }
	@Override public void onClose() { if (!skin.requestClose()) super.onClose(); }
	@Override public boolean visible(net.minecraft.client.gui.components.events.GuiEventListener w) { return ((net.minecraft.client.gui.components.AbstractWidget) w).visible; }
	@Override public void drawForeign(GuiGraphicsExtractor g, net.minecraft.client.gui.components.events.GuiEventListener w, int mx, int my) { ((net.minecraft.client.gui.components.AbstractWidget) w).extractRenderState(g, mx, my, 0); }
	@Override public void hovered(Slot slot) { hoveredSlot = slot; }


	// ---- drawing ----
	@Override public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float a) { skin.background(g); }
	@Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float a) { skin.render(g, mx, my); }

	// ---- input, mapped onto the native layout ----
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
	public int hoveredIndex() { return skin.hoveredIndex(); }
	public double poseYaw() { return skin.poseYaw(); }
	public boolean poseDragging() { return skin.poseDragging(); }
	public int focusedTarget() { return skin.focusedTarget(); }
	public boolean bookOpen() { return ((InventoryAccess.Book) this).nocten$recipeBook().isVisible(); }
}
