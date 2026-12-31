package io.github.joelyeen.mekanismfabric.compat.data;

import io.github.joelyeen.mekanismfabric.compat.bus.Event;
import io.github.joelyeen.mekanismfabric.compat.bus.IModBusEvent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.core.Registry;
import net.minecraft.data.worldgen.BootstrapContext;
import net.minecraft.resources.ResourceKey;

/** Mod-bus event collecting datapack registry bootstrap functions per registry key. */
public class GatherDataRegistryEntriesEvent extends Event implements IModBusEvent {

    private final Map<ResourceKey<? extends Registry<?>>, List<Consumer<BootstrapContext<?>>>> bootstraps = new LinkedHashMap<>();

    public <T> GatherDataRegistryEntriesEvent add(ResourceKey<? extends Registry<T>> key, Consumer<BootstrapContext<T>> bootstrap) {
        Consumer<BootstrapContext<?>> erased = context -> bootstrap.accept(castContext(context));
        bootstraps.computeIfAbsent(key, ignored -> new ArrayList<>()).add(erased);
        return this;
    }

    @SuppressWarnings("unchecked")
    private static <T> BootstrapContext<T> castContext(BootstrapContext<?> context) {
        return (BootstrapContext<T>) context;
    }

    /** {@return an immutable view of all registered bootstrap functions grouped by registry key} */
    public Map<ResourceKey<? extends Registry<?>>, List<Consumer<BootstrapContext<?>>>> getBootstraps() {
        Map<ResourceKey<? extends Registry<?>>, List<Consumer<BootstrapContext<?>>>> copy = new LinkedHashMap<>();
        bootstraps.forEach((key, list) -> copy.put(key, List.copyOf(list)));
        return Collections.unmodifiableMap(copy);
    }
}
