package io.github.joelyeen.mekanismfabric.compat.client.effects;

import io.github.joelyeen.mekanismfabric.compat.NeoForge;
import io.github.joelyeen.mekanismfabric.compat.client.ClientBootstrap;
import io.github.joelyeen.mekanismfabric.compat.client.CustomBlockOutlineRenderer;
import io.github.joelyeen.mekanismfabric.compat.client.IItemDecorator;
import io.github.joelyeen.mekanismfabric.compat.client.event.ExtractBlockOutlineRenderStateEvent;
import io.github.joelyeen.mekanismfabric.compat.client.event.RegisterFeatureRenderersEvent;
import io.github.joelyeen.mekanismfabric.compat.client.event.RegisterItemDecorationsEvent;
import io.github.joelyeen.mekanismfabric.compat.client.event.RegisterParticleGroupsEvent;
import io.github.joelyeen.mekanismfabric.compat.client.event.RegisterParticleProvidersEvent;
import io.github.joelyeen.mekanismfabric.compat.client.event.RegisterPictureInPictureRenderersEvent;
import io.github.joelyeen.mekanismfabric.compat.client.event.SubmitCustomGeometryEvent;
import io.github.joelyeen.mekanismfabric.compat.client.renderstate.RegisterRenderStateModifiersEvent;
import io.github.joelyeen.mekanismfabric.compat.registry.CompatBootstrap;
import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.client.particle.v1.ParticleProviderRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.ExtractItemDecorationsCallback;
import net.fabricmc.fabric.api.client.rendering.v1.FeatureRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.PictureInPictureRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.particle.ParticleGroup;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.BlockPos;
import net.minecraft.client.renderer.feature.FeatureRenderer;
import net.minecraft.client.renderer.feature.FeatureRendererType;
import net.minecraft.client.renderer.state.level.BlockOutlineRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Wires Mekanism's client effect registrations onto native Fabric rendering/particle APIs:
 * feature renderers, item decorations, particle providers and groups, picture-in-picture renderers,
 * entity render-state modifiers, custom block outlines and world-space custom geometry submits.
 * All callbacks registered here are invoked by Fabric on the client/render main thread.
 */
public final class ClientEffects {

    private static final Logger LOGGER = LoggerFactory.getLogger("mekanism/client-effects");

    private static final List<RegisterFeatureRenderersEvent.Entry> FEATURE_RENDERERS = new ArrayList<>();
    private static final List<RegisterParticleGroupsEvent.Entry> PARTICLE_GROUPS = new ArrayList<>();
    private static final List<RegisterPictureInPictureRenderersEvent.Entry> PIPS = new ArrayList<>();
    private static final List<PreparedModifier> PREPARED_MODIFIERS = new ArrayList<>();
    private static final Map<Item, List<IItemDecorator>> DECORATORS = new LinkedHashMap<>();
    private static final List<CustomBlockOutlineRenderer> PENDING_OUTLINES = new ArrayList<>();
    private static volatile List<ParticleRenderType> particleOrder;
    private static volatile boolean modifierWarned;
    private static volatile boolean initialized;

    private record PreparedModifier(boolean supported, String rawTypeName, BiConsumer<Object, Object> modifier) {
    }

    private ClientEffects() {
    }

    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;

        RegisterFeatureRenderersEvent features = new RegisterFeatureRenderersEvent();
        CompatBootstrap.MOD_BUS.post(features);
        FEATURE_RENDERERS.addAll(features.entries());

        RegisterParticleGroupsEvent groups = new RegisterParticleGroupsEvent();
        CompatBootstrap.MOD_BUS.post(groups);
        PARTICLE_GROUPS.addAll(groups.entries());

        RegisterPictureInPictureRenderersEvent pips = new RegisterPictureInPictureRenderersEvent();
        CompatBootstrap.MOD_BUS.post(pips);
        PIPS.addAll(pips.entries());

        RegisterRenderStateModifiersEvent modifiers = new RegisterRenderStateModifiersEvent();
        CompatBootstrap.MOD_BUS.post(modifiers);
        for (RegisterRenderStateModifiersEvent.Entry entry : modifiers.entries()) {
            String raw = entry.rendererType().getRawType().getSimpleName();
            boolean supported = raw.equals("LivingEntityRenderer") || raw.equals("EntityRenderer");
            @SuppressWarnings("unchecked")
            BiConsumer<Object, Object> modifier = (BiConsumer<Object, Object>) entry.modifier();
            PREPARED_MODIFIERS.add(new PreparedModifier(supported, raw, modifier));
        }

        RegisterItemDecorationsEvent decorations = new RegisterItemDecorationsEvent();
        CompatBootstrap.MOD_BUS.post(decorations);
        for (RegisterItemDecorationsEvent.Entry entry : decorations.entries()) {
            if (entry.item() != null && entry.decorator() != null) {
                DECORATORS.computeIfAbsent(entry.item().asItem(), key -> new ArrayList<>()).add(entry.decorator());
            }
        }

