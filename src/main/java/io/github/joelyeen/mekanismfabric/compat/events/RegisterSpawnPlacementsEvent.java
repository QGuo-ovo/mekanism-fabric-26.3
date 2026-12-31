package io.github.joelyeen.mekanismfabric.compat.events;

import io.github.joelyeen.mekanismfabric.compat.bus.Event;
import io.github.joelyeen.mekanismfabric.compat.bus.IModBusEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.SpawnPlacementType;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jspecify.annotations.Nullable;

/** Mod bus event for registering entity spawn placements. */
public class RegisterSpawnPlacementsEvent extends Event implements IModBusEvent {

    public enum Operation {
        AND,
        OR,
        REPLACE
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public <T extends net.minecraft.world.entity.LivingEntity> void register(EntityType<T> type, @Nullable SpawnPlacementType placementType,
          Heightmap.@Nullable Types heightmap, SpawnPlacements.SpawnPredicate<T> predicate, Operation operation) {
        SpawnPlacements.register((EntityType) type, placementType, heightmap, (SpawnPlacements.SpawnPredicate) predicate);
    }
}
