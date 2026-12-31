package io.github.joelyeen.mekanismfabric.compat.client;

import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.material.Fluid;
import org.jspecify.annotations.Nullable;

/**
 * Texture and tint registrations produced by the compat {@code RegisterFluidModelsEvent} (and the milk fallback).
 * {@link FluidModelFactory} turns these into vanilla {@link net.minecraft.client.renderer.block.FluidModel} instances that
 * {@code FluidStateModelSetMixin} serves to the renderer. Backed by a lock-free concurrent map so background model baking and
 * render-thread lookups never race.
 */
public final class FluidTextureFallback {

    public record Entry(Identifier still, Identifier flowing, int color) {
        public Entry {
            Objects.requireNonNull(still, "still");
            Objects.requireNonNull(flowing, "flowing");
        }
    }

    private static final ConcurrentMap<Fluid, Entry> ENTRIES = new ConcurrentHashMap<>();

    private FluidTextureFallback() {
    }

    public static void register(Fluid fluid, Entry entry) {
        Objects.requireNonNull(fluid, "fluid");
        Objects.requireNonNull(entry, "entry");
        ENTRIES.put(fluid, entry);
    }

    public static @Nullable Entry get(Fluid fluid) {
        return fluid == null ? null : ENTRIES.get(fluid);
    }
}
