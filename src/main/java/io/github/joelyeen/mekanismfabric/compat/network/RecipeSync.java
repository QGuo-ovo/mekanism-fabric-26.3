package io.github.joelyeen.mekanismfabric.compat.network;

import io.github.joelyeen.mekanismfabric.compat.events.OnDatapackSyncEvent;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.crafting.RecipeMap;

/**
 * Legacy recipe sync entry points retained for binary/source compatibility only.
 * <p>
 * Recipe synchronization on both dedicated and integrated servers is handled natively by Fabric's recipe sync API
 * ({@code RecipeSynchronization.synchronizeRecipeSerializer} on the server, which delivers recipes to the client's
 * synchronized recipe storage and fires Fabric's client recipe synchronized event). This class intentionally does NOT
 * send, encode, decode or apply any parallel recipe map, and never overwrites the official synchronized recipes.
 */
public final class RecipeSync {

    private static final AtomicBoolean INITIALIZED = new AtomicBoolean();

    private RecipeSync() {
    }

    /** Retained for callers that register a notifier; legacy notifications are no longer emitted. */
    public static void setClientRecipesNotifier(Consumer<RecipeMap> notifier) {
        // Legacy gzip recipe notifications are never emitted; official Fabric recipe events are used instead.
    }

    /** Registers the legacy payload type so stray packets decode cleanly instead of causing a protocol error. */
    public static void init() {
        if (INITIALIZED.compareAndSet(false, true)) {
            PayloadRegistrar.registerType(PayloadTypeRegistry.clientboundPlay(), RecipeSyncPayload.TYPE, RecipeSyncPayload.CODEC);
        }
    }

    /** No-op: no recipe chunks are cached anymore. */
    public static void invalidateCache() {
        // Official Fabric recipe synchronization owns server-to-client recipe delivery.
    }

    /** No-op: recipes are synchronized natively by Fabric's RecipeSynchronization, never via OnDatapackSyncEvent packets. */
    public static void sync(OnDatapackSyncEvent event) {
        // Intentionally empty; parallel recipe map sync would race and overwrite official synced recipes.
    }

    /** Safe ignore on the client (called on the client main thread); never mutates the official client recipe state. */
    public static void handleClient(RecipeSyncPayload payload, RegistryAccess registries, boolean integratedServer) {
        // Ignored by design: official Fabric recipe sync handles client recipes.
    }

    /** Clears only legacy local state; never touches the official synchronized recipe storage. */
    public static void resetClient() {
        // No legacy session state is kept.
    }

    /** Legacy payload shape kept for signature compatibility. */
    public record RecipeSyncPayload(int session, int index, int total, byte[] data) implements CustomPacketPayload {

        public static final Type<RecipeSyncPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("mekanism", "sync_recipes"));
        public static final StreamCodec<RegistryFriendlyByteBuf, RecipeSyncPayload> CODEC = StreamCodec.composite(
              ByteBufCodecs.VAR_INT, RecipeSyncPayload::session,
              ByteBufCodecs.VAR_INT, RecipeSyncPayload::index,
              ByteBufCodecs.VAR_INT, RecipeSyncPayload::total,
              ByteBufCodecs.BYTE_ARRAY, RecipeSyncPayload::data,
              RecipeSyncPayload::new);

        @Override
        public Type<RecipeSyncPayload> type() {
            return TYPE;
        }
    }
}
