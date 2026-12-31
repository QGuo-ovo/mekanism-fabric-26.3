package io.github.joelyeen.mekanismfabric.mixin;

import io.github.joelyeen.mekanismfabric.compat.common.inject.IBlockEntityExtension;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Bridges vanilla LevelChunk block-entity lifecycle to NeoForge's IBlockEntityExtension onLoad/onChunkUnloaded hooks.
 * Both ServerLevel and ClientLevel run clearAllBlockEntities() on chunk unload and onBlockEntityAdded via LevelChunk
 * registration paths, without calling subclass-overridden Level methods inconsistently.
 */
@Mixin(LevelChunk.class)
public abstract class BlockEntityLifecycleMixin {

    @Unique
    private final Set<BlockEntity> mekanism$loadedBlockEntities = Collections.newSetFromMap(new IdentityHashMap<>());

    @Inject(method = "addAndRegisterBlockEntity(Lnet/minecraft/world/level/block/entity/BlockEntity;)V", at = @At("TAIL"))
    private void mekanism$beLoadedOnAdd(BlockEntity blockEntity, CallbackInfo ci) {
        if (mekanism$loadedBlockEntities.add(blockEntity)) {
            ((IBlockEntityExtension) blockEntity).onLoad();
        }
    }

    @Inject(method = "registerAllBlockEntitiesAfterLevelLoad()V", at = @At("TAIL"))
    private void mekanism$beLoadedAfterLevelLoad(CallbackInfo ci) {
        LevelChunk self = (LevelChunk) (Object) this;
        for (BlockEntity blockEntity : self.getBlockEntities().values()) {
            if (mekanism$loadedBlockEntities.add(blockEntity)) {
                ((IBlockEntityExtension) blockEntity).onLoad();
            }
        }
    }

    @Inject(method = "clearAllBlockEntities()V", at = @At("HEAD"))
    private void mekanism$beChunkUnloaded(CallbackInfo ci) {
        LevelChunk self = (LevelChunk) (Object) this;
        for (BlockEntity blockEntity : self.getBlockEntities().values()) {
            ((IBlockEntityExtension) blockEntity).onChunkUnloaded();
        }
        mekanism$loadedBlockEntities.clear();
    }
}
