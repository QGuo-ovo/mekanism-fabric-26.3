package io.github.joelyeen.mekanismfabric.compat.crafting;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.joelyeen.mekanismfabric.compat.fluids.FluidStack;
import java.util.List;
import java.util.Objects;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.codec.HolderSetCodec;
import net.minecraft.world.level.material.Fluid;

/** Matches any fluid in a holder set (direct list or tag). */
public final class SimpleFluidIngredient extends FluidIngredient {

    public static final Codec<SimpleFluidIngredient> CODEC = RecordCodecBuilder.create(instance -> instance.group(
          HolderSetCodec.create(Registries.FLUID, BuiltInRegistries.FLUID.holderByNameCodec(), false)
                .fieldOf("fluids").forGetter(SimpleFluidIngredient::fluidSet)
    ).apply(instance, SimpleFluidIngredient::new));

    private final HolderSet<Fluid> fluidSet;

    public SimpleFluidIngredient(HolderSet<Fluid> fluidSet) {
        this.fluidSet = Objects.requireNonNull(fluidSet, "fluidSet");
    }

    public HolderSet<Fluid> fluidSet() {
        return fluidSet;
    }

    @Override
    public boolean test(FluidStack stack) {
        return stack != null && !stack.isEmpty() && fluidSet.contains(stack.typeHolder());
    }

    @Override
    public List<Holder<Fluid>> fluids() {
        return fluidSet.stream().toList();
    }

    @Override
    public boolean isSimple() {
        return true;
    }

    @Override
    public boolean equals(Object o) {
        return this == o || o instanceof SimpleFluidIngredient other && fluidSet.equals(other.fluidSet);
    }

    @Override
    public int hashCode() {
        return fluidSet.hashCode();
    }

    @Override
    public String toString() {
        return "SimpleFluidIngredient[" + fluidSet + "]";
    }
}
