package io.github.joelyeen.mekanismfabric.compat.util;

import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** Object persisted through a {@link ValueOutput}/{@link ValueInput} tree. */
public interface ValueIOSerializable {

    void serialize(ValueOutput output);

    void deserialize(ValueInput input);
}
