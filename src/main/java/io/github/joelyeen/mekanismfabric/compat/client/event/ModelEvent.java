package io.github.joelyeen.mekanismfabric.compat.client.event;

import io.github.joelyeen.mekanismfabric.compat.bus.Event;
import io.github.joelyeen.mekanismfabric.compat.bus.IModBusEvent;
import io.github.joelyeen.mekanismfabric.compat.client.model.standalone.StandaloneModelKey;
import io.github.joelyeen.mekanismfabric.compat.client.model.standalone.UnbakedStandaloneModel;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/** Model loading and baking events. */
public abstract class ModelEvent extends Event implements IModBusEvent {

    public static class RegisterLoaders extends ModelEvent {

        private final Map<Identifier, Object> loaders = new LinkedHashMap<>();

        public void register(Identifier id, Object loader) {
            loaders.put(id, loader);
        }

        public Map<Identifier, Object> loaders() {
            return loaders;
        }
    }

    public static class RegisterStandalone extends ModelEvent {

        private final Map<StandaloneModelKey<?>, UnbakedStandaloneModel<?>> models = new LinkedHashMap<>();

        public <T> void register(StandaloneModelKey<T> key, UnbakedStandaloneModel<T> model) {
            models.put(key, model);
        }

        public Map<StandaloneModelKey<?>, UnbakedStandaloneModel<?>> models() {
            return models;
        }
    }

    public static class StandaloneModels {

        private final Map<StandaloneModelKey<?>, Object> baked = new LinkedHashMap<>();

        @SuppressWarnings("unchecked")
        @Nullable
        public <T> T get(StandaloneModelKey<T> key) {
            return (T) baked.get(key);
        }

        public <T> void put(StandaloneModelKey<T> key, T value) {
            baked.put(key, value);
        }
    }

    public static class BakingResult {

        private final StandaloneModels standaloneModels = new StandaloneModels();

        public StandaloneModels standaloneModels() {
            return standaloneModels;
        }
    }

    public static class BakingCompleted extends ModelEvent {

        private final BakingResult result = new BakingResult();
        @Nullable
        private final ModelBakery bakery;

        public BakingCompleted() {
            this(null);
        }

        public BakingCompleted(@Nullable ModelBakery bakery) {
            this.bakery = bakery;
        }

        public BakingResult getBakingResult() {
            return result;
        }

        @Nullable
        public ModelBakery getModelBakery() {
            return bakery;
        }
    }

    public static class ModifyBakingResult extends ModelEvent {
    }
}
