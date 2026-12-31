package io.github.joelyeen.mekanismfabric.compat.crafting;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import io.github.joelyeen.mekanismfabric.compat.fluids.FluidStack;
import io.github.joelyeen.mekanismfabric.compat.fluids.FluidStackTemplate;
import io.github.joelyeen.mekanismfabric.compat.fluids.display.FluidStackSlotDisplay;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.codec.HolderSetCodec;
import net.minecraft.world.item.crafting.display.SlotDisplay;
import net.minecraft.world.level.material.Fluid;

/** Predicate over {@link FluidStack}s matching by fluid holder set and optional components. */
public abstract class FluidIngredient {

    private static final Codec<HolderSet<Fluid>> FLUID_SET_CODEC = HolderSetCodec.create(
          Registries.FLUID, BuiltInRegistries.FLUID.holderByNameCodec(), false);

    public static final Codec<FluidIngredient> CODEC = new Codec<>() {
        @Override
        public <T> DataResult<Pair<FluidIngredient, T>> decode(DynamicOps<T> ops, T input) {
            // DataComponentFluidIngredient must be tried before SimpleFluidIngredient, whose MapCodec only requires "fluids"
            // and would otherwise swallow the map while ignoring its "components" field.
            DataResult<Pair<FluidIngredient, T>> componentResult = DataComponentFluidIngredient.CODEC.decode(ops, input)
                  .map(pair -> pair.mapFirst(first -> (FluidIngredient) first));
            if (componentResult.result().isPresent()) {
                return componentResult;
            }
            DataResult<Pair<FluidIngredient, T>> simpleResult = SimpleFluidIngredient.CODEC.decode(ops, input)
                  .map(pair -> pair.mapFirst(first -> (FluidIngredient) first));
            if (simpleResult.result().isPresent()) {
                return simpleResult;
            }
            DataResult<Pair<FluidIngredient, T>> holderSetResult = FLUID_SET_CODEC.decode(ops, input)
                  .map(pair -> pair.mapFirst(set -> (FluidIngredient) new SimpleFluidIngredient(set)));
            if (holderSetResult.result().isPresent()) {
                return holderSetResult;
            }
            return CompoundFluidIngredient.CODEC.decode(ops, input)
                  .map(pair -> pair.mapFirst(first -> (FluidIngredient) first));
        }

        @Override
        public <T> DataResult<T> encode(FluidIngredient input, DynamicOps<T> ops, T prefix) {
            if (input instanceof SimpleFluidIngredient simple) {
                return FLUID_SET_CODEC.encode(simple.fluidSet(), ops, prefix);
            }
            if (input instanceof DataComponentFluidIngredient componentIngredient) {
                return DataComponentFluidIngredient.CODEC.encode(componentIngredient, ops, prefix);
            }
            if (input instanceof CompoundFluidIngredient compound) {
                return CompoundFluidIngredient.CODEC.encode(compound, ops, prefix);
            }
            return DataResult.error(() -> "Unknown FluidIngredient type: " + input.getClass().getName());
        }
    };

    public FluidIngredient() {
    }

    public static FluidIngredient of(HolderSet<Fluid> fluids) {
        return new SimpleFluidIngredient(fluids);
    }

    public static FluidIngredient of(Fluid... fluids) {
        return new SimpleFluidIngredient(HolderSet.direct(Fluid::builtInRegistryHolder, fluids));
    }

    public static FluidIngredient empty() {
        return new SimpleFluidIngredient(HolderSet.empty());
    }

    public abstract boolean test(FluidStack stack);

    /** {@return candidate fluids for display/preview, ignoring component predicates} */
    public abstract List<Holder<Fluid>> fluids();

    public abstract boolean isSimple();

    public SlotDisplay display() {
        return new SlotDisplay.Composite(fluids().stream()
              .<SlotDisplay>map(holder -> new FluidStackSlotDisplay(new FluidStackTemplate(holder, 1, DataComponentPatch.EMPTY)))
              .toList());
    }

    public boolean isEmpty() {
        return fluids().isEmpty();
    }
}
