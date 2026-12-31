package io.github.joelyeen.mekanismfabric.compat.capabilities;

import java.util.Objects;
import java.util.function.BooleanSupplier;
import net.fabricmc.fabric.api.lookup.v1.block.BlockApiCache;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Handle for querying a block capability at a fixed position and context. Block entity lookup is cached through
 * Fabric's {@link BlockApiCache} and refreshed by Fabric's block entity load/unload invalidation; capability handlers
 * themselves are looked up through the Fabric {@code BlockApiLookup} on each query.
 */
public final class BlockCapabilityCache<T, C> {

    public static <T, C> BlockCapabilityCache<T, C> create(BlockCapability<T, C> capability, ServerLevel level, BlockPos pos, C context) {
        return create(capability, level, pos, context, () -> true, () -> {
        });
    }

    public static <T, C> BlockCapabilityCache<T, C> create(BlockCapability<T, C> capability, ServerLevel level, BlockPos pos, C context,
          BooleanSupplier isValid, Runnable invalidationListener) {
        BlockCapabilityCache<T, C> cache = new BlockCapabilityCache<>(capability, level, pos.immutable(), context, isValid, invalidationListener);
        CapabilityInvalidation.track(cache);
        return cache;
    }

    private final BlockCapability<T, C> capability;
    private final ServerLevel level;
    private final BlockPos pos;
    private final C context;
    private final BooleanSupplier isValid;
    private final Runnable invalidationListener;
    private final BlockApiCache<T, C> blockEntityCache;

    private BlockCapabilityCache(BlockCapability<T, C> capability, ServerLevel level, BlockPos pos, C context, BooleanSupplier isValid,
          Runnable invalidationListener) {
        this.capability = Objects.requireNonNull(capability, "capability");
        this.level = Objects.requireNonNull(level, "level");
        this.pos = Objects.requireNonNull(pos, "pos");
        this.context = context;
        this.isValid = Objects.requireNonNull(isValid, "isValid");
        this.invalidationListener = Objects.requireNonNull(invalidationListener, "invalidationListener");
        this.blockEntityCache = BlockApiCache.create(capability.lookup(), level, this.pos);
    }

    public T getCapability() {
        if (!isStillValid() || !level.isLoaded(pos)) {
            return null;
        }
        BlockState state = level.getBlockState(pos);
        BlockEntity blockEntity = blockEntityCache.getBlockEntity();
        return capability.lookup().find(level, pos, state, blockEntity, context);
    }

    public BlockCapability<T, C> capability() {
        return capability;
    }

    public ServerLevel level() {
        return level;
    }

    public BlockPos pos() {
        return pos;
    }

    public C context() {
        return context;
    }

    boolean isStillValid() {
        return isValid.getAsBoolean();
    }

    void notifyInvalidated() {
        invalidationListener.run();
    }
}
