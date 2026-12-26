package io.github.joelyeen.mekanismfabric.compat.config;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Server to client: gzip-compressed UTF-8 JSON mapping config file name to TOML text for all {@code SYNCED} configs (see {@link ConfigSync}). */
public record ConfigSyncPayload(byte[] data) implements CustomPacketPayload {

    public static final Type<ConfigSyncPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("mekanism", "sync_configs"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ConfigSyncPayload> CODEC = StreamCodec.composite(
          ByteBufCodecs.BYTE_ARRAY, ConfigSyncPayload::data,
          ConfigSyncPayload::new);

    @Override
    public Type<ConfigSyncPayload> type() {
        return TYPE;
    }
}
