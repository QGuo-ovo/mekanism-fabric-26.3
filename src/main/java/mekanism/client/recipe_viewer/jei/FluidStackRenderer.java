package mekanism.client.recipe_viewer.jei;

import com.google.common.base.Preconditions;
import java.util.ArrayList;
import java.util.List;
import mekanism.api.math.MathUtils;
import mekanism.api.text.EnumColor;
import mekanism.client.gui.GuiUtils;
import mekanism.client.render.MekanismRenderer;
import mekanism.client.render.MekanismRenderer.FluidTextureType;
import mekanism.common.MekanismLang;
import mekanism.common.util.text.TextUtils;
import mezz.jei.api.ingredients.IIngredientRenderer;
import mezz.jei.api.ingredients.rendering.IIngredientRenderContext;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Item.TooltipContext;
import net.minecraft.world.item.TooltipFlag;
import io.github.joelyeen.mekanismfabric.compat.fluids.FluidStack;
import io.github.joelyeen.mekanismfabric.compat.fluids.FluidType;
import org.joml.Matrix3x2fStack;
import org.jspecify.annotations.Nullable;

public class FluidStackRenderer implements IIngredientRenderer<FluidStack> {

    private static final int TEXTURE_SIZE = 16;
    private static final int MIN_FLUID_HEIGHT = 1;

    private final int capacityMb;
    private final TooltipMode tooltipMode;
    private final int width;
    private final int height;

    public FluidStackRenderer() {
        this(FluidType.BUCKET_VOLUME, TooltipMode.ITEM_LIST, TEXTURE_SIZE, TEXTURE_SIZE);
    }

    public FluidStackRenderer(int capacityMb, int width, int height) {
        this(capacityMb, TooltipMode.SHOW_AMOUNT, width, height);
    }

    private FluidStackRenderer(int capacityMb, TooltipMode tooltipMode, int width, int height) {
        Preconditions.checkArgument(capacityMb > 0, "capacity must be > 0");
        this.capacityMb = capacityMb;
        this.tooltipMode = tooltipMode;
        this.width = width;
        this.height = height;
    }

    @Override
    @Deprecated(since = "JEI 31.18.0", forRemoval = true)
    public void render(GuiGraphicsExtractor guiGraphics, FluidStack stack) {
        render(guiGraphics, stack, 0, 0, IIngredientRenderContext.INGREDIENT);
    }

    @Override
    public void render(GuiGraphicsExtractor guiGraphics, FluidStack stack, int posX, int posY, IIngredientRenderContext context) {
        if (!stack.isEmpty()) {
            Matrix3x2fStack poseStack = guiGraphics.pose();
            poseStack.pushMatrix();
            poseStack.translate(posX, posY);
            int desiredHeight = MathUtils.clampToInt(height * MathUtils.divideToLevel(stack.amount(), capacityMb));
            desiredHeight = Math.clamp(desiredHeight, MIN_FLUID_HEIGHT, height);
            GuiUtils.drawTiledSprite(guiGraphics, 0, height - desiredHeight, width, desiredHeight,
                  MekanismRenderer.getFluidTexture(stack.getFluid(), FluidTextureType.STILL), GuiUtils.TilingDirection.UP_RIGHT,
                  MekanismRenderer.color(stack.toResource()));
            poseStack.popMatrix();
        }
    }

    @Override
    @Deprecated(since = "JEI 30.26.0", forRemoval = true)
    public List<Component> getTooltip(FluidStack stack, TooltipFlag tooltipFlag) {
        return getTooltip(stack, TooltipContext.EMPTY, null, tooltipFlag);
    }

    @Override
    public List<Component> getTooltip(FluidStack stack, Item.TooltipContext tooltipContext, @Nullable Player player, TooltipFlag tooltipFlag) {
        if (stack.isEmpty()) {
            return new ArrayList<>();
        }
        List<Component> tooltips = new ArrayList<>(stack.getTooltipLines(tooltipContext, player, tooltipFlag));
        if (tooltipMode == TooltipMode.SHOW_AMOUNT_AND_CAPACITY) {
            tooltips.add(MekanismLang.JEI_AMOUNT_WITH_CAPACITY.translateColored(EnumColor.GRAY, TextUtils.format(stack.amount()), TextUtils.format(capacityMb)));
        } else if (tooltipMode == TooltipMode.SHOW_AMOUNT) {
            tooltips.add(MekanismLang.GENERIC_MB.translateColored(EnumColor.GRAY, TextUtils.format(stack.amount())));
        }
        return tooltips;
    }

    @Override
    public int getWidth() {
        return width;
    }

    @Override
    public int getHeight() {
        return height;
    }

    enum TooltipMode {
        SHOW_AMOUNT,
        SHOW_AMOUNT_AND_CAPACITY,
        ITEM_LIST
    }
}
