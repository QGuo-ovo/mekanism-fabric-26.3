package io.github.joelyeen.mekanismfabric.compat.client.event;

import io.github.joelyeen.mekanismfabric.compat.bus.Event;
import io.github.joelyeen.mekanismfabric.compat.bus.IModBusEvent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.jspecify.annotations.Nullable;

/** Renderer and model layer registration events. */
public abstract class EntityRenderersEvent extends Event implements IModBusEvent {

    public static class RegisterRenderers extends EntityRenderersEvent {

        public record EntityEntry<T extends Entity>(EntityType<? extends T> type, EntityRendererProvider<T> provider) {
        }

        public record BlockEntityEntry<T extends BlockEntity, S extends BlockEntityRenderState>(BlockEntityType<? extends T> type,
              BlockEntityRendererProvider<T, S> provider) {
        }

        private final List<EntityEntry<?>> entities = new ArrayList<>();
        private final List<BlockEntityEntry<?, ?>> blockEntities = new ArrayList<>();

        public <T extends Entity> void registerEntityRenderer(EntityType<? extends T> type, EntityRendererProvider<T> provider) {
            entities.add(new EntityEntry<>(type, provider));
        }

        public <T extends BlockEntity, S extends BlockEntityRenderState> void registerBlockEntityRenderer(BlockEntityType<? extends T> type,
              BlockEntityRendererProvider<T, S> provider) {
            blockEntities.add(new BlockEntityEntry<>(type, provider));
        }

        public List<EntityEntry<?>> entities() {
            return entities;
        }

        public List<BlockEntityEntry<?, ?>> blockEntities() {
            return blockEntities;
        }
    }

    public static class RegisterLayerDefinitions extends EntityRenderersEvent {

        public void registerLayerDefinition(ModelLayerLocation layer, Supplier<LayerDefinition> supplier) {
            LayerDefinitions.add(layer, supplier);
            ModelLayerRegistry.registerModelLayer(layer, supplier::get);
        }
    }

    public static final class LayerDefinitions {

        private static final Map<ModelLayerLocation, Supplier<LayerDefinition>> DEFINITIONS = new LinkedHashMap<>();

        private LayerDefinitions() {
        }

        static void add(ModelLayerLocation layer, Supplier<LayerDefinition> supplier) {
            DEFINITIONS.put(layer, supplier);
        }

        public static Map<ModelLayerLocation, Supplier<LayerDefinition>> all() {
            return DEFINITIONS;
        }
    }

    public static class AddLayers extends EntityRenderersEvent {

        private final Set<PlayerModelType> skins;
        private final Set<EntityType<?>> entityTypes;
        private final Function<PlayerModelType, AvatarRenderer<AbstractClientPlayer>> playerRenderers;
        private final Function<EntityType<?>, EntityRenderer<?, ?>> renderers;
        private final EntityRendererProvider.Context context;

        public AddLayers(Set<PlayerModelType> skins, Set<EntityType<?>> entityTypes,
              Function<PlayerModelType, AvatarRenderer<AbstractClientPlayer>> playerRenderers,
              Function<EntityType<?>, EntityRenderer<?, ?>> renderers, EntityRendererProvider.Context context) {
            this.skins = skins;
            this.entityTypes = entityTypes;
            this.playerRenderers = playerRenderers;
            this.renderers = renderers;
            this.context = context;
        }

        public Set<PlayerModelType> getSkins() {
            return skins;
        }

        public Set<EntityType<?>> getEntityTypes() {
            return entityTypes;
        }

        @Nullable
        public AvatarRenderer<AbstractClientPlayer> getPlayerRenderer(PlayerModelType skin) {
            return playerRenderers.apply(skin);
        }

        @Nullable
        public EntityRenderer<?, ?> getRenderer(EntityType<?> type) {
            return renderers.apply(type);
        }

        public EntityRendererProvider.Context getContext() {
            return context;
        }
    }
}
