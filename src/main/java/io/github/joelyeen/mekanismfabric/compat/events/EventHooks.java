package io.github.joelyeen.mekanismfabric.compat.events;

import io.github.joelyeen.mekanismfabric.compat.NeoForge;
import io.github.joelyeen.mekanismfabric.compat.bus.Event;
import io.github.joelyeen.mekanismfabric.compat.bus.ICancellableEvent;
import io.github.joelyeen.mekanismfabric.compat.common.util.BlockSnapshot;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import org.jspecify.annotations.Nullable;

/**
 * Entry points for vanilla/Mekanism actions that have no Fabric callback or mixin hook. Each hook posts a real
 * cancellable event on {@link NeoForge#EVENT_BUS} (skipped cheaply via {@code hasListeners} when nobody subscribes)
 * and returns whether it was cancelled. Also posts {@link NeighborNotifyEvent} for reactor logic adapters.
 */
public final class EventHooks {

    private EventHooks() {
    }

    /** @return {@code true} if the lightning strike was cancelled by a listener. */
    public static boolean onEntityStruckByLightning(Entity entity, LightningBolt bolt) {
        if (!NeoForge.hasListeners(EntityStruckByLightningEvent.class)) {
            return false;
        }
        return NeoForge.EVENT_BUS.post(new EntityStruckByLightningEvent(entity, bolt)).isCanceled();
    }

    /** @return {@code true} if the explosion was cancelled by a listener. */
    public static boolean onExplosionStart(Level level, Explosion explosion) {
        if (!NeoForge.hasListeners(ExplosionStartEvent.class)) {
            return false;
        }
        return NeoForge.EVENT_BUS.post(new ExplosionStartEvent(level, explosion)).isCanceled();
    }

    /** @return {@code true} if the projectile impact was cancelled by a listener. */
    public static boolean onProjectileImpact(Entity projectile, HitResult result) {
        if (!NeoForge.hasListeners(ProjectileImpactEvent.class)) {
            return false;
        }
        return NeoForge.EVENT_BUS.post(new ProjectileImpactEvent(projectile, result)).isCanceled();
    }

    /** Posts a {@link NeighborNotifyEvent} on the game bus; callers check {@code isCanceled()} before notifying neighbours. */
    public static NeighborNotifyEvent onNeighborNotify(Level level, BlockPos pos, BlockState state, EnumSet<Direction> notifiedSides, boolean forceRedstoneUpdate) {
        return NeoForge.EVENT_BUS.post(new NeighborNotifyEvent(level, pos, state, notifiedSides, forceRedstoneUpdate));
    }

    /** @return {@code true} if the placement/modification was cancelled by a listener (caller restores its snapshot). */
    public static boolean onBlockPlace(@Nullable Entity placer, BlockSnapshot snapshot, Direction face) {
        if (!NeoForge.hasListeners(BlockPlaceEvent.class)) {
            return false;
        }
        return NeoForge.EVENT_BUS.post(new BlockPlaceEvent(placer, snapshot, face)).isCanceled();
    }

    /** Cancellable lightning strike hook fired by {@link #onEntityStruckByLightning}. */
    public static class EntityStruckByLightningEvent extends Event implements ICancellableEvent {

        private final Entity entity;
        private final LightningBolt bolt;

        public EntityStruckByLightningEvent(Entity entity, LightningBolt bolt) {
            this.entity = entity;
            this.bolt = bolt;
        }

        public Entity getEntity() {
            return entity;
        }

        public LightningBolt getBolt() {
            return bolt;
        }
    }

    /** Cancellable explosion hook fired by {@link #onExplosionStart}. */
    public static class ExplosionStartEvent extends Event implements ICancellableEvent {

        private final Level level;
        private final Explosion explosion;

        public ExplosionStartEvent(Level level, Explosion explosion) {
            this.level = level;
            this.explosion = explosion;
        }

        public Level getLevel() {
            return level;
        }

        public Explosion getExplosion() {
            return explosion;
        }
    }

    /** Cancellable projectile impact hook fired by {@link #onProjectileImpact}. */
    public static class ProjectileImpactEvent extends Event implements ICancellableEvent {

        private final Entity projectile;
        private final HitResult hitResult;

        public ProjectileImpactEvent(Entity projectile, HitResult hitResult) {
            this.projectile = projectile;
            this.hitResult = hitResult;
        }

        public Entity getProjectile() {
            return projectile;
        }

        public HitResult getHitResult() {
            return hitResult;
        }
    }

    /** Cancellable block placement/modification hook fired by {@link #onBlockPlace}. */
    public static class BlockPlaceEvent extends Event implements ICancellableEvent {

        private final Entity placer;
        private final BlockSnapshot snapshot;
        private final Direction face;

        public BlockPlaceEvent(@Nullable Entity placer, BlockSnapshot snapshot, Direction face) {
            this.placer = placer;
            this.snapshot = snapshot;
            this.face = face;
        }

        @Nullable
        public Entity getPlacer() {
            return placer;
        }

        public BlockSnapshot getBlockSnapshot() {
            return snapshot;
        }

        public Direction getFace() {
            return face;
        }

        public LevelAccessor getLevel() {
            return snapshot.getLevel();
        }
    }
}
