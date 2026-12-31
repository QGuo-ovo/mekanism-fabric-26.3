package io.github.joelyeen.mekanismfabric.compat.registry.holdersets;

import com.mojang.datafixers.util.Either;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderOwner;
import net.minecraft.core.HolderSet;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;

/**
 * Union of several holder sets, deduplicated while preserving component order. Flattened results are cached per tag generation
 * and invalidated globally via {@link #invalidateAll()} (tag reload, client sync or server stop) and when component sizes change.
 */
public class OrHolderSet<T> implements HolderSet<T> {

    private static final AtomicLong TAG_GENERATION = new AtomicLong();

    public static void invalidateAll() {
        TAG_GENERATION.incrementAndGet();
    }

    private record Cached<T>(List<Holder<T>> holders, long generation, int[] componentSizes) {
    }

    private final List<? extends HolderSet<T>> components;
    private volatile Cached<T> cache;

    public OrHolderSet(List<? extends HolderSet<T>> components) {
        this.components = List.copyOf(components);
    }

    public List<? extends HolderSet<T>> getComponents() {
        return components;
    }

    private List<Holder<T>> holders() {
        long generation = TAG_GENERATION.get();
        Cached<T> current = cache;
        if (current != null && current.generation() == generation && sizesMatch(current.componentSizes())) {
            return current.holders();
        }
        Set<Holder<T>> unique = new LinkedHashSet<>();
        for (HolderSet<T> component : components) {
            component.stream().forEach(unique::add);
        }
        List<Holder<T>> flattened = List.copyOf(unique);
        try {
            if (isBound()) {
                int[] sizes = new int[components.size()];
                for (int i = 0; i < sizes.length; i++) {
                    sizes[i] = components.get(i).size();
                }
                cache = new Cached<>(flattened, generation, sizes);
            }
        } catch (IllegalStateException e) {
            //A component tag was rebound concurrently; serve this result without caching
        }
        return flattened;
    }

    private boolean sizesMatch(int[] sizes) {
        if (sizes.length != components.size()) {
            return false;
        }
        try {
            for (int i = 0; i < sizes.length; i++) {
                if (components.get(i).size() != sizes[i]) {
                    return false;
                }
            }
            return true;
        } catch (IllegalStateException e) {
            return false;
        }
    }

    @Override
    public Stream<Holder<T>> stream() {
        return holders().stream();
    }

    @Override
    public int size() {
        return holders().size();
    }

    @Override
    public boolean isBound() {
        for (HolderSet<T> component : components) {
            if (!component.isBound()) {
                return false;
            }
        }
        return true;
    }

    @Override
    public Either<TagKey<T>, List<Holder<T>>> unwrap() {
        return Either.right(holders());
    }

    @Override
    public Optional<Holder<T>> getRandomElement(RandomSource random) {
        List<Holder<T>> all = holders();
        return all.isEmpty() ? Optional.empty() : Optional.of(all.get(random.nextInt(all.size())));
    }

    @Override
    public Holder<T> get(int index) {
        return holders().get(index);
    }

    @Override
    public boolean contains(Holder<T> holder) {
        for (HolderSet<T> component : components) {
            if (component.contains(holder)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean canSerializeIn(HolderOwner<T> owner) {
        for (HolderSet<T> component : components) {
            if (!component.canSerializeIn(owner)) {
                return false;
            }
        }
        return true;
    }

    @Override
    public Optional<TagKey<T>> unwrapKey() {
        return Optional.empty();
    }

    @Override
    public Iterator<Holder<T>> iterator() {
        return holders().iterator();
    }
}
