package io.github.joelyeen.mekanismfabric.compat.client;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import io.github.joelyeen.mekanismfabric.compat.NeoForge;
import io.github.joelyeen.mekanismfabric.compat.client.event.RegisterRenderPipelinesEvent;
import io.github.joelyeen.mekanismfabric.compat.client.event.RegisterTextureAtlasesEvent;
import io.github.joelyeen.mekanismfabric.compat.client.event.RenderGuiLayerEvent;
import io.github.joelyeen.mekanismfabric.compat.client.event.sound.SoundEngineLoadEvent;
import io.github.joelyeen.mekanismfabric.compat.client.gui.VanillaGuiLayers;
import io.github.joelyeen.mekanismfabric.compat.registry.CompatBootstrap;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.oit.OitPipelineSet;
import net.minecraft.client.resources.model.sprite.AtlasManager;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/**
 * Bridges client registrations that are consumed directly by vanilla classes through mixins (atlas list extension,
 * render pipelines) or that need special hook placement (crosshair HUD layer events, sound engine lifecycle event).
 * {@link #init()} runs once from {@code ClientBootstrap.init()} after upstream client listeners are registered.
 */
public final class ClientEventBridge {

    private static final Object ATLAS_LOCK = new Object();
    private static volatile boolean ready;
    private static volatile boolean pipelinesPosted;
    @Nullable
    private static volatile SoundEngine lastSoundEngine;
    @Nullable
    private static volatile List<AtlasManager.AtlasConfig> modAtlases;

    private ClientEventBridge() {
    }

    public static synchronized void init() {
        if (ready) {
            return;
        }
        postRenderPipelines();
        registerCrosshairHook();
        ready = true;
        SoundEngine pending = lastSoundEngine;
        if (pending != null) {
            postSoundEngineLoad(pending);
        }
    }

    public static boolean isReady() {
        return ready;
    }

    /** Called by the SoundEngine hook (or safely callable later); delivers SoundEngineLoadEvent once per engine instance. */
    public static void soundEngineCreated(SoundEngine engine) {
        if (engine == null) {
            return;
        }
        lastSoundEngine = engine;
        if (ready) {
            postSoundEngineLoad(engine);
        }
    }

    /** Called by {@code AtlasManagerRegisterMixin} with vanilla's atlas list; returns the merged list of vanilla + modded atlases. */
    public static List<AtlasManager.AtlasConfig> withModAtlases(List<AtlasManager.AtlasConfig> vanilla) {
        List<AtlasManager.AtlasConfig> extra = modAtlases;
        if (extra == null) {
            synchronized (ATLAS_LOCK) {
                extra = modAtlases;
                if (extra == null) {
                    RegisterTextureAtlasesEvent event = new RegisterTextureAtlasesEvent();
                    CompatBootstrap.MOD_BUS.post(event);
                    extra = List.copyOf(event.atlases());
                    modAtlases = extra;
                }
            }
        }
        if (extra.isEmpty()) {
            return vanilla == null ? List.of() : vanilla;
        }
        List<AtlasManager.AtlasConfig> merged = new ArrayList<>(vanilla == null ? List.of() : vanilla);
        Set<Identifier> present = new HashSet<>();
        for (AtlasManager.AtlasConfig config : merged) {
            present.add(config.textureId());
        }
        for (AtlasManager.AtlasConfig config : extra) {
            if (config != null && present.add(config.textureId())) {
                merged.add(config);
            }
        }
        return List.copyOf(merged);
    }

    private static void postRenderPipelines() {
        if (pipelinesPosted) {
            return;
        }
        pipelinesPosted = true;
        RegisterRenderPipelinesEvent event = new RegisterRenderPipelinesEvent();
        CompatBootstrap.MOD_BUS.post(event);
        for (RenderPipeline pipeline : event.pipelines()) {
            if (pipeline != null) {
                RenderPipelines.register(pipeline);
            }
        }
        for (OitPipelineSet set : event.oitSets()) {
            if (set != null) {
                RenderPipelines.register(set);
            }
        }
    }

    private static void registerCrosshairHook() {
        try {
            HudElementRegistry.replaceElement(VanillaHudElements.CROSSHAIR, original -> (graphics, tracker) -> {
                RenderGuiLayerEvent.Pre pre = new RenderGuiLayerEvent.Pre(VanillaGuiLayers.CROSSHAIR);
                if (!NeoForge.EVENT_BUS.post(pre).isCanceled()) {
                    original.extractRenderState(graphics, tracker);
                }
                NeoForge.EVENT_BUS.post(new RenderGuiLayerEvent.Post(VanillaGuiLayers.CROSSHAIR));
            });
        } catch (RuntimeException e) {
            io.github.joelyeen.mekanismfabric.Mekanism.LOGGER.warn("Could not hook the crosshair HUD element", e);
        }
    }

    private static synchronized void postSoundEngineLoad(SoundEngine engine) {
        //Avoid duplicate deliveries when soundEngineCreated is invoked again for the same instance after init.
        if (postedEngines.contains(engine)) {
            return;
        }
        postedEngines.add(engine);
        CompatBootstrap.MOD_BUS.post(new SoundEngineLoadEvent(engine));
    }

    private static final Set<SoundEngine> postedEngines = java.util.Collections.synchronizedSet(
          java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>()));
}
