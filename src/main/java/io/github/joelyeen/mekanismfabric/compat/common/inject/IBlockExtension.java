package io.github.joelyeen.mekanismfabric.compat.common.inject;

import io.github.joelyeen.mekanismfabric.compat.common.ItemAbility;
import io.github.joelyeen.mekanismfabric.compat.common.ItemAbilities;
import io.github.joelyeen.mekanismfabric.compat.common.Tags;
import io.github.joelyeen.mekanismfabric.compat.common.util.BlockRelocability;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.component.BlockTransformer;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BlockTransformers;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockAndLightGetter;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.AbstractCandleBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.GrowingPlantHeadBlock;
import net.minecraft.world.level.block.PumpkinBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.pathfinder.PathType;
import org.jspecify.annotations.Nullable;

/** Extension hooks injected into {@code Block}. Defaults mirror vanilla and NeoForge baseline behavior. */
public interface IBlockExtension {

    default BlockRelocability getRelocability(LevelReader level, BlockPos pos, BlockState state) {
        return state.is(Tags.Blocks.RELOCATION_NOT_SUPPORTED) ? BlockRelocability.No.INSTANCE : BlockRelocability.Yes.INSTANCE;
    }

    default ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean includeData, Player player) {
        return new ItemStack(((Block) this).asItem());
    }

    default float getExplosionResistance(BlockState state, BlockGetter level, BlockPos pos, Explosion explosion) {
        return ((Block) this).getExplosionResistance();
    }

    default int getLightEmission(BlockState state, BlockGetter level, BlockPos pos) {
        return state.getLightEmission();
    }

    @Nullable
    default PathType getBlockPathType(BlockState state, BlockGetter level, BlockPos pos, @Nullable Mob mob) {
        return null;
    }

    default int getExpDrop(BlockState state, LevelAccessor level, BlockPos pos, @Nullable BlockEntity blockEntity, @Nullable Entity breaker, ItemStack tool) {
        return 0;
    }

    default PushReaction getPistonPushReaction(BlockState state) {
        return state.getPistonPushReaction();
    }

    default void onBlockExploded(BlockState state, ServerLevel level, BlockPos pos, Explosion explosion) {
        BlockEntity blockEntity = level.getBlockEntity(pos);
        if (state.getBlock().dropFromExplosion(explosion)) {
            Block.dropResources(state, level, pos, blockEntity);
        }
        level.destroyBlock(pos, false);
    }

    default BlockState rotate(BlockState state, LevelAccessor level, BlockPos pos, Rotation rotation) {
        return state.rotate(rotation);
    }

    default boolean shouldDisplayFluidOverlay(BlockState state, BlockAndLightGetter level, BlockPos pos, FluidState fluidState) {
        return false;
    }

    default boolean onDestroyedByPlayer(BlockState state, Level level, BlockPos pos, Player player, ItemStack tool, boolean willHarvest, FluidState fluid) {
        return level.setBlock(pos, fluid.createLegacyBlock(), Block.UPDATE_ALL_IMMEDIATE);
    }

    default boolean isFlammable(BlockState state, BlockGetter level, BlockPos pos, Direction face) {
        return state.ignitedByLava();
    }

    default void onCaughtFire(BlockState state, Level level, BlockPos pos, @Nullable Direction face, @Nullable LivingEntity igniter, ItemStack stack) {
    }

    default void onNeighborChange(BlockState state, LevelReader level, BlockPos pos, BlockPos neighbor) {
    }

    default boolean getWeakChanges(BlockState state, LevelReader level, BlockPos pos) {
        return false;
    }

    @Nullable
    default BlockState getToolModifiedState(BlockState state, UseOnContext context, ItemAbility ability, boolean simulate) {
        String name = ability.name();
        if (ItemAbilities.FIRESTARTER_LIGHT.name().equals(name)) {
            return lightState(state);
        }
        if (ItemAbilities.SHOVEL_DOUSE.name().equals(name)) {
            if (state.getBlock() instanceof CampfireBlock && state.getValue(CampfireBlock.LIT)) {
                return state.setValue(CampfireBlock.LIT, false);
            }
            if (state.is(Blocks.FIRE)) {
                return Blocks.AIR.defaultBlockState();
            }
            return null;
        }
        if (ItemAbilities.SHEARS_CARVE.name().equals(name)) {
            if (state.getBlock() instanceof PumpkinBlock && state.getBlock() != Blocks.CARVED_PUMPKIN) {
                return Blocks.CARVED_PUMPKIN.defaultBlockState();
            }
            return null;
        }
        if (ItemAbilities.SHEARS_TRIM.name().equals(name) || ItemAbilities.SHEARS_HARVEST.name().equals(name)) {
            if (state.getBlock() instanceof GrowingPlantHeadBlock head && !head.isMaxAge(state)) {
                return head.getMaxAgeState(state);
            }
            return null;
        }
        ResourceKey<BlockTransformer> transformerKey = switch (name) {
            case "shovel_flatten" -> BlockTransformers.SHOVEL;
            case "axe_strip" -> BlockTransformers.AXE;
            case "hoe_till" -> BlockTransformers.HOE;
            default -> null;
        };
        return transformerKey == null ? null : applyTransformer(state, context, transformerKey);
    }

    @Nullable
    private static BlockState lightState(BlockState state) {
        if (Boolean.TRUE.equals(state.getOptionalValue(BlockStateProperties.WATERLOGGED).orElse(false))) {
            return null;
        }
        if ((state.getBlock() instanceof CampfireBlock || state.getBlock() instanceof AbstractCandleBlock)
              && state.hasProperty(BlockStateProperties.LIT) && !state.getValue(BlockStateProperties.LIT)) {
            return state.setValue(BlockStateProperties.LIT, true);
        }
        return null;
    }

    @Nullable
    private static BlockState applyTransformer(BlockState state, UseOnContext context, ResourceKey<BlockTransformer> key) {
        Level level = context.getLevel();
        Optional<BlockTransformer> transformer = level.registryAccess().lookup(Registries.BLOCK_TRANSFORMER)
              .flatMap(lookup -> lookup.get(key))
              .map(Holder::value);
        if (transformer.isEmpty()) {
            return null;
        }
        for (BlockTransformer.BlockTransformData data : transformer.get().transforms()) {
            if (data.disallowedFaces().contains(context.getClickedFace())) {
                continue;
            }
            BlockState candidate = data.blockStateProvider().value().getOptionalState(level, level.getRandom(), context.getClickedPos());
            if (candidate != null) {
                return data.updateFromNeighbors() ? Block.updateFromNeighbourShapes(candidate, level, context.getClickedPos()) : candidate;
            }
        }
        return null;
    }

    default SoundType getSoundType(BlockState state, LevelReader level, BlockPos pos, @Nullable Entity entity) {
        return state.getSoundType();
    }
}
