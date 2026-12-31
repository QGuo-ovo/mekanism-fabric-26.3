package io.github.joelyeen.mekanismfabric.mixin;

import io.github.joelyeen.mekanismfabric.compat.common.inject.IEntityExtension;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Entity.RemovalReason;
import net.minecraft.world.level.entity.EntityAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Invokes {@link IEntityExtension#onRemovedFromLevel()} once when an entity leaves its level section (discard, kill,
 * dimension change, or chunk unload). At HEAD the entity still has its level reference and position available.
 */
@Mixin(targets = "net.minecraft.world.level.entity.PersistentEntitySectionManager$Callback")
public abstract class EntitySectionUnloadExtensionsMixin {

    @Shadow
    private EntityAccess entity;

    @Unique
    private boolean mekanism$onRemovedFromLevelFired;

    @Inject(method = "onRemove(Lnet/minecraft/world/entity/Entity$RemovalReason;)V", at = @At("HEAD"))
    private void mekanism$onRemovedFromLevel(RemovalReason reason, CallbackInfo ci) {
        if (!mekanism$onRemovedFromLevelFired) {
            mekanism$onRemovedFromLevelFired = true;
            if (entity instanceof Entity e) {
                ((IEntityExtension) e).onRemovedFromLevel();
            }
        }
    }
}
