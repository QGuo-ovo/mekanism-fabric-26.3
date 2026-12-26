package io.github.joelyeen.mekanismtools.mixin;

import io.github.joelyeen.mekanismtools.compat.HumanoidArmorLayerMixinAccess;
import net.minecraft.client.renderer.entity.ArmorModelSet;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.EquipmentLayerRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Captures the vanilla equipment layer renderer so {@code GlowArmor} can render full-bright armor with the right textures. */
@Mixin(HumanoidArmorLayer.class)
public abstract class HumanoidArmorLayerMixin {

    @Inject(method = "<init>(Lnet/minecraft/client/renderer/entity/RenderLayerParent;Lnet/minecraft/client/renderer/entity/ArmorModelSet;Lnet/minecraft/client/renderer/entity/layers/EquipmentLayerRenderer;)V", at = @At("TAIL"))
    private void mekanismtools$captureEquipmentRenderer(RenderLayerParent<?, ?> parent, ArmorModelSet<?> modelSet, EquipmentLayerRenderer equipmentRenderer, CallbackInfo ci) {
        HumanoidArmorLayerMixinAccess.setEquipmentRenderer(equipmentRenderer);
    }

    @Inject(method = "<init>(Lnet/minecraft/client/renderer/entity/RenderLayerParent;Lnet/minecraft/client/renderer/entity/ArmorModelSet;Lnet/minecraft/client/renderer/entity/ArmorModelSet;Lnet/minecraft/client/renderer/entity/layers/EquipmentLayerRenderer;)V", at = @At("TAIL"))
    private void mekanismtools$captureEquipmentRendererWithBabyModel(RenderLayerParent<?, ?> parent, ArmorModelSet<?> modelSet, ArmorModelSet<?> babyModelSet, EquipmentLayerRenderer equipmentRenderer, CallbackInfo ci) {
        HumanoidArmorLayerMixinAccess.setEquipmentRenderer(equipmentRenderer);
    }
}
