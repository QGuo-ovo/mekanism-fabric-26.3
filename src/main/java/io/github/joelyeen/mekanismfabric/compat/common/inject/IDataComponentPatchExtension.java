package io.github.joelyeen.mekanismfabric.compat.common.inject;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;
import org.jspecify.annotations.Nullable;

/** Extension methods on {@code DataComponentPatch}. */
public interface IDataComponentPatchExtension {

    default Set<DataComponentType<?>> keySet() {
        DataComponentPatch.SplitResult split = ((DataComponentPatch) this).split();
        Set<DataComponentType<?>> keys = new LinkedHashSet<>(split.added().keySet());
        keys.addAll(split.removed());
        return Collections.unmodifiableSet(keys);
    }

    @Nullable
    default <T> T getPatch(DataComponentType<T> type) {
        return ((DataComponentPatch) this).split().added().get(type);
    }
}
