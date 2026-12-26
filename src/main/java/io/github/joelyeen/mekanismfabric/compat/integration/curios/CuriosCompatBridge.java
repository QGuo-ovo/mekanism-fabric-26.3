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

    private static final boolean TRINKETS_LOADED = isTrinketsApiAvailable();

    private CuriosCompatBridge() {
    }

    /**
     * A mod id alone is not enough: another mod could occupy the legacy {@code trinkets} id without shipping the
     * pb4 Trinkets API, in which case calling into {@link TrinketsCuriosImpl} would fail with
     * {@code NoClassDefFoundError}. Load (without initializing) the API class to make sure it is really there.
     */
    private static boolean isTrinketsApiAvailable() {
        FabricLoader loader = FabricLoader.getInstance();
        if (!loader.isModLoaded("trinkets_updated") && !loader.isModLoaded("trinkets")) {
            return false;
        }
        try {
            Class.forName("eu.pb4.trinkets.api.TrinketsApi", false, CuriosCompatBridge.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException | LinkageError e) {
            return false;
        }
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
