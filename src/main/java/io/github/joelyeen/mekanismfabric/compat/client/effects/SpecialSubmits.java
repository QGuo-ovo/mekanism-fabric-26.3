package io.github.joelyeen.mekanismfabric.compat.client.effects;

import io.github.joelyeen.mekanismfabric.compat.client.submit.RenderPhaseKey;
import io.github.joelyeen.mekanismfabric.compat.client.submit.RenderPhaseKeys;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.fabric.api.client.rendering.v1.SubmitRenderPhase;
import net.fabricmc.fabric.api.client.rendering.v1.SubmitRenderPhases;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.feature.submit.SubmitNode;
import net.minecraft.client.renderer.feature.submit.TranslucentSubmit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Backs {@code ISubmitNodeCollectorExtension.submitSpecial} by routing our typed {@link RenderPhaseKey}s onto Fabric's
 * {@link SubmitRenderPhases} through {@link OrderedSubmitNodeCollector#submitCustom(SubmitRenderPhase, SubmitNode)}.
 * Non-{@link TranslucentSubmit} nodes are never submitted into {@code TRANSLUCENT_BLOCKS_AND_ITEMS} (whose deferred render
 * pass casts entries to {@link TranslucentSubmit}); they are redirected to {@code TRANSLUCENT_CUSTOM_GEOMETRY} instead.
 */
public final class SpecialSubmits {

    private static final Logger LOGGER = LoggerFactory.getLogger("mekanism/special-submits");
    private static final Set<String> WARNED = ConcurrentHashMap.newKeySet();

    private SpecialSubmits() {
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void submit(Object collector, RenderPhaseKey<?> phase, Object submit) {
        if (!(submit instanceof SubmitNode node)) {
            warnOnce("not-a-node-" + (submit == null ? "null" : submit.getClass().getName()),
                  "submitSpecial got a non SubmitNode: " + (submit == null ? "null" : submit.getClass().getName()));
            return;
        }
        if (!(collector instanceof OrderedSubmitNodeCollector ordered)) {
            warnOnce("not-a-collector-" + (collector == null ? "null" : collector.getClass().getName()),
                  "submitSpecial called on a non OrderedSubmitNodeCollector: " + (collector == null ? "null" : collector.getClass().getName()));
            return;
        }
        SubmitRenderPhase<?> renderPhase = phaseFor(phase);
        if (renderPhase == null) {
            warnOnce("phase-" + phase, "Unknown render phase " + phase + ", falling back to SOLID");
            renderPhase = SubmitRenderPhases.SOLID;
        }
        if (renderPhase == SubmitRenderPhases.TRANSLUCENT_BLOCKS_AND_ITEMS && !(node instanceof TranslucentSubmit)) {
            warnOnce("translucent-type-" + node.getClass().getName(),
                  "Node " + node.getClass().getSimpleName() + " is not a TranslucentSubmit; routing to TRANSLUCENT_CUSTOM_GEOMETRY");
            renderPhase = SubmitRenderPhases.TRANSLUCENT_CUSTOM_GEOMETRY;
        }
        try {
            ordered.submitCustom((SubmitRenderPhase) renderPhase, node);
        } catch (RuntimeException e) {
            warnOnce("fail-" + phase + "-" + node.getClass().getName(),
                  "Custom submit " + node.getClass().getName() + " in phase " + phase + " failed: " + e);
        }
    }

    private static SubmitRenderPhase<?> phaseFor(RenderPhaseKey<?> key) {
        if (key == null || key.id() == null) {
            return null;
        }
        return switch (key.id().getPath()) {
            case "solid" -> SubmitRenderPhases.SOLID;
            case "outline" -> SubmitRenderPhases.OUTLINE;
            case "shape_outlines" -> SubmitRenderPhases.SHAPE_OUTLINES;
            case "after_terrain" -> SubmitRenderPhases.AFTER_TERRAIN;
            case "translucent_blocks_and_items" -> SubmitRenderPhases.TRANSLUCENT_BLOCKS_AND_ITEMS;
            case "translucent_custom_geometry" -> SubmitRenderPhases.TRANSLUCENT_CUSTOM_GEOMETRY;
            default -> null;
        };
    }

    private static void warnOnce(String key, String message) {
        if (WARNED.add(key)) {
            LOGGER.warn(message);
        }
    }
}
