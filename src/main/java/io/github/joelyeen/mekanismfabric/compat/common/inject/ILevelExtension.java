package io.github.joelyeen.mekanismfabric.compat.common.inject;

import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Util;
import net.minecraft.world.level.Level;

/** Extension methods on {@code Level}. */
public interface ILevelExtension {

    default <T> Optional<Holder.Reference<T>> holder(ResourceKey<T> key) {
        return ((Level) this).registryAccess().holder(key);
    }

    default Component getDescription() {
        return Component.translatable(Util.makeDescriptionId("dimension", ((Level) this).dimension().identifier()));
    }
}
