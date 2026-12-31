package io.github.joelyeen.mekanismfabric.compat.registry;

import com.mojang.datafixers.util.Either;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderOwner;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import org.jspecify.annotations.Nullable;

/**
 * Lazy reference to a registry entry that is registered later. Once the target entry is registered this resolves to the
 * registry's own vanilla {@link Holder.Reference} and delegates every {@link Holder} query to it, so tag membership,
 * components and serialization behave identically to a vanilla reference.
 */
public class DeferredHolder<R, T extends R> implements Supplier<T>, Holder<R> {

    private final ResourceKey<R> key;
    private volatile @Nullable T value;
    private volatile Holder.Reference<R> reference;

    public static <R, T extends R> DeferredHolder<R, T> create(ResourceKey<? extends Registry<R>> registryKey, Identifier id) {
        return new DeferredHolder<>(ResourceKey.create(registryKey, id));
    }

    public static <R, T extends R> DeferredHolder<R, T> create(ResourceKey<R> key) {
        return new DeferredHolder<>(key);
    }

    public DeferredHolder(ResourceKey<R> key) {
        this.key = Objects.requireNonNull(key, "key");
    }

    public ResourceKey<R> getKey() {
        return key;
    }

    public ResourceKey<R> key() {
        return key;
    }

    public Identifier getId() {
        return key.identifier();
    }

    /**
     * {@return the real vanilla reference holder for this entry from its registry}
     */
    @SuppressWarnings("unchecked")
    public Holder.Reference<R> asHolder() {
        Holder.Reference<R> cached = reference;
        if (cached != null && cached.isBound()) {
            return cached;
        }
        Registry<R> registry = registry();
        if (registry == null) {
            throw new IllegalStateException("Registry not found for " + key);
        }
        Optional<Holder.Reference<R>> found = registry.get(key);
        if (found.isPresent()) {
            Holder.Reference<R> ref = found.get();
            reference = ref;
            value = (T) ref.value();
            return ref;
        }
        throw new IllegalStateException("Trying to access unbound holder: " + key + " in registry " + key.registry());
    }

    public Holder<R> holder() {
        return asHolder();
    }

    /**
     * Replaces a deferred holder with the registry's real reference holder so vanilla holders/codecs never see a deferred wrapper.
     */
    @SuppressWarnings("unchecked")
    public static <T> Holder<T> registryHolder(Holder<T> holder) {
        if (holder instanceof DeferredHolder<?, ?> deferred) {
            return (Holder<T>) deferred.asHolder();
        }
        return holder;
    }

    @Override
    @SuppressWarnings("unchecked")
    public T get() {
        T current = value;
        if (current != null) {
            return current;
        }
        Holder.Reference<R> ref = asHolder();
        T resolved = (T) ref.value();
        value = resolved;
        return resolved;
    }

    @Override
    public T value() {
        return get();
    }

    @Override
    public boolean isBound() {
        Holder.Reference<R> ref = reference;
        if (ref != null && ref.isBound()) {
            return true;
        }
        Registry<R> registry = registry();
        return registry != null && registry.get(key).isPresent();
    }

    @Override
    public boolean is(Identifier id) {
        return key.identifier().equals(id);
    }

    @Override
    public boolean is(ResourceKey<R> other) {
        return key.equals(other);
    }

    @Override
    public boolean is(Predicate<ResourceKey<R>> predicate) {
        return predicate.test(key);
    }

    @Override
    public boolean is(TagKey<R> tag) {
        return isBound() && asHolder().is(tag);
    }

    @Override
    public boolean is(Holder<R> other) {
        return other.is(key);
    }

    @Override
    public Stream<TagKey<R>> tags() {
        return isBound() ? asHolder().tags() : Stream.empty();
    }

    @Override
    public boolean areComponentsBound() {
        return isBound() && asHolder().areComponentsBound();
    }

    @Override
    public DataComponentMap components() {
        return asHolder().components();
    }

    @Override
    public Either<ResourceKey<R>, R> unwrap() {
        return isBound() ? asHolder().unwrap() : Either.left(key);
    }

    @Override
    public Optional<ResourceKey<R>> unwrapKey() {
        return Optional.of(key);
    }

    @Override
    public Kind kind() {
        return isBound() ? asHolder().kind() : Kind.REFERENCE;
    }

    @Override
    public boolean canSerializeIn(HolderOwner<R> owner) {
        return isBound() && asHolder().canSerializeIn(owner);
    }

    @SuppressWarnings("unchecked")
    void bind(R registered) {
        this.value = (T) registered;
        Registry<R> registry = registry();
        if (registry != null) {
            registry.get(key).ifPresent(ref -> this.reference = ref);
        }
    }

    @SuppressWarnings("unchecked")
    void bindReference(Holder.Reference<R> holderReference) {
        this.reference = holderReference;
        if (holderReference.isBound()) {
            this.value = (T) holderReference.value();
        }
    }

    @SuppressWarnings("unchecked")
    private Registry<R> registry() {
        return (Registry<R>) BuiltInRegistries.REGISTRY.getValue(key.registry());
    }

    @Override
    public boolean equals(Object obj) {
        return this == obj || (obj instanceof DeferredHolder<?, ?> other && key.equals(other.key));
    }

    @Override
    public int hashCode() {
        return key.hashCode();
    }

    @Override
    public String toString() {
        return "DeferredHolder{" + key + "}";
    }
}
