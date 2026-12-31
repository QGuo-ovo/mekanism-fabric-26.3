package io.github.joelyeen.mekanismfabric.compat.crafting;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.recipe.v1.ingredient.CustomIngredient;
import net.fabricmc.fabric.api.recipe.v1.ingredient.CustomIngredientSerializer;
import net.fabricmc.fabric.api.recipe.v1.ingredient.FabricIngredient;
import net.minecraft.core.Holder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

/** Logical OR ingredient: matches when any child ingredient matches the stack. */
public record CompoundIngredient(List<Ingredient> children) implements CustomIngredient {

    public static final Serializer SERIALIZER = new Serializer();

    public CompoundIngredient {
        children = List.copyOf(children);
    }

    public static Ingredient of(Ingredient... children) {
        if (children.length == 1) {
            return children[0];
        }
        return new CompoundIngredient(Arrays.asList(children)).toVanilla();
    }

    @Override
    public boolean test(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        for (Ingredient child : children) {
            if (child.test(stack)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public Stream<Holder<Item>> items() {
        return children.stream().flatMap(Ingredient::items).distinct();
    }

    @Override
    public boolean requiresTesting() {
        for (Ingredient child : children) {
            if (((FabricIngredient) (Object) child).requiresTesting()) {
                return true;
            }
        }
        return false;
    }

    @Override
    public CustomIngredientSerializer<?> getSerializer() {
        return SERIALIZER;
    }

    public static final class Serializer implements CustomIngredientSerializer<CompoundIngredient> {

        private static final Identifier ID = Identifier.fromNamespaceAndPath("neoforge", "compound");
        private static final MapCodec<CompoundIngredient> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
              Ingredient.CODEC.listOf().fieldOf("children").forGetter(CompoundIngredient::children)
        ).apply(instance, CompoundIngredient::new));
        private static final StreamCodec<RegistryFriendlyByteBuf, CompoundIngredient> STREAM_CODEC =
              Ingredient.CONTENTS_STREAM_CODEC.apply(ByteBufCodecs.list()).map(CompoundIngredient::new, CompoundIngredient::children);

        @Override
        public Identifier getIdentifier() {
            return ID;
        }

        @Override
        public MapCodec<CompoundIngredient> getCodec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, CompoundIngredient> getStreamCodec() {
            return STREAM_CODEC;
        }
    }
}
