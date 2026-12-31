package io.github.joelyeen.mekanismfabric.compat.util;

import net.minecraft.resources.Identifier;

public final class IdentifierUtil {

    private IdentifierUtil() {
    }

    /** Compares by namespace first, then path. */
    public static int compareNamespaced(Identifier first, Identifier second) {
        int namespaceCompare = first.getNamespace().compareTo(second.getNamespace());
        return namespaceCompare != 0 ? namespaceCompare : first.getPath().compareTo(second.getPath());
    }
}
