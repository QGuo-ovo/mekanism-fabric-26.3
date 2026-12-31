package io.github.joelyeen.mekanismfabric.compat.client;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.item.crafting.RecipeBookCategory;

/** Stores search-category associations collected from the client recipe book registration event. */
public final class RecipeBookManager {

    private static final Map<RecipeBookCategory, List<RecipeBookCategory>> SEARCH_CATEGORIES = new LinkedHashMap<>();

    private RecipeBookManager() {
    }

    public static synchronized Map<RecipeBookCategory, List<RecipeBookCategory>> getSearchCategories() {
        return java.util.Collections.unmodifiableMap(new LinkedHashMap<>(SEARCH_CATEGORIES));
    }

    public static synchronized void update(Map<?, RecipeBookCategory[]> associations) {
        SEARCH_CATEGORIES.clear();
        for (Map.Entry<?, RecipeBookCategory[]> entry : associations.entrySet()) {
            if (entry.getKey() instanceof RecipeBookCategory parent && entry.getValue() != null) {
                SEARCH_CATEGORIES.computeIfAbsent(parent, _ -> new ArrayList<>()).addAll(List.of(entry.getValue()));
            }
        }
    }
}
