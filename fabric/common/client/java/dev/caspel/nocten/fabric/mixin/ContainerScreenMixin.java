package dev.caspel.nocten.fabric.mixin;

import dev.caspel.nocten.fabric.InventoryAccess;
import java.util.Set;
import net.minecraft.network.chat.Component;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * The Nocten inventory draws the drag-split preview itself, so it reads vanilla's drag state; the container skins read
 * the image rectangle and label anchors (InventoryAccess).
 */
@Mixin(AbstractContainerScreen.class)
public abstract class ContainerScreenMixin implements InventoryAccess.Container, InventoryAccess.Frame {
	@Shadow private boolean isQuickCrafting;
	@Shadow private int quickCraftingType;
	@Shadow private int quickCraftingRemainder;
	@Shadow @Final protected Set<?> quickCraftSlots;
	@Shadow protected int leftPos;
	@Shadow protected int topPos;
	@Shadow @Final protected int imageWidth;
	@Shadow @Final protected int imageHeight;
	@Shadow protected int titleLabelX;
	@Shadow protected int titleLabelY;
	@Shadow protected int inventoryLabelX;
	@Shadow protected int inventoryLabelY;
	@Shadow @Final protected Component playerInventoryTitle;

	@Override public boolean nocten$quickCrafting() { return isQuickCrafting; }
	@Override public int nocten$quickCraftingType() { return quickCraftingType; }
	@Override public int nocten$quickCraftingRemainder() { return quickCraftingRemainder; }
	@Override public Set<?> nocten$quickCraftSlots() { return quickCraftSlots; }
	@Override public int nocten$left() { return leftPos; }
	@Override public int nocten$top() { return topPos; }
	@Override public int nocten$imageWidth() { return imageWidth; }
	@Override public int nocten$imageHeight() { return imageHeight; }
	@Override public int nocten$titleX() { return titleLabelX; }
	@Override public int nocten$titleY() { return titleLabelY; }
	@Override public int nocten$inventoryLabelX() { return inventoryLabelX; }
	@Override public int nocten$inventoryLabelY() { return inventoryLabelY; }
	@Override public Component nocten$inventoryTitle() { return playerInventoryTitle; }
}
