package io.github.joelyeen.mekanismfabric.compat.registry;

import io.github.joelyeen.mekanismfabric.compat.NeoForge;
import io.github.joelyeen.mekanismfabric.compat.attachment.AttachmentType;
import io.github.joelyeen.mekanismfabric.compat.bus.IEventBus;
import io.github.joelyeen.mekanismfabric.compat.bus.SimpleEventBus;
import io.github.joelyeen.mekanismfabric.compat.capabilities.CapabilityRegistry;
import io.github.joelyeen.mekanismfabric.compat.capabilities.RegisterCapabilitiesEvent;
import io.github.joelyeen.mekanismfabric.compat.common.NeoForgeMod;
import io.github.joelyeen.mekanismfabric.compat.common.world.chunk.RegisterTicketControllersEvent;
import io.github.joelyeen.mekanismfabric.compat.crafting.CompoundIngredient;
import io.github.joelyeen.mekanismfabric.compat.crafting.DataComponentIngredient;
import io.github.joelyeen.mekanismfabric.compat.crafting.DifferenceIngredient;
import io.github.joelyeen.mekanismfabric.compat.datamaps.RegisterDataMapTypesEvent;
import io.github.joelyeen.mekanismfabric.compat.events.AddServerReloadListenersEvent;
import io.github.joelyeen.mekanismfabric.compat.events.EntityAttributeCreationEvent;
import io.github.joelyeen.mekanismfabric.compat.events.RegisterCauldronInteractionEvent;
import io.github.joelyeen.mekanismfabric.compat.events.RegisterSpawnPlacementsEvent;
import io.github.joelyeen.mekanismfabric.compat.events.RegisterTooltipAppendersEvent;
import io.github.joelyeen.mekanismfabric.compat.events.ServerEventBridge;
import io.github.joelyeen.mekanismfabric.compat.fluids.display.FluidSlotDisplays;
import io.github.joelyeen.mekanismfabric.compat.fml.FMLCommonSetupEvent;
import io.github.joelyeen.mekanismfabric.compat.fml.InterModEnqueueEvent;
import io.github.joelyeen.mekanismfabric.compat.network.RegisterPayloadHandlersEvent;
import io.github.joelyeen.mekanismfabric.compat.permission.PermissionGatherEvent;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.event.lifecycle.v1.CommonLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityDataRegistry;
import net.fabricmc.fabric.api.recipe.v1.ingredient.CustomIngredientSerializer;
import net.fabricmc.fabric.api.recipe.v1.sync.RecipeSynchronization;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.EntityDataSerializer;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.crafting.RecipeSerializer;

/**
 * Orchestrates the mod-bus lifecycle for the Fabric port.
 *
 * <p>Ported code registers its lifecycle listeners on {@link #MOD_BUS}. The Fabric common entrypoint
 * runs once all listeners are attached and calls {@link #fireRegistration()}.</p>
 */
public final class CompatBootstrap {

    public static final IEventBus MOD_BUS = new SimpleEventBus();

    private static final List<ResourceKey<? extends Registry<?>>> FIRST = List.of(
          NeoForgeRegistries.Keys.FLUID_TYPES,
          Registries.SOUND_EVENT,
          Registries.DATA_COMPONENT_TYPE,
          Registries.MOB_EFFECT,
          Registries.ATTRIBUTE,
          Registries.FLUID,
          Registries.BLOCK,
          Registries.ITEM
    );

    private CompatBootstrap() {
    }

    public static void fireRegistration() {
        NeoForgeRegistries.init();
        NeoForgeMod.init();
        FluidSlotDisplays.register(MOD_BUS);

        MOD_BUS.post(new NewRegistryEvent());
        MOD_BUS.post(new NewDatapackRegistryEvent());
        MOD_BUS.post(new RegisterDataMapTypesEvent());

        fireRegistryEventsInOrder();

        registerEntityDataSerializers();
        bindAttachmentTypes();

        MOD_BUS.post(new RegisterSpawnPlacementsEvent());
        MOD_BUS.post(new EntityAttributeCreationEvent());

        registerCustomIngredients();
        syncRecipeSerializers();

        MOD_BUS.post(new RegisterCapabilitiesEvent());
        CapabilityRegistry.freeze();
        CapabilityRegistry.logChemicalSummary();
        hookHolderSetInvalidation();

        MOD_BUS.post(new RegisterPayloadHandlersEvent());
        MOD_BUS.post(new RegisterTooltipAppendersEvent());
        MOD_BUS.post(new FMLCommonSetupEvent());
        MOD_BUS.post(new InterModEnqueueEvent());
        MOD_BUS.post(new RegisterTicketControllersEvent());
        MOD_BUS.post(new RegisterCauldronInteractionEvent.Interaction());

        NeoForge.EVENT_BUS.post(new PermissionGatherEvent.Nodes());
        ServerEventBridge.init();
        // Mekanism's recipe cache manager is created during common setup.
        NeoForge.EVENT_BUS.post(new AddServerReloadListenersEvent());
    }

