package io.github.joelyeen.mekanismfabric.compat.registry;

import com.mojang.serialization.Codec;
import io.github.joelyeen.mekanismfabric.compat.bus.Event;
import java.util.Objects;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.event.registry.DynamicRegistries;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;

/**
 * Registers datapack (dynamic) registries with Fabric's {@link DynamicRegistries} so vanilla's datapack loader and network sync handle them.
 */
public class NewDatapackRegistryEvent extends Event {

    @Deprecated
    public record Entry<T>(ResourceKey<? extends Registry<T>> key, Codec<T> codec, Codec<T> networkCodec) {
    }

    public <T> void worldRegistry(ResourceKey<? extends Registry<T>> key, Codec<T> codec, Codec<T> networkCodec) {
        DynamicRegistries.registerSynced(key, codec, networkCodec);
    }

    public static final class WorldRegistryBuilder<T> {
        private ResourceKey<? extends Registry<T>> key;
        private Codec<T> codec;
        private Codec<T> networkCodec;
        private Consumer<RegistryBuilder<T>> configurator = builder -> {
        };

        public WorldRegistryBuilder<T> key(ResourceKey<? extends Registry<T>> key) {
            this.key = key;
            return this;
        }

        public WorldRegistryBuilder<T> codec(Codec<T> codec) {
            this.codec = codec;
            return this;
        }

        public WorldRegistryBuilder<T> networkCodec(Codec<T> networkCodec) {
            this.networkCodec = networkCodec;
            return this;
        }

        public WorldRegistryBuilder<T> configurator(Consumer<RegistryBuilder<T>> configurator) {
            this.configurator = configurator;
            return this;
        }
    }

    public <T> void worldRegistry(Consumer<WorldRegistryBuilder<T>> consumer) {
        WorldRegistryBuilder<T> builder = new WorldRegistryBuilder<>();
        consumer.accept(builder);
        Objects.requireNonNull(builder.key, "Datapack registry key is required");
        Objects.requireNonNull(builder.codec, "Datapack registry codec is required");
        RegistryBuilder<T> options = new RegistryBuilder<>(builder.key);
        builder.configurator.accept(options);
        DatapackRegistryOptions.record(builder.key, options);
        if (builder.networkCodec == null) {
            dataPackRegistry(builder.key, builder.codec);
        } else {
            worldRegistry(builder.key, builder.codec, builder.networkCodec);
        }
    }

    public <T> void dataPackRegistry(ResourceKey<? extends Registry<T>> key, Codec<T> codec) {
        DynamicRegistries.register(key, codec);
    }

    public <T> void dataPackRegistry(ResourceKey<? extends Registry<T>> key, Codec<T> codec, Codec<T> networkCodec) {
        DynamicRegistries.registerSynced(key, codec, networkCodec);
    }
}
