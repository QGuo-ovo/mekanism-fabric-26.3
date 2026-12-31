package io.github.joelyeen.mekanismfabric.compat.registry.holdersets;

import com.mojang.datafixers.util.Either;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderOwner;
import net.minecraft.core.HolderSet;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;

/** A holder set containing every entry currently in a registry lookup. */
public class AnyHolderSet<T> implements HolderSet<T> {

    private final HolderLookup.RegistryLookup<T> registry;

    public AnyHolderSet(HolderLookup.RegistryLookup<T> registry) {
        this.registry = registry;
    }

    private List<Holder<T>> holders() {
        return registry.listElements().map(h -> (Holder<T>) h).toList();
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
        return holder != null && holder.unwrapKey().map(key -> key.registryKey().equals(registry.key())).orElse(false);
    }

    @Override
    public boolean canSerializeIn(HolderOwner<T> owner) {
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
