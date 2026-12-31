package io.github.joelyeen.mekanismfabric.compat.capabilities;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerBlockEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Tracks live {@link BlockCapabilityCache}s and notifies them when capabilities at their position may have changed. */
public final class CapabilityInvalidation {

    private static final Object LOCK = new Object();
    private static final Map<Level, Map<Long, List<WeakReference<BlockCapabilityCache<?, ?>>>>> CACHES = new WeakHashMap<>();
    private static final int SWEEP_INTERVAL = 64;
    private static int tracksSinceSweep;
    private static volatile boolean hooksRegistered;

    static {
        ensureHooks();
    }

    private CapabilityInvalidation() {
    }

    /** Registers native Fabric lifecycle hooks so block entity load/unload and server stop clean or invalidate caches. */
    public static void ensureHooks() {
        if (hooksRegistered) {
            return;
        }
        synchronized (CapabilityInvalidation.class) {
            if (hooksRegistered) {
                return;
            }
            ServerBlockEntityEvents.BLOCK_ENTITY_LOAD.register(CapabilityInvalidation::onBlockEntityChanged);
            ServerBlockEntityEvents.BLOCK_ENTITY_UNLOAD.register(CapabilityInvalidation::onBlockEntityChanged);
            ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
                synchronized (LOCK) {
                    CACHES.clear();
                }
            });
            hooksRegistered = true;
        }
    }

    private static void onBlockEntityChanged(BlockEntity blockEntity, ServerLevel level) {
        invalidate(level, blockEntity.getBlockPos());
    }

    static synchronized void track(BlockCapabilityCache<?, ?> cache) {
        ensureHooks();
        synchronized (LOCK) {
            Map<Long, List<WeakReference<BlockCapabilityCache<?, ?>>>> byPos = CACHES.computeIfAbsent(cache.level(), key -> new HashMap<>());
            List<WeakReference<BlockCapabilityCache<?, ?>>> refs = byPos.computeIfAbsent(cache.pos().asLong(), key -> new ArrayList<>(2));
            refs.removeIf(ref -> ref.get() == null);
            refs.add(new WeakReference<>(cache));
            if (++tracksSinceSweep >= SWEEP_INTERVAL) {
                tracksSinceSweep = 0;
                CACHES.entrySet().removeIf(entry -> {
                    entry.getValue().values().removeIf(list -> {
                        list.removeIf(ref -> ref.get() == null);
                        return list.isEmpty();
                    });
                    return entry.getValue().isEmpty();
                });
            }
        }
    }

    public static synchronized int trackedCount(Level level, BlockPos pos) {
        synchronized (LOCK) {
            Map<Long, List<WeakReference<BlockCapabilityCache<?, ?>>>> byPos = CACHES.get(level);
            List<WeakReference<BlockCapabilityCache<?, ?>>> refs = byPos == null ? null : byPos.get(pos.asLong());
            if (refs == null) {
                return 0;
            }
            int count = 0;
            for (WeakReference<BlockCapabilityCache<?, ?>> ref : refs) {
                if (ref.get() != null) {
                    count++;
                }
            }
            return count;
        }
    }

    public static void invalidate(Level level, BlockPos pos) {
        if (level == null || pos == null) {
            return;
        }
        List<BlockCapabilityCache<?, ?>> toNotify = null;
        synchronized (LOCK) {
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
        if (toNotify != null) {
            //Notify outside the lock: listeners may query capabilities or create further caches
            for (BlockCapabilityCache<?, ?> cache : toNotify) {
                cache.notifyInvalidated();
            }
        }
    }
}
