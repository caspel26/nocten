package dev.caspel.nocten.fabric;

import java.util.Set;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.CreativeModeTab;

/**
 * What the Nocten inventory reads from vanilla's container screens, implemented by mixins (mixin/ContainerScreenMixin,
 * RecipeBookScreenMixin, CreativeScreenMixin) with shadowed fields: the same names on 26.3 and 26.4, and no
 * {@code @Accessor}, which LabyMod's annotation processor does not accept.
 */
public final class InventoryAccess {
	private InventoryAccess() {}

	/** AbstractContainerScreen's drag (quick-craft) state. The set holds Slots on 26.3 and SlotWidgets on 26.4. */
	public interface Container {
		boolean nocten$quickCrafting();
		int nocten$quickCraftingType();
		int nocten$quickCraftingRemainder();
		Set<?> nocten$quickCraftSlots();
	}

	/** AbstractContainerScreen's image rectangle and label anchors (the container skins draw around vanilla's layout). */
	public interface Frame {
		int nocten$left();
		int nocten$top();
		int nocten$imageWidth();
		int nocten$imageHeight();
		int nocten$titleX();
		int nocten$titleY();
		int nocten$inventoryLabelX();
		int nocten$inventoryLabelY();
		net.minecraft.network.chat.Component nocten$inventoryTitle();
	}

	/** AbstractRecipeBookScreen's native recipe book. */
	public interface Book {
		RecipeBookComponent<?> nocten$recipeBook();
	}

	/** CreativeModeInventoryScreen: tab, scroll offset, search box, destroy slot, and vanilla's own selectTab. */
	public interface Creative {
		CreativeModeTab nocten$selectedTab();
		float nocten$scroll();
		void nocten$scroll(float v);
		EditBox nocten$searchBox();
		Slot nocten$destroySlot();
		void nocten$selectTab(CreativeModeTab tab);
	}
}
