package io.github.joelyeen.mekanismfabric.compat.common.inject;

import java.util.List;
import net.fabricmc.fabric.api.recipe.v1.ingredient.FabricIngredient;
import net.minecraft.core.Holder;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.Ingredient;

/** Extension methods on {@code Ingredient}. */
public interface IIngredientExtension {

    default boolean isSimple() {
        return !((FabricIngredient) this).requiresTesting();
    }

    default List<Holder<Item>> getValues() {
        return ((Ingredient) this).items().toList();
    }
}
