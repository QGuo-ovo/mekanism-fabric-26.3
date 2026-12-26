package mekanism.generators.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import mekanism.client.render.MekanismRenderer;
import mekanism.client.render.outline.IWireFrameRenderer;
import mekanism.client.render.outline.Outlines;
import mekanism.client.render.outline.Outlines.Line;
import mekanism.client.render.tileentity.MekanismTileEntityRenderer;
import io.github.joelyeen.mekanismfabric.compat.client.model.obj.ObjArmorModels;
import io.github.joelyeen.mekanismfabric.compat.client.model.obj.ObjModelSubmitter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import mekanism.generators.client.model.GeneratorsModelCache;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Vector3f;
import mekanism.generators.client.render.RenderWindGenerator.WindGeneratorRenderState;
import mekanism.generators.common.tile.TileEntityWindGenerator;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public class RenderWindGenerator extends MekanismTileEntityRenderer<TileEntityWindGenerator, WindGeneratorRenderState> implements IWireFrameRenderer {

    public static final Vec3 BLADE_OFFSET = new Vec3(0.5, 4.5, 0.5);
    @Nullable
    private static List<Line> lines;

    public static void resetCached() {
        lines = null;
        //Called after every model bake (resource reload): forget the OBJ block models so changed resources are read again
        ObjArmorModels.clearBlock();
    }

    @Override
    public WindGeneratorRenderState createRenderState() {
        return new WindGeneratorRenderState();
    }

    @Override
    public void extractRenderState(TileEntityWindGenerator generator, WindGeneratorRenderState state, float partialTick, Vec3 cameraPosition,
          ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        super.extractRenderState(generator, state, partialTick, cameraPosition, breakProgress);
        state.direction = generator.getDirection();
        state.rotation = generator.getAngle();
        if (generator.getActive() && partialTick > 0) {
            state.rotation = (state.rotation + generator.getHeightSpeedRatio() * partialTick) % 360;
        }
        if (generator.getLevel() != null) {
            //Have the blades use the light level of the top bounding block where the rotor is
            state.lightCoords = LightCoordsUtil.getLightCoords(generator.getLevel(), state.blockPos.above(4));
            //The mast spans the whole height, the block itself is a solid base (dark inside), so sample the light just above it
            state.mastLightCoords = LightCoordsUtil.getLightCoords(generator.getLevel(), state.blockPos.above(2));
        } else {
            state.mastLightCoords = state.lightCoords;
        }
    }

    @Override
    public void submit(WindGeneratorRenderState state, PoseStack poseStack, SubmitNodeCollector nodeCollector, CameraRenderState camera) {
        if (state.direction != null) {
            //Fabric port: upstream bakes the OBJ mast into the block model and the OBJ blades into a standalone model. There is no OBJ loader on Fabric,
            // so both are drawn here as custom geometry (no crumbling overlay)
            poseStack.pushPose();
            //The mast model is offset by half a block (see its json), so rotate about the block centre
            poseStack.translate(0.5, 0, 0.5);
            MekanismRenderer.rotate(poseStack, state.direction, 0, 180, 90, 270);
            poseStack.translate(-0.5, 0, -0.5);
            ObjModelSubmitter.submit(nodeCollector, poseStack, GeneratorsModelCache.INSTANCE.windGeneratorMast(), state.mastLightCoords, OverlayTexture.NO_OVERLAY);
            poseStack.popPose();
            poseStack.pushPose();
            poseStack.translate(BLADE_OFFSET);
            MekanismRenderer.rotate(poseStack, state.direction, 0, 180, 90, 270);
            poseStack.rotateDegrees(Axis.ZP, state.rotation % 360);
            ObjModelSubmitter.submit(nodeCollector, poseStack, GeneratorsModelCache.INSTANCE.windGeneratorBlades(), state.lightCoords, OverlayTexture.NO_OVERLAY);
            poseStack.popPose();
        }
    }

    @Override
    public int getViewDistance() {
        //Fabric port: the mast is drawn here instead of being part of the chunk mesh, keep it visible from further away than the usual TER range
        return Math.max(super.getViewDistance(), 128);
    }

    @Override
    public boolean shouldRenderOffScreen() {
        return true;
    }

    @Override
    public AABB getRenderBoundingBox(TileEntityWindGenerator tile) {
        //Note: we just extend it to the max size (including blades) it could be for the direction it is facing
        BlockPos pos = tile.getBlockPos();
        Direction direction = tile.getDirection();
        return (switch (direction) {
            case NORTH, SOUTH -> AABB.encapsulatingFullBlocks(pos.offset(-2, 0, 0), pos.offset(2, 6, 0))
                  .deflate(0.4);
            case EAST, WEST -> AABB.encapsulatingFullBlocks(pos.offset(0, 0, -2), pos.offset(0, 6, 2))
                  .deflate(0.4);
            //This should never be the case
            default -> AABB.encapsulatingFullBlocks(pos.offset(-2, 0, -2), pos.offset(2, 6, 2))
                  .deflate(0.4);
        }).move(0.375 * direction.getStepX(), 0, 0.375 * direction.getStepZ());
    }

    @Override
    public Collection<Line> applyTransformAndGetFrame(BlockEntity tile, PoseStack poseStack, LevelRenderState levelRenderState) {
        if (!(tile instanceof TileEntityWindGenerator generator)) {
            return Collections.emptyList();
        } else if (lines == null) {
            lines = extractLines(GeneratorsModelCache.INSTANCE.windGeneratorBlades());
        }
        poseStack.translate(BLADE_OFFSET);
        MekanismRenderer.rotate(poseStack, generator.getDirection(), 0, 180, 90, 270);
        float angle;
        if (generator.getActive() && levelRenderState.worldPartialTicks > 0) {
            angle = (generator.getAngle() + generator.getHeightSpeedRatio() * levelRenderState.worldPartialTicks) % 360;
        } else {
            angle = generator.getAngle();
        }
        poseStack.rotateDegrees(Axis.ZP, angle % 360);
        return lines;
    }

    private static List<Line> extractLines(ObjArmorModels.Model model) {
        Set<Line> lines = new HashSet<>();
        for (ObjArmorModels.Quad q : model.quads(model.partNames())) {
            Outlines.addQuad(lines, new Vector3f(q.x()[0], q.y()[0], q.z()[0]), new Vector3f(q.x()[1], q.y()[1], q.z()[1]),
                  new Vector3f(q.x()[2], q.y()[2], q.z()[2]), new Vector3f(q.x()[3], q.y()[3], q.z()[3]));
        }
        return new ArrayList<>(lines);
    }

    public static class WindGeneratorRenderState extends BlockEntityRenderState {

        public int mastLightCoords;
        public float rotation = 0;
        @Nullable
        public Direction direction;
    }
}