package io.github.joelyeen.mekanismfabric.compat.client.event;

import io.github.joelyeen.mekanismfabric.compat.bus.Event;
import net.minecraft.world.item.crafting.RecipeMap;

/** Fired on the client after recipes arrive: from vanilla's recipe packet on integrated servers and from {@code RecipeSync} on remote servers. */
public class RecipesReceivedEvent extends Event {

    private final RecipeMap recipeMap;

    public RecipesReceivedEvent(RecipeMap recipeMap) {
        this.recipeMap = recipeMap;
    }

    public RecipeMap getRecipeMap() {
        return recipeMap;
    }
}
