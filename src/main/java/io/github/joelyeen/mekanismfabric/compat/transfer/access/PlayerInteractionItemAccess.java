package io.github.joelyeen.mekanismfabric.compat.transfer.access;

import io.github.joelyeen.mekanismfabric.compat.transfer.TransferPreconditions;
import io.github.joelyeen.mekanismfabric.compat.transfer.item.ItemResource;
import io.github.joelyeen.mekanismfabric.compat.transfer.transaction.Transaction;
import io.github.joelyeen.mekanismfabric.compat.transfer.transaction.TransactionContext;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** Item access for the stack in a player's hand, handling creative infinite materials and overflow to inventory. */
final class PlayerInteractionItemAccess extends ContainerSlotItemAccess {

    private final Player player;

    PlayerInteractionItemAccess(Player player, int slot) {
        super(player.getInventory(), slot);
        this.player = player;
    }

    private boolean infinite() {
        return player.hasInfiniteMaterials();
    }

    @Override
    public int extract(ItemResource resource, int amount, TransactionContext transaction) {
        if (amount <= 0 || resource.isEmpty()) {
            return 0;
        }
        if (infinite()) {
            ItemStack current = stack();
            return current.isEmpty() || !resource.matches(current) ? 0 : Math.min(amount, current.getCount());
        }
        return super.extract(resource, amount, transaction);
    }

    @Override
    public int exchange(ItemResource newResource, int amount, TransactionContext transaction) {
        TransferPreconditions.checkNonNegative(amount);
        ItemResource current = getResource();
        if (amount <= 0 || current.isEmpty()) {
            return 0;
        }
        boolean infinite = infinite();
        if (!infinite) {
            int exchanged = super.exchange(newResource, amount, transaction);
            if (exchanged > 0 || amount >= getAmount()) {
                return exchanged;
            }
        }
        //Partial exchange or creative player: replacements go into the inventory (or are dropped) once the outer tx commits
        try (Transaction nested = Transaction.open(transaction)) {
            int taken = infinite ? Math.min(amount, getAmount()) : extract(current, amount, nested);
            if ((taken != amount && !infinite) || taken == 0) {
                return 0;
            }
            if (!newResource.isEmpty()) {
                ItemStack replacement = newResource.toStack(taken);
                nested.addOuterCloseCallback(result -> {
                    if (result.wasCommitted()) {
                        ItemStack toGive = replacement.copy();
                        if (!player.getInventory().add(toGive) && !player.level().isClientSide()) {
                            Containers.dropItemStack(player.level(), player.getX(), player.getY(), player.getZ(), toGive);
                        }
                    }
                });
            }
            nested.commit();
            return taken;
        }
    }
}
