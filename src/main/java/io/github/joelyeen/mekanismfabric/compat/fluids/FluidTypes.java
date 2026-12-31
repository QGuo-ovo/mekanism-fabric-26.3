package io.github.joelyeen.mekanismfabric.compat.fluids;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

/**
 * Maps each fluid to its {@link FluidType}. Fluids without an explicitly registered type lazily get a default type
 * named after their registry id.
 */
public final class FluidTypes {

    private static final Map<Fluid, FluidType> TYPES = new ConcurrentHashMap<>();

    private FluidTypes() {
    }

    public static void register(Fluid fluid, FluidType type) {
        TYPES.put(fluid, type);
    }

    public static FluidType of(Fluid fluid) {
        return TYPES.computeIfAbsent(fluid, key -> new FluidType(FluidType.Properties.create()
              .descriptionId(key == Fluids.EMPTY ? "block.minecraft.air" : "block." + BuiltInRegistries.FLUID.getKey(key).toLanguageKey())));
    }
}
