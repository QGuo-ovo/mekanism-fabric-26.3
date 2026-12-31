package io.github.joelyeen.mekanismfabric.compat.transfer.access;

import io.github.joelyeen.mekanismfabric.compat.transfer.ResourceHandler;
import io.github.joelyeen.mekanismfabric.compat.transfer.item.ItemResource;
import net.minecraft.world.item.ItemStack;

public final class ItemUtil {

    private ItemUtil() {
    }

    /** {@return a copy of the stack stored at the given index of the handler, or {@link ItemStack#EMPTY}} */
    public static ItemStack getStack(ResourceHandler<ItemResource> handler, int index) {
        ItemResource resource = handler.getResource(index);
        int amount = handler.getAmountAsInt(index);
        return resource.isEmpty() || amount <= 0 ? ItemStack.EMPTY : resource.toStack(amount);
    }
}
