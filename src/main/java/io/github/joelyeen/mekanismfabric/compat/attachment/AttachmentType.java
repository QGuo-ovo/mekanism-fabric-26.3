package io.github.joelyeen.mekanismfabric.compat.attachment;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapCodec;
import io.github.joelyeen.mekanismfabric.compat.network.ServerLifecycleHooks;
import io.github.joelyeen.mekanismfabric.compat.util.ValueIOSerializable;
import java.util.Objects;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import org.jspecify.annotations.Nullable;

/**
 * Thin NeoForge-compatible description of an attachment backed directly by Fabric's native data attachment API.
 * Persistence, initial defaults, copy-on-death and network synchronization are all handled natively by the Fabric
 * {@link net.fabricmc.fabric.api.attachment.v1.AttachmentType} created in {@link #bind(Identifier)}.
 */
public final class AttachmentType<T> {

    @FunctionalInterface
    public interface CopyHandler<T> {

        @Nullable
        T copy(T value, Object holder, Object registries);
    }

    private final Supplier<T> defaultSupplier;
    @Nullable
    private final MapCodec<T> codec;
    @Nullable
    private final Predicate<T> shouldSerialize;
    @Nullable
    private final CopyHandler<T> copyHandler;
    @Nullable
    private final BiPredicate<Object, Object> syncPredicate;
    @Nullable
    private final StreamCodec<? super RegistryFriendlyByteBuf, T> syncCodec;
    private final boolean selfSerializingFlag;
    private final boolean copyOnDeath;

    private volatile net.fabricmc.fabric.api.attachment.v1.AttachmentType<T> fabricType;

    private AttachmentType(Builder<T> b) {
        this.defaultSupplier = b.defaultSupplier;
        this.codec = b.codec;
        this.shouldSerialize = b.shouldSerialize;
        this.copyHandler = b.copyHandler;
        this.syncPredicate = b.syncPredicate;
        this.syncCodec = b.syncCodec;
        this.selfSerializingFlag = b.selfSerializing;
        this.copyOnDeath = b.copyOnDeath;
    }

    public static <T> Builder<T> builder(Supplier<T> defaultSupplier) {
        return new Builder<>(defaultSupplier);
    }

    /** For values that serialize themselves through {@link ValueIOSerializable} instead of a MapCodec. */
    public static <T> Builder<T> serializable(Supplier<T> defaultSupplier) {
        Builder<T> builder = new Builder<>(defaultSupplier);
        builder.selfSerializing = true;
        return builder;
    }

    /**
     * Registers the backing Fabric attachment type once its registry id is known. Called by {@code CompatBootstrap}
     * after attachment registry population, before any world is loaded. Idempotent per instance.
     */
    public synchronized void bind(Identifier id) {
        if (fabricType != null) {
            return;
        }
        AttachmentRegistry.Builder<T> builder = AttachmentRegistry.<T>builder().initializer(defaultSupplier);
        if (codec != null) {
            builder.persistent(codec.codec());
        } else if (selfSerializingFlag) {
            builder.persistent(selfSerializingCodec());
        }
        // Only copy on death when explicitly requested (matches NeoForge copyOnDeath rather than general copyHandler).
        if (copyOnDeath) {
            builder.copyOnDeath();
        }
        if (syncCodec != null) {
            BiPredicate<Object, Object> predicate = syncPredicate;
            builder.syncWith(syncCodec, predicate == null ? AttachmentSyncPredicate.all() : (target, player) -> predicate.test(target, player));
        }
        this.fabricType = builder.buildAndRegister(id);
    }

