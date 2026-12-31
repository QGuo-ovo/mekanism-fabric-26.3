package io.github.joelyeen.mekanismfabric.compat.client;

import io.github.joelyeen.mekanismfabric.compat.NeoForge;
import io.github.joelyeen.mekanismfabric.compat.bus.AutoSubscribers;
import io.github.joelyeen.mekanismfabric.compat.client.event.ClientTickEvent;
import io.github.joelyeen.mekanismfabric.compat.client.event.EntityRenderersEvent;
import io.github.joelyeen.mekanismfabric.compat.client.event.RegisterColorHandlersEvent;
import io.github.joelyeen.mekanismfabric.compat.client.event.RegisterConditionalItemModelPropertyEvent;
import io.github.joelyeen.mekanismfabric.compat.client.event.RegisterGuiLayersEvent;
import io.github.joelyeen.mekanismfabric.compat.client.event.RegisterItemModelsEvent;
import io.github.joelyeen.mekanismfabric.compat.client.event.RegisterKeyMappingsEvent;
import io.github.joelyeen.mekanismfabric.compat.client.event.RegisterMenuScreensEvent;
import io.github.joelyeen.mekanismfabric.compat.client.event.RegisterParticleProvidersEvent;
import io.github.joelyeen.mekanismfabric.compat.client.event.RegisterRecipeBookSearchCategoriesEvent;
import io.github.joelyeen.mekanismfabric.compat.client.event.RegisterSelectItemModelPropertyEvent;
import io.github.joelyeen.mekanismfabric.compat.client.event.RegisterSpecialModelRendererEvent;
import io.github.joelyeen.mekanismfabric.compat.client.event.RenderGuiLayerEvent;
import io.github.joelyeen.mekanismfabric.compat.client.events.ClientPlayerNetworkEvent;
import io.github.joelyeen.mekanismfabric.compat.client.gui.HudHeights;
import io.github.joelyeen.mekanismfabric.compat.client.gui.VanillaGuiLayers;
import io.github.joelyeen.mekanismfabric.compat.config.ConfigManager;
import io.github.joelyeen.mekanismfabric.compat.fml.FMLClientSetupEvent;
import io.github.joelyeen.mekanismfabric.compat.network.RecipeSync;
import io.github.joelyeen.mekanismfabric.compat.registry.CompatBootstrap;
import java.util.HashSet;
import java.util.Set;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.BlockColorRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.network.Connection;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Native Fabric client bootstrap: runs mod-bus client registration events once (after mod listeners and addon client
 * entrypoints exist), applies their results directly through Fabric's official client registries, and bridges Fabric's
 * lifecycle, tick, connection and HUD callbacks onto Mekanism's game event bus on the client main thread.
 */
public final class ClientBootstrap {

    private static final Logger LOGGER = LoggerFactory.getLogger("mekanism/client-bootstrap");

    public static RegisterMenuScreensEvent menuScreens;
    public static RegisterGuiLayersEvent guiLayers;
    public static RegisterParticleProvidersEvent particleProviders;

    private static boolean initialized;
    private static boolean hudResetRegistered;
    @Nullable
    private static volatile Connection activeConnection;
    @Nullable
    private static LocalPlayer lastSeenPlayer;

    private ClientBootstrap() {
    }

    public static void init() {
        if (initialized) {
            return;
        }
        initialized = true;

        //Must run first so @EventBusSubscriber client classes (ClientRegistration, MekanismRenderer, Outlines, ...) receive mod-bus posts.
        AutoSubscribers.registerClient();
        new mekanism.client.MekanismClient(new io.github.joelyeen.mekanismfabric.compat.config.ModContainer(io.github.joelyeen.mekanismfabric.Mekanism.MOD_ID), CompatBootstrap.MOD_BUS);

        //Pipelines, atlas additions and the crosshair hook must be in place before the first shader/model/atlas bake.
        ClientEventBridge.init();
        ArmorClientSupport.init();

        registerKeyMappings();
        registerRenderers();
        CompatBootstrap.MOD_BUS.post(new EntityRenderersEvent.RegisterLayerDefinitions());
        registerMenuScreens();
        registerGuiLayers();
        registerModelTypes();
        registerBlockTints();
        registerRecipeBookCategories();

        //Particle providers are collected first because ClientEffects registers them with Fabric's ParticleProviderRegistry.
        particleProviders = new RegisterParticleProvidersEvent();
        CompatBootstrap.MOD_BUS.post(particleProviders);
        io.github.joelyeen.mekanismfabric.compat.client.effects.ClientEffects.init();

        CompatBootstrap.MOD_BUS.post(new io.github.joelyeen.mekanismfabric.compat.client.event.RegisterFluidModelsEvent());
        registerMilkFallback();

        registerConnectionCallbacks();
        registerTickCallbacks();

        //FMLClientSetupEvent constructs per-instance handlers on NeoForge.EVENT_BUS; post exactly once, on the client thread.
        ClientLifecycleEvents.CLIENT_STARTED.register(client -> CompatBootstrap.MOD_BUS.post(new FMLClientSetupEvent()));
    }

