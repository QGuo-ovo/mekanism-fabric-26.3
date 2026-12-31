package io.github.joelyeen.mekanismfabric.compat.registry;

import io.github.joelyeen.mekanismfabric.compat.bus.EventPriority;
import io.github.joelyeen.mekanismfabric.compat.bus.IEventBus;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;

/**
 * Lazy, idempotent deferred registration. Entries are queued locally and committed to their target registry at most
 * once, either when the matching {@link RegisterEvent} fires or via an explicit {@link #commit(Registry)} call.
 */
public class DeferredRegister<T> {

    private final ResourceKey<? extends Registry<T>> registryKey;
    private final String namespace;
    private final Object lock = new Object();
    private final Map<DeferredHolder<T, ? extends T>, Function<Identifier, ? extends T>> entries = new LinkedHashMap<>();
    private boolean listenerRegistered;
    private volatile boolean committed;

    public static <T> DeferredRegister<T> create(ResourceKey<? extends Registry<T>> registryKey, String namespace) {
        return new DeferredRegister<>(registryKey, namespace);
    }

    public static <T> DeferredRegister<T> create(Registry<T> registry, String namespace) {
        return new DeferredRegister<>(registry.key(), namespace);
    }

    public DeferredRegister(ResourceKey<? extends Registry<T>> registryKey, String namespace) {
        this.registryKey = Objects.requireNonNull(registryKey, "registryKey");
        this.namespace = Objects.requireNonNull(namespace, "namespace");
    }

    public <I extends T> DeferredHolder<T, I> register(String name, Function<Identifier, ? extends I> func) {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(func, "func");
        synchronized (lock) {
            if (committed) {
                throw new IllegalStateException("Cannot register new entries to " + registryKey.identifier() + " after it was populated");
            }
            Identifier id = Identifier.fromNamespaceAndPath(namespace, name);
            DeferredHolder<T, I> holder = createHolder(registryKey, id);
            if (entries.putIfAbsent(holder, func) != null) {
                throw new IllegalArgumentException("Duplicate registration " + id);
            }
            return holder;
        }
    }

    public <I extends T> DeferredHolder<T, I> register(String name, Supplier<? extends I> supplier) {
        Objects.requireNonNull(supplier, "supplier");
        return register(name, id -> supplier.get());
    }

    protected <I extends T> DeferredHolder<T, I> createHolder(ResourceKey<? extends Registry<T>> registryKey, Identifier key) {
        return new DeferredHolder<>(ResourceKey.create(registryKey, key));
    }

    public Collection<DeferredHolder<T, ? extends T>> getEntries() {
        synchronized (lock) {
            return List.copyOf(entries.keySet());
        }
    }

    public String getNamespace() {
        return namespace;
    }

    public ResourceKey<? extends Registry<T>> getRegistryKey() {
        return registryKey;
    }

    public void register(IEventBus bus) {
        synchronized (lock) {
            if (listenerRegistered) {
                return;
            }
            listenerRegistered = true;
        }
        bus.addListener(EventPriority.NORMAL, RegisterEvent.class, this::addEntries);
    }

    public void commit() {
        Registry<T> registry = targetRegistry();
        if (registry == null) {
            throw new IllegalStateException("Cannot commit deferred register: registry " + registryKey.identifier() + " does not exist");
        }
        commit(registry);
    }

    public void commit(Registry<T> registry) {
        Objects.requireNonNull(registry, "registry");
        synchronized (lock) {
            if (committed) {
                return;
            }
            List<Map.Entry<DeferredHolder<T, ? extends T>, Function<Identifier, ? extends T>>> toRegister = new ArrayList<>(entries.entrySet());
            for (Map.Entry<DeferredHolder<T, ? extends T>, Function<Identifier, ? extends T>> entry : toRegister) {
                DeferredHolder<T, ? extends T> holder = entry.getKey();
                Identifier id = holder.getId();
                ResourceKey<T> key = ResourceKey.create(registryKey, id);
                T value = Objects.requireNonNull(entry.getValue().apply(id), "Deferred supplier returned null for " + id);
                Holder.Reference<T> reference = Registry.registerForHolder(registry, key, value);
                holder.bindReference(reference);
                holder.bind(value);
            }
            committed = true;
        }
        RegistryBuilder.runBakeCallback(registry.key(), registry);
    }

    @SuppressWarnings("unchecked")
    private void commitUnchecked(Registry<?> registry) {
        commit((Registry<T>) registry);
    }

    @SuppressWarnings("unchecked")
    private Registry<T> targetRegistry() {
        return (Registry<T>) BuiltInRegistries.REGISTRY.getValue(registryKey.identifier());
    }

    private void addEntries(RegisterEvent event) {
        if (!event.getRegistryKey().equals(registryKey)) {
            return;
        }
        commitUnchecked(event.getRegistry());
    }
}
