package io.github.joelyeen.mekanismtools.compat;

import net.minecraft.client.renderer.entity.layers.EquipmentLayerRenderer;

/** Holder for the vanilla equipment renderer captured by {@code HumanoidArmorLayerMixin} (kept out of the mixin class so callers can read it safely). */
public final class HumanoidArmorLayerMixinAccess {

    private static EquipmentLayerRenderer equipmentRenderer;

    private HumanoidArmorLayerMixinAccess() {
    }

    public static void setEquipmentRenderer(EquipmentLayerRenderer renderer) {
        equipmentRenderer = renderer;
    }

    public static EquipmentLayerRenderer getEquipmentRenderer() {
        return equipmentRenderer;
    }
}
