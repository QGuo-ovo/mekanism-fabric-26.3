package mekanism.client.recipe_viewer.jei;

import io.github.joelyeen.mekanismfabric.compat.network.RecipeSync;
import java.util.Collection;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.client.recipe.v1.sync.ClientRecipeSynchronizedEvent;
import net.fabricmc.fabric.api.recipe.v1.sync.SynchronizedRecipes;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeMap;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

/**
 * Client-only bridge from {@link RecipeSync} to Fabric API's recipe synchronization event and JEI's recipe refresh lifecycle.
 * Keeping this out of {@code RecipeSync} ensures dedicated servers never load client-only or JEI classes.
 */
public final class RecipeSyncNotifier {

    private static final AtomicBoolean REGISTERED = new AtomicBoolean();

    private RecipeSyncNotifier() {
    }

    /** Idempotently installs the notification callback; call only from client-side code. */
    public static void register() {
        if (REGISTERED.compareAndSet(false, true)) {
            RecipeSync.setClientRecipesNotifier(RecipeSyncNotifier::onRecipesReceived);
        }
    }

    private static void onRecipesReceived(RecipeMap map) {
        SynchronizedRecipes synced = new SynchronizedRecipes() {
            @Override
            public <I extends RecipeInput, T extends Recipe<I>> Stream<RecipeHolder<T>> getAllMatches(RecipeType<T> type, I input, Level level) {
                return map.getRecipesFor(type, input, level);
            }

            @Override
            public <I extends RecipeInput, T extends Recipe<I>> Collection<RecipeHolder<T>> getAllOfType(RecipeType<T> type) {
                return map.byType(type);
            }

            @Override
            public <I extends RecipeInput, T extends Recipe<I>> Optional<RecipeHolder<T>> getFirstMatch(RecipeType<T> type, I input, Level level) {
                return map.getRecipesFor(type, input, level).findFirst();
            }

            @Override
            public RecipeHolder<?> get(ResourceKey<Recipe<?>> key) {
                return map.byKey(key);
            }

            @Override
            public Collection<RecipeHolder<?>> recipes() {
                return map.values();
            }
        };
        ClientRecipeSynchronizedEvent.EVENT.invoker().onRecipesSynchronized(Minecraft.getInstance(), synced);
        if (FabricLoader.getInstance().isModLoaded("jei")) {
            JeiRefresh.run();
        }
    }

    /** Isolated so that {@code mezz.jei.*} is only loaded when JEI is present. */
    private static final class JeiRefresh {

        static void run() {
            mezz.jei.fabric.events.JeiLifecycleEvents.AFTER_RECIPES_UPDATED.invoker().run();
        }
    }
}
