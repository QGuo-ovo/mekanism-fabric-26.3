package mekanism.tools.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.joelyeen.mekanismtools.compat.HumanoidArmorLayerMixinAccess;
import mekanism.client.render.armor.ICustomArmor;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.EquipmentLayerRenderer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.item.equipment.EquipmentAsset;

/**
 * Fabric replacement for upstream's {@code GlowArmor} model subclass.
 * <p>
 * In 26.3 {@link net.minecraft.client.model.Model#renderToBuffer} is final and the caller supplies the light coordinates, so a model subclass cannot force
 * full brightness. The base mod's {@link ICustomArmor} / {@code ISpecialGear} hook replaces the vanilla armor layer for registered items; this renders the
 * standard humanoid armor layers at {@link LightCoordsUtil#FULL_BRIGHT} using the vanilla {@link EquipmentLayerRenderer} captured by
 * {@code io.github.joelyeen.mekanismtools.mixin.HumanoidArmorLayerMixin}.
 */
public final class GlowArmor implements ICustomArmor {

    @Override
    public <STATE extends HumanoidRenderState> boolean isVisible(HumanoidModel<STATE> baseModel, STATE state) {
        return true;
    }

    @Override
    public <STATE extends HumanoidRenderState> void render(HumanoidModel<STATE> baseModel, PoseStack poseStack, SubmitNodeCollector nodeCollector,
                                                           int lightCoords, STATE state, boolean isBaby, ItemStack stack) {
        EquipmentLayerRenderer renderer = HumanoidArmorLayerMixinAccess.getEquipmentRenderer();
        if (renderer == null) {
            return;
        }
        Equippable equippable = stack.get(DataComponents.EQUIPPABLE);
        if (equippable == null || equippable.assetId().isEmpty()) {
            return;
        }
        EquipmentSlot slot = equippable.slot();
        EquipmentClientInfo.LayerType layerType = isBaby && state.entityType != net.minecraft.world.entity.EntityTypes.ARMOR_STAND
                                                  ? EquipmentClientInfo.LayerType.HUMANOID_BABY
                                                  : slot == EquipmentSlot.LEGS ? EquipmentClientInfo.LayerType.HUMANOID_LEGGINGS
                                                                                : EquipmentClientInfo.LayerType.HUMANOID;
        ResourceKey<EquipmentAsset> assetId = equippable.assetId().get();
        renderer.renderLayers(layerType, assetId, baseModel, state, stack, poseStack, nodeCollector, LightCoordsUtil.FULL_BRIGHT, state.outlineColor);
    }
}
