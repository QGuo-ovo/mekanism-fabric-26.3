package io.github.joelyeen.mekanismtools.mixin;

import io.github.joelyeen.mekanismfabric.compat.NeoForge;
import io.github.joelyeen.mekanismtools.compat.FinalizeSpawnEvent;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.level.ServerLevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Bridges {@link Mob#finalizeSpawn} to the compat {@link FinalizeSpawnEvent} bus so mobs can spawn with Mekanism armor/tools. */
@Mixin(Mob.class)
public abstract class FinalizeSpawnMixin {

    @Inject(method = "finalizeSpawn", at = @At("RETURN"))
    private void mekanismtools$finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                             EntitySpawnReason spawnReason, SpawnGroupData spawnGroupData,
                                             CallbackInfoReturnable<SpawnGroupData> cir) {
        NeoForge.EVENT_BUS.post(new FinalizeSpawnEvent((Mob) (Object) this, level, difficulty));
    }
}
