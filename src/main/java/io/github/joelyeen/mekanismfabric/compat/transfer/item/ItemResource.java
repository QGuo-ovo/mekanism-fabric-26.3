package io.github.joelyeen.mekanismfabric.compat.transfer.item;

import com.mojang.serialization.Codec;
import io.github.joelyeen.mekanismfabric.compat.transfer.resource.RegisteredResource;
import java.util.function.Supplier;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentPatch;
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

/** Immutable item type and component patch (without a count), backed by an immutable {@link ItemStackTemplate}. */
public final class ItemResource implements RegisteredResource<Item>, DataComponentGetter {

    public static final ItemResource EMPTY = new ItemResource(null);

    public static final Codec<ItemResource> CODEC = ItemStack.CODEC.xmap(ItemResource::of, resource -> resource.toStack(1));
    public static final Codec<ItemResource> OPTIONAL_CODEC = ItemStack.OPTIONAL_CODEC.xmap(ItemResource::of, resource -> resource.toStack(1));
    public static final StreamCodec<RegistryFriendlyByteBuf, ItemResource> STREAM_CODEC = ItemStack.OPTIONAL_STREAM_CODEC.map(ItemResource::of,
          resource -> resource.toStack(1));

    public static ItemResource of(ItemStack stack) {
        return stack.isEmpty() ? EMPTY : new ItemResource(ItemStackTemplate.fromNonEmptyStack(stack, 1));
    }

    public static ItemResource of(ItemLike item) {
        return of(item.asItem().builtInRegistryHolder());
    }

    public static ItemResource of(Holder<Item> item) {
        return of(item, DataComponentPatch.EMPTY);
    }

    public static ItemResource of(Holder<Item> item, DataComponentPatch patch) {
        if (item.value() == Items.AIR) {
            return EMPTY;
        }
        return new ItemResource(new ItemStackTemplate(item, 1, patch == null ? DataComponentPatch.EMPTY : patch));
    }

    public static ItemResource of(ItemStackTemplate template) {
        if (template == null || template.item().value() == Items.AIR) {
            return EMPTY;
        }
        return new ItemResource(template.withCount(1));
    }

    @Nullable
    private final ItemStackTemplate template;
    private final int hashCode;

    private ItemResource(@Nullable ItemStackTemplate template) {
        this.template = template;
        this.hashCode = template == null ? 0 : 31 * template.item().hashCode() + template.components().hashCode();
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

    public <T> ItemResource with(DataComponentType<T> type, T value) {
        if (isEmpty()) {
            return this;
        }
        ItemStack copy = toStack();
        copy.set(type, value);
        return of(copy);
    }

    public ItemStack toStack(int count) {
        if (count < 0) {
            throw new IllegalArgumentException("Count may not be negative: " + count);
        }
        return count == 0 || template == null ? ItemStack.EMPTY : template.withCount(count).create();
    }

    public boolean matches(ItemStack other) {
        if (isEmpty()) {
            return other.isEmpty();
        }
        return !other.isEmpty() && getItem() == other.getItem() && getComponentsPatch().equals(other.getComponentsPatch());
    }

    public boolean matches(ItemStackTemplate other) {
        return !isEmpty() && other != null && typeHolder().equals(other.item()) && getComponentsPatch().equals(other.components());
    }

    public boolean is(ItemLike item) {
        return item != null && getItem() == item.asItem();
    }

    public ItemResource without(DataComponentType<?> type) {
        if (isEmpty() || !has(type)) {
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
        return hashCode;
    }

    @Override
    public String toString() {
        return isEmpty() ? "ItemResource{empty}" : "ItemResource{" + getItem() + (getComponentsPatch().isEmpty() ? "" : " " + getComponentsPatch()) + "}";
    }
}
