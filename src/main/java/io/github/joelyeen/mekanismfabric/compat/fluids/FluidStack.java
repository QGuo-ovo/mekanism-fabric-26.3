package io.github.joelyeen.mekanismfabric.compat.fluids;

import io.github.joelyeen.mekanismfabric.compat.transfer.fluid.FluidResource;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentHolder;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.PatchedDataComponentMap;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.tags.TagKey;

/**
 * A fluid with a mutable amount in millibuckets (mB) and immutable data component patch. Any stack with non-positive amount
 * or the empty fluid is considered empty, and all empty stacks are equal.
 */
public final class FluidStack implements FluidInstance, DataComponentHolder {

    public static final FluidStack EMPTY = new FluidStack(Fluids.EMPTY.builtInRegistryHolder(), 0, DataComponentPatch.EMPTY);

    private final Holder<Fluid> holder;
    private final DataComponentPatch patch;
    private int amount;

    public FluidStack(Fluid fluid, int amount) {
        this(fluid.builtInRegistryHolder(), amount, DataComponentPatch.EMPTY);
    }

    public FluidStack(Holder<Fluid> holder, int amount) {
        this(holder, amount, DataComponentPatch.EMPTY);
    }

    public FluidStack(Holder<Fluid> holder, int amount, DataComponentPatch patch) {
        this.holder = Objects.requireNonNull(holder, "holder");
        this.patch = patch == null ? DataComponentPatch.EMPTY : patch;
        this.amount = amount;
    }

    public FluidStack(FluidResource resource, int amount) {
        this(resource.typeHolder(), amount, resource.getComponentsPatch());
    }

    public static boolean matches(FluidStack first, FluidStack second) {
        if (first == second) {
            return true;
        }
        if (first.isEmpty() || second.isEmpty()) {
            return first.isEmpty() && second.isEmpty();
        }
        return first.amount == second.amount && isSameFluidSameComponents(first, second);
    }

    public static boolean isSameFluid(FluidStack first, FluidStack second) {
        return first.getFluid() == second.getFluid();
    }

    public static boolean isSameFluidSameComponents(FluidStack first, FluidStack second) {
        if (first.isEmpty() || second.isEmpty()) {
            return first.isEmpty() && second.isEmpty();
        }
        return first.getFluid() == second.getFluid() && first.patch.equals(second.patch);
    }

    public static int hashFluidAndComponents(FluidStack stack) {
        if (stack.isEmpty()) {
            return 0;
        }
        return 31 * System.identityHashCode(stack.getFluid()) + stack.patch.hashCode();
    }

    /** Converts a Fabric {@link FluidVariant} with an amount in droplets to a millibucket {@link FluidStack}. */
    public static FluidStack fromFluidVariant(FluidVariant variant, long droplets) {
        if (variant == null || variant.isBlank() || droplets <= 0) {
            return EMPTY;
        }
        long mB = Math.round(droplets * (double) FluidType.BUCKET_VOLUME / (double) FluidConstants.BUCKET);
        if (mB <= 0) {
            mB = 1;
        }
        if (mB > Integer.MAX_VALUE) {
            mB = Integer.MAX_VALUE;
        }
        return new FluidStack(variant.typeHolder(), (int) mB, variant.getComponentsPatch());
    }

    @Override
    public Holder<Fluid> typeHolder() {
        return holder;
    }

    public Holder<Fluid> getFluidHolder() {
        return holder;
    }

    @Override
    public int amount() {
        return isEmpty() ? 0 : amount;
    }

    public int getAmount() {
        return amount();
    }

    public void setAmount(int amount) {
        this.amount = amount;
    }

    public void grow(int amount) {
        this.amount += amount;
    }

    public void shrink(int amount) {
        this.amount -= amount;
    }

    @Override
    public DataComponentPatch getComponentsPatch() {
        return patch;
    }

    @Override
    public boolean isEmpty() {
        return amount <= 0 || getFluid() == Fluids.EMPTY;
    }

    public boolean is(TagKey<Fluid> tag) {
        return !isEmpty() && getFluid().is(tag);
    }

    public FluidStack copy() {
        return isEmpty() ? EMPTY : new FluidStack(holder, amount, patch);
    }

    public FluidStack copyWithAmount(int amount) {
        return amount <= 0 || isEmpty() ? EMPTY : new FluidStack(holder, amount, patch);
    }

    @Override
    public FluidType getFluidType() {
        return FluidTypes.of(getFluid());
    }

    public FluidResource toResource() {
        return FluidResource.of(holder, patch);
    }

    /** Converts this stack to a Fabric {@link FluidVariant} (components and fluid type only; amount lives on the Storage). */
    public FluidVariant toFluidVariant() {
        return isEmpty() ? FluidVariant.blank() : FluidVariant.of(getFluid(), patch);
    }

    /** {@return the amount of this stack expressed in Fabric droplets (81,000 droplets per bucket)} */
    public long getAmountInDroplets() {
        return Math.round(amount() * (double) FluidConstants.BUCKET / (double) FluidType.BUCKET_VOLUME);
    }

    public List<Component> getTooltipLines(Item.TooltipContext context, Player player, TooltipFlag flag) {
        List<Component> lines = new ArrayList<>(1);
        lines.add(getHoverName());
        return lines;
    }

    public Component getHoverName() {
        return getFluidType().getDescription(this);
    }

    public String getDescriptionId() {
        return getFluidType().getDescriptionId(this);
    }

    @Override
    public DataComponentMap getComponents() {
        return isEmpty() ? DataComponentMap.EMPTY : PatchedDataComponentMap.fromPatch(DataComponentMap.EMPTY, patch);
    }

    @Override
    public <T> T get(DataComponentType<? extends T> type) {
        return isEmpty() ? null : patch.get(DataComponentMap.EMPTY, type);
    }

    @Override
    public boolean equals(Object obj) {
        return this == obj || (obj instanceof FluidStack other && matches(this, other));
    }

    @Override
    public int hashCode() {
        return 31 * hashFluidAndComponents(this) + amount();
    }

    @Override
    public String toString() {
        return isEmpty() ? "FluidStack{empty}" : amount + " " + holder.getRegisteredName();
    }
}