    private static void fireRegistryEventsInOrder() {
        Set<Identifier> fired = new HashSet<>();

        // Modded registries (chemicals, etc.) first, mirroring NeoForge's registry event ordering.
        for (Registry<?> registry : BuiltInRegistries.REGISTRY) {
            Identifier id = registry.key().identifier();
            String namespace = id.getNamespace();
            if (!"minecraft".equals(namespace)
                  && !registry.key().equals(NeoForgeRegistries.Keys.FLUID_TYPES)
                  && fired.add(id)) {
                MOD_BUS.post(new RegisterEvent(registry.key(), registry));
            }
        }

        // Foundational vanilla registries needed while constructing later objects.
        for (ResourceKey<? extends Registry<?>> key : FIRST) {
            Registry<?> registry = BuiltInRegistries.REGISTRY.getValue(key.identifier());
            if (registry != null && fired.add(key.identifier())) {
                MOD_BUS.post(new RegisterEvent(registry.key(), registry));
            }
        }

        // Everything else.
        for (Registry<?> registry : BuiltInRegistries.REGISTRY) {
            if (fired.add(registry.key().identifier())) {
                MOD_BUS.post(new RegisterEvent(registry.key(), registry));
            }
        }
    }

    private static void registerEntityDataSerializers() {
        for (EntityDataSerializer<?> serializer : NeoForgeRegistries.ENTITY_DATA_SERIALIZERS) {
            FabricEntityDataRegistry.register(NeoForgeRegistries.ENTITY_DATA_SERIALIZERS.getKey(serializer), serializer);
        }
    }

    private static void bindAttachmentTypes() {
        for (AttachmentType<?> type : NeoForgeRegistries.ATTACHMENT_TYPES) {
            type.bind(NeoForgeRegistries.ATTACHMENT_TYPES.getKey(type));
        }
    }

    private static void registerCustomIngredients() {
        CustomIngredientSerializer.register(CompoundIngredient.SERIALIZER);
        CustomIngredientSerializer.register(DifferenceIngredient.SERIALIZER);
        CustomIngredientSerializer.register(DataComponentIngredient.SERIALIZER);
    }

    /**
     * Fabric syncs recipe serializers to clients only when explicitly opted in, and JEI on 26.3 reads its entire
     * recipe map from Fabric's {@code ClientRecipeSynchronizedEvent}. JEI's own server opt-in covers only
     * {@code minecraft:*} serializers, so a server without JEI (or a server with other mods that do not opt in) would
     * otherwise leave client JEI without vanilla or Mekanism machine recipes. Opt in every registered serializer that
     * has a network {@code StreamCodec}, matching NeoForge's network-sync semantics. Fabric stores these in a
     * reference set, so duplicate calls (e.g. also from JEI) are deduplicated.
     */
    private static void syncRecipeSerializers() {
        syncAllRecipeSerializers();
        // Re-scan before Fabric's own recipe_sync phase so serializers registered by later-init mods are included too.
        ServerLifecycleEvents.SYNC_DATA_PACK_CONTENTS.register(
              net.fabricmc.fabric.api.event.Event.DEFAULT_PHASE,
              (player, joined) -> syncAllRecipeSerializers());
    }

    public static void syncAllRecipeSerializers() {
        Registry<RecipeSerializer<?>> serializers = BuiltInRegistries.RECIPE_SERIALIZER;
        int count = 0;
        for (RecipeSerializer<?> serializer : serializers) {
            try {
                if (serializer.streamCodec() != null) {
                    RecipeSynchronization.synchronizeRecipeSerializer(serializer);
                    count++;
                }
            } catch (RuntimeException e) {
                Identifier id = serializers.getKey(serializer);
                io.github.joelyeen.mekanismfabric.Mekanism.LOGGER.warn("Failed to opt recipe serializer {} into Fabric sync: {}", id, e.toString());
            }
        }
        io.github.joelyeen.mekanismfabric.Mekanism.LOGGER.info("Opted {} recipe serializers into Fabric sync", count);
    }

    private static void hookHolderSetInvalidation() {
        CommonLifecycleEvents.TAGS_LOADED.register((registries, client) ->
              io.github.joelyeen.mekanismfabric.compat.registry.holdersets.OrHolderSet.invalidateAll());
        ServerLifecycleEvents.SERVER_STOPPED.register(server ->
              io.github.joelyeen.mekanismfabric.compat.registry.holdersets.OrHolderSet.invalidateAll());
    }
}
