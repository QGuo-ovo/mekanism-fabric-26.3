package io.github.joelyeen.mekanismfabric.compat.common.inject;

import io.github.joelyeen.mekanismfabric.compat.datamaps.DataMapStore;
import io.github.joelyeen.mekanismfabric.compat.datamaps.DataMapType;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import org.jspecify.annotations.Nullable;

/** Extension methods on {@code Holder} for keys and data maps. */
public interface IHolderExtension<T> {

    default ResourceKey<T> key() {
        return ((Holder<T>) this).unwrapKey()
              .orElseThrow(() -> new IllegalStateException("Holder has no registry key: " + this));
    }

    default @Nullable ResourceKey<T> keyOrNull() {
        return ((Holder<T>) this).unwrapKey().orElse(null);
    }

    default <A> @Nullable A getData(DataMapType<T, A> type) {
        ResourceKey<T> key = keyOrNull();
        return key == null ? null : DataMapStore.get(type, key);
    }
}