        registerFeatureRenderers();
        RegisterParticleProvidersEvent providers = ClientBootstrap.particleProviders;
        if (providers == null) {
            providers = new RegisterParticleProvidersEvent();
            CompatBootstrap.MOD_BUS.post(providers);
            ClientBootstrap.particleProviders = providers;
        }
        applyParticleProviders(providers);
        registerPips();
        if (!DECORATORS.isEmpty()) {
            ExtractItemDecorationsCallback.EVENT.register(ClientEffects::decorate);
        }
        registerOutlineHooks();
        registerCustomGeometryHook();
        LOGGER.info("Client effects: {} feature renderers, {} particle groups, {} PiPs, {} state modifiers, {} decorated items",
              FEATURE_RENDERERS.size(), PARTICLE_GROUPS.size(), PIPS.size(), PREPARED_MODIFIERS.size(), DECORATORS.size());
    }

    // ---------------------------------------------------------------- feature renderers

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void registerFeatureRenderers() {
        for (RegisterFeatureRenderersEvent.Entry entry : FEATURE_RENDERERS) {
            if (!(entry.renderer() instanceof FeatureRenderer<?> first)) {
                LOGGER.warn("Ignoring non FeatureRenderer registration: {}", entry.renderer());
                continue;
            }
            if (!(entry.type() instanceof FeatureRendererType type)) {
                LOGGER.warn("Ignoring invalid FeatureRendererType registration: {}", entry.type());
                continue;
            }
            try {
                registerFeatureTyped(type, first);
            } catch (RuntimeException e) {
                LOGGER.error("Could not register feature renderer {}", entry.renderer(), e);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static <T extends net.minecraft.client.renderer.feature.submit.SubmitNode> void registerFeatureTyped(FeatureRendererType<T> type, FeatureRenderer<?> renderer) {
        FeatureRenderer<T> first = (FeatureRenderer<T>) renderer;
        boolean[] handedOut = {false};
        Supplier<FeatureRenderer<T>> supplier = () -> {
            if (!handedOut[0]) {
                handedOut[0] = true;
                return first;
            }
            try {
                Constructor<?> ctor = first.getClass().getDeclaredConstructor();
                ctor.setAccessible(true);
                return (FeatureRenderer<T>) ctor.newInstance();
            } catch (ReflectiveOperationException | RuntimeException e) {
                //Fallback to the shared instance if a second dispatcher is ever created and there is no no-arg ctor.
                return first;
            }
        };
        FeatureRendererRegistry.register(type, supplier);
    }

    // ---------------------------------------------------------------- item decorations

    public static void decorate(GuiGraphicsExtractor graphics, Font font, ItemStack stack, int x, int y) {
        if (stack.isEmpty() || DECORATORS.isEmpty()) {
            return;
        }
        List<IItemDecorator> list = DECORATORS.get(stack.getItem());
        if (list != null) {
            for (IItemDecorator decorator : list) {
                decorator.render(graphics, font, stack, x, y);
            }
        }
    }

    // ---------------------------------------------------------------- particle groups (ParticleEngineGroupsMixin)

    /** @return the group for a modded render type, or {@code null} when vanilla should handle the type. */
    public static @Nullable ParticleGroup<?> createParticleGroup(Object renderType, ParticleEngine engine) {
        if (renderType == null) {
            return null;
        }
        for (RegisterParticleGroupsEvent.Entry entry : PARTICLE_GROUPS) {
            if (entry.type() == renderType || entry.type().equals(renderType)) {
                Object created = entry.factory().apply(engine);
                return created instanceof ParticleGroup<?> group ? group : null;
            }
        }
        return null;
    }

    /** Vanilla's immutable {@code RENDER_ORDER} extended with modded particle render types. */
    public static List<ParticleRenderType> particleRenderOrder(List<ParticleRenderType> vanilla) {
        if (PARTICLE_GROUPS.isEmpty()) {
            return vanilla;
        }
        List<ParticleRenderType> order = particleOrder;
        if (order == null || order.size() < vanilla.size()) {
            List<ParticleRenderType> merged = new ArrayList<>(vanilla);
            for (RegisterParticleGroupsEvent.Entry entry : PARTICLE_GROUPS) {
                if (entry.type() instanceof ParticleRenderType type && !merged.contains(type)) {
                    merged.add(type);
                }
            }
            order = List.copyOf(merged);
            particleOrder = order;
        }
        return order;
    }

    // ---------------------------------------------------------------- render state modifiers (mixins)

    public static void applyStateModifiers(Entity entity, net.minecraft.client.renderer.entity.state.@Nullable EntityRenderState state) {
        if (PREPARED_MODIFIERS.isEmpty() || state == null) {
            return;
        }
        if (state instanceof io.github.joelyeen.mekanismfabric.compat.client.inject.IEntityRenderStateExtension ext) {
            try {
                //Render states are pooled and reused; clear visibility overrides from the previous frame before applying new ones.
                ext.getModelPartVisibilityOverrides().clear();
            } catch (UnsupportedOperationException ignored) {
                //Immutable extension map: nothing to clear.
            }
        }
        if (!(entity instanceof LivingEntity)) {
            return;
        }
        for (PreparedModifier entry : PREPARED_MODIFIERS) {
            if (!entry.supported()) {
                if (!modifierWarned) {
                    modifierWarned = true;
                    LOGGER.warn("Render state modifier for {} is not supported", entry.rawTypeName());
                }
                continue;
            }
            try {
                entry.modifier().accept(entity, state);
            } catch (ClassCastException ignored) {
                //Modifier targets a narrower entity or render-state subclass (e.g. HumanoidRenderState) than this state.
            }
        }
    }

    // ---------------------------------------------------------------- custom geometry

    private static void registerCustomGeometryHook() {
        LevelRenderEvents.COLLECT_SUBMITS.register(context -> {
            if (NeoForge.hasListeners(SubmitCustomGeometryEvent.class)) {
                NeoForge.EVENT_BUS.post(new SubmitCustomGeometryEvent(context.levelState(), context.poseStack(), context.submitNodeCollector()));
            }
        });
    }

    // ---------------------------------------------------------------- block outlines

    private static void registerOutlineHooks() {
        LevelExtractionEvents.AFTER_BLOCK_OUTLINE_EXTRACTION.register((context, hit) -> {
            PENDING_OUTLINES.clear();
            LevelRenderState levelState = context.levelState();
            if (levelState == null) {
                return;
            }
            BlockOutlineRenderState outline = levelState.blockOutlineRenderState;
            if (outline == null || !(hit instanceof BlockHitResult blockHit) || context.level() == null) {
                return;
            }
            Minecraft minecraft = Minecraft.getInstance();
            BlockPos pos = outline.pos();
            Entity cameraEntity = context.camera() != null ? context.camera().entity() : null;
            CollisionContext collision = CollisionContext.of(cameraEntity != null ? cameraEntity : minecraft.player);
            BlockState blockState = context.level().getBlockState(pos);
            ExtractBlockOutlineRenderStateEvent event = new ExtractBlockOutlineRenderStateEvent(minecraft.levelExtractor, context.level(), pos,
                  blockState, blockHit, collision, outline.isTranslucent(), outline.highContrast(), context.camera(), levelState);
            if (NeoForge.EVENT_BUS.post(event).isCanceled()) {
                levelState.blockOutlineRenderState = null;
            } else {
                PENDING_OUTLINES.addAll(event.getCustomRenderers());
            }
        });
        LevelRenderEvents.BEFORE_BLOCK_OUTLINE.register((context, state) -> {
            if (state == null || PENDING_OUTLINES.isEmpty()) {
                return true;
            }
            return !runCustomOutlines(context.poseStack(), context.submitNodeCollector(), state, context.levelState());
        });
    }

    public static void setPendingOutlines(List<CustomBlockOutlineRenderer> renderers) {
        PENDING_OUTLINES.clear();
        if (renderers != null) {
            PENDING_OUTLINES.addAll(renderers);
        }
    }

    /** @return true if vanilla's own block outline should be skipped. */
    public static boolean runCustomOutlines(com.mojang.blaze3d.vertex.PoseStack poseStack, SubmitNodeCollector collector,
          BlockOutlineRenderState state, LevelRenderState levelState) {
        boolean cancelVanilla = false;
        for (CustomBlockOutlineRenderer renderer : PENDING_OUTLINES) {
            cancelVanilla |= renderer.render(state, collector, poseStack, levelState);
        }
        return cancelVanilla;
    }

    // ---------------------------------------------------------------- particle providers

    private static void applyParticleProviders(RegisterParticleProvidersEvent event) {
        if (event == null || event.entries().isEmpty()) {
            return;
        }
        ParticleProviderRegistry registry = ParticleProviderRegistry.getInstance();
        for (RegisterParticleProvidersEvent.Entry<?> entry : event.entries()) {
            registerProvider(registry, entry);
        }
        LOGGER.info("Registered {} particle providers", event.entries().size());
    }

    private static <T extends ParticleOptions> void registerProvider(ParticleProviderRegistry registry, RegisterParticleProvidersEvent.Entry<T> entry) {
        ParticleProviderRegistry.PendingParticleProvider<T> pending = sprites -> entry.registration().create(sprites);
        registry.register(entry.type(), pending);
    }

    // ---------------------------------------------------------------- picture in picture

    private static void registerPips() {
        for (RegisterPictureInPictureRenderersEvent.Entry entry : PIPS) {
            try {
                PictureInPictureRendererRegistry.register(context -> {
                    Object renderer = entry.factory().get();
                    if (!(renderer instanceof PictureInPictureRenderer<?> pip)) {
                        throw new IllegalStateException("Registered PiP factory returned non PictureInPictureRenderer: " + renderer);
                    }
                    return pip;
                });
            } catch (RuntimeException e) {
                LOGGER.error("Could not register picture-in-picture renderer {}", entry.stateType(), e);
            }
        }
        if (!PIPS.isEmpty()) {
            LOGGER.info("Registered {} picture-in-picture renderers", PIPS.size());
        }
    }
}
