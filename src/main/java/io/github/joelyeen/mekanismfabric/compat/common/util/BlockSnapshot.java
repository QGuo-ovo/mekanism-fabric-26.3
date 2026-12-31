package io.github.joelyeen.mekanismfabric.compat.common.util;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueInput;

/** The state of a block at one moment, so it can be put back. Captures block entity data when present. */
public final class BlockSnapshot {

    private final ResourceKey<Level> dimension;
    private final LevelAccessor level;
    private final BlockPos pos;
    private final BlockState state;
    private final int flags;
    private final CompoundTag blockEntityTag;

    private BlockSnapshot(ResourceKey<Level> dimension, LevelAccessor level, BlockPos pos, BlockState state, int flags) {
        this.dimension = dimension;
        this.level = level;
        this.pos = pos.immutable();
        this.state = state;
        this.flags = flags;
        BlockEntity blockEntity = level.getBlockEntity(pos);
        this.blockEntityTag = blockEntity == null ? null : blockEntity.saveWithFullMetadata(level.registryAccess());
    }

    public static BlockSnapshot create(ResourceKey<Level> dimension, LevelAccessor level, BlockPos pos) {
        return create(dimension, level, pos, Block.UPDATE_ALL);
    }

    public static BlockSnapshot create(ResourceKey<Level> dimension, LevelAccessor level, BlockPos pos, int flags) {
        return new BlockSnapshot(dimension, level, pos, level.getBlockState(pos), flags);
    }

    public ResourceKey<Level> getDimension() {
        return dimension;
    }

    public LevelAccessor getLevel() {
        return level;
    }

    public BlockPos getPos() {
        return pos;
    }

    public BlockState getState() {
        return state;
    }

    public int getFlags() {
        return flags;
    }

    public boolean restore() {
        return restore(flags);
    }

    public boolean restore(int flags) {
        boolean ok = level.setBlock(pos, state, flags);
        if (ok && blockEntityTag != null) {
            BlockEntity blockEntity = level.getBlockEntity(pos);
            if (blockEntity == null) {
                blockEntity = BlockEntity.loadStatic(pos, state, blockEntityTag.copy(), level.registryAccess());
                if (blockEntity != null && level instanceof Level actualLevel) {
                    actualLevel.setBlockEntity(blockEntity);
                }
            }
            if (blockEntity != null) {
                blockEntity.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), blockEntityTag.copy()));
                blockEntity.setChanged();
            }
        }
        return ok;
    }
}
