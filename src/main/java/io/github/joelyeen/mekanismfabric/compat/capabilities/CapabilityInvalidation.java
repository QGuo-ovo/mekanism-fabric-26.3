package io.github.joelyeen.mekanismfabric.compat.capabilities;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/**
 * Tracks live {@link BlockCapabilityCache}s so they can be told when the capabilities at a position may have changed.
 * <p>
 * Call {@link #invalidate(Level, BlockPos)} when a block there changes, is removed, or its capabilities change. The
 * injected {@code Level#invalidateCapabilities(BlockPos)} and {@code BlockEntity#invalidateCapabilities()} do this.
 * NOTE: NeoForge also invalidates automatically on block and chunk changes. That wiring is not done yet.
 */
public final class CapabilityInvalidation {

    private static final Map<Level, Map<Long, List<WeakReference<BlockCapabilityCache<?, ?>>>>> CACHES = new WeakHashMap<>();
    /** Every this many tracked caches, sweep all levels for cleared weak references so dead entries cannot accumulate. */
    private static final int SWEEP_INTERVAL = 64;
    private static int tracksSinceSweep;

    private CapabilityInvalidation() {
    }

    static synchronized void track(BlockCapabilityCache<?, ?> cache) {
        Map<Long, List<WeakReference<BlockCapabilityCache<?, ?>>>> byPos = CACHES.computeIfAbsent(cache.level(), key -> new HashMap<>());
        List<WeakReference<BlockCapabilityCache<?, ?>>> refs = byPos.computeIfAbsent(cache.pos().asLong(), key -> new ArrayList<>(2));
        refs.removeIf(ref -> ref.get() == null);
        refs.add(new WeakReference<>(cache));
        if (++tracksSinceSweep >= SWEEP_INTERVAL) {
            tracksSinceSweep = 0;
            for (Map<Long, List<WeakReference<BlockCapabilityCache<?, ?>>>> levelCaches : CACHES.values()) {
                levelCaches.values().removeIf(list -> {
                    list.removeIf(ref -> ref.get() == null);
                    return list.isEmpty();
                });
            }
        }
    }

    /** Diagnostics only: how many live caches are currently tracked at the position. */
    public static synchronized int trackedCount(Level level, BlockPos pos) {
        Map<Long, List<WeakReference<BlockCapabilityCache<?, ?>>>> byPos = CACHES.get(level);
        List<WeakReference<BlockCapabilityCache<?, ?>>> refs = byPos == null ? null : byPos.get(pos.asLong());
        return refs == null ? 0 : refs.size();
    }

    public static void invalidate(Level level, BlockPos pos) {
        //Most positions have no tracked caches, so stay allocation free until there is at least one live cache to notify
        List<BlockCapabilityCache<?, ?>> toNotify = null;
        synchronized (CapabilityInvalidation.class) {
            Map<Long, List<WeakReference<BlockCapabilityCache<?, ?>>>> byPos = CACHES.get(level);
            if (byPos == null) {
                return;
            }
            List<WeakReference<BlockCapabilityCache<?, ?>>> refs = byPos.get(pos.asLong());
            if (refs == null) {
                return;
            }
            for (int i = refs.size() - 1; i >= 0; i--) {
                BlockCapabilityCache<?, ?> cache = refs.get(i).get();
                if (cache == null || !cache.isStillValid()) {
                    refs.remove(i);
                } else {
                    if (toNotify == null) {
                        toNotify = new ArrayList<>(refs.size());
                    }
                    toNotify.add(cache);
                }
            }
            if (refs.isEmpty()) {
                byPos.remove(pos.asLong());
            }
        }
        if (toNotify == null) {
            return;
        }
        //Notify outside the lock, listeners may query capabilities or create new caches
        if (io.github.joelyeen.mekanismfabric.compat.Diag.isEnabled()) {
            io.github.joelyeen.mekanismfabric.compat.Diag.event("cap-invalidate", "capabilities at {} invalidated, notifying {} cache listener(s) (transmitter acceptor refresh / ejector / multiblock)", pos, toNotify.size());
        }
        for (BlockCapabilityCache<?, ?> cache : toNotify) {
            cache.notifyInvalidated();
        }
    }
}