    /** Codec adapting {@link ValueIOSerializable} to/from a compound tag using registry-aware ValueOutput/ValueInput. */
    private Codec<T> selfSerializingCodec() {
        return new Codec<>() {
            @Override
            public <U> DataResult<Pair<T, U>> decode(DynamicOps<U> ops, U input) {
                return CompoundTag.CODEC.decode(ops, input).flatMap(pair -> {
                    MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
                    if (server == null) {
                        return DataResult.error(() -> "No server available to provide registries for self-serializing attachment");
                    }
                    try {
                        T value = defaultSupplier.get();
                        if (!(value instanceof ValueIOSerializable serializable)) {
                            return DataResult.error(() -> "Self-serializing attachment value is not ValueIOSerializable");
                        }
                        serializable.deserialize(TagValueInput.create(ProblemReporter.DISCARDING, server.registryAccess(), pair.getFirst()));
                        return DataResult.success(Pair.of(value, pair.getSecond()));
                    } catch (RuntimeException e) {
                        return DataResult.error(() -> "Failed to deserialize self-serializing attachment: " + e);
                    }
                });
            }

            @Override
            public <U> DataResult<U> encode(T value, DynamicOps<U> ops, U prefix) {
                MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
                if (server == null) {
                    return DataResult.error(() -> "No server available to provide registries for self-serializing attachment");
                }
                if (!(value instanceof ValueIOSerializable serializable)) {
                    return DataResult.error(() -> "Self-serializing attachment value is not ValueIOSerializable");
                }
                try {
                    TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, server.registryAccess());
                    serializable.serialize(output);
                    return CompoundTag.CODEC.encode(output.buildResult(), ops, prefix);
                } catch (RuntimeException e) {
                    return DataResult.error(() -> "Failed to serialize self-serializing attachment: " + e);
                }
            }
        };
    }

    /** The underlying Fabric attachment type. Throws if {@link #bind} has not run yet. */
    public net.fabricmc.fabric.api.attachment.v1.AttachmentType<T> fabric() {
        net.fabricmc.fabric.api.attachment.v1.AttachmentType<T> bound = fabricType;
        if (bound == null) {
            throw new IllegalStateException("Attachment type used before registration finished");
        }
        return bound;
    }

    public T createDefault() {
        return defaultSupplier.get();
    }

    @Nullable
    public MapCodec<T> codec() {
        return codec;
    }

    public boolean isSelfSerializing() {
        return codec == null && shouldSerialize == null && selfSerializingFlag;
    }

    public boolean shouldSerialize(T value) {
        return shouldSerialize == null || shouldSerialize.test(value);
    }

    @Nullable
    public CopyHandler<T> copyHandler() {
        return copyHandler;
    }

    @Nullable
    public BiPredicate<Object, Object> syncPredicate() {
        return syncPredicate;
    }

    @Nullable
    public StreamCodec<? super RegistryFriendlyByteBuf, T> syncCodec() {
        return syncCodec;
    }

    public static final class Builder<T> {

        private final Supplier<T> defaultSupplier;
        @Nullable
        private MapCodec<T> codec;
        @Nullable
        private Predicate<T> shouldSerialize;
        @Nullable
        private CopyHandler<T> copyHandler;
        @Nullable
        private BiPredicate<Object, Object> syncPredicate;
        @Nullable
        private StreamCodec<? super RegistryFriendlyByteBuf, T> syncCodec;
        private boolean selfSerializing;
        private boolean copyOnDeath;

        private Builder(Supplier<T> defaultSupplier) {
            this.defaultSupplier = Objects.requireNonNull(defaultSupplier, "defaultSupplier");
        }

        public Builder<T> serialize(MapCodec<T> codec) {
            this.codec = codec;
            return this;
        }

        public Builder<T> serialize(MapCodec<T> codec, Predicate<T> shouldSerialize) {
            this.codec = codec;
            this.shouldSerialize = shouldSerialize;
            return this;
        }

        public Builder<T> copyHandler(CopyHandler<T> copyHandler) {
            this.copyHandler = copyHandler;
            return this;
        }

        public Builder<T> copyOnDeath() {
            this.copyHandler = (value, holder, registries) -> value;
            this.copyOnDeath = true;
            return this;
        }

        @SuppressWarnings("unchecked")
        public <H> Builder<T> sync(BiPredicate<H, ?> predicate, StreamCodec<? super RegistryFriendlyByteBuf, T> codec) {
            this.syncPredicate = (BiPredicate<Object, Object>) (BiPredicate<?, ?>) predicate;
            this.syncCodec = codec;
            return this;
        }

        public Builder<T> sync(StreamCodec<? super RegistryFriendlyByteBuf, T> codec) {
            this.syncCodec = codec;
            return this;
        }

        public AttachmentType<T> build() {
            return new AttachmentType<>(this);
        }
    }
}
