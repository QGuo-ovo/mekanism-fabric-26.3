package mekanism.client.recipe_viewer.jei;

import com.google.common.base.MoreObjects;
import com.google.common.base.MoreObjects.ToStringHelper;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import mekanism.client.render.MekanismRenderer;
import mekanism.client.render.MekanismRenderer.FluidTextureType;
import mezz.jei.api.constants.Tags;
import mezz.jei.api.helpers.IColorHelper;
import mezz.jei.api.ingredients.IIngredientHelper;
import mezz.jei.api.ingredients.IIngredientType;
import mezz.jei.api.ingredients.subtypes.UidContext;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderSet.Named;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.display.DisplayContentsFactory;
import net.minecraft.world.level.material.Fluid;
import io.github.joelyeen.mekanismfabric.compat.fluids.FluidStack;
import io.github.joelyeen.mekanismfabric.compat.fluids.FluidType;
import io.github.joelyeen.mekanismfabric.compat.fluids.display.FluidStackContentsFactory;
import org.jspecify.annotations.Nullable;

public class FluidStackHelper implements IIngredientHelper<FluidStack> {

    private static final TagKey<Fluid> HIDDEN_FROM_RECIPE_VIEWERS = TagKey.create(Registries.FLUID, Tags.HIDDEN_FROM_RECIPE_VIEWERS);

    private final HolderLookup.RegistryLookup<Fluid> fluidLookup;
    private final IIngredientType<FluidStack> fluidType;
    private final IColorHelper colorHelper;

    public FluidStackHelper(IIngredientType<FluidStack> fluidType, IColorHelper colorHelper, HolderLookup.RegistryLookup<Fluid> fluidLookup) {
        this.fluidType = fluidType;
        this.colorHelper = colorHelper;
        this.fluidLookup = fluidLookup;
    }

    @Override
    public String getDisplayName(FluidStack ingredient) {
        return ingredient.getHoverName().getString();
    }

    @Override
    public Object getUid(FluidStack ingredient, UidContext context) {
        return List.of(getIdentifier(ingredient), ingredient.getComponentsPatch());
    }

    @Override
    public Object getGroupingUid(FluidStack ingredient) {
        return getIdentifier(ingredient);
    }

    @Override
    public Identifier getIdentifier(FluidStack ingredient) {
        ResourceKey<Fluid> key = ingredient.typeHolder().unwrapKey().orElse(null);
        if (key != null) {
            return key.identifier();
        }
        Identifier identifier = BuiltInRegistries.FLUID.getKey(ingredient.getFluid());
        return identifier == null ? BuiltInRegistries.FLUID.getKey(net.minecraft.world.level.material.Fluids.EMPTY) : identifier;
    }

    @Override
    public ItemStack getCheatItemStack(FluidStack ingredient) {
        if (ingredient.isEmpty()) {
            return ItemStack.EMPTY;
        }
        Item bucket = ingredient.getFluid().getBucket();
        return bucket == null ? ItemStack.EMPTY : new ItemStack(bucket);
    }

    @Override
    public FluidStack normalizeIngredient(FluidStack ingredient) {
        return copyWithAmount(ingredient, FluidType.BUCKET_VOLUME);
    }

    @Override
    public boolean isValidIngredient(FluidStack ingredient) {
        return !ingredient.isEmpty();
    }

    @Override
    public Iterable<Integer> getColors(FluidStack ingredient) {
        return colorHelper.getColors(MekanismRenderer.getFluidTexture(ingredient.getFluid(), FluidTextureType.STILL),
              MekanismRenderer.color(ingredient.toResource()), 1);
    }

    @Override
    public IIngredientType<FluidStack> getIngredientType() {
        return fluidType;
    }

    @Override
    public long getAmount(FluidStack ingredient) {
        return ingredient.amount();
    }

    @Override
    public FluidStack copyWithAmount(FluidStack ingredient, long amount) {
        if (ingredient.isEmpty() || amount <= 0) {
            return FluidStack.EMPTY;
        }
        return ingredient.copyWithAmount((int) Math.clamp(amount, 0, Integer.MAX_VALUE));
    }

    @Override
    public FluidStack copyIngredient(FluidStack ingredient) {
        return ingredient.copy();
    }

    @Override
    public Stream<Identifier> getTagStream(FluidStack ingredient) {
        return ingredient.typeHolder().tags().map(TagKey::location);
    }

    @Override
    public boolean isHiddenFromRecipeViewersByTags(FluidStack ingredient) {
        return ingredient.typeHolder().is(HIDDEN_FROM_RECIPE_VIEWERS);
    }

    @Override
    public Optional<TagKey<?>> getTagKeyEquivalent(Collection<FluidStack> stacks) {
        if (stacks.size() < 2) {
            return Optional.empty();
        }
        Map<Identifier, Holder<Fluid>> values = new LinkedHashMap<>();
        for (FluidStack stack : stacks) {
            values.putIfAbsent(getIdentifier(stack), stack.typeHolder());
        }
        int expected = values.size();
        if (expected != stacks.size()) {
            return Optional.empty();
        }
        for (TagKey<Fluid> tagKey : values.values().iterator().next().tags().toList()) {
            Optional<Named<Fluid>> optionalTag = fluidLookup.get(tagKey);
            if (optionalTag.isPresent()) {
                Named<Fluid> tag = optionalTag.get();
                if (tag.size() == expected && values.values().stream().allMatch(tag::contains)) {
                    return Optional.of(tagKey);
                }
            }
        }
        return Optional.empty();
    }

    @Override
    public Optional<DisplayContentsFactory<FluidStack>> getDisplayContentsFactory() {
        return Optional.of(FluidStackContentsFactory.INSTANCE);
    }

    @Override
    public String getErrorInfo(@Nullable FluidStack ingredient) {
        if (ingredient == null) {
            return "null";
        }
        ToStringHelper toStringHelper = MoreObjects.toStringHelper(ingredient.getClass());
        toStringHelper.add("Fluid", ingredient.isEmpty() ? "none" : ingredient.getHoverName().getString());
        if (!ingredient.isEmpty()) {
            toStringHelper.add("Amount", ingredient.amount());
            if (!ingredient.getComponentsPatch().isEmpty()) {
                toStringHelper.add("Components", ingredient.getComponentsPatch().toString());
            }
        }
        return toStringHelper.toString();
    }
}
