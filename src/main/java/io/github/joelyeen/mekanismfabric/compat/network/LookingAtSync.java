package io.github.joelyeen.mekanismfabric.compat.network;

import io.netty.buffer.Unpooled;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import mekanism.common.integration.lookingat.ILookingAtElement;
import mekanism.common.integration.lookingat.LookingAtElementType;
import mekanism.common.integration.lookingat.LookingAtUtils;
import mekanism.common.integration.lookingat.SimpleLookingAtHelper;
import mekanism.common.tile.base.TileEntityUpdateable;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Carries LookingAt (Jade) energy/fluid/chemical elements over Mekanism's own network channel.
 * <p>
 * Mekanism's stock Jade integration relies on Jade's {@code IServerDataProvider}, which only runs when Jade is also
 * installed on the server. Players frequently install Jade on their client only and connect to a server that has Mekanism
 * but not Jade; in that case {@code accessor.getServerData()} never contains {@code mek_data} and the tooltip shows only
 * the block name. With this channel the client can request the exact same element list from the server as long as
 * Mekanism itself is present on both sides. Entities (the Robit) use a separate request/response pair on the same channel.
 * <p>
 * Responses are size limited on the server ({@link #MAX_ELEMENTS} elements, {@link #MAX_RESPONSE_BYTES} encoded bytes, the
 * list is truncated when needed) and the payload types are registered as large payloads so an oversized tooltip can never
 * exceed the vanilla frame limit. Requests and responses carry the dimension so the client cache cannot mix up identical
 * positions in different dimensions.
 * <p>
 * This class intentionally references no Jade classes so it loads safely on dedicated servers without Jade.
 */
public final class LookingAtSync {

    private static final Logger LOGGER = LoggerFactory.getLogger("Mekanism/LookingAtSync");
    private static final String MEKANISM_NAMESPACE = "mekanism";
    private static final double MAX_RANGE_SQR = 64 * 64;
    /** Minimum interval between requests per player. */
    private static final long MIN_REQUEST_INTERVAL_NANOS = TimeUnit.MILLISECONDS.toNanos(40);
    /** Maximum amount of elements encoded into one response. */
    private static final int MAX_ELEMENTS = 64;
    /** Maximum size of the encoded element list in one response. */
    private static final int MAX_RESPONSE_BYTES = 16 * 1024;
    /** Maximum total payload size accepted by Fabric for the response payloads (includes the position/dimension header). */
    private static final int MAX_PACKET_BYTES = 32 * 1024;
    /** Upper bound for the per-player throttle map (normally entries are removed on disconnect). */
    private static final int MAX_TRACKED_PLAYERS = 1024;
    /**
     * Server thread only (request handling, disconnect and server stop all run on the server thread). Bounded so a missed
     * disconnect can never make it grow without limit.
     */
    private static final Map<UUID, Long> LAST_SERVER_REQUEST = new LinkedHashMap<>(64, 0.75f, false) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<UUID, Long> eldest) {
            return size() > MAX_TRACKED_PLAYERS;
        }
    };

    private LookingAtSync() {
    }

    /** Registers payload types and the serverbound request handlers. Call once from the common entrypoint. */
    public static void init() {
        PayloadTypeRegistry.serverboundPlay().register(LookingAtRequestPayload.TYPE, LookingAtRequestPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(LookingAtEntityRequestPayload.TYPE, LookingAtEntityRequestPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().registerLarge(LookingAtResponsePayload.TYPE, LookingAtResponsePayload.CODEC, MAX_PACKET_BYTES);
        PayloadTypeRegistry.clientboundPlay().registerLarge(LookingAtEntityResponsePayload.TYPE, LookingAtEntityResponsePayload.CODEC, MAX_PACKET_BYTES);
        ServerPlayNetworking.registerGlobalReceiver(LookingAtRequestPayload.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            BlockPos pos = payload.pos();
            ResourceKey<Level> dimension = payload.dimension();
            if (pos == null || dimension == null) {
                return;
            }
            context.server().execute(() -> handleServerRequest(player, dimension, pos));
        });
        ServerPlayNetworking.registerGlobalReceiver(LookingAtEntityRequestPayload.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            ResourceKey<Level> dimension = payload.dimension();
            if (dimension == null) {
                return;
            }
            context.server().execute(() -> handleServerEntityRequest(player, dimension, payload.entityId()));
        });
        // Drop the throttle entry of players that leave; the map is otherwise only bounded by MAX_TRACKED_PLAYERS
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> LAST_SERVER_REQUEST.remove(handler.getPlayer().getUUID()));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> LAST_SERVER_REQUEST.clear());
    }

    /**
     * Whether the server should spend time collecting LookingAt elements for this block. Only Mekanism blocks / block
     * entities (or blocks carrying a Mekanism tile) can produce elements; everything else is answered with an empty list.
     */
    public static boolean isMekanismTarget(@Nullable BlockState state, @Nullable BlockEntity tile) {
        if (tile instanceof TileEntityUpdateable) {
            return true;
        }
        if (state != null) {
            Identifier blockId = BuiltInRegistries.BLOCK.getKey(state.getBlock());
            if (blockId != null && MEKANISM_NAMESPACE.equals(blockId.getNamespace())) {
                return true;
            }
        }
        if (tile != null) {
            Identifier typeId = BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(tile.getType());
            return typeId != null && MEKANISM_NAMESPACE.equals(typeId.getNamespace());
        }
        return false;
    }

    private static void handleServerRequest(ServerPlayer player, ResourceKey<Level> dimension, BlockPos pos) {
        try {
            if (!ServerPlayNetworking.canSend(player, LookingAtResponsePayload.TYPE)) {
                return;
            }
            ServerLevel level = player.level();
            if (!level.dimension().equals(dimension)) {
                // The player changed dimension after sending the request
                return;
            }
            if (player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > MAX_RANGE_SQR) {
                return;
            }
            if (!level.hasChunkAt(pos)) {
                return;
            }
            long now = System.nanoTime();
            UUID playerId = player.getUUID();
            Long last = LAST_SERVER_REQUEST.get(playerId);
            if (last != null && now - last < MIN_REQUEST_INTERVAL_NANOS) {
                return;
            }
            BlockState state = level.getBlockState(pos);
            BlockEntity tile = level.getBlockEntity(pos);
            boolean target = isMekanismTarget(state, tile);
            // All cheap validations passed: consume the throttle window before collecting/encoding, so a request that fails
            // to encode still counts against the per-player budget instead of allowing unbounded retries.
            LAST_SERVER_REQUEST.put(playerId, now);
            List<ILookingAtElement> elements;
            if (target) {
                SimpleLookingAtHelper helper = new SimpleLookingAtHelper() {
                };
                LookingAtUtils.addInfoOrRedirect(helper, level, pos, state, tile, true, true);
                elements = helper.elements;
            } else {
                // Not a Mekanism block: answer with an empty list so the client clears any stale cached tooltip
                elements = List.of();
            }
            byte[] data = encodeElements(level.registryAccess(), elements);
            ServerPlayNetworking.send(player, new LookingAtResponsePayload(level.dimension(), pos, data));
        } catch (RuntimeException e) {
            LOGGER.error("Failed to answer LookingAt request for {} at {}", dimension.identifier(), pos, e);
        }
    }

    private static void handleServerEntityRequest(ServerPlayer player, ResourceKey<Level> dimension, int entityId) {
        try {
            if (!ServerPlayNetworking.canSend(player, LookingAtEntityResponsePayload.TYPE)) {
                return;
            }
            ServerLevel level = player.level();
            if (!level.dimension().equals(dimension)) {
                return;
            }
            Entity entity = level.getEntity(entityId);
            if (entity == null || entity.isRemoved()) {
                return;
            }
            if (player.distanceToSqr(entity) > MAX_RANGE_SQR) {
                return;
            }
            long now = System.nanoTime();
            UUID playerId = player.getUUID();
            Long last = LAST_SERVER_REQUEST.get(playerId);
            if (last != null && now - last < MIN_REQUEST_INTERVAL_NANOS) {
                return;
            }
            Identifier entityType = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
            if (entityType == null) {
                return;
            }
            LAST_SERVER_REQUEST.put(playerId, now);
            SimpleLookingAtHelper helper = new SimpleLookingAtHelper() {
            };
            LookingAtUtils.addInfo(helper, entity);
            byte[] data = encodeElements(level.registryAccess(), helper.elements);
            ServerPlayNetworking.send(player, new LookingAtEntityResponsePayload(level.dimension(), entityId, entityType, data));
        } catch (RuntimeException e) {
            LOGGER.error("Failed to answer LookingAt entity request for {} entity {}", dimension.identifier(), entityId, e);
        }
    }

    /**
     * Encodes the given elements, truncating the list to {@link #MAX_ELEMENTS} and shrinking it until the encoded form
     * fits into {@link #MAX_RESPONSE_BYTES}. An empty list is a valid response (clears the client cache) and always fits.
     */
    private static byte[] encodeElements(RegistryAccess registries, List<ILookingAtElement> elements) {
        int size = Math.min(elements.size(), MAX_ELEMENTS);
        while (true) {
            List<ILookingAtElement> slice = size == elements.size() ? elements : elements.subList(0, size);
            RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), registries);
            try {
                LookingAtElementType.ELEMENT_LIST_STREAM_CODEC.encode(buf, slice);
                if (buf.readableBytes() <= MAX_RESPONSE_BYTES) {
                    byte[] bytes = new byte[buf.readableBytes()];
                    buf.readBytes(bytes);
                    return bytes;
                }
            } finally {
                buf.release();
            }
            if (size <= 0) {
                // Unreachable (an empty list is a single byte), but never loop forever
                return new byte[]{0};
            }
            size = size / 2;
        }
    }

    /** Client to server: asks for the LookingAt elements of a block position in the given dimension. */
    public record LookingAtRequestPayload(ResourceKey<Level> dimension, BlockPos pos) implements CustomPacketPayload {

        public static final Type<LookingAtRequestPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("mekanism", "looking_at_request"));
        public static final StreamCodec<RegistryFriendlyByteBuf, LookingAtRequestPayload> CODEC = StreamCodec.composite(
              ResourceKey.streamCodec(Registries.DIMENSION), LookingAtRequestPayload::dimension,
              BlockPos.STREAM_CODEC.<RegistryFriendlyByteBuf>cast(), LookingAtRequestPayload::pos,
              LookingAtRequestPayload::new);

        @Override
        public Type<LookingAtRequestPayload> type() {
            return TYPE;
        }
    }

    /** Server to client: encoded element list for the given block position (may encode an empty list). */
    public record LookingAtResponsePayload(ResourceKey<Level> dimension, BlockPos pos, byte[] data) implements CustomPacketPayload {

        public static final Type<LookingAtResponsePayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("mekanism", "looking_at_response"));
        public static final StreamCodec<RegistryFriendlyByteBuf, LookingAtResponsePayload> CODEC = StreamCodec.composite(
              ResourceKey.streamCodec(Registries.DIMENSION), LookingAtResponsePayload::dimension,
              BlockPos.STREAM_CODEC.<RegistryFriendlyByteBuf>cast(), LookingAtResponsePayload::pos,
              ByteBufCodecs.BYTE_ARRAY, LookingAtResponsePayload::data,
              LookingAtResponsePayload::new);

        @Override
        public Type<LookingAtResponsePayload> type() {
            return TYPE;
        }
    }

    /** Client to server: asks for the LookingAt elements of an entity (network id) in the given dimension. */
    public record LookingAtEntityRequestPayload(ResourceKey<Level> dimension, int entityId) implements CustomPacketPayload {

        public static final Type<LookingAtEntityRequestPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("mekanism", "looking_at_entity_request"));
        public static final StreamCodec<RegistryFriendlyByteBuf, LookingAtEntityRequestPayload> CODEC = StreamCodec.composite(
              ResourceKey.streamCodec(Registries.DIMENSION), LookingAtEntityRequestPayload::dimension,
              ByteBufCodecs.VAR_INT, LookingAtEntityRequestPayload::entityId,
              LookingAtEntityRequestPayload::new);

        @Override
        public Type<LookingAtEntityRequestPayload> type() {
            return TYPE;
        }
    }

    /** Server to client: encoded element list for the given entity (may encode an empty list). */
    public record LookingAtEntityResponsePayload(ResourceKey<Level> dimension, int entityId, Identifier entityType, byte[] data) implements CustomPacketPayload {

        public static final Type<LookingAtEntityResponsePayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("mekanism", "looking_at_entity_response"));
        public static final StreamCodec<RegistryFriendlyByteBuf, LookingAtEntityResponsePayload> CODEC = StreamCodec.composite(
              ResourceKey.streamCodec(Registries.DIMENSION), LookingAtEntityResponsePayload::dimension,
              ByteBufCodecs.VAR_INT, LookingAtEntityResponsePayload::entityId,
              Identifier.STREAM_CODEC, LookingAtEntityResponsePayload::entityType,
              ByteBufCodecs.BYTE_ARRAY, LookingAtEntityResponsePayload::data,
              LookingAtEntityResponsePayload::new);

        @Override
        public Type<LookingAtEntityResponsePayload> type() {
            return TYPE;
        }
    }
}
