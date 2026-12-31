package io.github.joelyeen.mekanismfabric.compat.registry;

import com.mojang.serialization.Lifecycle;
import io.github.joelyeen.mekanismfabric.compat.bus.EventPriority;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;

/**
 * Builder for custom {@link MappedRegistry} instances registered into the root registry on {@link #create()}.
 * Bake callbacks run after all normal-priority listeners of the registry's {@link RegisterEvent} have populated it.
 */
public class RegistryBuilder<T> {

    private static final Map<ResourceKey<?>, RegistryBuilder<?>> ACTIVE_BUILDERS = new ConcurrentHashMap<>();
    private static boolean bakeHookInstalled;

    private final ResourceKey<? extends Registry<T>> key;
    private boolean sync;
    private ResourceKey<T> defaultKey;
    private Consumer<Registry<T>> onBake;

    public RegistryBuilder(ResourceKey<? extends Registry<T>> key) {
        this.key = key;
    }

    public RegistryBuilder<T> sync(boolean sync) {
        this.sync = sync;
        return this;
    }

    public RegistryBuilder<T> defaultKey(Identifier key) {
        this.defaultKey = ResourceKey.create(this.key, key);
        return this;
    }

    public RegistryBuilder<T> defaultKey(ResourceKey<T> key) {
        this.defaultKey = key;
        return this;
    }

    public RegistryBuilder<T> onBake(Consumer<Registry<T>> onBake) {
        this.onBake = onBake;
        return this;
    }

    public RegistryBuilder<T> maxId(int maxId) {
        return this;
    }

    public RegistryBuilder<T> disableSaving() {
        return this;
    }

    public RegistryBuilder<T> disableRegistrationCheck() {
        return this;
    }

    public RegistryBuilder<T> callback(BiConsumer<Registry<T>, ?> callback) {
        return this;
    }

    public ResourceKey<T> defaultKey() {
        return defaultKey;
    }

    public Consumer<Registry<T>> onBake() {
        return onBake;
    }

    public boolean isSynced() {
        return sync;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public Registry<T> create() {
        ensureBakeHook();
        Registry<T> result = existing();
        if (result == null) {
            MappedRegistry<T> registry = new MappedRegistry<>(key, Lifecycle.stable());
            result = (Registry<T>) Registry.register((Registry) BuiltInRegistries.REGISTRY, key.identifier(), registry);
        }
        ACTIVE_BUILDERS.put(key, this);
        return result;
    }

    @SuppressWarnings("unchecked")
    private Registry<T> existing() {
        return (Registry<T>) BuiltInRegistries.REGISTRY.getValue(key.identifier());
    }

    private static synchronized void ensureBakeHook() {
        if (bakeHookInstalled) {
            return;
        }
        bakeHookInstalled = true;
        CompatBootstrap.MOD_BUS.addListener(EventPriority.LOWEST, RegisterEvent.class, event ->
              runBakeCallback(event.getRegistryKey(), event.getRegistry()));
    }

    static void runBakeCallback(ResourceKey<? extends Registry<?>> registryKey, Registry<?> registry) {
        RegistryBuilder<?> builder = ACTIVE_BUILDERS.remove(registryKey);
        if (builder != null && builder.onBake != null) {
            ((RegistryBuilder) builder).onBake.accept(registry);
        }
    }
}
