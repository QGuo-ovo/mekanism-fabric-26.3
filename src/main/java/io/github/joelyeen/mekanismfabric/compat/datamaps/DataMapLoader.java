package io.github.joelyeen.mekanismfabric.compat.datamaps;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.datafixers.util.Either;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import io.github.joelyeen.mekanismfabric.compat.NeoForge;
import io.github.joelyeen.mekanismfabric.compat.network.PayloadRegistrar;
import java.io.BufferedReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.tags.TagKey;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

/**
 * Loads {@code data/<ns>/data_maps/<registry...>/<name>.json} into {@link DataMapStore}, posts {@link DataMapsUpdatedEvent}
 * and syncs network-capable data map values to clients over a native Fabric payload.
 * <p>
 * Data map type id is {@code <file namespace>:<file name>}. Supports pack-level {@code replace}, entry wrappers
 * ({@code value}, {@code replace}, {@code required}, and advanced {@code remove} value removers), root
 * {@code neoforge:remove} key lists, tag keys ({@code #tag}) and value merging via {@link DataMapValueMerger}.
 * <p>
 * Server loading and sending run on the server thread; client {@link #handleClient} is invoked by {@code ClientPayloads}
 * on the client main thread, so listeners of {@link DataMapsUpdatedEvent} never run on Netty threads.
 */
public final class DataMapLoader {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final AtomicBoolean INITIALIZED = new AtomicBoolean();
    /** Cached UTF-8 JSON of all network-synced data map values; server thread only. */
    private static volatile @Nullable byte[] encodedCache;

    private DataMapLoader() {
    }

