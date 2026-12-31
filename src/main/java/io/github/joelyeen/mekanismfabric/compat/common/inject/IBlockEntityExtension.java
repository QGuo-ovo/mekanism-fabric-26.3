package io.github.joelyeen.mekanismfabric.compat.common.inject;

import io.github.joelyeen.mekanismfabric.compat.model.data.ModelData;
import net.minecraft.network.Connection;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.storage.ValueInput;

/** Extension hooks injected into {@code BlockEntity} by Loom and applied at runtime by mixin. */
public interface IBlockEntityExtension {

    default void onLoad() {
    }

    default void onChunkUnloaded() {
    }

    default void handleUpdateTag(ValueInput input) {
        if (this instanceof BlockEntity blockEntity) {
            blockEntity.loadWithComponents(input);
        }
    }

    default void onDataPacket(Connection connection, ValueInput input) {
        handleUpdateTag(input);
    }

    default ModelData getModelData() {
        return ModelData.EMPTY;
    }

    default void requestModelDataUpdate() {
        if (this instanceof BlockEntity blockEntity && blockEntity.getLevel() != null && blockEntity.getLevel().isClientSide()) {
            var pos = blockEntity.getBlockPos();
            blockEntity.getLevel().sendBlockUpdated(pos, blockEntity.getBlockState(), blockEntity.getBlockState(), net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
        }
    }
}
