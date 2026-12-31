package io.github.joelyeen.mekanismfabric.compat.client;

import com.mojang.blaze3d.vertex.PoseStack;
import mekanism.client.render.MekanismRenderer;
import mekanism.client.render.RenderResizableCuboid;
import mekanism.client.render.RenderResizableCuboid.SideRender;
import mekanism.client.render.transmitter.TransmitterRenderState;
import mekanism.common.lib.transmitter.ConnectionType;
import mekanism.common.util.EnumUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.data.AtlasIds;
import net.minecraft.world.phys.Vec3;

/** Draws transmitter core faces and pipe arms as textured resizable cuboids. */
public final class TransmitterContentsRenderer {

    private static final float HALF_WIDTH = 0.16875F;
    private static final float MIN = 0.5F - HALF_WIDTH;
    private static final float MAX = 0.5F + HALF_WIDTH;

    private static final float[][] NORMAL_STEPS = {{0.16875F, 0.16875F, 0.5F}};
    private static final float[][] PUSH_STEPS = {{0.16875F, 0.16875F, 0.29375F}, {0.1125F, 0.29375F, 0.41875F}, {0.05625F, 0.41875F, 0.5F}};
    private static final float[][] PULL_STEPS = {{0.16875F, 0.16875F, 0.23125F}, {0.1125F, 0.23125F, 0.39375F}, {0.225F, 0.39375F, 0.5F}};

    private TransmitterContentsRenderer() {
    }

    public static void submit(TransmitterRenderState state, PoseStack poseStack, SubmitNodeCollector nodeCollector, CameraRenderState camera) {
        if (state.contentsTexture == null || state.contentsConnections == null) {
            return;
        }
        TextureAtlasSprite sprite = Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS).getSprite(state.contentsTexture);
        RenderResizableCuboid.TexturePicker picker = MekanismRenderer.getSinglePicker(sprite);
        int tint = state.modelTint.length > 0 ? state.modelTint[0] : -1;
        Vec3 blockOrigin = Vec3.atLowerCornerOf(state.blockPos);
        byte coreFaces = 0;

        for (Direction side : EnumUtils.DIRECTIONS) {
            ConnectionType connection = state.contentsConnections[side.ordinal()];
            if (connection == null) {
                continue;
            }
            if (connection == ConnectionType.NONE) {
                coreFaces |= SideRender.of(side);
                continue;
            }
            float[][] steps = switch (connection) {
                case PUSH -> PUSH_STEPS;
                case PULL -> PULL_STEPS;
                default -> NORMAL_STEPS;
            };
            for (int i = 0; i < steps.length; i++) {
                float half = steps[i][0];
                @SideRender.SideRenderFlags
                byte faces = (byte) (SideRender.ALL_FACES ^ SideRender.of(side) ^ SideRender.of(side.getOpposite()));
                if (i + 1 < steps.length && steps[i + 1][0] < half) {
                    faces |= SideRender.of(side);
                }
                if (i > 0 && steps[i - 1][0] < half) {
                    faces |= SideRender.of(side.getOpposite());
                }
                boolean positive = side.getAxisDirection() == Direction.AxisDirection.POSITIVE;
                float alongMin = 0.5F + (positive ? steps[i][1] : -steps[i][2]);
                float alongMax = 0.5F + (positive ? steps[i][2] : -steps[i][1]);
                float minX = 0.5F - half, minY = 0.5F - half, minZ = 0.5F - half;
                float maxX = 0.5F + half, maxY = 0.5F + half, maxZ = 0.5F + half;
                switch (side.getAxis()) {
                    case X -> {
                        minX = alongMin;
                        maxX = alongMax;
                    }
                    case Y -> {
                        minY = alongMin;
                        maxY = alongMax;
                    }
                    case Z -> {
                        minZ = alongMin;
                        maxZ = alongMax;
                    }
                }
                RenderResizableCuboid.renderCube(faces, minX, minY, minZ, maxX, maxY, maxZ, poseStack,
                      Sheets.translucentBlockItemSheet(), nodeCollector, tint, state.lightCoords, OverlayTexture.NO_OVERLAY,
                      RenderResizableCuboid.FaceDisplay.FRONT, camera.pos, blockOrigin, picker);
            }
        }
        if (coreFaces != 0) {
            RenderResizableCuboid.renderCube(coreFaces, MIN, MIN, MIN, MAX, MAX, MAX, poseStack,
                  Sheets.translucentBlockItemSheet(), nodeCollector, tint, state.lightCoords, OverlayTexture.NO_OVERLAY,
                  RenderResizableCuboid.FaceDisplay.FRONT, camera.pos, blockOrigin, picker);
        }
    }
}
