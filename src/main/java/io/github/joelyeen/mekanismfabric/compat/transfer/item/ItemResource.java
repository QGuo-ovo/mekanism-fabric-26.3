package io.github.joelyeen.mekanismfabric.compat.transfer.item;

import io.github.joelyeen.mekanismfabric.compat.transfer.resource.RegisteredResource;
import com.mojang.serialization.Codec;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentPatch;
import java.util.function.Supplier;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import org.jspecify.annotations.Nullable;

/**
 * An immutable item type plus data components, without a count. Backed by vanilla's immutable
 * {@link ItemStackTemplate}, so reading a resource never copies the source stack's mutable component map.
 */
public final class ItemResource implements RegisteredResource<Item>, DataComponentGetter {

    public static final ItemResource EMPTY = new ItemResource(null);

    /** Codec for a non-empty resource. */
    public static final Codec<ItemResource> CODEC = ItemStack.CODEC.xmap(ItemResource::of, resource -> resource.toStack(1));

    /** Same format as {@link #CODEC}, but also accepts the empty resource. */
    public static final Codec<ItemResource> OPTIONAL_CODEC = ItemStack.OPTIONAL_CODEC.xmap(ItemResource::of, resource -> resource.toStack(1));

    /** Accepts the empty resource. */
    public static final StreamCodec<RegistryFriendlyByteBuf, ItemResource> STREAM_CODEC = ItemStack.OPTIONAL_STREAM_CODEC.map(ItemResource::of,
          resource -> resource.toStack(1));

    public static ItemResource of(ItemStack stack) {
        return stack.isEmpty() ? EMPTY : new ItemResource(ItemStackTemplate.fromNonEmptyStack(stack, 1));
    }

    public static ItemResource of(ItemLike item) {
        return of(item.asItem().builtInRegistryHolder());
    }

    public static ItemResource of(Holder<Item> item) {
        return item.value() == Items.AIR ? EMPTY : new ItemResource(new ItemStackTemplate(item, 1, DataComponentPatch.EMPTY));
    }

    public static ItemResource of(Holder<Item> item, DataComponentPatch patch) {
        return item.value() == Items.AIR ? EMPTY : new ItemResource(new ItemStackTemplate(item, 1, patch));
    }

    /** The count of the template is ignored. */
    public static ItemResource of(ItemStackTemplate template) {
        return new ItemResource(template.withCount(1));
    }

    @Nullable
    private final ItemStackTemplate template;

    private ItemResource(@Nullable ItemStackTemplate template) {
        this.template = template;
    }

    @Override
    public boolean isEmpty() {
        return template == null;
    }

    @Override
    public Holder<Item> typeHolder() {
        return template == null ? Items.AIR.builtInRegistryHolder() : template.item();
    }

    public Item getItem() {
        return template == null ? Items.AIR : template.item().value();
    }

    public DataComponentPatch getComponentsPatch() {
        return template == null ? DataComponentPatch.EMPTY : template.components();
    }

    @Override
    public <T> T get(DataComponentType<? extends T> type) {
        return template == null ? null : template.get(type);
    }

    public boolean has(DataComponentType<?> type) {
        return get(type) != null;
    }

    /**
     * {@return a copy of this resource with the component set to the value}
     */
    public <T> ItemResource with(DataComponentType<T> type, T value) {
        if (isEmpty()) {
            return this;
        }
        ItemStack copy = toStack();
        copy.set(type, value);
        return of(copy);
    }

    /**
     * {@return a new stack of this resource with the given count, or {@link ItemStack#EMPTY} if the count is 0 or this is empty}
     */
    public ItemStack toStack(int count) {
        if (count < 0) {
            throw new IllegalArgumentException("Count may not be negative: " + count);
        }
        return count == 0 || template == null ? ItemStack.EMPTY : template.withCount(count).create();
    }

    /**
     * {@return true if the stack has the same item and components as this resource}. Counts are ignored.
     */
    public boolean matches(ItemStack other) {
        if (isEmpty()) {
            return other.isEmpty();
        }
        return !other.isEmpty() && getItem() == other.getItem() && getComponentsPatch().equals(other.getComponentsPatch());
    }

    public boolean matches(ItemStackTemplate other) {
        return !isEmpty() && typeHolder().equals(other.item()) && getComponentsPatch().equals(other.components());
    }

    public boolean is(net.minecraft.world.level.ItemLike item) {
        return getItem() == item.asItem();
    }

    /** {@return the resource without the given component, as an explicit removal} */
    public ItemResource without(DataComponentType<?> type) {
        if (isEmpty()) {
            return this;
        }
        ItemStack copy = toStack();
        copy.remove(type);
        return of(copy);
    }

    public ItemResource without(Supplier<? extends DataComponentType<?>> type) {
        return without(type.get());
    }

    public <T> T get(Supplier<? extends DataComponentType<? extends T>> type) {
        return get(type.get());
    }

    public boolean has(Supplier<? extends DataComponentType<?>> type) {
        return has(type.get());
    }

    public <T> ItemResource with(Supplier<? extends DataComponentType<T>> type, T value) {
        return with(type.get(), value);
    }

    /** {@return a single item stack of this resource} */
    public ItemStack toStack() {
        return toStack(1);
    }

    public int getMaxStackSize() {
        if (isEmpty()) {
            return 0;
        }
        Integer maxStackSize = get(net.minecraft.core.component.DataComponents.MAX_STACK_SIZE);
        return maxStackSize == null ? getItem().getDefaultMaxStackSize() : maxStackSize;
    }

    public Component getHoverName() {
        return toStack().getHoverName();
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof ItemResource other)) {
            return false;
        }
        if (isEmpty() || other.isEmpty()) {
            return isEmpty() == other.isEmpty();
        }
        return typeHolder().equals(other.typeHolder()) && getComponentsPatch().equals(other.getComponentsPatch());
    }

    @Override
    public int hashCode() {
        return template == null ? 0 : template.hashCode();
    }

    @Override
    public String toString() {
        return isEmpty() ? "ItemResource{empty}" : "ItemResource{" + template + "}";
    }
}
