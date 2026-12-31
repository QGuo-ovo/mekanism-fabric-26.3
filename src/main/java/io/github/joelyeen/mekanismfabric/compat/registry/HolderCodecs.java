package io.github.joelyeen.mekanismfabric.compat.registry;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;

/**
 * Holder codecs that always encode real vanilla reference holders (including holders resolved from deferred wrappers).
 */
public final class HolderCodecs {

    private HolderCodecs() {
    }

    public static <T> Holder<T> normalize(Registry<T> registry, Holder<T> holder) {
        if (holder instanceof Holder.Reference<T> || holder == null) {
            return holder;
        }
        if (holder instanceof DeferredHolder<?, ?>) {
            return DeferredHolder.registryHolder(holder);
        }
        return holder.unwrapKey()
              .flatMap(registry::get)
              .<Holder<T>>map(ref -> ref)
              .orElse(holder);
    }

    public static <T> Codec<Holder<T>> byName(Registry<T> registry) {
        Codec<Holder<T>> base = registry.holderByNameCodec();
        return new Codec<>() {
            @Override
            public <O> DataResult<Pair<Holder<T>, O>> decode(DynamicOps<O> ops, O input) {
                return base.decode(ops, input).map(pair -> pair.mapFirst(h -> normalize(registry, h)));
            }

            @Override
            public <O> DataResult<O> encode(Holder<T> input, DynamicOps<O> ops, O prefix) {
                return base.encode(normalize(registry, input), ops, prefix);
            }

            @Override
            public String toString() {
                return "HolderByName[" + registry.key().identifier() + "]";
            }
        };
    }
}
