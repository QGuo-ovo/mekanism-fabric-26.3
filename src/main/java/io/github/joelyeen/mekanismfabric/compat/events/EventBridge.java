package io.github.joelyeen.mekanismfabric.compat.events;

import io.github.joelyeen.mekanismfabric.compat.NeoForge;
import io.github.joelyeen.mekanismfabric.compat.common.UsernameCache;
import io.github.joelyeen.mekanismfabric.compat.registry.CompatBootstrap;
import java.util.concurrent.atomic.AtomicBoolean;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.CommonLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLevelEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.item.v1.DefaultItemComponentEvents;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.RegistryAccess;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/**
 * Bridges Fabric's official callbacks to {@link NeoForge#EVENT_BUS} (and Fabric default-component hooks to
 * {@code CompatBootstrap.MOD_BUS}). Events already posted by mixins (damage, fall, death, jump, player block break,
 * right click block via {@link InteractionBridge}, entity join level, entity tick, respawn and dimension change)
 * are deliberately not re-posted here so listeners never fire twice.
 *
 * <p>Call {@link #init()} once from the common entrypoint; repeated calls are safe no-ops.
 */
public final class EventBridge {

    private static final AtomicBoolean INITIALIZED = new AtomicBoolean();

    private EventBridge() {
    }

    public static void init() {
        if (!INITIALIZED.compareAndSet(false, true)) {
            return;
        }

        DefaultItemComponentEvents.MODIFY.register(context ->
                CompatBootstrap.MOD_BUS.post(new ModifyDefaultComponentsEvent(context)));

        ServerLevelEvents.LOAD.register((server, level) -> NeoForge.EVENT_BUS.post(new LevelEvent.Load(level)));
        ServerLevelEvents.UNLOAD.register((server, level) -> NeoForge.EVENT_BUS.post(new LevelEvent.Unload(level)));

        CommandRegistrationCallback.EVENT.register((dispatcher, buildContext, selection) ->
                NeoForge.EVENT_BUS.post(new RegisterCommandsEvent(dispatcher, selection, buildContext)));

        CommonLifecycleEvents.TAGS_LOADED.register(EventBridge::onTagsLoaded);

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayer player = handler.getPlayer();
            UsernameCache.setUsername(player.getUUID(), player.getName().getString());
            NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedInEvent(player));
            //Recipes themselves are synced by Fabric's official RecipeSynchronization (mekanism* serializers registered in CompatBootstrap).
            NeoForge.EVENT_BUS.post(new OnDatapackSyncEvent(server.getPlayerList(), player));
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedOutEvent(handler.getPlayer())));

        EntityTrackingEvents.START_TRACKING.register((trackedEntity, player) ->
                NeoForge.EVENT_BUS.post(new PlayerEvent.StartTracking(player, trackedEntity)));

        ServerChunkEvents.CHUNK_LOAD.register((level, chunk, newlyGenerated) ->
                NeoForge.EVENT_BUS.post(new ChunkEvent.Load(level, chunk, newlyGenerated)));
        ServerChunkEvents.CHUNK_UNLOAD.register((level, chunk) ->
                NeoForge.EVENT_BUS.post(new ChunkEvent.Unload(level, chunk)));

        ServerLifecycleEvents.SERVER_STARTED.register(server -> NeoForge.EVENT_BUS.post(new ServerStartedEvent(server)));
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> NeoForge.EVENT_BUS.post(new ServerStoppingEvent(server)));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> NeoForge.EVENT_BUS.post(new ServerStoppedEvent(server)));
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resourceManager, success) -> {
            if (success) {
                NeoForge.EVENT_BUS.post(new OnDatapackSyncEvent(server.getPlayerList(), null));
            }
        });

        ServerTickEvents.START_SERVER_TICK.register(server -> {
            if (NeoForge.hasListeners(ServerTickEvent.Pre.class)) {
                NeoForge.EVENT_BUS.post(new ServerTickEvent.Pre(server));
            }
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (NeoForge.hasListeners(ServerTickEvent.Post.class)) {
                NeoForge.EVENT_BUS.post(new ServerTickEvent.Post(server));
            }
        });
        ServerTickEvents.START_LEVEL_TICK.register(level -> {
            if (NeoForge.hasListeners(LevelTickEvent.Pre.class)) {
                NeoForge.EVENT_BUS.post(new LevelTickEvent.Pre(level));
            }
        });
        ServerTickEvents.END_LEVEL_TICK.register(level -> {
            if (NeoForge.hasListeners(LevelTickEvent.Post.class)) {
                NeoForge.EVENT_BUS.post(new LevelTickEvent.Post(level));
            }
        });
    }

    private static void onTagsLoaded(RegistryAccess registries, boolean client) {
        if (client) {
            //Lazy inner holder so dedicated servers never load client-only Minecraft classes.
            NeoForge.EVENT_BUS.post(new TagsUpdatedEvent.ClientPacketReceived(registries, ClientTagContext.integratedServer()));
        } else {
            NeoForge.EVENT_BUS.post(new TagsUpdatedEvent(registries, TagsUpdatedEvent.UpdateCause.SERVER_DATA_LOAD, false));
        }
    }

    private static final class ClientTagContext {

        private ClientTagContext() {
        }

        static boolean integratedServer() {
            return net.minecraft.client.Minecraft.getInstance().hasSingleplayerServer();
        }
    }

    /** Called from {@code PlayerTickMixin} on the owning logical thread (HEAD for pre=false, TAIL for post=true). */
    public static void playerTick(Player player, boolean post) {
        if (post) {
            if (NeoForge.hasListeners(PlayerTickEvent.Post.class)) {
                NeoForge.EVENT_BUS.post(new PlayerTickEvent.Post(player));
            }
        } else if (NeoForge.hasListeners(PlayerTickEvent.Pre.class)) {
            NeoForge.EVENT_BUS.post(new PlayerTickEvent.Pre(player));
        }
    }
}