    /** Registers the sync payload and lifecycle hooks. Idempotent. */
    public static void init() {
        if (!INITIALIZED.compareAndSet(false, true)) {
            return;
        }
        PayloadRegistrar.registerType(PayloadTypeRegistry.clientboundPlay(), DataMapSyncPayload.TYPE, DataMapSyncPayload.CODEC);
        // Tags are bound at SERVER_STARTING and block entities load afterwards, so data maps exist before tile entity construction.
        ServerLifecycleEvents.SERVER_STARTING.register(server -> load(server, server.getResourceManager(), false));
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resourceManager, success) -> {
            if (success) {
                server.execute(() -> load(server, resourceManager, true));
            }
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> encodedCache = null);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
              server.execute(() -> send(handler.getPlayer(), server)));
    }

    private static void load(MinecraftServer server, ResourceManager resourceManager, boolean sync) {
        RegistryAccess access = server.registryAccess();
        try {
            loadAll(access, resourceManager);
        } catch (RuntimeException e) {
            LOGGER.error("Failed to load data maps", e);
        }
        try {
            NeoForge.EVENT_BUS.post(new DataMapsUpdatedEvent(access, DataMapsUpdatedEvent.UpdateCause.SERVER_REGISTRY_REBUILT));
        } catch (RuntimeException e) {
            LOGGER.error("Failed to process updated data maps", e);
        }
        // Event listeners may have modified the store, so recompute the encoded snapshot lazily.
        encodedCache = null;
        if (sync) {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                send(player, server);
            }
        }
    }

    private static void loadAll(RegistryAccess access, ResourceManager resourceManager) {
        encodedCache = null;
        DataMapStore.clear();
        RegistryOps<JsonElement> ops = access.createSerializationContext(JsonOps.INSTANCE);
        FileToIdConverter converter = FileToIdConverter.json("data_maps");
        Map<Identifier, DataMapType<?, ?>> registered = DataMapStore.types();
        for (Map.Entry<Identifier, List<Resource>> entry : converter.listMatchingResourceStacks(resourceManager).entrySet()) {
            Identifier fileId = converter.fileToId(entry.getKey());
            String path = fileId.getPath();
            String name = path.substring(path.lastIndexOf('/') + 1);
            Identifier typeId = Identifier.fromNamespaceAndPath(fileId.getNamespace(), name);
            DataMapType<?, ?> type = registered.get(typeId);
            if (type == null) {
                LOGGER.debug("Skipping data map file {} of unregistered data map type {}", entry.getKey(), typeId);
                continue;
            }
            loadType(castType(type), entry.getValue(), entry.getKey(), access, ops);
        }
    }

    @SuppressWarnings("unchecked")
    private static DataMapType<Object, Object> castType(DataMapType<?, ?> type) {
        return (DataMapType<Object, Object>) type;
    }

    @SuppressWarnings("unchecked")
    private static <R> @Nullable Registry<R> findRegistry(RegistryAccess access, ResourceKey<? extends Registry<R>> key) {
        Optional<Registry<R>> found = access.lookup(key);
        if (found.isPresent()) {
            return found.get();
        }
        return (Registry<R>) BuiltInRegistries.REGISTRY.getValue(key.identifier());
    }

    private record Value<R, T>(Either<TagKey<R>, ResourceKey<R>> source, T value) {
    }

    private static <R, T> void loadType(DataMapType<R, T> type, List<Resource> stack, Identifier fileName, RegistryAccess access, RegistryOps<JsonElement> ops) {
        Registry<R> registry = findRegistry(access, type.registryKey());
        if (registry == null) {
            LOGGER.warn("Data map type {} targets unknown registry {}", type.id(), type.registryKey().identifier());
            return;
        }
        Map<ResourceKey<R>, Value<R, T>> values = new LinkedHashMap<>();
        for (Resource resource : stack) {
            JsonObject root;
            try (BufferedReader reader = resource.openAsReader()) {
                JsonElement element = JsonParser.parseReader(reader);
                if (!element.isJsonObject()) {
                    LOGGER.warn("Data map file {} is not a JSON object", fileName);
                    continue;
                }
                root = element.getAsJsonObject();
            } catch (Exception e) {
                LOGGER.warn("Failed to read data map file {}", fileName, e);
                continue;
            }
            if (root.has("replace") && root.get("replace").isJsonPrimitive() && root.get("replace").getAsBoolean()) {
                values.clear();
            }
            if (root.has("values") && root.get("values").isJsonObject()) {
                for (Map.Entry<String, JsonElement> valueEntry : root.getAsJsonObject("values").entrySet()) {
                    addEntry(type, registry, ops, values, fileName, valueEntry.getKey(), valueEntry.getValue());
                }
            }
            JsonElement remove = root.get("neoforge:remove");
            if (remove != null && remove.isJsonArray()) {
                for (JsonElement removal : remove.getAsJsonArray()) {
                    if (removal.isJsonPrimitive()) {
                        Either<TagKey<R>, ResourceKey<R>> source = parseSource(type, removal.getAsString());
                        if (source != null) {
                            for (ResourceKey<R> key : expand(registry, source)) {
                                values.remove(key);
                            }
                        }
                    }
                }
            }
        }
        Map<ResourceKey<?>, Object> result = new LinkedHashMap<>();
        values.forEach((key, value) -> result.put(key, value.value()));
        DataMapStore.setValues(type, result);
        LOGGER.debug("Loaded {} entries for data map {}", result.size(), type.id());
    }

    private static <R, T> void addEntry(DataMapType<R, T> type, Registry<R> registry, RegistryOps<JsonElement> ops,
          Map<ResourceKey<R>, Value<R, T>> values, Identifier fileName, String keyString, JsonElement json) {
        Either<TagKey<R>, ResourceKey<R>> source = parseSource(type, keyString);
        if (source == null) {
            LOGGER.warn("Invalid key '{}' in data map file {}", keyString, fileName);
            return;
        }
        boolean replace = false;
        boolean required = true;
        DataResult<T> direct = type.codec().parse(ops, json);
        T value;
        if (direct.result().isPresent()) {
            value = direct.result().get();
        } else if (json.isJsonObject() && (json.getAsJsonObject().has("value") || json.getAsJsonObject().has("remove"))) {
            JsonObject wrapper = json.getAsJsonObject();
            if (wrapper.has("replace")) {
                replace = wrapper.get("replace").getAsBoolean();
            }
            if (wrapper.has("required")) {
                required = wrapper.get("required").getAsBoolean();
            }
            if (wrapper.has("remove")) {
                applyRemover(type, registry, ops, values, source, keyString, fileName, wrapper.get("remove"));
                return;
            }
            DataResult<T> wrapped = type.codec().parse(ops, wrapper.get("value"));
            if (wrapped.result().isEmpty()) {
                LOGGER.warn("Failed to parse value of '{}' in data map file {}: {}", keyString, fileName, wrapped.error().map(DataResult.Error::message).orElse("?"));
                return;
            }
            value = wrapped.result().get();
        } else {
            LOGGER.warn("Failed to parse value of '{}' in data map file {}: {}", keyString, fileName, direct.error().map(DataResult.Error::message).orElse("?"));
            return;
        }
        List<ResourceKey<R>> keys = expand(registry, source);
        if (keys.isEmpty() && source.right().isPresent() && required) {
            LOGGER.warn("Data map file {} references unknown entry '{}'", fileName, keyString);
        }
        for (ResourceKey<R> key : keys) {
            Value<R, T> existing = values.get(key);
            T newValue = value;
            if (existing != null && !replace && type instanceof AdvancedDataMapType<R, T, ?> advanced) {
                newValue = mergeTyped(advanced, registry, existing.source(), existing.value(), source, value);
            }
            values.put(key, new Value<>(source, newValue));
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static <R, T> T mergeTyped(AdvancedDataMapType<R, T, ?> type, Registry<R> registry,
          Either<TagKey<R>, ResourceKey<R>> firstSource, T firstValue, Either<TagKey<R>, ResourceKey<R>> secondSource, T secondValue) {
        DataMapValueMerger merger = type.merger();
        return (T) merger.merge(registry, firstSource, firstValue, secondSource, secondValue);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static <R, T> void applyRemover(DataMapType<R, T> type, Registry<R> registry, RegistryOps<JsonElement> ops,
          Map<ResourceKey<R>, Value<R, T>> values, Either<TagKey<R>, ResourceKey<R>> source, String keyString, Identifier fileName, JsonElement removeJson) {
        if (!(type instanceof AdvancedDataMapType advanced)) {
            LOGGER.warn("Data map {} is not advanced; cannot apply partial remover on '{}'", type.id(), keyString);
            return;
        }
        DataResult<?> parsedResult = advanced.removerCodec().parse(ops, removeJson);
        if (parsedResult.result().isEmpty()) {
            LOGGER.warn("Failed to parse remover of '{}' in data map file {}: {}", keyString, fileName,
                  parsedResult.error().map(DataResult.Error::message).orElse("?"));
            return;
        }
        DataMapValueRemover remover = (DataMapValueRemover) parsedResult.result().get();
        List<ResourceKey<R>> keys = expand(registry, source);
        for (ResourceKey<R> key : keys) {
            Value<R, T> existing = values.get(key);
            if (existing == null) {
                continue;
            }
            Optional<R> obj = registry.getOptional(key);
            if (obj.isEmpty()) {
                continue;
            }
            R object = obj.get();
            Optional<T> remaining = remover.remove(existing.value(), registry, source, object);
            if (remaining.isPresent()) {
                values.put(key, new Value<>(existing.source(), remaining.get()));
            } else {
                values.remove(key);
            }
        }
    }

    private static <R, T> @Nullable Either<TagKey<R>, ResourceKey<R>> parseSource(DataMapType<R, T> type, String key) {
        try {
            if (key.startsWith("#")) {
                return Either.left(TagKey.create(type.registryKey(), Identifier.parse(key.substring(1))));
            }
            return Either.right(ResourceKey.create(type.registryKey(), Identifier.parse(key)));
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static <R> List<ResourceKey<R>> expand(Registry<R> registry, Either<TagKey<R>, ResourceKey<R>> source) {
        List<ResourceKey<R>> keys = new ArrayList<>();
        if (source.right().isPresent()) {
            ResourceKey<R> key = source.right().get();
            if (registry.containsKey(key)) {
                keys.add(key);
            }
        } else {
            registry.get(source.left().get()).ifPresent(set -> {
                for (Holder<R> holder : set) {
                    holder.unwrapKey().ifPresent(keys::add);
                }
            });
        }
        return keys;
    }

    private static void send(ServerPlayer player, MinecraftServer server) {
        if (!ServerPlayNetworking.canSend(player, DataMapSyncPayload.TYPE)) {
            return;
        }
        try {
            byte[] data = encodedCache;
            if (data == null) {
                data = encode(server.registryAccess()).getBytes(StandardCharsets.UTF_8);
                encodedCache = data;
            }
            ServerPlayNetworking.send(player, new DataMapSyncPayload(data));
        } catch (RuntimeException e) {
            LOGGER.error("Failed to sync data maps to {}", player.getName().getString(), e);
        }
    }

    private static String encode(RegistryAccess access) {
        RegistryOps<JsonElement> ops = access.createSerializationContext(JsonOps.INSTANCE);
        JsonObject root = new JsonObject();
        for (DataMapType<?, ?> type : DataMapStore.types().values()) {
            if (type.networkCodec() != null) {
                root.add(type.id().toString(), encodeType(castType(type), ops));
            }
        }
        return root.toString();
    }

    private static <R, T> JsonArray encodeType(DataMapType<R, T> type, RegistryOps<JsonElement> ops) {
        JsonArray array = new JsonArray();
        for (Map.Entry<ResourceKey<R>, T> entry : DataMapStore.getAll(type).entrySet()) {
            DataResult<JsonElement> encoded = type.networkCodec().encodeStart(ops, entry.getValue());
            if (encoded.result().isPresent()) {
                JsonObject object = new JsonObject();
                object.addProperty("k", entry.getKey().identifier().toString());
                object.add("v", encoded.result().get());
                array.add(object);
            } else {
                LOGGER.warn("Failed to encode data map value for {} in {}: {}", entry.getKey().identifier(), type.id(),
                      encoded.error().map(DataResult.Error::message).orElse("?"));
            }
        }
        return array;
    }

    /**
     * Client side, called on the client main thread by {@code ClientPayloads}. When {@code integratedServer} is true the
     * client shares {@link DataMapStore} with the in-process server and nothing is overwritten.
     */
    public static void handleClient(DataMapSyncPayload payload, RegistryAccess registries, boolean integratedServer) {
        if (integratedServer || payload.json() == null) {
            return;
        }
        try {
            JsonObject root = JsonParser.parseString(new String(payload.json(), StandardCharsets.UTF_8)).getAsJsonObject();
            RegistryOps<JsonElement> ops = registries.createSerializationContext(JsonOps.INSTANCE);
            Map<Identifier, DataMapType<?, ?>> types = DataMapStore.types();
            Map<DataMapType<?, ?>, Map<ResourceKey<?>, Object>> decodedAll = new LinkedHashMap<>();
            for (DataMapType<?, ?> type : types.values()) {
                JsonElement array = root.get(type.id().toString());
                if (array != null && array.isJsonArray() && type.networkCodec() != null) {
                    decodedAll.put(type, decodeType(castType(type), array.getAsJsonArray(), ops));
                }
            }
            // Replace the whole client snapshot only after full decode succeeded: avoids partial wipe on malformed packets
            // and drops any leftover values from a previously joined server or singleplayer session.
            DataMapStore.clear();
            for (Map.Entry<DataMapType<?, ?>, Map<ResourceKey<?>, Object>> entry : decodedAll.entrySet()) {
                DataMapStore.setValues(entry.getKey(), entry.getValue());
            }
        } catch (RuntimeException e) {
            LOGGER.error("Failed to read synced data maps", e);
        }
        try {
            NeoForge.EVENT_BUS.post(new DataMapsUpdatedEvent(registries, DataMapsUpdatedEvent.UpdateCause.CLIENT_SYNC));
        } catch (RuntimeException e) {
            LOGGER.error("Failed to process synced data maps", e);
        }
    }

    private static <R, T> Map<ResourceKey<?>, Object> decodeType(DataMapType<R, T> type, JsonArray array, RegistryOps<JsonElement> ops) {
        Map<ResourceKey<?>, Object> values = new LinkedHashMap<>();
        for (JsonElement element : array) {
            JsonObject object = element.getAsJsonObject();
            ResourceKey<R> key = ResourceKey.create(type.registryKey(), Identifier.parse(object.get("k").getAsString()));
            DataResult<T> decoded = type.networkCodec().parse(ops, object.get("v"));
            if (decoded.result().isPresent()) {
                values.put(key, decoded.result().get());
            } else {
                LOGGER.warn("Failed to decode synced data map value for {} in {}: {}", key.identifier(), type.id(),
                      decoded.error().map(DataResult.Error::message).orElse("?"));
            }
        }
        return values;
    }
}
