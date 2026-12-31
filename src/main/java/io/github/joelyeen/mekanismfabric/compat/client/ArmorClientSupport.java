package io.github.joelyeen.mekanismfabric.compat.client;

import io.github.joelyeen.mekanismfabric.compat.client.extensions.common.RegisterClientExtensionsEvent;
import io.github.joelyeen.mekanismfabric.compat.client.model.obj.ObjArmorModels;
import io.github.joelyeen.mekanismfabric.compat.registry.CompatBootstrap;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import mekanism.client.render.layer.MekanismArmorLayer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.PlayerModelType;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Connects Mekanism's worn-gear rendering to native Fabric client hooks:
 * <ul>
 *   <li>publishes {@link RegisterClientExtensionsEvent} on the mod bus once before renderers/models need {@code IClientItemExtensions};</li>
 *   <li>collects every living/player renderer built by vanilla through Fabric's {@link LivingEntityRenderLayerRegistrationCallback}
 *       (invoked directly from the mixin into {@code EntityRenderers}, no reflection or dynamic proxies);</li>
 *   <li>fires the compat {@link io.github.joelyeen.mekanismfabric.compat.client.event.EntityRenderersEvent.AddLayers} mod-bus event
 *       once all initial renderers exist (satisfying upstream {@code ClientRegistration#addLayers}), and guarantees every renderer
 *       with an exact vanilla {@link HumanoidArmorLayer} also has a {@link MekanismArmorLayer} — without ever adding a duplicate;</li>
 *   <li>invalidates parsed OBJ caches on every client resource reload via Fabric's resource manager.</li>
 * </ul>
 */
public final class ArmorClientSupport {

    private static final Logger LOGGER = LoggerFactory.getLogger("mekanism/armor");
    private static final Object LOCK = new Object();
    private static final List<LivingEntityRenderer<?, ?, ?>> RENDERERS = new ArrayList<>();
    private static final Map<EntityType<?>, LivingEntityRenderer<?, ?, ?>> BY_TYPE = new LinkedHashMap<>();
    private static final List<AvatarRenderer<AbstractClientPlayer>> PLAYER_RENDERERS = new ArrayList<>();

    private static volatile boolean initialized;
    private static volatile boolean extensionsPosted;
    private static volatile boolean initialLayersPosted;
    private static volatile EntityRendererProvider.@Nullable Context context;

    private ArmorClientSupport() {
    }

    public static void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        LivingEntityRenderLayerRegistrationCallback.EVENT.register(ArmorClientSupport::onRegisterLayers);
        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).addReloadListener(new SimpleSynchronousResourceReloadListener() {
            @Override
            public Identifier getFabricId() {
                return Identifier.fromNamespaceAndPath("mekanism", "compat_obj_cache");
            }

            @Override
            public void onResourceManagerReload(ResourceManager manager) {
                onResourcesReloaded();
            }
        });
        postClientExtensions();
        ClientLifecycleEvents.CLIENT_STARTED.register(client -> {
            postClientExtensions();
            postInitialAddLayers();
        });
    }

    /** Idempotent; also safe to call from elsewhere if another bootstrap needs the extensions earlier. */
    public static synchronized void postClientExtensions() {
        if (extensionsPosted) {
            return;
        }
        extensionsPosted = true;
        CompatBootstrap.MOD_BUS.post(new RegisterClientExtensionsEvent());
    }

    /** Clears cached OBJ geometry; safe to call from any resource reload thread. */
    public static void onResourcesReloaded() {
        ObjArmorModels.clear();
        ObjArmorModels.clearBlock();
    }

    private static void onRegisterLayers(EntityType<? extends LivingEntity> entityType, LivingEntityRenderer<?, ?, ?> renderer,
          LivingEntityRenderLayerRegistrationCallback.RegistrationHelper helper, EntityRendererProvider.Context providerContext) {
        if (context == null) {
            context = providerContext;
        }
        if (initialLayersPosted) {
            //Renderers rebuilt after startup (e.g. resource pack reload): attach directly on the render thread, guarded against duplicates.
            EntityRendererProvider.Context ctx = context;
            runOnRenderThread(() -> ensureArmorLayer(renderer, ctx));
            return;
        }
        synchronized (LOCK) {
            if (!RENDERERS.contains(renderer)) {
                RENDERERS.add(renderer);
            }
            BY_TYPE.putIfAbsent(entityType, renderer);
            if (entityType == EntityTypes.PLAYER && renderer instanceof AvatarRenderer<?> avatar) {
                @SuppressWarnings("unchecked")
                AvatarRenderer<AbstractClientPlayer> playerRenderer = (AvatarRenderer<AbstractClientPlayer>) avatar;
                if (!PLAYER_RENDERERS.contains(playerRenderer)) {
                    PLAYER_RENDERERS.add(playerRenderer);
                }
            }
        }
    }

    private static void postInitialAddLayers() {
        List<LivingEntityRenderer<?, ?, ?>> all;
        Map<EntityType<?>, LivingEntityRenderer<?, ?, ?>> byType;
        List<AvatarRenderer<AbstractClientPlayer>> avatars;
        synchronized (LOCK) {
            all = new ArrayList<>(RENDERERS);
            byType = new LinkedHashMap<>(BY_TYPE);
            avatars = new ArrayList<>(PLAYER_RENDERERS);
            initialLayersPosted = true;
        }
        EntityRendererProvider.Context ctx = context;
        if (ctx != null) {
            Set<PlayerModelType> skins = new LinkedHashSet<>(Set.of(PlayerModelType.values()));
            List<PlayerModelType> skinList = new ArrayList<>(skins);
            //Return each distinct AvatarRenderer for at most one skin key so listeners visiting every skin never touch one renderer twice.
            FunctionPlayerRenderers playerLookup = new FunctionPlayerRenderers(avatars, skinList);
            Set<EntityType<?>> types = new LinkedHashSet<>(byType.keySet());
            types.remove(EntityTypes.PLAYER);
            try {
                io.github.joelyeen.mekanismfabric.compat.client.event.EntityRenderersEvent.AddLayers event =
                      new io.github.joelyeen.mekanismfabric.compat.client.event.EntityRenderersEvent.AddLayers(
                            skins, types, playerLookup::forSkin, byType::get, ctx);
                CompatBootstrap.MOD_BUS.post(event);
            } catch (RuntimeException e) {
                LOGGER.error("Failed to dispatch EntityRenderersEvent.AddLayers", e);
            }
        }
        for (LivingEntityRenderer<?, ?, ?> renderer : all) {
            ensureArmorLayer(renderer, ctx);
        }
    }

    /** Maps distinct avatar renderers one-to-one onto skin types, returning null once each renderer was handed out. */
    private static final class FunctionPlayerRenderers {
        private final Map<PlayerModelType, AvatarRenderer<AbstractClientPlayer>> bySkin = new LinkedHashMap<>();
        private final Set<AvatarRenderer<AbstractClientPlayer>> used = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

        FunctionPlayerRenderers(List<AvatarRenderer<AbstractClientPlayer>> avatars, List<PlayerModelType> skins) {
            Set<PlayerModelType> assigned = new java.util.HashSet<>();
            for (AvatarRenderer<AbstractClientPlayer> avatar : avatars) {
                if (used.contains(avatar)) {
                    continue;
                }
                for (PlayerModelType skin : skins) {
                    if (!assigned.contains(skin) && !bySkin.containsValue(avatar)) {
                        bySkin.put(skin, avatar);
                        assigned.add(skin);
                        used.add(avatar);
                        break;
                    }
                }
            }
        }

        @Nullable
        AvatarRenderer<AbstractClientPlayer> forSkin(PlayerModelType skin) {
            return bySkin.get(skin);
        }
    }

    private static void runOnRenderThread(Runnable task) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.isSameThread()) {
            task.run();
        } else {
            mc.execute(task);
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void ensureArmorLayer(@Nullable LivingEntityRenderer<?, ?, ?> renderer, EntityRendererProvider.@Nullable Context ctx) {
        if (renderer == null || ctx == null) {
            return;
        }
        HumanoidArmorLayer vanilla = null;
        for (Object layer : renderer.layers) {
            if (layer instanceof MekanismArmorLayer) {
                return;
            }
            //Exact class match only, matching upstream: modded subclasses of HumanoidArmorLayer are left alone.
            if (layer != null && layer.getClass() == HumanoidArmorLayer.class) {
                vanilla = (HumanoidArmorLayer) layer;
            }
        }
        if (vanilla != null) {
            renderer.addLayer((RenderLayer) new MekanismArmorLayer(renderer, vanilla, ctx));
        }
    }
}
