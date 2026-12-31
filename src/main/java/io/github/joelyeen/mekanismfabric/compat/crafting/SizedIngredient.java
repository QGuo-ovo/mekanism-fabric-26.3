package io.github.joelyeen.mekanismfabric.compat.crafting;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.ItemLike;

/** Item {@link Ingredient} paired with a positive required stack count. */
public record SizedIngredient(Ingredient ingredient, int count) {

    public static final Codec<SizedIngredient> NESTED_CODEC = RecordCodecBuilder.create(instance -> instance.group(
          Ingredient.CODEC.fieldOf("ingredient").forGetter(SizedIngredient::ingredient),
          ExtraCodecs.POSITIVE_INT.optionalFieldOf("count", 1).forGetter(SizedIngredient::count)
    ).apply(instance, SizedIngredient::new));

    public static final Codec<SizedIngredient> CODEC = Codec.withAlternative(NESTED_CODEC,
          Ingredient.CODEC.xmap(ingredient -> new SizedIngredient(ingredient, 1), SizedIngredient::ingredient));

    public static final StreamCodec<RegistryFriendlyByteBuf, SizedIngredient> STREAM_CODEC = StreamCodec.composite(
          Ingredient.CONTENTS_STREAM_CODEC, SizedIngredient::ingredient,
          ByteBufCodecs.VAR_INT, SizedIngredient::count,
          SizedIngredient::new);

    public SizedIngredient {
        if (count <= 0) {
            throw new IllegalArgumentException("Count must be positive: " + count);
        }
        ingredient = java.util.Objects.requireNonNull(ingredient, "ingredient");
    }

    public static SizedIngredient of(ItemLike item, int count) {
        return new SizedIngredient(Ingredient.of(item), count);
    }

    public boolean test(ItemStack stack) {
        return stack != null && !stack.isEmpty() && ingredient.test(stack) && stack.getCount() >= count;
    }

    public List<ItemStack> getItems() {
        return ingredient.items().map(holder -> new ItemStack(holder, count)).toList();
    }

    public boolean isEmpty() {
        return ingredient.isEmpty();
    }
}
