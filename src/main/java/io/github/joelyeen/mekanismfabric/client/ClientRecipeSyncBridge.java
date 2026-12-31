package io.github.joelyeen.mekanismfabric.client;

import io.github.joelyeen.mekanismfabric.compat.NeoForge;
import io.github.joelyeen.mekanismfabric.compat.client.event.RecipesReceivedEvent;
import net.fabricmc.fabric.api.client.recipe.v1.sync.ClientRecipeSynchronizedEvent;
import net.fabricmc.fabric.api.recipe.v1.sync.SynchronizedRecipes;
import net.minecraft.client.Minecraft;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.RegistrySetBuilder;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Bridges Fabric's native recipe synchronization into Mekanism's client recipe cache.
 *
 * <p>Fabric's {@code fabric-recipe-api-v1} sends all serializers opted in via
 * {@code RecipeSynchronization.synchronizeRecipeSerializer} (which covers every Mekanism custom recipe type and the
 * {@code mek_data} crafting recipes for factories, energy cubes, tanks, digital miner, jetpack, etc.) in the exact same
 * synchronization stream that JEI reads.</p>
 *
 * <p>Listening to {@link ClientRecipeSynchronizedEvent} guarantees:</p>
 * <ul>
 *   <li>Identical behavior on singleplayer and dedicated servers (no direct singleplayerServer access, no EMPTY on remotes).</li>
 *   <li>Execution on the client main thread, never on Netty IO threads.</li>
 *   <li>Mekanism's machine recipes and JEI's recipe viewer see the exact same set of recipes.</li>
 * </ul>
 */
public final class ClientRecipeSyncBridge {

    private static final Logger LOGGER = LoggerFactory.getLogger("mekanism/recipe-sync");

    private ClientRecipeSyncBridge() {
    }

    public static void init() {
        // Ensure late-registered client serializers (e.g. jei:jei_shaped or mods initializing after Mekanism)
        // are advertised to the server before configuration-phase serializer negotiation.
        net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationConnectionEvents.START.register((handler, client) ->
              io.github.joelyeen.mekanismfabric.compat.registry.CompatBootstrap.syncAllRecipeSerializers());
        ClientRecipeSynchronizedEvent.EVENT.register(ClientRecipeSyncBridge::onRecipesSynchronized);
    }

    private static void onRecipesSynchronized(Minecraft client, SynchronizedRecipes synced) {
        if (client == null || synced == null) {
            return;
        }
        if (client.isSameThread()) {
            applySyncedRecipes(client, synced);
        } else {
            client.execute(() -> applySyncedRecipes(client, synced));
        }
    }

    private static void applySyncedRecipes(Minecraft client, SynchronizedRecipes synced) {
        try {
            RegistryAccess access = client.level != null ? client.level.registryAccess()
                  : (client.player != null ? client.player.level().registryAccess()
                  : (client.getConnection() != null ? client.getConnection().registryAccess() : null));
            if (access == null) {
                LOGGER.warn("Client registry access not ready yet; deferring Mekanism recipe cache update");
                return;
            }
            HolderLookup.Provider lookupProvider = new RegistrySetBuilder()
                  .add(Registries.RECIPE, bootstrap -> {
                      for (RecipeHolder<?> holder : synced.recipes()) {
                          registerHolder(bootstrap, holder);
                      }
                  })
                  .build(access);
            RecipeMap map = RecipeMap.create(lookupProvider.lookupOrThrow(Registries.RECIPE));
            NeoForge.EVENT_BUS.post(new RecipesReceivedEvent(map));
            LOGGER.info("Applied {} synced recipes to Mekanism client recipe cache", map.values().size());
        } catch (Exception e) {
            LOGGER.error("Failed to apply Fabric-synchronized recipes to Mekanism client recipe map", e);
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void registerHolder(net.minecraft.data.worldgen.BootstrapContext<Recipe<?>> bootstrap, RecipeHolder<?> holder) {
        bootstrap.register((net.minecraft.resources.ResourceKey) holder.id(), holder.value());
    }
}
