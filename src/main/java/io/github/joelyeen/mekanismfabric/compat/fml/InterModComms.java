package io.github.joelyeen.mekanismfabric.compat.fml;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;

/**
 * In-process mod-to-mod message channel backed by a thread-safe per-(receiverModId, method) queue.
 */
public final class InterModComms {

    private static final Map<String, Map<String, List<Supplier<?>>>> MESSAGES = new ConcurrentHashMap<>();

    private InterModComms() {
    }

    /** Queues a message supplier for {@code modId}'s listener of {@code method}. @return false if an argument was null. */
    public static boolean sendTo(String modId, String method, Supplier<?> thing) {
        if (modId == null || method == null || thing == null) {
            return false;
        }
        MESSAGES.computeIfAbsent(modId, k -> new ConcurrentHashMap<>())
                .computeIfAbsent(method, k -> new CopyOnWriteArrayList<>())
                .add(thing);
        return true;
    }

    /** Atomically takes and removes all queued messages for ({@code modId}, {@code method}). */
    public static List<Supplier<?>> drain(String modId, String method) {
        Objects.requireNonNull(modId, "modId");
        Objects.requireNonNull(method, "method");
        Map<String, List<Supplier<?>>> byMethod = MESSAGES.get(modId);
        if (byMethod == null) {
            return List.of();
        }
        List<Supplier<?>> removed = byMethod.remove(method);
        return removed == null ? List.of() : List.copyOf(removed);
    }
}
