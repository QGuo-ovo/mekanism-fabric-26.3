package io.github.joelyeen.mekanismfabric.compat.common.inject;

import io.github.joelyeen.mekanismfabric.compat.util.ValueIOSerializable;
import net.minecraft.world.level.storage.ValueOutput;

/** Extension methods on {@code ValueOutput}. */
public interface IValueOutputExtension {

    default void putChild(String key, ValueIOSerializable serializable) {
        serializable.serialize(((ValueOutput) this).child(key));
    }
}
