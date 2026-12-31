package io.github.joelyeen.mekanismfabric.compat.transfer.access;

import io.github.joelyeen.mekanismfabric.compat.capabilities.CapabilityRegistry;
import io.github.joelyeen.mekanismfabric.compat.capabilities.ItemCapability;
import io.github.joelyeen.mekanismfabric.compat.transfer.ResourceHandler;
import io.github.joelyeen.mekanismfabric.compat.transfer.TransferPreconditions;
import io.github.joelyeen.mekanismfabric.compat.transfer.item.ItemResource;
import io.github.joelyeen.mekanismfabric.compat.transfer.transaction.Transaction;
import io.github.joelyeen.mekanismfabric.compat.transfer.transaction.TransactionContext;
import java.util.Objects;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * Access to a single item stack location. Capabilities on items receive an {@code ItemAccess} context so handlers can
 * modify the stack where it actually lives while participating in transactions.
 */
public interface ItemAccess {

    ItemResource getResource();

    int getAmount();

    int insert(ItemResource resource, int amount, TransactionContext transaction);

    int extract(ItemResource resource, int amount, TransactionContext transaction);

    /**
     * Exchanges up to {@code amount} of the current resource for {@code newResource} atomically. Passing an empty
     * {@code newResource} extracts the current resource.
     */
    default int exchange(ItemResource newResource, int amount, TransactionContext transaction) {
        Objects.requireNonNull(newResource, "newResource");
        TransferPreconditions.checkNonNegative(amount);
        ItemResource current = getResource();
        if (amount == 0 || current.isEmpty()) {
            return 0;
        }
        if (newResource.equals(current)) {
            return Math.min(amount, getAmount());
        }
        try (Transaction nested = Transaction.open(transaction)) {
            int extracted = extract(current, amount, nested);
            if (extracted == 0) {
                return 0;
            }
            int inserted = newResource.isEmpty() ? extracted : insert(newResource, extracted, nested);
            if (inserted == extracted) {
                nested.commit();
                return extracted;
            }
        }
        return 0;
    }

    default ItemAccess oneByOne() {
        return new OneByOneItemAccess(this);
    }

    default <T> @Nullable T getCapability(ItemCapability<T, ItemAccess> capability) {
        Objects.requireNonNull(capability, "capability");
        ItemResource resource = getResource();
        if (resource.isEmpty()) {
            return null;
        }
        return CapabilityRegistry.queryItem(resource.toStack(Math.max(1, getAmount())), capability, this);
    }

    static ItemAccess forStack(ItemStack stack) {
        return new StackItemAccess(stack);
    }

    static ItemAccess forHandlerIndex(ResourceHandler<ItemResource> handler, int index) {
        return new HandlerIndexItemAccess(handler, index, false);
    }

    static ItemAccess forHandlerIndexStrict(ResourceHandler<ItemResource> handler, int index) {
        return new HandlerIndexItemAccess(handler, index, true);
    }

    static ItemAccess forPlayerSlot(Player player, int slot) {
        return new ContainerSlotItemAccess(player.getInventory(), slot);
    }

    static ItemAccess forPlayerInteraction(Player player, InteractionHand hand) {
        Inventory inventory = player.getInventory();
        int slot = switch (hand) {
            case MAIN_HAND -> inventory.getSelectedSlot();
            case OFF_HAND -> Inventory.SLOT_OFFHAND;
        };
        return new PlayerInteractionItemAccess(player, slot);
    }

    static ItemAccess forPlayerCursor(Player player, AbstractContainerMenu menu) {
        return new MenuCursorItemAccess(menu);
    }

    static ItemAccess forInfiniteMaterials(Player player, ItemStack stack) {
        return new DetachedItemAccess(ItemResource.of(stack), stack.isEmpty() ? 0 : stack.getCount());
    }
}
