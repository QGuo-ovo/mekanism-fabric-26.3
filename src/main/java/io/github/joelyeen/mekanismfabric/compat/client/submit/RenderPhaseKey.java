package io.github.joelyeen.mekanismfabric.compat.client.submit;

import java.util.Objects;
import net.minecraft.resources.Identifier;

/** Typed identifier for a custom submit phase in the level renderer. */
public record RenderPhaseKey<T>(Identifier id) {

    public RenderPhaseKey {
        Objects.requireNonNull(id, "id");
    }
}
