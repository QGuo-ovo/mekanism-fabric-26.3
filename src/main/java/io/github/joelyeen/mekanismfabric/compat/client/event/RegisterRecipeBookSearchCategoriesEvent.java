package io.github.joelyeen.mekanismfabric.compat.client.event;

import io.github.joelyeen.mekanismfabric.compat.bus.Event;
import io.github.joelyeen.mekanismfabric.compat.bus.IModBusEvent;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.item.crafting.RecipeBookCategory;

public class RegisterRecipeBookSearchCategoriesEvent extends Event implements IModBusEvent {

    private final Map<Object, RecipeBookCategory[]> categories = new LinkedHashMap<>();
    private final List<Object> indexers = new ArrayList<>();

    public void register(Object type, RecipeBookCategory... children) {
        categories.put(type, children.clone());
    }

    public void registerResultIndexer(Object... extractors) {
        indexers.addAll(List.of(extractors));
    }

    public Map<Object, RecipeBookCategory[]> categories() {
        return categories;
    }

    public List<Object> indexers() {
        return indexers;
    }
}