    private static void registerKeyMappings() {
        RegisterKeyMappingsEvent keys = new RegisterKeyMappingsEvent();
        CompatBootstrap.MOD_BUS.post(keys);
        Set<String> seen = new HashSet<>();
        for (KeyMapping mapping : keys.mappings()) {
            if (mapping == null || !seen.add(mapping.getName())) {
                continue;
            }
            try {
                KeyMappingHelper.registerKeyMapping(mapping);
            } catch (RuntimeException e) {
                LOGGER.error("Failed to register key mapping {}", mapping.getName(), e);
            }
        }
    }

    private static void registerRenderers() {
        EntityRenderersEvent.RegisterRenderers renderers = new EntityRenderersEvent.RegisterRenderers();
        CompatBootstrap.MOD_BUS.post(renderers);
        for (EntityRenderersEvent.RegisterRenderers.EntityEntry<?> entry : renderers.entities()) {
            try {
                registerEntity(entry);
            } catch (RuntimeException e) {
                LOGGER.error("Failed to register entity renderer for {}", entry.type(), e);
            }
        }
        for (EntityRenderersEvent.RegisterRenderers.BlockEntityEntry<?, ?> entry : renderers.blockEntities()) {
            try {
                registerBlockEntity(entry);
            } catch (RuntimeException e) {
                LOGGER.error("Failed to register block entity renderer for {}", entry.type(), e);
            }
        }
    }

    private static void registerMenuScreens() {
        menuScreens = new RegisterMenuScreensEvent();
        CompatBootstrap.MOD_BUS.post(menuScreens);
        for (RegisterMenuScreensEvent.Entry<?, ?> entry : menuScreens.entries()) {
            try {
                registerScreen(entry);
            } catch (RuntimeException e) {
                LOGGER.error("Failed to register menu screen for {}", entry.type(), e);
            }
        }
    }

    private static void registerGuiLayers() {
        guiLayers = new RegisterGuiLayersEvent();
        CompatBootstrap.MOD_BUS.post(guiLayers);
        for (RegisterGuiLayersEvent.Entry entry : guiLayers.entries()) {
            try {
                registerLayer(entry);
            } catch (RuntimeException e) {
                LOGGER.error("Failed to register HUD layer {}", entry.id(), e);
            }
        }
    }

    private static void registerModelTypes() {
        var items = new RegisterItemModelsEvent();
        CompatBootstrap.MOD_BUS.post(items);
        items.entries().forEach(e -> ModelTypeRegistry.put(ModelTypeRegistry.ITEM_MODELS, e.id(), e.codec()));

        var special = new RegisterSpecialModelRendererEvent();
        CompatBootstrap.MOD_BUS.post(special);
        special.entries().forEach(e -> ModelTypeRegistry.put(ModelTypeRegistry.SPECIAL_RENDERERS, e.id(), e.codec()));

        var tints = new RegisterColorHandlersEvent.ItemTintSources();
        CompatBootstrap.MOD_BUS.post(tints);
        tints.entries().forEach(e -> ModelTypeRegistry.put(ModelTypeRegistry.TINT_SOURCES, e.id(), e.codec()));

        var select = new RegisterSelectItemModelPropertyEvent();
        CompatBootstrap.MOD_BUS.post(select);
        select.entries().forEach(e -> ModelTypeRegistry.put(ModelTypeRegistry.SELECT_PROPERTIES, e.id(), e.type()));

        var conditional = new RegisterConditionalItemModelPropertyEvent();
        CompatBootstrap.MOD_BUS.post(conditional);
        conditional.entries().forEach(e -> ModelTypeRegistry.put(ModelTypeRegistry.CONDITIONAL_PROPERTIES, e.id(), e.codec()));
    }

    private static void registerBlockTints() {
        //Fabric's native BlockColorRegistry runs before BlockColors is built, so tint caches and coloring properties see modded tints.
        RegisterColorHandlersEvent.BlockTintSources tints = new RegisterColorHandlersEvent.BlockTintSources();
        CompatBootstrap.MOD_BUS.post(tints);
        for (RegisterColorHandlersEvent.BlockTintSources.Entry entry : tints.entries()) {
            try {
                BlockColorRegistry.register(entry.sources(), entry.blocks());
            } catch (RuntimeException e) {
                LOGGER.error("Failed to register block tint sources for {} blocks", entry.blocks().length, e);
            }
        }
    }

    private static void registerRecipeBookCategories() {
        RegisterRecipeBookSearchCategoriesEvent event = new RegisterRecipeBookSearchCategoriesEvent();
        CompatBootstrap.MOD_BUS.post(event);
        RecipeBookManager.update(event.categories());
    }

