package io.github.joelyeen.mekanismfabric.compat.client.model.standalone;

import io.github.joelyeen.mekanismfabric.compat.client.event.ModelEvent;
import io.github.joelyeen.mekanismfabric.compat.client.model.obj.ObjArmorModels;
import io.github.joelyeen.mekanismfabric.compat.registry.CompatBootstrap;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.model.loading.v1.ExtraModelKey;
import net.fabricmc.fabric.api.client.model.loading.v1.FabricModelManager;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.UnbakedExtraModel;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.client.resources.model.ResolvableModel;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Bridges standalone model registration and baked model delivery to Fabric's typed extra-model API
 * ({@link ModelLoadingPlugin}, {@link UnbakedExtraModel}, {@link FabricModelManager}), with no reflection or dynamic proxies.
 */
public final class StandaloneModelLoader {

    private static final Logger LOGGER = LoggerFactory.getLogger("mekanism/StandaloneModelLoader");

    private static final Map<StandaloneModelKey<?>, ExtraModelKey<?>> EXTRA_KEYS = new IdentityHashMap<>();
    private static volatile List<StandaloneModelKey<?>> registered = List.of();
    private static volatile @Nullable ModelBakery lastBakery;
    private static boolean initialized;

    private StandaloneModelLoader() {
    }

    /** Registers the Fabric model loading plugin; must run before the first model reload. */
    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        ModelLoadingPlugin.register(StandaloneModelLoader::onInitializeModelLoader);
        LOGGER.info("Registered Mekanism standalone model loading plugin");
    }

    private static void onInitializeModelLoader(ModelLoadingPlugin.Context context) {
        ObjArmorModels.clearBlock();
        ModelEvent.RegisterStandalone event = new ModelEvent.RegisterStandalone();
        CompatBootstrap.MOD_BUS.post(event);
        List<StandaloneModelKey<?>> keys = new ArrayList<>();
        for (Map.Entry<StandaloneModelKey<?>, UnbakedStandaloneModel<?>> entry : event.models().entrySet()) {
            StandaloneModelKey<?> key = entry.getKey();
            ExtraModelKey<?> extra;
            synchronized (EXTRA_KEYS) {
                extra = EXTRA_KEYS.computeIfAbsent(key, k -> ExtraModelKey.create(k::toString));
            }
            registerTypedModel(context, extra, key, entry.getValue());
            keys.add(key);
        }
        registered = List.copyOf(keys);
        LOGGER.info("Registered {} standalone models with Fabric", keys.size());
    }

    private static <T> UnbakedExtraModel<T> wrap(StandaloneModelKey<T> key, UnbakedStandaloneModel<T> model) {
        return new UnbakedExtraModel<>() {
            @Override
            public void resolveDependencies(ResolvableModel.Resolver resolver) {
                model.resolveDependencies(resolver);
            }

            @Override
            public T bake(ModelBaker baker) {
                return model.bake(baker, key.name());
            }

            @Override
            public String toString() {
                return "UnbakedStandalone[" + key + "]";
            }
        };
    }

    @SuppressWarnings("unchecked")
    private static <T> void registerTypedModel(ModelLoadingPlugin.Context context, ExtraModelKey<T> extra,
          StandaloneModelKey<?> key, UnbakedStandaloneModel<?> model) {
        //StandaloneModelKey and its UnbakedStandaloneModel are paired under one type parameter in RegisterStandalone;
        //Java's wildcard capture cannot express that map invariant directly, so narrow once here.
        context.addModel(extra, wrap((StandaloneModelKey<T>) key, (UnbakedStandaloneModel<T>) model));
    }

    /** Called by the ModelBakery constructor mixin so {@link ModelEvent.BakingCompleted#getModelBakery()} works. */
    public static void captureBakery(ModelBakery bakery) {
        lastBakery = bakery;
    }

    /** Called at the end of ModelManager.apply: collects Fabric's extra models and posts {@link ModelEvent.BakingCompleted}. */
    public static void afterBake(ModelManager manager) {
        ModelEvent.BakingCompleted event = new ModelEvent.BakingCompleted(lastBakery);
        lastBakery = null;
        int found = 0;
        List<StandaloneModelKey<?>> keys = registered;
        if (manager instanceof FabricModelManager fabricManager) {
            for (StandaloneModelKey<?> key : keys) {
                ExtraModelKey<?> extra;
                synchronized (EXTRA_KEYS) {
                    extra = EXTRA_KEYS.get(key);
                }
                Object baked = extra == null ? null : getExtra(fabricManager, extra);
                if (baked != null) {
                    put(event, key, baked);
                    found++;
                }
            }
        } else {
            LOGGER.warn("ModelManager is not a FabricModelManager; {} standalone models unavailable", keys.size());
        }
        CompatBootstrap.MOD_BUS.post(event);
        if (found < keys.size()) {
            LOGGER.warn("Standalone models available after bake: {}/{}", found, keys.size());
        }
    }

    private static <T> T getExtra(FabricModelManager manager, ExtraModelKey<T> key) {
        return manager.getModel(key);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void put(ModelEvent.BakingCompleted event, StandaloneModelKey key, Object baked) {
        event.getBakingResult().standaloneModels().put(key, baked);
    }
}
