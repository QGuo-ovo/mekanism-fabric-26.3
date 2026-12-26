package mekanism.client.recipe_viewer.emi;

import com.google.common.primitives.Ints;
import dev.emi.emi.api.render.EmiRender;
import dev.emi.emi.api.render.EmiTooltipComponents;
import dev.emi.emi.api.stack.EmiStack;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import mekanism.api.chemical.BasicChemical;
import mekanism.api.chemical.Chemical;
import mekanism.api.chemical.ChemicalIds;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.SizedChemicalInstance;
import mekanism.api.text.EnumColor;
import mekanism.client.MekanismClient;
import mekanism.client.render.MekanismRenderer;
import mekanism.common.Mekanism;
import mekanism.common.MekanismLang;
import mekanism.common.util.text.TextUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.ARGB;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Item.TooltipContext;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import io.github.joelyeen.mekanismfabric.compat.client.ClientTooltipFlag;

public class ChemicalEmiStack extends EmiStack {

    //Non-null fallback holder so EMI's getKey()/hashCode()/isEqual() never dereference null when the chemical registry is unavailable
    private static final Holder<Chemical> EMPTY_CHEMICAL = Holder.direct(
          new BasicChemical(ChemicalIds.EMPTY.identifier(), 0xFFFFFFFF, 0xFFFFFFFF, 0));

    private final Holder<Chemical> chemical;

    public ChemicalEmiStack(SizedChemicalInstance stack) {
        this(stack.typeHolder(), stack.amount());
    }

    public ChemicalEmiStack(Chemical chemical, DataComponentPatch ignored, long amount) {
        //TODO - Emi: Re-evaluate usage and if we can just use the below, or what needs to happen
        // I am not sure if EmiRegistryAdapter even works with data pack registries in the first place,
        // so we might have to request a different entry point from Emi anyway
        Optional<Registry<Chemical>> optionalRegistry = MekanismEmi.findChemicalRegistry();
        if (optionalRegistry.isEmpty()) {
            //Something went horribly wrong, bail with an empty stack
            Mekanism.logger.warn("Failed to find chemical registry while constructing EMI chemical stack");
        }
        this.chemical = optionalRegistry.<Holder<Chemical>>map(registry -> registry.wrapAsHolder(chemical)).orElse(EMPTY_CHEMICAL);
        this.amount = optionalRegistry.isEmpty() ? 0 : amount;
    }

    public ChemicalEmiStack(Holder<Chemical> chemical, long amount) {
        this.chemical = chemical;
        this.amount = amount;
    }

    @Override
    public EmiStack copy() {
        ChemicalEmiStack e = new ChemicalEmiStack(this.chemical, this.amount);
        e.setChance(this.chance);
        e.setRemainder(getRemainder().copy());
        e.comparison = this.comparison;
        return e;
    }

    @Override
    public void render(GuiGraphicsExtractor graphics, int x, int y, float delta, int flags) {
        if ((flags & RENDER_ICON) != 0 && !isEmpty()) {
            int color = chemical.value().tint();
            TextureAtlasSprite sprite = MekanismRenderer.getChemicalTexture(chemical);
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, x, y, 16, 16, ARGB.color(255, color));

        }

        if ((flags & RENDER_REMAINDER) != 0) {
            EmiRender.renderRemainderIcon(this, graphics, x, y);
        }
    }

    public ChemicalStack getStack() {
        if (isEmpty()) {
            return ChemicalStack.EMPTY;
        }
        return new ChemicalStack(chemical, Ints.saturatedCast(amount));
    }

    @Override
    public boolean isEmpty() {
        return amount <= 0 || chemical.is(ChemicalIds.EMPTY);
    }

    @Override
    public DataComponentPatch getComponentChanges() {
        return DataComponentPatch.EMPTY;
    }

    @Override
    public Chemical getKey() {
        return chemical.value();
    }

    @Override
    public Identifier getId() {
        ResourceKey<Chemical> key = chemical.keyOrNull();
        return key == null ? ChemicalIds.EMPTY.identifier() : key.identifier();
    }

    @Override
    public List<Component> getTooltipText() {
        if (isEmpty()) {
            return Collections.emptyList();
        }
        ChemicalStack stack = new ChemicalStack(chemical, amount > 1 ? Ints.saturatedCast(amount) : 1);
        TooltipFlag tooltipFlag = ClientTooltipFlag.of(Minecraft.getInstance().options.advancedItemTooltips ? TooltipFlag.Default.ADVANCED : TooltipFlag.Default.NORMAL);
        return stack.getTooltipLines(getRVTooltipContext(), null, tooltipFlag);
    }

    private static TooltipContext getRVTooltipContext() {
        //Similar to how ItemEmiStack works
        Level level = MekanismClient.tryGetClientWorld();
        if (level == null) {
            return TooltipContext.EMPTY;
        } else if (Minecraft.getInstance().isSameThread()) {
            return Item.TooltipContext.of(level);
        }
        // Don't provide world as context, as it is not thread safe
        return Item.TooltipContext.of(level.registryAccess());
    }

    @Override
    public List<ClientTooltipComponent> getTooltip() {
        List<ClientTooltipComponent> tooltips = getTooltipText().stream()
              .map(EmiTooltipComponents::of)
              .collect(Collectors.toList());
        if (amount > 1) {
            //TODO - 1.20.4: https://github.com/emilyploszaj/emi/issues/482
            tooltips.add(EmiTooltipComponents.of(MekanismLang.GENERIC_MB.translateColored(EnumColor.GRAY, TextUtils.format(amount))));
        }

        EmiTooltipComponents.appendModName(tooltips, getId().getNamespace());
        tooltips.addAll(super.getTooltip());
        return tooltips;
    }

    @Override
    public Component getName() {
        ResourceKey<Chemical> key = chemical.keyOrNull();
        return Chemical.getTranslatedName(key == null ? ChemicalIds.EMPTY : key);
    }
}
