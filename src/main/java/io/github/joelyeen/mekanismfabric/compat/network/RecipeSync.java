package io.github.joelyeen.mekanismfabric.compat.network;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.Lifecycle;
import io.github.joelyeen.mekanismfabric.compat.NeoForge;
import io.github.joelyeen.mekanismfabric.compat.client.event.RecipesReceivedEvent;
import io.github.joelyeen.mekanismfabric.compat.events.OnDatapackSyncEvent;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeMap;
import net.minecraft.world.item.crafting.RecipeType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Server to client recipe sync for dedicated servers and LAN guests. Vanilla's recipe update packet only carries recipe book
 * property sets, so on a remote client the full {@link RecipeMap} would stay {@link RecipeMap#EMPTY} and every client side
 * recipe lookup (recipe viewer, formulaic assemblicator, recipe caching) would come up empty. This sends the recipes requested
 * through {@link OnDatapackSyncEvent#sendRecipes(RecipeType)} in gzip-compressed JSON chunks and rebuilds the map on the client,
 * where {@link RecipesReceivedEvent} is posted just like on an integrated server.
 * <p>
 * Recipes are encoded with {@link Recipe#DIRECT_CODEC} (the same codec used to load recipe JSON files) instead of
 * {@code RecipeHolder.STREAM_CODEC}, because the latter dispatches on numeric recipe serializer registry ids which are not
 * synchronized between server and client. JSON keys are serializer names, so it works even if the two sides register mods in a
 * different order.
 * <p>
 * The encoded (gzipped) chunks are cached on the server per requested recipe type set until {@link #invalidateCache()} is
 * called (successful data pack reload / server stop), so players joining after the first one do not re-encode the whole map.
 * Chunk sizes are capped after compression (recipes are moved into an additional chunk when a chunk grows too large),
 * decompression on the client is capped, and the client session state is bounded and timed out so a broken peer cannot grow
 * memory without limit.
 */
public final class RecipeSync {

    private static final Logger LOGGER = LoggerFactory.getLogger("Mekanism/RecipeSync");
    private static final Gson GSON = new Gson();
    /** Maximum amount of recipes per chunk. Chunks are gzip compressed before being sent. */
    private static final int MAX_CHUNK = 256;
    /** Target maximum size of a chunk after gzip compression; chunks are split further when they exceed it. */
    private static final int MAX_CHUNK_BYTES = 256 * 1024;
    /** Absolute maximum size of a single compressed chunk (a single recipe larger than this is skipped). */
    private static final int MAX_CHUNK_BYTES_LIMIT = 1024 * 1024;
    /** Maximum wire size accepted for one chunk payload (payload type is registered as a large payload with this limit). */
    private static final int MAX_PAYLOAD_BYTES = MAX_CHUNK_BYTES_LIMIT + 64 * 1024;
    /** Maximum decompressed size of one chunk on the client (zip bomb protection). */
    private static final int MAX_DECOMPRESSED_BYTES = 4 * 1024 * 1024;
    /** Maximum number of chunks in one sync session (also bounds the client chunk map). */
    private static final int MAX_TOTAL_CHUNKS = 1024;
    /** A partially received client session is dropped after this long without completion. */
    private static final long CLIENT_SESSION_TIMEOUT_NANOS = TimeUnit.SECONDS.toNanos(60);
    /** Maximum number of cached recipe type sets on the server. */
    private static final int MAX_CACHED_TYPE_SETS = 8;
    private static final AtomicInteger SESSION = new AtomicInteger();

    /** Server thread only: encoded (compressed) chunks per requested recipe type set. */
    private static final Map<Set<RecipeType<?>>, List<byte[]>> CHUNK_CACHE = new LinkedHashMap<>(4, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Set<RecipeType<?>>, List<byte[]>> eldest) {
            return size() > MAX_CACHED_TYPE_SETS;
        }
    };

    //Client side state of the sync that is currently being received (client main thread only)
    private static int clientSession = -1;
    private static int clientTotal;
    private static long clientSessionStartedNanos;
    private static final Map<Integer, List<RecipeHolder<?>>> CLIENT_CHUNKS = new LinkedHashMap<>();
    /** Installed by the client-only notifier; kept as a common callback so this class never references client-only classes. */
    private static Consumer<RecipeMap> clientRecipesNotifier;

    private RecipeSync() {
    }

    /** Registers the client-side recipe refresh callback. Must only be called from client-side code. */
    public static void setClientRecipesNotifier(Consumer<RecipeMap> notifier) {
        clientRecipesNotifier = notifier;
    }

    /** Registers the payload type. Call once from the common entrypoint. */
    public static void init() {
        PayloadTypeRegistry.clientboundPlay().registerLarge(RecipeSyncPayload.TYPE, RecipeSyncPayload.CODEC, MAX_PAYLOAD_BYTES);
    }

    /** Drops the cached encoded chunks; call when recipes change (successful data pack reload) or the server stops. */
    public static void invalidateCache() {
        CHUNK_CACHE.clear();
    }

    /** Sends the recipes requested by the listeners of the given event to the relevant players. */
    public static void sync(OnDatapackSyncEvent event) {
        Set<RecipeType<?>> types = Set.copyOf(event.getRequestedRecipeTypes());
        if (types.isEmpty()) {
            return;
        }
        MinecraftServer server = event.getPlayerList().getServer();
        List<ServerPlayer> players = event.getRelevantPlayers().toList();
        if (players.isEmpty()) {
            return;
        }
        List<byte[]> chunks = CHUNK_CACHE.get(types);
        boolean cached = chunks != null;
        if (!cached) {
            chunks = encodeAll(server, types);
            if (chunks.isEmpty()) {
                //Encoding failed or would need too many chunks; nothing has been sent so no client state needs cleaning up
                return;
            }
            CHUNK_CACHE.put(types, chunks);
        }
        int total = chunks.size();
        int session = SESSION.incrementAndGet();
        try {
            for (int index = 0; index < total; index++) {
                RecipeSyncPayload payload = new RecipeSyncPayload(session, index, total, chunks.get(index));
                for (ServerPlayer player : players) {
                    if (!ServerPlayNetworking.canSend(player, RecipeSyncPayload.TYPE)) {
                        continue;
                    }
                    try {
                        ServerPlayNetworking.send(player, payload);
                    } catch (RuntimeException e) {
                        LOGGER.error("Failed to send recipes to {}", player.getName().getString(), e);
                    }
                }
            }
        } catch (RuntimeException e) {
            //Tell clients to drop the partially received session
            LOGGER.error("Failed to send recipe sync session {}, cancelling it on the clients", session, e);
            RecipeSyncPayload cancel = new RecipeSyncPayload(session, 0, -1, EMPTY_DATA);
            for (ServerPlayer player : players) {
                try {
                    if (ServerPlayNetworking.canSend(player, RecipeSyncPayload.TYPE)) {
                        ServerPlayNetworking.send(player, cancel);
                    }
                } catch (RuntimeException ignored) {
                    //Connection closing
                }
            }
            return;
        }
        LOGGER.info("Synced {} recipe chunk(s) to {} player(s) ({})", total, players.size(), cached ? "cached" : "encoded");
    }

    private static final byte[] EMPTY_DATA = new byte[0];

    /** Encodes all recipes of the requested types into size-capped compressed chunks. Returns an empty list on failure. */
    private static List<byte[]> encodeAll(MinecraftServer server, Set<RecipeType<?>> types) {
        List<RecipeHolder<?>> recipes = new ArrayList<>();
        for (RecipeHolder<?> holder : server.getRecipeManager().getRecipes()) {
            if (types.contains(holder.value().getType())) {
                recipes.add(holder);
            }
        }
        RegistryAccess registries = server.registryAccess();
        List<byte[]> chunks = new ArrayList<>();
        int size = recipes.size();
        if (size == 0) {
            chunks.add(encodeChunk(registries, List.of()));
            return chunks;
        }
        int index = 0;
        while (index < size) {
            if (chunks.size() >= MAX_TOTAL_CHUNKS) {
                LOGGER.error("Recipe sync for {} recipe type(s) needs more than {} chunks ({} recipes), not syncing", types.size(), MAX_TOTAL_CHUNKS, size);
                return List.of();
            }
            int count = Math.min(MAX_CHUNK, size - index);
            byte[] data;
            while (true) {
                byte[] encoded;
                try {
                    encoded = encodeChunk(registries, recipes.subList(index, index + count));
                } catch (RuntimeException e) {
                    LOGGER.error("Failed to encode recipe sync chunk at recipe index {} ({} recipes)", index, count, e);
                    return List.of();
                }
                if (encoded.length <= MAX_CHUNK_BYTES) {
                    data = encoded;
                    break;
                }
                if (count <= 1) {
                    if (encoded.length <= MAX_CHUNK_BYTES_LIMIT) {
                        data = encoded;
                    } else {
                        LOGGER.error("Skipping recipe {} in the sync because its compressed form is {} bytes (limit {})",
                              recipes.get(index).id().identifier(), encoded.length, MAX_CHUNK_BYTES_LIMIT);
                        data = encodeChunk(registries, List.of());
                    }
                    break;
                }
                //Too large: shrink the chunk and try again
                count = Math.max(1, count / 2);
            }
            chunks.add(data);
            index += count;
        }
        return chunks;
    }

    private static byte[] encodeChunk(RegistryAccess registries, List<RecipeHolder<?>> chunk) {
        RegistryOps<JsonElement> ops = registries.createSerializationContext(JsonOps.INSTANCE);
        JsonArray array = new JsonArray();
        for (RecipeHolder<?> holder : chunk) {
            DataResult<JsonElement> encoded = Recipe.DIRECT_CODEC.encodeStart(ops, holder.value());
            if (encoded.result().isPresent()) {
                JsonObject object = new JsonObject();
                object.addProperty("id", holder.id().identifier().toString());
                object.add("recipe", encoded.result().get());
                array.add(object);
            } else {
                LOGGER.warn("Failed to encode recipe {}: {}", holder.id().identifier(), encoded.error().map(DataResult.Error::message).orElse("?"));
            }
        }
        return gzip(GSON.toJson(array).getBytes(StandardCharsets.UTF_8));
    }

    private static List<RecipeHolder<?>> decodeChunk(RegistryAccess registries, byte[] data) {
        RegistryOps<JsonElement> ops = registries.createSerializationContext(JsonOps.INSTANCE);
        JsonElement root = JsonParser.parseString(new String(gunzip(data), StandardCharsets.UTF_8));
        List<RecipeHolder<?>> recipes = new ArrayList<>();
        for (JsonElement element : root.getAsJsonArray()) {
            JsonObject object = element.getAsJsonObject();
            ResourceKey<Recipe<?>> key = ResourceKey.create(Registries.RECIPE, Identifier.parse(object.get("id").getAsString()));
            DataResult<Recipe<?>> decoded = Recipe.DIRECT_CODEC.parse(ops, object.get("recipe"));
            if (decoded.result().isPresent()) {
                recipes.add(new RecipeHolder<>(key, decoded.result().get()));
            } else {
                LOGGER.warn("Failed to decode synced recipe {}: {}", key.identifier(), decoded.error().map(DataResult.Error::message).orElse("?"));
            }
        }
        return recipes;
    }

    /** Client side, from the payload receiver. {@code integratedServer} is true when the server runs in this JVM (full map is shared). */
    public static void handleClient(RecipeSyncPayload payload, RegistryAccess registries, boolean integratedServer) {
        if (integratedServer) {
            return;
        }
        try {
            long now = System.nanoTime();
            if (clientSession != -1 && now - clientSessionStartedNanos > CLIENT_SESSION_TIMEOUT_NANOS) {
                resetClient();
            }
            int session = payload.session();
            int total = payload.total();
            int index = payload.index();
            byte[] data = payload.data();
            if (total < 0) {
                //Server cancelled the session (encoding/sending failed); drop the partial data if it is the current session
                if (session == clientSession) {
                    resetClient();
                }
                return;
            }
            if (total <= 0 || total > MAX_TOTAL_CHUNKS || data == null || data.length > MAX_PAYLOAD_BYTES) {
                return;
            }
            if (session != clientSession) {
                clientSession = session;
                clientTotal = total;
                clientSessionStartedNanos = now;
                CLIENT_CHUNKS.clear();
            }
            if (total != clientTotal || index < 0 || index >= clientTotal || CLIENT_CHUNKS.size() >= MAX_TOTAL_CHUNKS) {
                return;
            }
            List<RecipeHolder<?>> decodedChunk;
            try {
                decodedChunk = decodeChunk(registries, data);
            } catch (RuntimeException e) {
                LOGGER.error("Failed to decode synced recipe chunk {}/{}", index, clientTotal, e);
                resetClient();
                return;
            }
            CLIENT_CHUNKS.put(index, decodedChunk);
            if (CLIENT_CHUNKS.size() < clientTotal) {
                return;
            }
            List<RecipeHolder<?>> recipes = new ArrayList<>();
            for (int i = 0; i < clientTotal; i++) {
                List<RecipeHolder<?>> chunk = CLIENT_CHUNKS.get(i);
                if (chunk != null) {
                    recipes.addAll(chunk);
                }
            }
            resetClient();
            RecipeMap map = buildRecipeMap(recipes);
            NeoForge.EVENT_BUS.post(new RecipesReceivedEvent(map));
            if (clientRecipesNotifier != null) {
                clientRecipesNotifier.accept(map);
            }
            LOGGER.info("Received {} synced recipes", recipes.size());
        } catch (RuntimeException e) {
            LOGGER.error("Failed to process synced recipes", e);
        }
    }

    /** Clears the partially received sync (called when joining/leaving a server). */
    public static void resetClient() {
        clientSession = -1;
        clientTotal = 0;
        clientSessionStartedNanos = 0;
        CLIENT_CHUNKS.clear();
    }

    private static RecipeMap buildRecipeMap(List<RecipeHolder<?>> recipes) {
        if (recipes.isEmpty()) {
            return RecipeMap.EMPTY;
        }
        MappedRegistry<Recipe<?>> registry = new MappedRegistry<>(Registries.RECIPE, Lifecycle.stable());
        for (RecipeHolder<?> holder : recipes) {
            registry.register(holder.id(), (Recipe<?>) holder.value(), RegistrationInfo.BUILT_IN);
        }
        registry.freeze();
        return RecipeMap.create(registry);
    }

    private static byte[] gzip(byte[] data) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (GZIPOutputStream gzip = new GZIPOutputStream(out)) {
            gzip.write(data);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toByteArray();
    }

    /** Decompresses {@code data} with a hard upper bound so a malicious/corrupt stream cannot exhaust the client heap. */
    private static byte[] gunzip(byte[] data) {
        try (GZIPInputStream gzip = new GZIPInputStream(new ByteArrayInputStream(data))) {
            byte[] out = gzip.readNBytes(MAX_DECOMPRESSED_BYTES + 1);
            if (out.length > MAX_DECOMPRESSED_BYTES) {
                throw new IllegalStateException("Synced recipe chunk is larger than " + MAX_DECOMPRESSED_BYTES + " bytes decompressed");
            }
            return out;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Server to client: one gzip-compressed chunk of the recipe map. {@code total < 0} cancels the session. */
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
