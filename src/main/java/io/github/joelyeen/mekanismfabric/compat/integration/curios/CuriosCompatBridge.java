package io.github.joelyeen.mekanismfabric.compat.integration.curios;

import io.github.joelyeen.mekanismfabric.compat.transfer.ResourceHandler;
import io.github.joelyeen.mekanismfabric.compat.transfer.item.ItemResource;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.entity.LivingEntity;
import org.jspecify.annotations.Nullable;

/**
 * Bridge used by {@code MekanismHooks#getCuriosInventory(LivingEntity)} to expose Trinket inventories when
 * Trinkets (or the Trinkets Updated fork) is loaded. Contains no Trinkets types in its signature so it can
 * be safely loaded and linked when Trinkets is absent.
 */
public final class CuriosCompatBridge {

    private static final boolean TRINKETS_LOADED = FabricLoader.getInstance().isModLoaded("trinkets_updated")
          || FabricLoader.getInstance().isModLoaded("trinkets");

    private CuriosCompatBridge() {
    }

    public static boolean isTrinketsLoaded() {
        return TRINKETS_LOADED;
    }

    @Nullable
    public static ResourceHandler<ItemResource> getInventory(LivingEntity entity) {
        if (TRINKETS_LOADED) {
            return TrinketsCuriosImpl.getInventory(entity);
        }
        return null;
    }
}
