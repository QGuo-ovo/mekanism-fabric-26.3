package io.github.joelyeen.mekanismfabric.compat.client.model.obj;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import io.github.joelyeen.mekanismfabric.compat.client.model.obj.ObjArmorModels.Quad;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.CommonColors;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Draws an {@link ObjArmorModels} model as custom geometry through vanilla's {@link SubmitNodeCollector} (one submit per
 * texture, plus an optional armor-glint pass). Used in place of NeoForge's baked OBJ block models by block entity and
 * special item renderers on the render thread.
 */
public final class ObjModelSubmitter {

    private ObjModelSubmitter() {
    }

    /** Cutout render of every quad of the model (all groups) at the pose stack's current transform. */
    public static void submit(SubmitNodeCollector collector, PoseStack poseStack, ObjArmorModels.Model model, int lightCoords, int overlayCoords) {
        submit(collector, poseStack, model, model.partNames(), lightCoords, overlayCoords, false);
    }

    /** Renders only the given groups, with an optional enchantment glint pass. */
    public static void submit(SubmitNodeCollector collector, PoseStack poseStack, ObjArmorModels.Model model, Set<String> groups, int lightCoords,
          int overlayCoords, boolean foil) {
        Map<Identifier, List<Quad>> byTexture = new LinkedHashMap<>();
        for (Quad quad : model.quads(groups)) {
            if (quad.texture() != null) {
                byTexture.computeIfAbsent(quad.texture(), key -> new ArrayList<>()).add(quad);
            }
        }
        for (Map.Entry<Identifier, List<Quad>> entry : byTexture.entrySet()) {
            Identifier texture = entry.getKey();
            List<Quad> quads = entry.getValue();
            submitQuads(collector, poseStack, RenderTypes.entityCutout(texture), quads, lightCoords, overlayCoords);
            if (foil) {
                //Same glint render type and ordering phase as MekaSuit armor's enchantment pass.
                submitQuads(collector.order(1), poseStack, RenderTypes.armorCutoutNoCullGlint(texture), quads, lightCoords, OverlayTexture.NO_OVERLAY);
            }
        }
    }

    private static void submitQuads(OrderedSubmitNodeCollector collector, PoseStack poseStack, RenderType renderType, List<Quad> quads, int light, int overlay) {
        collector.submitCustomGeometry(poseStack, renderType, (pose, buffer) -> {
            Matrix4f matrix = pose.pose();
            Vector3f inNormal = new Vector3f();
            Vector3f outNormal = new Vector3f();
            for (Quad q : quads) {
                inNormal.set(q.nx(), q.ny(), q.nz());
                pose.transformNormal(inNormal, outNormal);
                for (int i = 0; i < 4; i++) {
                    buffer.addVertex(matrix, q.x()[i], q.y()[i], q.z()[i])
                          .setColor(CommonColors.WHITE)
                          .setUv(q.u()[i], q.v()[i])
                          .setOverlay(overlay)
                          .setLight(light)
                          .setNormal(outNormal.x(), outNormal.y(), outNormal.z());
                }
            }
        });
    }
}
