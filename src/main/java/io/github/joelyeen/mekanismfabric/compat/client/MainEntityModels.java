package io.github.joelyeen.mekanismfabric.compat.client;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import net.minecraft.client.model.Model;

/** Tracks entity renderers' primary models so part-visibility overrides never affect armor models. */
public final class MainEntityModels {

    private static final Set<Model<?>> MODELS = Collections.synchronizedSet(Collections.newSetFromMap(new IdentityHashMap<>()));

    private MainEntityModels() {
    }

    public static void register(Model<?> model) {
        if (model != null) {
            MODELS.add(model);
        }
    }

    public static boolean isMain(Model<?> model) {
        return model != null && MODELS.contains(model);
    }
}
