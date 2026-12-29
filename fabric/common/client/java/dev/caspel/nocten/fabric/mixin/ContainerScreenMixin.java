package dev.caspel.nocten.fabric.mixin;

import dev.caspel.nocten.fabric.InventoryAccess;
import java.util.Set;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** The Nocten inventory draws the drag-split preview itself, so it reads vanilla's drag state (InventoryAccess). */
@Mixin(AbstractContainerScreen.class)
public abstract class ContainerScreenMixin implements InventoryAccess.Container {
	@Shadow private boolean isQuickCrafting;
	@Shadow private int quickCraftingType;
	@Shadow private int quickCraftingRemainder;
	@Shadow @Final protected Set<?> quickCraftSlots;

	@Override public boolean nocten$quickCrafting() { return isQuickCrafting; }
	@Override public int nocten$quickCraftingType() { return quickCraftingType; }
	@Override public int nocten$quickCraftingRemainder() { return quickCraftingRemainder; }
	@Override public Set<?> nocten$quickCraftSlots() { return quickCraftSlots; }
}
