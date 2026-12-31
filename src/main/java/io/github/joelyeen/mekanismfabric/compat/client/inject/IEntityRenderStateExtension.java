package io.github.joelyeen.mekanismfabric.compat.client.inject;

import java.util.Collections;
import java.util.Map;
import net.minecraft.util.context.ContextKey;
import org.jspecify.annotations.Nullable;

/** Per-render-state extension data and model part visibility overrides. */
public interface IEntityRenderStateExtension {

    <T> void setRenderData(ContextKey<T> key, @Nullable T value);

    <T> @Nullable T getRenderData(ContextKey<T> key);

    default <T> T getRenderDataOrDefault(ContextKey<T> key, T fallback) {
        T value = getRenderData(key);
        return value != null ? value : fallback;
    }

    void overrideModelPartVisibility(String part, boolean visible);

    default Map<String, Boolean> getModelPartVisibilityOverrides() {
        return Collections.emptyMap();
    }
}
