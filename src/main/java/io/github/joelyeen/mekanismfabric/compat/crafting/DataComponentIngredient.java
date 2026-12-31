package io.github.joelyeen.mekanismfabric.compat.crafting;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.recipe.v1.ingredient.CustomIngredient;
import net.fabricmc.fabric.api.recipe.v1.ingredient.CustomIngredientSerializer;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.TypedDataComponent;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

/** Item ingredient matching an item set plus a component patch (subset match unless {@code strict}). */
public record DataComponentIngredient(HolderSet<Item> itemSet, DataComponentPatch components, boolean strict) implements CustomIngredient {

    public static final Serializer SERIALIZER = new Serializer();

    @SafeVarargs
    public static Ingredient of(boolean strict, DataComponentPatch components, Holder<Item>... items) {
        return new DataComponentIngredient(HolderSet.direct(items), components, strict).toVanilla();
    }

    public boolean componentsExhaustive() {
        return strict;
    }

    @Override
    public boolean test(ItemStack stack) {
        if (stack.isEmpty() || !itemSet.contains(stack.typeHolder())) {
            return false;
        }
        DataComponentPatch actualPatch = stack.getComponentsPatch();
        if (strict) {
            return actualPatch.equals(components);
        }
        DataComponentPatch.SplitResult expected = components.split();
        for (TypedDataComponent<?> added : expected.added()) {
            if (!added.value().equals(stack.get(added.type()))) {
                return false;
            }
        }
        if (!expected.removed().isEmpty()) {
            java.util.Set<DataComponentType<?>> actuallyRemoved = actualPatch.split().removed();
            for (DataComponentType<?> removed : expected.removed()) {
                if (!actuallyRemoved.contains(removed) && stack.get(removed) != null) {
                    return false;
                }
            }
        }
        return true;
    }

    @Override
    public Stream<Holder<Item>> items() {
        return itemSet.stream();
    }

    @Override
    public boolean requiresTesting() {
        return true;
    }

    @Override
    public CustomIngredientSerializer<?> getSerializer() {
        return SERIALIZER;
    }

    public static final class Serializer implements CustomIngredientSerializer<DataComponentIngredient> {

        private static final Identifier ID = Identifier.fromNamespaceAndPath("neoforge", "components");
        private static final MapCodec<DataComponentIngredient> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
              Ingredient.NON_AIR_HOLDER_SET_CODEC.fieldOf("items").forGetter(DataComponentIngredient::itemSet),
              DataComponentPatch.CODEC.fieldOf("components").forGetter(DataComponentIngredient::components),
              Codec.BOOL.optionalFieldOf("strict", false).forGetter(DataComponentIngredient::strict)
        ).apply(instance, DataComponentIngredient::new));
        private static final StreamCodec<RegistryFriendlyByteBuf, DataComponentIngredient> STREAM_CODEC = StreamCodec.composite(
              ByteBufCodecs.holderSet(Registries.ITEM), DataComponentIngredient::itemSet,
              DataComponentPatch.STREAM_CODEC, DataComponentIngredient::components,
              ByteBufCodecs.BOOL, DataComponentIngredient::strict,
              DataComponentIngredient::new);

        @Override
        public Identifier getIdentifier() {
            return ID;
        }

        @Override
        public MapCodec<DataComponentIngredient> getCodec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, DataComponentIngredient> getStreamCodec() {
            return STREAM_CODEC;
        }
    }
}
