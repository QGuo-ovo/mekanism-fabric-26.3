package io.github.joelyeen.mekanismfabric.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.joelyeen.mekanismfabric.compat.NeoForge;
import io.github.joelyeen.mekanismfabric.compat.client.event.RenderArmEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.entity.HumanoidArm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Posts {@link RenderArmEvent} right before the vanilla first person arm is drawn, so gear models (the MekaSuit arm) can replace it.
 *
 * <p>The vanilla arm is drawn by {@code FirstPersonHandsAndItemsRenderer#renderPlayerHand}, which looks up the {@link AvatarRenderer} of the local player and
 * forwards to {@code renderRightHand}/{@code renderLeftHand}. Hooking there is the only place where the pose stack, the submit node collector, the light
 * coordinates and the {@link PlayerRenderState} are all available together with the arm {@link ModelPart}.
 */
@Mixin(FirstPersonHandsAndItemsRenderer.class)
public abstract class FirstPersonArmRenderMixin {

    @Inject(method = "renderPlayerHand", at = @At("HEAD"), cancellable = true)
    private void mekanism$renderArm(PoseStack poseStack, SubmitNodeCollector nodeCollector, int lightCoords, HumanoidArm arm, PlayerRenderState playerRenderState,
          CallbackInfo ci) {
        AvatarRenderState avatarState = playerRenderState.avatarRenderState;
        if (avatarState == null) {
            return;
        }
        AvatarRenderer<?> renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(avatarState);
        if (renderer == null) {
            return;
        }
        PlayerModel model = renderer.getModel();
        ModelPart armPart = arm == HumanoidArm.RIGHT ? model.rightArm : model.leftArm;
        //Vanilla renderHand makes the arm visible before submitting it; do the same so replacement renderers see the part in the same state
        armPart.visible = true;
        RenderArmEvent event = new RenderArmEvent(playerRenderState, armPart, poseStack, nodeCollector, lightCoords, arm);
        NeoForge.EVENT_BUS.post(event);
        if (event.isCanceled()) {
            ci.cancel();
        }
    }
}
