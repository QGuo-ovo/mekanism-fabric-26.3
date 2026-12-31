package io.github.joelyeen.mekanismfabric.compat.client.recipebook;

import java.util.Objects;
import net.minecraft.resources.ResourceKey;

/** Identifies recipe result indexers registered for a specific registry type. */
public interface RecipeDisplayResultIdExtractor {

    static RecipeDisplayResultIdExtractor forRegisteredType(Object factory, ResourceKey<?> registry) {
        Objects.requireNonNull(registry, "registry");
        return new RecipeDisplayResultIdExtractor() {
            @Override
            public String toString() {
                return "RegistryResultIdExtractor[" + registry.identifier() + "]";
            }
        };
    }
}
