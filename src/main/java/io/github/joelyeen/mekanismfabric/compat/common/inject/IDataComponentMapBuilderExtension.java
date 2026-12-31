package io.github.joelyeen.mekanismfabric.compat.common.inject;

import java.util.function.Supplier;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentType;

/** Extension methods on {@code DataComponentMap.Builder} accepting deferred component type suppliers. */
public interface IDataComponentMapBuilderExtension {

    default <T> DataComponentMap.Builder set(Supplier<? extends DataComponentType<T>> type, T value) {
        return ((DataComponentMap.Builder) this).set(type.get(), value);
    }
}
