package io.github.joelyeen.mekanismfabric.compat.common.inject;

import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/** Extension methods on {@code Registry}. */
public interface IRegistryExtension<T> extends IRegistryLookupExtension<T> {

    @Nullable
    default Identifier getKeyOrNull(T value) {
        return ((Registry<T>) this).getKey(value);
    }
}
