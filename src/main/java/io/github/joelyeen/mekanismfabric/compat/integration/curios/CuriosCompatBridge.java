package io.github.joelyeen.mekanismfabric.compat.integration.curios;

import io.github.joelyeen.mekanismfabric.compat.transfer.ResourceHandler;
import io.github.joelyeen.mekanismfabric.compat.transfer.item.ItemResource;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.entity.LivingEntity;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Safe entry point for exposing Trinkets inventories through Mekanism's item-handler bridge.
 * This class references no Trinkets types in its constant-pool signatures, fields or method descriptors.
 * Trinkets Updated's jar id is {@code trinkets_updated} (and it declares {@code provides: ["trinkets"]}); older builds
 * use id {@code trinkets}, so both are accepted alongside a non-initializing class check for {@code TrinketsApi}.
 */
public final class CuriosCompatBridge {

    private static final Logger LOGGER = LoggerFactory.getLogger("mekanism/curios-bridge");
    private static final boolean TRINKETS_LOADED = detectTrinkets();
    private static volatile boolean linkFailureLogged;

    private CuriosCompatBridge() {
    }

    private static boolean detectTrinkets() {
        FabricLoader loader = FabricLoader.getInstance();
        if (!loader.isModLoaded("trinkets_updated") && !loader.isModLoaded("trinkets")) {
            return false;
        }
        try {
            Class.forName("eu.pb4.trinkets.api.TrinketsApi", false, CuriosCompatBridge.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException | LinkageError ignored) {
            return false;
        }
    }

    public static boolean isTrinketsLoaded() {
        return TRINKETS_LOADED;
    }

    @Nullable
    public static ResourceHandler<ItemResource> getInventory(LivingEntity entity) {
        if (!TRINKETS_LOADED || entity == null) {
            return null;
        }
        try {
            return TrinketsCuriosImpl.getInventory(entity);
        } catch (LinkageError e) {
            if (!linkFailureLogged) {
                linkFailureLogged = true;
                LOGGER.warn("Trinkets API linkage failed while querying trinket inventory", e);
            }
            return null;
        }
    }
}
