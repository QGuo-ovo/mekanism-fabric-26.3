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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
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
 */
public final class RecipeSync {

    private static final Logger LOGGER = LoggerFactory.getLogger("Mekanism/RecipeSync");
    private static final Gson GSON = new Gson();
    /** Maximum amount of recipes per chunk. Chunks are gzip compressed before being sent. */
    private static final int MAX_CHUNK = 128;
    private static final AtomicInteger SESSION = new AtomicInteger();

    //Client side state of the sync that is currently being received
    private static int clientSession = -1;
    private static int clientTotal;
    private static final Map<Integer, List<RecipeHolder<?>>> CLIENT_CHUNKS = new HashMap<>();

    private RecipeSync() {
    }

    /** Registers the payload type. Call once from the common entrypoint. */
    public static void init() {
        PayloadTypeRegistry.clientboundPlay().register(RecipeSyncPayload.TYPE, RecipeSyncPayload.CODEC);
    }

    /** Sends the recipes requested by the listeners of the given event to the relevant players. */
    public static void sync(OnDatapackSyncEvent event) {
        Set<RecipeType<?>> types = event.getRequestedRecipeTypes();
        if (types.isEmpty()) {
            return;
        }
        MinecraftServer server = event.getPlayerList().getServer();
        List<ServerPlayer> players = event.getRelevantPlayers().toList();
        if (players.isEmpty()) {
            return;
        }
        List<RecipeHolder<?>> recipes = new ArrayList<>();
        for (RecipeHolder<?> holder : server.getRecipeManager().getRecipes()) {
            if (types.contains(holder.value().getType())) {
                recipes.add(holder);
            }
        }
        int total = Math.max(1, (recipes.size() + MAX_CHUNK - 1) / MAX_CHUNK);
        int session = SESSION.incrementAndGet();
        int sentRecipes = 0;
        for (int index = 0; index < total; index++) {
            List<RecipeHolder<?>> chunk;
            if (recipes.isEmpty()) {
                chunk = List.of();
            } else {
                chunk = recipes.subList(index * MAX_CHUNK, Math.min(recipes.size(), (index + 1) * MAX_CHUNK));
            }
            RecipeSyncPayload payload;
            try {
                payload = new RecipeSyncPayload(session, index, total, encodeChunk(server.registryAccess(), chunk));
            } catch (RuntimeException e) {
                LOGGER.error("Failed to encode recipe sync chunk {}/{}", index, total, e);
                return;
            }
            sentRecipes += chunk.size();
            for (ServerPlayer player : players) {
                try {
                    ServerPlayNetworking.send(player, payload);
                } catch (RuntimeException e) {
                    LOGGER.error("Failed to send recipes to {}", player.getName().getString(), e);
                }
            }
        }
        LOGGER.info("Synced {} recipes ({} packets) to {} player(s)", sentRecipes, total, players.size());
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
            if (payload.session() != clientSession) {
                clientSession = payload.session();
                clientTotal = payload.total();
                CLIENT_CHUNKS.clear();
            }
            if (payload.total() != clientTotal || payload.index() < 0 || payload.index() >= clientTotal) {
                return;
            }
            CLIENT_CHUNKS.put(payload.index(), decodeChunk(registries, payload.data()));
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
            CLIENT_CHUNKS.clear();
            clientSession = -1;
            RecipeMap map = buildRecipeMap(recipes);
            NeoForge.EVENT_BUS.post(new RecipesReceivedEvent(map));
            LOGGER.info("Received {} synced recipes", recipes.size());
        } catch (RuntimeException e) {
            LOGGER.error("Failed to process synced recipes", e);
        }
    }

    /** Clears the partially received sync (called when leaving a server). */
    public static void resetClient() {
        clientSession = -1;
        clientTotal = 0;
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

    private static byte[] gunzip(byte[] data) {
        try (GZIPInputStream gzip = new GZIPInputStream(new ByteArrayInputStream(data))) {
            return gzip.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Server to client: one gzip-compressed chunk of the recipe map. */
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
