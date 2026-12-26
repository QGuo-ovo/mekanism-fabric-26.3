package io.github.joelyeen.mekanismfabric.compat.registry.holdersets;

import com.mojang.datafixers.util.Either;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderOwner;
import net.minecraft.core.HolderSet;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;

/** The union of several holder sets. */
public class OrHolderSet<T> implements HolderSet<T> {

    /**
     * Bumped whenever tags may have been rebound (data pack reload, client tag sync, server stop). Cached flattened unions carry
     * the generation they were computed in, so a tag that was rebound in place (vanilla mutates {@code HolderSet.Named} via
     * {@code bind}) is never served stale.
     */
    private static final AtomicLong TAG_GENERATION = new AtomicLong();

    /** Drops every cached flattened union. Called when tags are (re)loaded. */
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
        Cached<T> cached = cache;
        long generation = TAG_GENERATION.get();
        if (cached != null && cached.generation() == generation && sizesMatch(cached.componentSizes())) {
            return cached.holders();
        }
        List<Holder<T>> holders = components.stream().flatMap(HolderSet::stream).distinct().toList();
        try {
            if (isBound()) {
                int[] sizes = new int[components.size()];
                for (int i = 0; i < sizes.length; i++) {
                    sizes[i] = components.get(i).size();
                }
                cache = new Cached<>(holders, generation, sizes);
            } else {
                //Tags are not bound yet; do not cache an incomplete union
                cache = null;
            }
        } catch (IllegalStateException e) {
            //A tag was rebound while we were reading it; just hand out this result uncached
            cache = null;
        }
        return holders;
    }

    private boolean sizesMatch(int[] sizes) {
        if (sizes.length != components.size()) {
            return false;
        }
        for (int i = 0; i < sizes.length; i++) {
            try {
                if (components.get(i).size() != sizes[i]) {
                    return false;
                }
            } catch (IllegalStateException e) {
                //A tag component is unbound again (its size() throws)
                return false;
            }
        }
        return true;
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
        return components.stream().allMatch(HolderSet::isBound);
    }

    @Override
    public Either<TagKey<T>, List<Holder<T>>> unwrap() {
        return Either.right(new ArrayList<>(holders()));
    }

    @Override
    public Optional<Holder<T>> getRandomElement(RandomSource random) {
        List<Holder<T>> holders = holders();
        return holders.isEmpty() ? Optional.empty() : Optional.of(holders.get(random.nextInt(holders.size())));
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
        return components.stream().allMatch(component -> component.canSerializeIn(owner));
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
