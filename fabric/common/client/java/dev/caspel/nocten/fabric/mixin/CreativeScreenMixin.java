package dev.caspel.nocten.fabric.mixin;

import dev.caspel.nocten.fabric.InventoryAccess;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.CreativeModeTab;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * The Nocten creative inventory lays out its own tabs, scroll rail and search field but drives the native screen: tabs
 * change through vanilla's selectTab, the native EditBox keeps query, caret and IME, the scroll offset is vanilla's.
 */
@Mixin(CreativeModeInventoryScreen.class)
public abstract class CreativeScreenMixin implements InventoryAccess.Creative {
	@Shadow private static CreativeModeTab selectedTab;
	@Shadow private float scrollOffs;
	@Shadow private EditBox searchBox;
	@Shadow private Slot destroyItemSlot;
	@Shadow private void selectTab(CreativeModeTab tab) { }

	@Override public CreativeModeTab nocten$selectedTab() { return selectedTab; }
	@Override public float nocten$scroll() { return scrollOffs; }
	@Override public void nocten$scroll(float v) { scrollOffs = v; }
	@Override public EditBox nocten$searchBox() { return searchBox; }
	@Override public Slot nocten$destroySlot() { return destroyItemSlot; }
	@Override public void nocten$selectTab(CreativeModeTab tab) { selectTab(tab); }
}
