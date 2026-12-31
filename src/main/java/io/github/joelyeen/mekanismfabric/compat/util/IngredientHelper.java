package io.github.joelyeen.mekanismfabric.compat.util;

import net.fabricmc.fabric.api.recipe.v1.ingredient.FabricIngredient;
import net.minecraft.world.item.crafting.Ingredient;

public final class IngredientHelper {

    private IngredientHelper() {
    }

    /** {@return whether this ingredient wraps a Fabric custom ingredient with non-trivial matching logic} */
    public static boolean isCustom(Ingredient ingredient) {
        return ((FabricIngredient) (Object) ingredient).getCustomIngredient() != null;
    }
}
