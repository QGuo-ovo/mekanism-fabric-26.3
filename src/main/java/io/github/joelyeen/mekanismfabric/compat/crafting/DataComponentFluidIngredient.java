package io.github.joelyeen.mekanismfabric.compat.crafting;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.joelyeen.mekanismfabric.compat.fluids.FluidStack;
import java.util.List;
import java.util.Objects;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.component.DataComponentExactPredicate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.codec.HolderSetCodec;
import net.minecraft.world.level.material.Fluid;

/** Fluid ingredient matching a holder set together with a data component predicate. */
public final class DataComponentFluidIngredient extends FluidIngredient {

    public static final Codec<DataComponentFluidIngredient> CODEC = RecordCodecBuilder.create(instance -> instance.group(
          HolderSetCodec.create(Registries.FLUID, BuiltInRegistries.FLUID.holderByNameCodec(), false)
                .fieldOf("fluids").forGetter(DataComponentFluidIngredient::fluidSet),
          DataComponentExactPredicate.CODEC.fieldOf("components").forGetter(DataComponentFluidIngredient::components),
          Codec.BOOL.optionalFieldOf("strict", false).forGetter(DataComponentFluidIngredient::isStrict)
    ).apply(instance, DataComponentFluidIngredient::new));

    private final HolderSet<Fluid> fluidSet;
    private final DataComponentExactPredicate components;
    private final boolean strict;

    public DataComponentFluidIngredient(HolderSet<Fluid> fluidSet, DataComponentExactPredicate components, boolean strict) {
        this.fluidSet = Objects.requireNonNull(fluidSet, "fluidSet");
        this.components = Objects.requireNonNull(components, "components");
        this.strict = strict;
    }

    @SafeVarargs
    public static DataComponentFluidIngredient of(boolean strict, DataComponentExactPredicate components, Holder<Fluid>... fluids) {
        return new DataComponentFluidIngredient(HolderSet.direct(fluids), components, strict);
    }

    public HolderSet<Fluid> fluidSet() {
        return fluidSet;
    }

    public DataComponentExactPredicate components() {
        return components;
    }

    public boolean isStrict() {
        return strict;
    }

    @Override
    public boolean test(FluidStack stack) {
        if (stack == null || stack.isEmpty() || !fluidSet.contains(stack.typeHolder())) {
            return false;
        }
        if (!components.test(stack)) {
            return false;
        }
        if (strict) {
            java.util.Set<net.minecraft.core.component.DataComponentType<?>> expectedKeys =
                  components.asPatch().split().added().keySet();
            for (net.minecraft.core.component.DataComponentType<?> key : stack.getComponentsPatch().split().added().keySet()) {
                if (!expectedKeys.contains(key)) {
                    return false;
                }
            }
        }
        return true;
    }

    @Override
    public List<Holder<Fluid>> fluids() {
        return fluidSet.stream().toList();
    }

    @Override
    public boolean isSimple() {
        return false;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof DataComponentFluidIngredient other)) {
            return false;
        }
        return strict == other.strict && fluidSet.equals(other.fluidSet) && components.equals(other.components);
    }

    @Override
    public int hashCode() {
        return Objects.hash(fluidSet, components, strict);
    }
}
