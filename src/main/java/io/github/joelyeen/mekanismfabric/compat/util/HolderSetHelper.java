package io.github.joelyeen.mekanismfabric.compat.util;

import net.minecraft.core.HolderSet;

/** Utilities for {@link HolderSet}. */
public final class HolderSetHelper {

    private HolderSetHelper() {
    }

    /** {@return whether the set is a direct set or a tag set whose backing tags have already been bound} */
    public static boolean isImmediatelyResolvable(HolderSet<?> set) {
        return set.isBound();
    }
}
