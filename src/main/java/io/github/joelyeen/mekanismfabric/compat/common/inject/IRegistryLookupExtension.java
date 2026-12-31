package io.github.joelyeen.mekanismfabric.compat.common.inject;

import io.github.joelyeen.mekanismfabric.compat.datamaps.DataMapStore;
import io.github.joelyeen.mekanismfabric.compat.datamaps.DataMapType;
import java.util.Map;
import net.minecraft.resources.ResourceKey;

/** Extension methods on {@code HolderLookup.RegistryLookup} for data map access. */
public interface IRegistryLookupExtension<T> {

    default <A> Map<ResourceKey<T>, A> getDataMap(DataMapType<T, A> type) {
        return DataMapStore.getAll(type);
    }
}
