package io.github.joelyeen.mekanismfabric.compat.datamaps;

import com.mojang.datafixers.util.Either;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;

/** Merges two data map values sourced from an entry or tag. */
@FunctionalInterface
public interface DataMapValueMerger<R, T> {

    T merge(Registry<R> registry, Either<TagKey<R>, ResourceKey<R>> first, T firstValue, Either<TagKey<R>, ResourceKey<R>> second, T secondValue);
}
