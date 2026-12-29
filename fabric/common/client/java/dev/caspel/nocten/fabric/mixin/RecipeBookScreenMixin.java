package dev.caspel.nocten.fabric.mixin;

import dev.caspel.nocten.fabric.InventoryAccess;
import net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** The Nocten inventory keeps the native recipe book and draws it beside its card (InventoryAccess). */
@Mixin(AbstractRecipeBookScreen.class)
public abstract class RecipeBookScreenMixin implements InventoryAccess.Book {
	@Shadow @Final private RecipeBookComponent<?> recipeBookComponent;

	@Override public RecipeBookComponent<?> nocten$recipeBook() { return recipeBookComponent; }
}
