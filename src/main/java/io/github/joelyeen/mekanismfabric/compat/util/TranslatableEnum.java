package io.github.joelyeen.mekanismfabric.compat.util;

import net.minecraft.network.chat.Component;

/** Enum values with a translatable display name. */
public interface TranslatableEnum {

    Component getTranslatedName();
}