    private static void registerMilkFallback() {
        try {
            FluidTextureFallback.Entry milk = new FluidTextureFallback.Entry(
                  Identifier.fromNamespaceAndPath("mekanism", "mek_liquid/liquid"),
                  Identifier.fromNamespaceAndPath("mekanism", "mek_liquid/liquid_flow"),
                  0xFFF2F2EA);
            if (io.github.joelyeen.mekanismfabric.compat.common.NeoForgeMod.MILK.get() != null) {
                FluidTextureFallback.register(io.github.joelyeen.mekanismfabric.compat.common.NeoForgeMod.MILK.get(), milk);
            }
            if (io.github.joelyeen.mekanismfabric.compat.common.NeoForgeMod.FLOWING_MILK.get() != null) {
                FluidTextureFallback.register(io.github.joelyeen.mekanismfabric.compat.common.NeoForgeMod.FLOWING_MILK.get(), milk);
            }
        } catch (RuntimeException | LinkageError e) {
            LOGGER.warn("Could not register milk fluid texture fallback", e);
        }
    }

    private static void registerConnectionCallbacks() {
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) ->
              runOnClientThread(() -> {
                  Connection connection = handler.getConnection();
                  activeConnection = connection;
                  lastSeenPlayer = client.player;
                  NeoForge.EVENT_BUS.post(new ClientPlayerNetworkEvent.LoggingIn(connection));
              }));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) ->
              runOnClientThread(() -> {
                  Connection connection = handler.getConnection();
                  if (activeConnection != null || lastSeenPlayer != null) {
                      NeoForge.EVENT_BUS.post(new ClientPlayerNetworkEvent.LoggingOut(connection));
                  }
                  activeConnection = null;
                  lastSeenPlayer = null;
                  ConfigManager.resetSynced();
                  RecipeSync.resetClient();
              }));
    }

    private static void registerTickCallbacks() {
        //Fabric client tick callbacks fire on the client thread; never re-queue them (would lose tick phase ordering).
        ClientTickEvents.START_CLIENT_TICK.register(client -> {
            if (NeoForge.hasListeners(ClientTickEvent.Pre.class)) {
                NeoForge.EVENT_BUS.post(new ClientTickEvent.Pre());
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (NeoForge.hasListeners(ClientTickEvent.Post.class)) {
                NeoForge.EVENT_BUS.post(new ClientTickEvent.Post());
            }
            LocalPlayer current = client.player;
            LocalPlayer previous = lastSeenPlayer;
            if (current != previous) {
                lastSeenPlayer = current;
                if (previous != null && current != null && client.level != null) {
                    NeoForge.EVENT_BUS.post(new ClientPlayerNetworkEvent.Clone(previous, current));
                }
            }
        });
    }

    private static void runOnClientThread(Runnable task) {
        Minecraft client = Minecraft.getInstance();
        if (client.isSameThread()) {
            task.run();
        } else {
            client.execute(task);
        }
    }

    private static <M extends AbstractContainerMenu, U extends Screen & MenuAccess<M>> void registerScreen(RegisterMenuScreensEvent.Entry<M, U> entry) {
        MenuScreens.register(entry.type(), entry.constructor());
    }

    private static void registerLayer(RegisterGuiLayersEvent.Entry entry) {
        if (!hudResetRegistered) {
            hudResetRegistered = true;
            HudElementRegistry.addFirst(Identifier.fromNamespaceAndPath("mekanism", "hud_heights_reset"),
                  (graphics, tracker) -> HudHeights.reset());
        }
        HudElement element = (graphics, tracker) -> {
            if (NeoForge.hasListeners(RenderGuiLayerEvent.Pre.class)) {
                RenderGuiLayerEvent.Pre pre = new RenderGuiLayerEvent.Pre(entry.id());
                if (NeoForge.EVENT_BUS.post(pre).isCanceled()) {
                    return;
                }
            }
            entry.layer().render(graphics, tracker);
            if (NeoForge.hasListeners(RenderGuiLayerEvent.Post.class)) {
                NeoForge.EVENT_BUS.post(new RenderGuiLayerEvent.Post(entry.id()));
            }
        };
        switch (entry.position()) {
            case BELOW_ALL -> HudElementRegistry.addFirst(entry.id(), element);
            case ABOVE_ALL -> HudElementRegistry.addLast(entry.id(), element);
            case BELOW -> attachRelative(VanillaGuiLayers.fabricId(entry.other()), entry.id(), element, true);
            case ABOVE -> attachRelative(VanillaGuiLayers.fabricId(entry.other()), entry.id(), element, false);
        }
    }

    private static void attachRelative(Identifier target, Identifier id, HudElement element, boolean before) {
        try {
            if (before) {
                HudElementRegistry.attachElementBefore(target, id, element);
            } else {
                HudElementRegistry.attachElementAfter(target, id, element);
            }
        } catch (RuntimeException e) {
            LOGGER.warn("HUD anchor {} unavailable for {}, appending to HUD end instead ({})", target, id, e.toString());
            HudElementRegistry.addLast(id, element);
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void registerEntity(EntityRenderersEvent.RegisterRenderers.EntityEntry<?> entry) {
        EntityRendererRegistry.register((net.minecraft.world.entity.EntityType) entry.type(),
              (net.minecraft.client.renderer.entity.EntityRendererProvider) entry.provider());
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void registerBlockEntity(EntityRenderersEvent.RegisterRenderers.BlockEntityEntry<?, ?> entry) {
        BlockEntityRendererRegistry.register((BlockEntityType) entry.type(),
              (net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider) entry.provider());
    }
}
