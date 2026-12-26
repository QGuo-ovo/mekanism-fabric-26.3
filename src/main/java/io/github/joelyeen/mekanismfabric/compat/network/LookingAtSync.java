package io.github.joelyeen.mekanismfabric.compat.network;

import io.netty.buffer.Unpooled;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import mekanism.common.integration.lookingat.ILookingAtElement;
import mekanism.common.integration.lookingat.LookingAtElementType;
import mekanism.common.integration.lookingat.LookingAtUtils;
import mekanism.common.integration.lookingat.SimpleLookingAtHelper;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Carries LookingAt (Jade) energy/fluid/chemical elements over Mekanism's own network channel.
 * <p>
 * Mekanism's stock Jade integration relies on Jade's {@code IServerDataProvider}, which only runs when Jade is also
 * installed on the server. Players frequently install Jade on their client only and connect to a server that has Mekanism
 * but not Jade; in that case {@code accessor.getServerData()} never contains {@code mek_data} and the tooltip shows only
 * the block name. With this channel the client can request the exact same element list from the server as long as
 * Mekanism itself is present on both sides.
 * <p>
 * This class intentionally references no Jade classes so it loads safely on dedicated servers without Jade.
 */
public final class LookingAtSync {

    private static final Logger LOGGER = LoggerFactory.getLogger("Mekanism/LookingAtSync");
    private static final double MAX_RANGE_SQR = 64 * 64;
    /** Minimum interval between requests per player (ms). */
    private static final long MIN_REQUEST_INTERVAL_MS = 40;
    private static final Map<UUID, Long> LAST_SERVER_REQUEST = new HashMap<>();

    private LookingAtSync() {
    }

    /** Registers payload types and the serverbound request handler. Call once from the common entrypoint. */
    public static void init() {
        PayloadTypeRegistry.serverboundPlay().register(LookingAtRequestPayload.TYPE, LookingAtRequestPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(LookingAtResponsePayload.TYPE, LookingAtResponsePayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(LookingAtRequestPayload.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            BlockPos pos = payload.pos();
            if (pos == null) {
                return;
            }
            context.server().execute(() -> handleServerRequest(player, pos));
        });
    }

    private static void handleServerRequest(ServerPlayer player, BlockPos pos) {
        try {
            if (!ServerPlayNetworking.canSend(player, LookingAtResponsePayload.TYPE)) {
                return;
            }
            long now = System.currentTimeMillis();
            synchronized (LAST_SERVER_REQUEST) {
                Long last = LAST_SERVER_REQUEST.get(player.getUUID());
                if (last != null && now - last < MIN_REQUEST_INTERVAL_MS) {
                    return;
                }
                LAST_SERVER_REQUEST.put(player.getUUID(), now);
            }
            if (player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > MAX_RANGE_SQR) {
                return;
            }
            ServerLevel level = player.level();
            if (!level.hasChunkAt(pos)) {
                return;
            }
            BlockState state = level.getBlockState(pos);
            BlockEntity tile = level.getBlockEntity(pos);
            SimpleLookingAtHelper helper = new SimpleLookingAtHelper() {
            };
            LookingAtUtils.addInfoOrRedirect(helper, level, pos, state, tile, true, true);
            List<ILookingAtElement> elements = helper.elements;
            RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess());
            try {
                LookingAtElementType.ELEMENT_LIST_STREAM_CODEC.encode(buf, elements);
                byte[] bytes = new byte[buf.readableBytes()];
                buf.readBytes(bytes);
                ServerPlayNetworking.send(player, new LookingAtResponsePayload(pos, bytes));
            } finally {
                buf.release();
            }
        } catch (RuntimeException e) {
            LOGGER.error("Failed to answer LookingAt request for {} at {} to {}", player.level().dimension(), pos, player.getName().getString(), e);
        }
    }

    /** Client to server: asks for the LookingAt elements of a block position. */
    public record LookingAtRequestPayload(BlockPos pos) implements CustomPacketPayload {

        public static final Type<LookingAtRequestPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("mekanism", "looking_at_request"));
        public static final StreamCodec<RegistryFriendlyByteBuf, LookingAtRequestPayload> CODEC = StreamCodec.composite(
              BlockPos.STREAM_CODEC.<RegistryFriendlyByteBuf>cast(), LookingAtRequestPayload::pos,
              LookingAtRequestPayload::new);

        @Override
        public Type<LookingAtRequestPayload> type() {
            return TYPE;
        }
    }

    /** Server to client: encoded element list for the given block position (may encode an empty list). */
    public record LookingAtResponsePayload(BlockPos pos, byte[] data) implements CustomPacketPayload {

        public static final Type<LookingAtResponsePayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("mekanism", "looking_at_response"));
        public static final StreamCodec<RegistryFriendlyByteBuf, LookingAtResponsePayload> CODEC = StreamCodec.composite(
              BlockPos.STREAM_CODEC.<RegistryFriendlyByteBuf>cast(), LookingAtResponsePayload::pos,
              ByteBufCodecs.BYTE_ARRAY, LookingAtResponsePayload::data,
              LookingAtResponsePayload::new);

        @Override
        public Type<LookingAtResponsePayload> type() {
            return TYPE;
        }
    }
}
