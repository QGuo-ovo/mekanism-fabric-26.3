package io.github.joelyeen.mekanismfabric.compat.common.inject;

import java.util.stream.Stream;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;

/** Extension methods on {@code EntityType}. */
public interface IEntityTypeExtension {

    default Stream<TagKey<EntityType<?>>> getTags() {
        return BuiltInRegistries.ENTITY_TYPE.wrapAsHolder((EntityType<?>) this).tags();
    }
}
