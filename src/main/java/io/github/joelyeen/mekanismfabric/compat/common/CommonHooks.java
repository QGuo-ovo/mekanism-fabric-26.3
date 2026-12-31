package io.github.joelyeen.mekanismfabric.compat.common;

import io.github.joelyeen.mekanismfabric.compat.NeoForge;
import io.github.joelyeen.mekanismfabric.compat.common.damagesource.DamageContainer;
import io.github.joelyeen.mekanismfabric.compat.common.inject.IBlockStateExtension;
import io.github.joelyeen.mekanismfabric.compat.events.BreakBlockEvent;
import io.github.joelyeen.mekanismfabric.compat.events.LivingShieldBlockEvent;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.dispenser.BlockSource;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class CommonHooks {

    private static final ThreadLocal<Player> CRAFTING_PLAYER = new ThreadLocal<>();

    private CommonHooks() {
    }

    /** Posts a {@link BreakBlockEvent} for a block break attempt, cancelling it up front if the game mode doesn't allow breaking. */
    public static BreakBlockEvent fireBlockBreak(Level level, GameType gameType, Player player, BlockPos pos, BlockState state) {
        BreakBlockEvent event = new BreakBlockEvent(level, pos, state, player);
        if (gameType == GameType.SPECTATOR || gameType == GameType.ADVENTURE && !player.mayBuild()) {
            event.setCanceled(true);
        }
        return NeoForge.EVENT_BUS.post(event);
    }

    public static LivingShieldBlockEvent onDamageBlock(LivingEntity entity, DamageContainer container, float blockedDamage, boolean originalBlock) {
        return NeoForge.EVENT_BUS.post(new LivingShieldBlockEvent(entity, container, blockedDamage, originalBlock));
    }

    public static void setCraftingPlayer(@Nullable Player player) {
        if (player == null) {
            CRAFTING_PLAYER.remove();
        } else {
            CRAFTING_PLAYER.set(player);
        }
    }

    public static @Nullable Player getCraftingPlayer() {
        return CRAFTING_PLAYER.get();
    }

    /**
     * Runs shears harvest on the block in front of a dispenser: custom {@link IShearable} blocks first, then the
     * {@link ItemAbilities#SHEARS_HARVEST} / {@link ItemAbilities#SHEARS_CARVE} tool-modified states. Beehive comb shearing
     * is handled separately by vanilla's {@code ShearsDispenseItemBehavior.tryShearBeehive}.
     *
     * @return {@code true} if something was sheared.
     */
    public static boolean tryDispenseShearsHarvestBlock(BlockSource source, ItemStack stack, ServerLevel level, BlockPos pos) {
        if (!level.getServer().isSameThread()) {
            level.getServer().execute(() -> tryDispenseShearsHarvestBlock(source, stack.copy(), level, pos));
            return false;
        }
        BlockState state = level.getBlockState(pos);
        if (state.isAir()) {
            return false;
        }
        Direction facing = source.state().getValue(DispenserBlock.FACING);
        UseOnContext context = new UseOnContext(level, null, InteractionHand.MAIN_HAND, stack,
              new BlockHitResult(Vec3.atCenterOf(pos), facing, pos, false));

        if (state.getBlock() instanceof IShearable shearable && shearable.isShearable(null, stack, level, pos)) {
            List<ItemStack> drops = shearable.onSheared(null, stack, level, pos);
            if (level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL)) {
                for (ItemStack drop : drops) {
                    if (drop != null && !drop.isEmpty()) {
                        shearable.spawnShearedDrop(level, pos, drop);
                    }
                }
                level.gameEvent(GameEvent.BLOCK_DESTROY, pos, GameEvent.Context.of(state));
                return true;
            }
        }

        IBlockStateExtension ext = (IBlockStateExtension) state;
        BlockState modified = ext.getToolModifiedState(context, ItemAbilities.SHEARS_HARVEST, false);
        if (modified == null) {
            modified = ext.getToolModifiedState(context, ItemAbilities.SHEARS_CARVE, false);
        }
        if (modified != null && !modified.equals(state)) {
            if (level.setBlockAndUpdate(pos, modified)) {
                level.gameEvent(GameEvent.BLOCK_CHANGE, pos, GameEvent.Context.of(state));
                return true;
            }
        }
        return false;
    }
}
