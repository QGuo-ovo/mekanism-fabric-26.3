package io.github.joelyeen.mekanismfabric.compat.datamaps;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import org.jspecify.annotations.Nullable;

/**
 * Stores registered data map types and their current values. Reads may happen from render or server threads, so all maps
 * and returned views are immutable or concurrent-safe snapshots.
 */
public final class DataMapStore {

    private static final Map<Identifier, DataMapType<?, ?>> TYPES = new ConcurrentHashMap<>();
    private static final Map<Identifier, Map<ResourceKey<?>, Object>> VALUES = new ConcurrentHashMap<>();

    private DataMapStore() {
    }

    public static void registerType(DataMapType<?, ?> type) {
        TYPES.put(type.id(), type);
    }

    /** Immutable snapshot of registered data map types. */
    public static Map<Identifier, DataMapType<?, ?>> types() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(TYPES));
    }

    /** Replaces the values of a type with an immutable copy of the given map. */
    public static void setValues(DataMapType<?, ?> type, Map<ResourceKey<?>, Object> values) {
        if (type == null) {
            return;
        }
        if (values == null || values.isEmpty()) {
            VALUES.remove(type.id());
        } else {
            VALUES.put(type.id(), Collections.unmodifiableMap(new LinkedHashMap<>(values)));
        }
    }

    public static void clear() {
        VALUES.clear();
    }

    @Nullable
    @SuppressWarnings("unchecked")
    public static <R, T> T get(DataMapType<R, T> type, ResourceKey<R> key) {
        Map<ResourceKey<?>, Object> values = VALUES.get(type.id());
        return values == null ? null : (T) values.get(key);
    }

    @SuppressWarnings("unchecked")
    public static <R, T> Map<ResourceKey<R>, T> getAll(DataMapType<R, T> type) {
        Map<ResourceKey<?>, Object> values = VALUES.get(type.id());
        return values == null ? Map.of() : (Map<ResourceKey<R>, T>) (Map<?, ?>) values;
    }
}
