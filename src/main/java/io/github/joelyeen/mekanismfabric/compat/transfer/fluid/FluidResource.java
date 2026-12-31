package io.github.joelyeen.mekanismfabric.compat.transfer.fluid;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.joelyeen.mekanismfabric.compat.fluids.FluidStack;
import io.github.joelyeen.mekanismfabric.compat.fluids.FluidStackTemplate;
import io.github.joelyeen.mekanismfabric.compat.fluids.FluidType;
import io.github.joelyeen.mekanismfabric.compat.fluids.FluidTypes;
import io.github.joelyeen.mekanismfabric.compat.registry.HolderCodecs;
import io.github.joelyeen.mekanismfabric.compat.transfer.resource.RegisteredResource;
import java.util.Objects;
import java.util.function.Supplier;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

/** Immutable fluid type and data component patch (without an amount). Fluid patches represent all components. */
public final class FluidResource implements RegisteredResource<Fluid>, DataComponentGetter {

    public static final FluidResource EMPTY = new FluidResource(Fluids.EMPTY.builtInRegistryHolder(), DataComponentPatch.EMPTY);

    private static final Codec<FluidResource> RAW_CODEC = RecordCodecBuilder.create(instance -> instance.group(
          HolderCodecs.byName(BuiltInRegistries.FLUID).fieldOf("id").forGetter(FluidResource::typeHolder),
          DataComponentPatch.CODEC.optionalFieldOf("components", DataComponentPatch.EMPTY).forGetter(FluidResource::getComponentsPatch)
    ).apply(instance, FluidResource::of));

    public static final Codec<FluidResource> OPTIONAL_CODEC = RAW_CODEC;
    public static final Codec<FluidResource> CODEC = RAW_CODEC.validate(
          resource -> resource.isEmpty() ? DataResult.error(() -> "Fluid must not be empty") : DataResult.success(resource));

    public static final StreamCodec<RegistryFriendlyByteBuf, FluidResource> STREAM_CODEC = StreamCodec.composite(
          ByteBufCodecs.holderRegistry(Registries.FLUID), FluidResource::typeHolder,
          DataComponentPatch.STREAM_CODEC, FluidResource::getComponentsPatch,
          FluidResource::of);

    public static FluidResource of(FluidStack stack) {
        return of(stack.typeHolder(), stack.getComponentsPatch());
    }

    public static FluidResource of(FluidStackTemplate template) {
        return of(template.typeHolder(), template.getComponentsPatch());
    }

    public static FluidResource of(Fluid fluid) {
        return of(fluid, DataComponentPatch.EMPTY);
    }

    public static FluidResource of(Fluid fluid, DataComponentPatch patch) {
        return fluid == Fluids.EMPTY ? EMPTY : new FluidResource(fluid.builtInRegistryHolder(), patch);
    }

    public static FluidResource of(Holder<Fluid> fluid) {
        return of(fluid, DataComponentPatch.EMPTY);
    }

    public static FluidResource of(Holder<Fluid> fluid, DataComponentPatch patch) {
        Objects.requireNonNull(fluid, "fluid");
        return fluid.value() == Fluids.EMPTY ? EMPTY : new FluidResource(fluid, patch);
    }

    private final Holder<Fluid> fluid;
    private final DataComponentPatch patch;
    private final int hashCode;

    private FluidResource(Holder<Fluid> fluid, DataComponentPatch patch) {
        this.fluid = Objects.requireNonNull(fluid, "fluid");
        this.patch = patch == null ? DataComponentPatch.EMPTY : patch;
        this.hashCode = 31 * System.identityHashCode(this.fluid.value()) + this.patch.hashCode();
    }

    @Override
    public boolean isEmpty() {
        return fluid.value() == Fluids.EMPTY;
    }

    @Override
    public Holder<Fluid> typeHolder() {
        return fluid;
    }

    public Fluid getFluid() {
        return fluid.value();
    }

    public DataComponentPatch getComponentsPatch() {
        return patch;
    }

    @Override
    public <T> T get(DataComponentType<? extends T> type) {
        return isEmpty() ? null : patch.get(DataComponentMap.EMPTY, type);
    }

    public <T> T get(Supplier<? extends DataComponentType<? extends T>> type) {
        return get(type.get());
    }

    public FluidType getFluidType() {
        return FluidTypes.of(getFluid());
    }

    public FluidStack toStack(int amount) {
        return amount <= 0 || isEmpty() ? FluidStack.EMPTY : new FluidStack(fluid, amount, patch);
    }

    public Component getHoverName() {
        return getFluidType().getDescription(toStack(1));
    }

    public boolean matches(FluidStack stack) {
        return !stack.isEmpty() && stack.getFluid() == getFluid() && stack.getComponentsPatch().equals(patch);
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        return obj instanceof FluidResource other && fluid.value() == other.fluid.value() && patch.equals(other.patch);
    }

    @Override
    public int hashCode() {
        return hashCode;
    }

    @Override
    public String toString() {
        return isEmpty() ? "FluidResource{empty}" : "FluidResource{" + fluid.getRegisteredName() + (patch.isEmpty() ? "" : " " + patch) + "}";
    }
}
