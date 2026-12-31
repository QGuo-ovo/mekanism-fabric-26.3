package io.github.joelyeen.mekanismfabric.compat.client.event;

import io.github.joelyeen.mekanismfabric.compat.bus.Event;
import net.minecraft.world.item.crafting.RecipeMap;

/** Fired on the game bus once the server recipe map has been synchronized to the client. */
public class RecipesReceivedEvent extends Event {

    private final RecipeMap recipeMap;

    public RecipesReceivedEvent(RecipeMap recipeMap) {
        this.recipeMap = recipeMap;
    }

    public RecipeMap getRecipeMap() {
        return recipeMap;
    }
}
