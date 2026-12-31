package io.github.joelyeen.mekanismfabric.compat.transfer.resource;

import net.minecraft.core.Holder;
import net.minecraft.core.TypedInstance;

/** A {@link Resource} backed by a registry entry. */
public interface RegisteredResource<T> extends Resource, TypedInstance<T> {

    /** {@return the registered value represented by this resource} */
    default T value() {
        Holder<T> holder = typeHolder();
        return holder.value();
    }
}
