package io.github.joelyeen.mekanismfabric.compat.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import org.jspecify.annotations.Nullable;

/**
 * A menu factory that also receives the extra client-side data the server wrote when opening the menu.
 * <p>
 * Vanilla's open screen packet carries no extra buffer, so it arrives in a {@link MenuDataPayload} sent just before it; the
 * buffer is {@code null} when none was sent. The temporary buffer is released once the menu has been created.
 */
@FunctionalInterface
public interface IContainerFactory<T extends AbstractContainerMenu> extends MenuType.MenuSupplier<T> {

    T create(int windowId, Inventory inv, @Nullable RegistryFriendlyByteBuf data);

    @Override
    default T create(int windowId, Inventory inv) {
        RegistryFriendlyByteBuf data = MenuDataPayload.take(windowId, inv);
        try {
            return create(windowId, inv, data);
        } finally {
            if (data != null) {
                data.release();
            }
        }
    }
}
