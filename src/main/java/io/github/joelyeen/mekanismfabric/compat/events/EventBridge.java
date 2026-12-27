package io.github.joelyeen.mekanismfabric.compat.events;

import io.github.joelyeen.mekanismfabric.compat.NeoForge;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

/** Turns Fabric callbacks into events on {@link NeoForge#EVENT_BUS}. Call {@link #init()} once from the common entrypoint. */
public final class EventBridge {

    private EventBridge() {
    }

    public static void init() {
        net.fabricmc.fabric.api.item.v1.DefaultItemComponentEvents.MODIFY.register(context ->
              io.github.joelyeen.mekanismfabric.compat.registry.CompatBootstrap.MOD_BUS.post(new ModifyDefaultComponentsEvent(context)));
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLevelEvents.LOAD.register((server, level) -> NeoForge.EVENT_BUS.post(new LevelEvent.Load(level)));
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLevelEvents.UNLOAD.register((server, level) -> NeoForge.EVENT_BUS.post(new LevelEvent.Unload(level)));
        net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback.EVENT.register((dispatcher, buildContext, selection) ->
              NeoForge.EVENT_BUS.post(new RegisterCommandsEvent(dispatcher, selection, buildContext)));
        net.fabricmc.fabric.api.event.lifecycle.v1.CommonLifecycleEvents.TAGS_LOADED.register((registries, client) ->
              NeoForge.EVENT_BUS.post(client ? new TagsUpdatedEvent.ClientPacketReceived(registries, false)
                                             : new TagsUpdatedEvent(registries, TagsUpdatedEvent.UpdateCause.SERVER_DATA_LOAD, false)));
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            io.github.joelyeen.mekanismfabric.compat.common.UsernameCache.setUsername(handler.getPlayer().getUUID(), handler.getPlayer().getName().getString());
            NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedInEvent(handler.getPlayer()));
            OnDatapackSyncEvent syncEvent = new OnDatapackSyncEvent(server.getPlayerList(), handler.getPlayer());
            NeoForge.EVENT_BUS.post(syncEvent);
            io.github.joelyeen.mekanismfabric.compat.network.RecipeSync.sync(syncEvent);
        });
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
              NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedOutEvent(handler.getPlayer())));
        net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents.START_TRACKING.register((trackedEntity, player) ->
              NeoForge.EVENT_BUS.post(new PlayerEvent.StartTracking(player, trackedEntity)));
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents.CHUNK_LOAD.register((level, chunk, newlyGenerated) ->
              NeoForge.EVENT_BUS.post(new ChunkEvent.Load(level, chunk, newlyGenerated)));
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents.CHUNK_UNLOAD.register((level, chunk) ->
              NeoForge.EVENT_BUS.post(new ChunkEvent.Unload(level, chunk)));
        ServerLifecycleEvents.SERVER_STARTED.register(server -> NeoForge.EVENT_BUS.post(new ServerStartedEvent(server)));
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> NeoForge.EVENT_BUS.post(new ServerStoppingEvent(server)));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            io.github.joelyeen.mekanismfabric.compat.network.RecipeSync.invalidateCache();
            NeoForge.EVENT_BUS.post(new ServerStoppedEvent(server));
        });
        //Like NeoForge: after a successful data pack reload the sync event is posted for all players (player == null)
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resourceManager, success) -> {
            if (success) {
                //Recipes may have changed: drop the cached encoded chunks before asking the listeners what to sync
                io.github.joelyeen.mekanismfabric.compat.network.RecipeSync.invalidateCache();
                OnDatapackSyncEvent syncEvent = new OnDatapackSyncEvent(server.getPlayerList(), null);
                NeoForge.EVENT_BUS.post(syncEvent);
                io.github.joelyeen.mekanismfabric.compat.network.RecipeSync.sync(syncEvent);
            }
        });
        ServerTickEvents.START_SERVER_TICK.register(server -> NeoForge.EVENT_BUS.post(new ServerTickEvent.Pre(server)));
        ServerTickEvents.END_SERVER_TICK.register(server -> NeoForge.EVENT_BUS.post(new ServerTickEvent.Post(server)));
        //No subscriber listens to LevelTickEvent.Pre, so only allocate it if an addon/plugin registers one later
        ServerTickEvents.START_LEVEL_TICK.register(level -> {
            if (NeoForge.hasListeners(LevelTickEvent.Pre.class)) {
                NeoForge.EVENT_BUS.post(new LevelTickEvent.Pre(level));
            }
        });
        ServerTickEvents.END_LEVEL_TICK.register(level -> NeoForge.EVENT_BUS.post(new LevelTickEvent.Post(level)));
    }

    /** Called from {@code PlayerTickMixin}. */
    public static void playerTick(net.minecraft.world.entity.player.Player player, boolean post) {
        //Only PlayerTickEvent.Post has subscribers; skip allocating the Pre event unless somebody listens to it
        if (post || NeoForge.hasListeners(PlayerTickEvent.Pre.class)) {
            NeoForge.EVENT_BUS.post(post ? new PlayerTickEvent.Post(player) : new PlayerTickEvent.Pre(player));
        }
    }
}
