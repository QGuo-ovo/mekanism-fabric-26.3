package io.github.joelyeen.mekanismfabric.compat.events;

import io.github.joelyeen.mekanismfabric.compat.NeoForge;
import io.github.joelyeen.mekanismfabric.compat.common.inject.IItemExtension;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.TriState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.Nullable;

/** Converts {@link PlayerInteractEvent.RightClickBlock} results into an {@link InteractionResult} for vanilla's {@code useItemOn}. */
public final class InteractionBridge {

    private InteractionBridge() {
    }

    private static boolean sneakBypassesUse(ServerPlayer player, Level level, BlockPos pos) {
        if (!player.isSecondaryUseActive()) {
            return false;
        }
        ItemStack main = player.getMainHandItem();
        ItemStack off = player.getOffhandItem();
        if (main.isEmpty() && off.isEmpty()) {
            return false;
        }
        return (main.isEmpty() || bypasses(main, level, pos, player)) && (off.isEmpty() || bypasses(off, level, pos, player));
    }

    private static boolean bypasses(ItemStack stack, Level level, BlockPos pos, ServerPlayer player) {
        return ((IItemExtension) stack.getItem()).doesSneakBypassUse(stack, level, pos, player);
    }

    /** @return the result vanilla should return immediately, or {@code null} to let vanilla carry on. */
    public static @Nullable InteractionResult rightClickBlock(ServerPlayer player, Level level, ItemStack stack, InteractionHand hand, BlockHitResult hit) {
        PlayerInteractEvent.RightClickBlock event = NeoForge.EVENT_BUS.post(
                new PlayerInteractEvent.RightClickBlock(player, hand, hit.getBlockPos(), hit, level));
        if (event.isCanceled()) {
            return InteractionResult.FAIL;
        }
        TriState useBlock = event.getUseBlock();
        TriState useItem = event.getUseItem();

        if (useItem != TriState.FALSE && !stack.isEmpty()) {
            InteractionResult first = ((IItemExtension) stack.getItem()).onItemUseFirst(stack, new UseOnContext(player, hand, hit));
            if (first != null && first != InteractionResult.PASS) {
                return first;
            }
        }

        if (useBlock == TriState.DEFAULT && sneakBypassesUse(player, level, hit.getBlockPos())) {
            useBlock = TriState.TRUE;
        }
        if (useBlock == TriState.DEFAULT && useItem == TriState.DEFAULT) {
            return null;
        }

        boolean sneakingWithItem = player.isSecondaryUseActive() && (!player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty());
        if (useBlock == TriState.FALSE) {
            if (useItem == TriState.FALSE || stack.isEmpty()) {
                return InteractionResult.PASS;
            }
            return stack.useOn(new UseOnContext(player, hand, hit));
        }

        boolean blockUsed = useBlock == TriState.TRUE || !sneakingWithItem;
        if (blockUsed && ((useBlock == TriState.TRUE && sneakingWithItem) || useItem == TriState.FALSE)) {
            BlockState state = level.getBlockState(hit.getBlockPos());
            InteractionResult result = state.useItemOn(stack, level, player, hand, hit);
            if (result == InteractionResult.TRY_WITH_EMPTY_HAND && hand == InteractionHand.MAIN_HAND) {
                result = state.useWithoutItem(level, player, hit);
            }
            if (result.consumesAction()) {
                return result;
            }
            return useItem == TriState.FALSE ? InteractionResult.PASS : null;
        }
        return useItem == TriState.FALSE ? InteractionResult.PASS : null;
    }
}
