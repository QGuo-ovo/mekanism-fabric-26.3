package io.github.joelyeen.mekanismgenerators.client;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelModifier;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.client.resources.model.cuboid.CuboidModel;
import net.minecraft.client.resources.model.cuboid.CuboidModelElement;
import net.minecraft.client.resources.model.cuboid.CuboidRotation;
import net.minecraft.client.resources.model.cuboid.UnbakedCuboidGeometry;
import net.minecraft.resources.Identifier;
import org.joml.Vector3f;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Replacement for the NeoForge root {@code "transform": {"translation": [0, 1, 0]}} of {@code models/block/advanced_solar_generator.json}.
 * <p>
 * Upstream authored that model one block too low (its elements span y -16..32 so they fit the vanilla element limit of -16..32) and lets NeoForge's model loader move the
 * whole geometry up by one block. Vanilla ignores {@code transform}, so on Fabric the model was drawn one block below the block, while the shape (see
 * {@code BlockShapes.ADVANCED_SOLAR_GENERATOR}, {@code .move(0, 1, 0)}) and the bounding blocks are where upstream has them: the hitbox appeared one block above the model.
 * <p>
 * The limit is only checked while the JSON is parsed, so the elements of the already loaded model are shifted by 16 units here ({@code modifyModelOnLoad}); this is used
 * by the block state model and by the item model alike.
 */
public final class ModelYOffsetFix {

    private static final Logger LOGGER = LoggerFactory.getLogger("mekanismgenerators/ModelYOffsetFix");
    private static final Identifier ADVANCED_SOLAR = Identifier.fromNamespaceAndPath("mekanismgenerators", "block/advanced_solar_generator");
    /// Upstream's {@code transform.translation.y} (blocks) times 16 model units
    private static final float SHIFT = 16;

    private static boolean registered;

    private ModelYOffsetFix() {
    }

    public static synchronized void init() {
        if (registered) {
            return;
        }
        registered = true;
        ModelLoadingPlugin.register(context -> context.modifyModelOnLoad().register(ModelYOffsetFix::onLoad));
    }

    private static UnbakedModel onLoad(UnbakedModel model, ModelModifier.OnLoad.Context context) {
        if (!ADVANCED_SOLAR.equals(context.id())) {
            return model;
        }
        try {
            if (model instanceof CuboidModel cuboid && cuboid.geometry() instanceof UnbakedCuboidGeometry geometry) {
                List<CuboidModelElement> shifted = new ArrayList<>(geometry.elements().size());
                for (CuboidModelElement element : geometry.elements()) {
                    CuboidRotation rotation = element.rotation();
                    if (rotation != null) {
                        Vector3f origin = new Vector3f(rotation.origin());
                        origin.y += SHIFT;
                        rotation = new CuboidRotation(origin, rotation.value(), rotation.rescale());
                    }
                    shifted.add(new CuboidModelElement(
                          new Vector3f(element.from()).add(0, SHIFT, 0), new Vector3f(element.to()).add(0, SHIFT, 0),
                          element.faces(), rotation, element.shadeDirectionOverride(), element.lightEmission()));
                }
                LOGGER.info("Moved {} up by one block ({} elements), replacing the NeoForge model transform", context.id(), shifted.size());
                return new CuboidModel(new UnbakedCuboidGeometry(shifted), cuboid.guiLight(), cuboid.ambientOcclusion(), cuboid.transforms(), cuboid.textureSlots(), cuboid.parent());
            }
            LOGGER.error("{} is not a plain cuboid model ({}), it stays one block too low", context.id(), model.getClass().getName());
        } catch (Throwable t) {
            LOGGER.error("Failed to move {} up by one block", context.id(), t);
        }
        return model;
    }
}
