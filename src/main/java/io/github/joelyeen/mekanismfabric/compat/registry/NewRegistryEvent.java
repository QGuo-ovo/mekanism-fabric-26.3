package io.github.joelyeen.mekanismfabric.compat.registry;

import io.github.joelyeen.mekanismfabric.compat.bus.Event;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;

/** Allows mods to register new custom registries into the root registry. */
public class NewRegistryEvent extends Event {

    @SuppressWarnings({"unchecked", "rawtypes"})
    public <T> Registry<T> register(Registry<T> registry) {
        Registry<T> existing = (Registry<T>) BuiltInRegistries.REGISTRY.getValue(registry.key().identifier());
        if (existing != null) {
            return existing;
        }
        return (Registry<T>) Registry.register((Registry) BuiltInRegistries.REGISTRY, registry.key().identifier(), registry);
    }
}
