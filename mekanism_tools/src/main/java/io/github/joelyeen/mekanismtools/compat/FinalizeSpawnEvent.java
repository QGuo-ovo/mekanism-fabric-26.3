package io.github.joelyeen.mekanismtools.compat;

import io.github.joelyeen.mekanismfabric.compat.bus.Event;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ServerLevelAccessor;

/**
 * Stand-in for {@code net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent}, which the base compat layer does not provide.
 * Posted on {@link io.github.joelyeen.mekanismfabric.compat.NeoForge#EVENT_BUS} by {@code FinalizeSpawnMixin} at the end of
 * {@link Mob#finalizeSpawn(ServerLevelAccessor, DifficultyInstance, net.minecraft.world.entity.EntitySpawnReason, net.minecraft.world.entity.SpawnGroupData)}.
 */
public final class FinalizeSpawnEvent extends Event {

    private final Mob entity;
    private final ServerLevelAccessor level;
    private final DifficultyInstance difficulty;

    public FinalizeSpawnEvent(Mob entity, ServerLevelAccessor level, DifficultyInstance difficulty) {
        this.entity = entity;
        this.level = level;
        this.difficulty = difficulty;
    }

    public Mob getEntity() {
        return entity;
    }

    public ServerLevelAccessor getLevel() {
        return level;
    }

    public DifficultyInstance getDifficulty() {
        return difficulty;
    }
}
