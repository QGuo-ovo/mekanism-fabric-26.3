package io.github.joelyeen.mekanismfabric.compat.common.inject;

import java.util.function.Supplier;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;

/** Extension methods on {@code DataComponentPatch.Builder} accepting deferred component type suppliers. */
public interface IDataComponentPatchBuilderExtension {

    default <T> DataComponentPatch.Builder set(Supplier<? extends DataComponentType<T>> type, T value) {
        return ((DataComponentPatch.Builder) this).set(type.get(), value);
    }
}
