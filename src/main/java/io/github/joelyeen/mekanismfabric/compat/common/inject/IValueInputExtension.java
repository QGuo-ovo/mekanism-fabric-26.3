package io.github.joelyeen.mekanismfabric.compat.common.inject;

import io.github.joelyeen.mekanismfabric.compat.util.ValueIOSerializable;
import net.minecraft.world.level.storage.ValueInput;

/** Extension methods on {@code ValueInput}. */
public interface IValueInputExtension {

    default void readChild(String key, ValueIOSerializable serializable) {
        ((ValueInput) this).child(key).ifPresent(serializable::deserialize);
    }
}
