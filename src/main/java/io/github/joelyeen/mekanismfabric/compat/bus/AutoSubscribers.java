package io.github.joelyeen.mekanismfabric.compat.bus;

import io.github.joelyeen.mekanismfabric.compat.NeoForge;
import io.github.joelyeen.mekanismfabric.compat.registry.CompatBootstrap;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Explicit registry of the {@link EventBusSubscriber} classes of the base Mekanism mod.
 * The lists below cover 100% of the {@code @EventBusSubscriber(modid = Mekanism.MODID)} classes with
 * {@code @SubscribeEvent} methods in {@code ported/java} and {@code src/main/java} (11 total: 6 side-agnostic + 5 Dist.CLIENT;
 * {@code SoundHandler} carries no subscriber annotations).
 * <ul>
 *     <li>{@code CLASSES}: all side-agnostic (empty value) subscribers, registered on common init for both physical sides.</li>
 *     <li>{@code CLIENT_CLASSES}: all {@code Dist.CLIENT} subscribers (including {@code mekanism.client.ClientRegistration}),
 *     registered only on client init before client events fire, so dedicated servers never load client-only classes.</li>
 * </ul>
 * Addon subscribers ({@code mekanismgenerators}, {@code mekanismtools}) are registered by their own
 * {@code mekanism_addon_client} entrypoints, so they are excluded here to prevent duplicate handlers.
 */
public final class AutoSubscribers {

    private static final Logger LOGGER = LoggerFactory.getLogger("Mekanism/AutoSubscribers");

    private static final List<String> CLASSES = List.of(
          "mekanism.common.world.QueuedRegenLevelData",
          "mekanism.common.lib.transmitter.TransmitterNetworkRegistry",
          "mekanism.common.lib.inventory.personalstorage.PersonalStorageManager",
          "mekanism.common.lib.radiation.PlayerExposure",
          "mekanism.common.lib.radiation.MeltdownLevelData",
          "mekanism.common.lib.multiblock.MultiblockManager"
    );

    private static final List<String> CLIENT_CLASSES = List.of(
          "mekanism.client.ClientRegistration",
          "mekanism.client.MekanismClient",
          "mekanism.client.render.MekanismRenderPipelines",
          "mekanism.client.render.MekanismRenderer",
          "mekanism.client.render.outline.Outlines"
    );

    private static volatile boolean commonRegistered;
    private static volatile boolean clientRegistered;

    private AutoSubscribers() {
    }

    /** Registers all common (side-agnostic) subscribers on both the game bus and the mod bus. */
    public static void registerAll() {
        synchronized (AutoSubscribers.class) {
            if (commonRegistered) {
                return;
            }
            commonRegistered = true;
        }
        registerAll(CLASSES);
    }

    /** Registers all {@code Dist.CLIENT} subscribers. Call once from client bootstrap before client events fire. */
    public static void registerClient() {
        synchronized (AutoSubscribers.class) {
            if (clientRegistered) {
                return;
            }
            clientRegistered = true;
        }
        registerAll(CLIENT_CLASSES);
    }

    /** Subscriber classes mix game bus and mod bus methods, so register on both; each bus only dispatches its own events. */
    private static void registerAll(List<String> names) {
        for (String name : names) {
            Class<?> clazz;
            try {
                clazz = Class.forName(name, true, AutoSubscribers.class.getClassLoader());
            } catch (ClassNotFoundException | LinkageError e) {
                LOGGER.warn("Skipping unavailable subscriber {}: {}", name, e.toString());
                continue;
            }
            try {
                NeoForge.EVENT_BUS.register(clazz);
            } catch (RuntimeException e) {
                LOGGER.warn("Failed to register {} on game bus", name, e);
            }
            try {
                CompatBootstrap.MOD_BUS.register(clazz);
            } catch (RuntimeException e) {
                LOGGER.warn("Failed to register {} on mod bus", name, e);
            }
        }
    }
}
