package io.github.joelyeen.mekanismfabric.compat.transfer.fluid;

import io.github.joelyeen.mekanismfabric.compat.capabilities.Capabilities;
import io.github.joelyeen.mekanismfabric.compat.fluids.FluidStack;
import io.github.joelyeen.mekanismfabric.compat.fluids.FluidType;
import io.github.joelyeen.mekanismfabric.compat.transfer.ResourceHandler;
import io.github.joelyeen.mekanismfabric.compat.transfer.ResourceHandlerUtil;
import io.github.joelyeen.mekanismfabric.compat.transfer.access.ItemAccess;
import io.github.joelyeen.mekanismfabric.compat.transfer.transaction.Transaction;
import io.github.joelyeen.mekanismfabric.compat.transfer.transaction.TransactionContext;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BucketPickup;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import org.jspecify.annotations.Nullable;

/** Placement, pickup and player-item interaction helpers for fluid handlers. */
public final class FluidUtil {

    private FluidUtil() {
    }

    public static boolean tryPlaceFluid(FluidResource resource, @Nullable Player player, Level level, BlockPos pos, boolean doPlace) {
        if (resource.isEmpty() || level == null || pos == null) {
            return false;
        }
        Fluid fluid = resource.getFluid();
        if (!fluid.isSource(fluid.defaultFluidState()) && !(fluid instanceof FlowingFluid)) {
            return false;
        }
        BlockState existing = level.getBlockState(pos);
        Fluid source = fluid instanceof FlowingFluid flowing ? flowing.getSource() : fluid;

        boolean vaporizes = resource.getFluidType().isVaporizedOnPlacement(level, pos, resource.toStack(FluidType.BUCKET_VOLUME));
        if (!vaporizes) {
            if (existing.getBlock() instanceof LiquidBlockContainer containerBlock) {
                if (!containerBlock.canPlaceLiquid(player, level, pos, existing, source)) {
                    return false;
                }
            } else if (!existing.isAir() && !existing.canBeReplaced(fluid) && existing.getFluidState().isEmpty()) {
                return false;
            }
            if (!resource.getFluidType().canBePlacedInLevel(level, pos, resource.toStack(FluidType.BUCKET_VOLUME))) {
                return false;
            }
        }
        if (!doPlace) {
            return true;
        }
        //Client side never mutates its own world copy; it only reports that placement is possible
        if (level.isClientSide()) {
            return true;
        }
        if (vaporizes) {
            resource.getFluidType().onVaporize(player, level, pos, resource.toStack(FluidType.BUCKET_VOLUME));
            if (!existing.isAir() && !(existing.getBlock() instanceof LiquidBlockContainer)) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL_IMMEDIATE);
            }
            return true;
        }
        if (existing.getBlock() instanceof LiquidBlockContainer containerBlock) {
            boolean placed = containerBlock.placeLiquid(level, pos, existing, source.defaultFluidState());
            if (placed) {
                level.scheduleTick(pos, source, 1);
            }
            return placed;
        }
        boolean placed = level.setBlock(pos, source.defaultFluidState().createLegacyBlock(), Block.UPDATE_ALL_IMMEDIATE);
        if (placed) {
            level.scheduleTick(pos, source, source instanceof FlowingFluid flowing ? flowing.getTickDelay(level) : 5);
        }
        return placed;
    }

    public static FluidStack tryPlaceFluid(ResourceHandler<FluidResource> handler, @Nullable Player player, Level level, BlockPos pos, boolean doPlace,
          @Nullable TransactionContext transaction) {
        try (Transaction tx = Transaction.open(transaction)) {
            for (int i = 0, size = handler.size(); i < size; i++) {
                FluidResource resource = handler.getResource(i);
                if (resource.isEmpty() || handler.getAmountAsLong(i) < FluidType.BUCKET_VOLUME) {
                    continue;
                }
                if (!tryPlaceFluid(resource, player, level, pos, false)) {
                    continue;
                }
                if (handler.extract(i, resource, FluidType.BUCKET_VOLUME, tx) != FluidType.BUCKET_VOLUME) {
                    continue;
                }
                if (doPlace && !tryPlaceFluid(resource, player, level, pos, true)) {
                    continue;
                }
                tx.commit();
                return resource.toStack(FluidType.BUCKET_VOLUME);
            }
        }
        return FluidStack.EMPTY;
    }

    public static FluidStack tryPickupFluid(ResourceHandler<FluidResource> handler, @Nullable Player player, Level level, BlockPos pos,
          @Nullable TransactionContext transaction) {
        if (handler == null || level == null || pos == null) {
            return FluidStack.EMPTY;
        }
        FluidState fluidState = level.getFluidState(pos);
        if (fluidState.isEmpty() || !fluidState.isSource()) {
            return FluidStack.EMPTY;
        }
        BlockState state = level.getBlockState(pos);
        boolean canPickup = state.getBlock() instanceof BucketPickup || state.getFluidState().isSource();
        if (!canPickup) {
            return FluidStack.EMPTY;
        }
        FluidResource resource = FluidResource.of(fluidState.getType());
        try (Transaction tx = Transaction.open(transaction)) {
            if (handler.insert(resource, FluidType.BUCKET_VOLUME, tx) != FluidType.BUCKET_VOLUME) {
                return FluidStack.EMPTY;
            }
            if (!level.isClientSide()) {
                if (state.getBlock() instanceof BucketPickup pickup) {
                    if (pickup.pickupBlock(player, level, pos, state).isEmpty()) {
                        return FluidStack.EMPTY;
                    }
                } else if (!level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL_IMMEDIATE)) {
                    return FluidStack.EMPTY;
                }
            }
            tx.commit();
            return resource.toStack(FluidType.BUCKET_VOLUME);
        }
    }

    public static boolean interactWithFluidHandler(Player player, InteractionHand hand, @Nullable BlockPos pos, ResourceHandler<FluidResource> handler,
          @Nullable TransactionContext transaction) {
        if (player == null || handler == null) {
            return false;
        }
        ItemAccess itemAccess = ItemAccess.forPlayerInteraction(player, hand).oneByOne();
        ResourceHandler<FluidResource> handHandler = itemAccess.getCapability(Capabilities.Fluid.ITEM);
        if (handHandler == null) {
            return false;
        }
        return ResourceHandlerUtil.moveFirst(handler, handHandler, resource -> true, Integer.MAX_VALUE, transaction) != null ||
              ResourceHandlerUtil.moveFirst(handHandler, handler, resource -> true, Integer.MAX_VALUE, transaction) != null;
    }
}
