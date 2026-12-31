package io.github.joelyeen.mekanismfabric.compat.common.world.chunk;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Forces chunks for an owner, tracked per controller and per owner position/UUID.
 * Normal (loading-only) and ticking (natural spawning) tickets use separate non-persistent vanilla {@link TicketType}s
 * with reference counts so owners never release each other's tickets. Ticket ownership records persist in world saved data,
 * are restored on server start, and are validated by {@link LoadingValidationCallback} on the server thread after startup.
 */
public class TicketController {

    private final Identifier id;
    @Nullable
    private final LoadingValidationCallback callback;

    public TicketController(Identifier id) {
        this(id, null);
    }

    public TicketController(Identifier id, @Nullable LoadingValidationCallback callback) {
        this.id = Objects.requireNonNull(id, "id");
        this.callback = callback;
        Manager.register(this);
    }

    public Identifier id() {
        return id;
    }

    @Nullable
    public LoadingValidationCallback callback() {
        return callback;
    }

    public boolean forceChunk(ServerLevel level, BlockPos owner, int chunkX, int chunkZ, boolean add, boolean ticking) {
        return Manager.force(this, level, Owner.keyOf(owner), ChunkPos.pack(chunkX, chunkZ), add, ticking);
    }

    /** Forces or releases a chunk ticket owned by an entity UUID. */
    public boolean forceEntityChunk(ServerLevel level, UUID owner, int chunkX, int chunkZ, boolean add, boolean ticking) {
        return Manager.force(this, level, Owner.keyOf(owner), ChunkPos.pack(chunkX, chunkZ), add, ticking);
    }

    // Package-private helpers for TicketHelper

    Map<BlockPos, TicketSet> blockTickets(ServerLevel level) {
        Map<BlockPos, TicketSet> out = new LinkedHashMap<>();
        synchronized (Manager.class) {
            Map<String, Map<Long, LongSet>> current = Manager.ticketsOf(this, level);
            if (current != null) {
                for (Map.Entry<String, Map<Long, LongSet>> e : current.entrySet()) {
                    if (e.getKey().startsWith("b:")) {
                        BlockPos pos = BlockPos.of(Long.parseLong(e.getKey().substring(2)));
                        TicketSet set = toTicketSet(e.getValue());
                        if (set != null) {
                            out.put(pos, set);
                        }
                    }
                }
            }
        }
        return Collections.unmodifiableMap(out);
    }

    Map<UUID, TicketSet> entityTickets(ServerLevel level) {
        Map<UUID, TicketSet> out = new LinkedHashMap<>();
        synchronized (Manager.class) {
            Map<String, Map<Long, LongSet>> current = Manager.ticketsOf(this, level);
            if (current != null) {
                for (Map.Entry<String, Map<Long, LongSet>> e : current.entrySet()) {
                    if (e.getKey().startsWith("u:")) {
                        UUID uuid = UUID.fromString(e.getKey().substring(2));
                        TicketSet set = toTicketSet(e.getValue());
                        if (set != null) {
                            out.put(uuid, set);
                        }
                    }
                }
            }
        }
        return Collections.unmodifiableMap(out);
    }

    @Nullable
    private static TicketSet toTicketSet(Map<Long, LongSet> sets) {
        LongSet normal = sets.get(0L);
        LongSet spawning = sets.get(1L);
        if ((normal == null || normal.isEmpty()) && (spawning == null || spawning.isEmpty())) {
            return null;
        }
        LongSet n = normal == null ? new LongOpenHashSet() : new LongOpenHashSet(normal);
        LongSet s = spawning == null ? new LongOpenHashSet() : new LongOpenHashSet(spawning);
        return new TicketSet(n, s);
    }

    void removeBlockTicket(ServerLevel level, BlockPos owner, long chunk, boolean ticking) {
        Manager.removeTicket(this, level, Owner.keyOf(owner), chunk, ticking);
    }

    void removeAllBlockTickets(ServerLevel level, BlockPos owner) {
        Manager.removeAll(this, level, Owner.keyOf(owner));
    }

    void removeEntityTicket(ServerLevel level, UUID owner, long chunk, boolean ticking) {
        Manager.removeTicket(this, level, Owner.keyOf(owner), chunk, ticking);
    }

    void removeAllEntityTickets(ServerLevel level, UUID owner) {
        Manager.removeAll(this, level, Owner.keyOf(owner));
    }

    private static final class Owner {

        final String id;
        @Nullable
        final BlockPos pos;
        @Nullable
        final UUID uuid;

        private Owner(String id, @Nullable BlockPos pos, @Nullable UUID uuid) {
            this.id = id;
            this.pos = pos;
            this.uuid = uuid;
        }

        static Owner keyOf(BlockPos pos) {
            BlockPos immutable = pos.immutable();
            return new Owner("b:" + immutable.asLong(), immutable, null);
        }

        static Owner keyOf(UUID uuid) {
            return new Owner("u:" + uuid, null, uuid);
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Owner other && id.equals(other.id);
        }

        @Override
        public int hashCode() {
            return id.hashCode();
        }
    }

    /** Persisted owner ticket entry. */
    private record TicketEntry(String controller, String dimension, String owner, List<Long> normal, List<Long> spawning) {

        public static final Codec<TicketEntry> CODEC = RecordCodecBuilder.create(instance -> instance.group(
              Codec.STRING.fieldOf("controller").forGetter(TicketEntry::controller),
              Codec.STRING.fieldOf("dimension").forGetter(TicketEntry::dimension),
              Codec.STRING.fieldOf("owner").forGetter(TicketEntry::owner),
              Codec.LONG.listOf().fieldOf("normal").forGetter(TicketEntry::normal),
              Codec.LONG.listOf().fieldOf("spawning").forGetter(TicketEntry::spawning)
        ).apply(instance, TicketEntry::new));
    }

    /** Saved data backing persistent owner tickets; vanilla runtime chunk tickets themselves are non-persistent. */
    private static final class SavedTickets extends SavedData {

        private static final Codec<SavedTickets> CODEC = RecordCodecBuilder.create(instance -> instance.group(
              TicketEntry.CODEC.listOf().optionalFieldOf("tickets", List.of()).forGetter(SavedTickets::entries)
        ).apply(instance, SavedTickets::new));

        private static final SavedDataType<SavedTickets> TYPE = new SavedDataType<>(
              Identifier.fromNamespaceAndPath("mekanism", "compat_chunk_tickets"),
              SavedTickets::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

        private final Map<String, Map<String, TicketEntry>> byController;

        public SavedTickets() {
            this(List.of());
        }

        private SavedTickets(List<TicketEntry> entries) {
            this.byController = new HashMap<>();
            for (TicketEntry entry : entries) {
                put(entry);
            }
        }

        public List<TicketEntry> entries() {
            List<TicketEntry> all = new ArrayList<>();
            for (Map<String, TicketEntry> byOwner : byController.values()) {
                all.addAll(byOwner.values());
            }
            return all;
        }

        void put(TicketEntry entry) {
            byController.computeIfAbsent(entry.controller() + "|" + entry.dimension(), k -> new HashMap<>())
                  .put(entry.owner(), entry);
            setDirty(true);
        }

        void remove(String controllerKey, String ownerId) {
            Map<String, TicketEntry> map = byController.get(controllerKey);
            if (map != null) {
                map.remove(ownerId);
                if (map.isEmpty()) {
                    byController.remove(controllerKey);
                }
                setDirty(true);
            }
        }
    }

    private static final class Manager {

        private static final Logger LOGGER = LoggerFactory.getLogger("Mekanism/Tickets");
        private static final TicketType NORMAL_TICKET = new TicketType(TicketType.NO_TIMEOUT,
              TicketType.FLAG_LOADING | TicketType.FLAG_KEEP_DIMENSION_ACTIVE);
        private static final TicketType TICKING_TICKET = new TicketType(TicketType.NO_TIMEOUT,
              TicketType.FLAG_LOADING | TicketType.FLAG_SIMULATION | TicketType.FLAG_KEEP_DIMENSION_ACTIVE);

        private static final List<TicketController> CONTROLLERS = new CopyOnWriteArrayList<>();
        /** Per controller -> per level -> per owner key -> (0 = normal, 1 = spawning) -> chunk set. */
        private static final Map<TicketController, Map<ServerLevel, Map<String, Map<Long, LongSet>>>> TICKETS = new IdentityHashMap<>();
        private static final Map<ServerLevel, Map<Long, Integer>> NORMAL_COUNTS = new IdentityHashMap<>();
        private static final Map<ServerLevel, Map<Long, Integer>> TICKING_COUNTS = new IdentityHashMap<>();
        private static final Map<MinecraftServer, Integer> TICK_AGE = new IdentityHashMap<>();
        @Nullable
        private static SavedTickets savedData;
        private static boolean hooksInstalled;

        private Manager() {
        }

        static synchronized void register(TicketController controller) {
            if (!CONTROLLERS.contains(controller)) {
                CONTROLLERS.add(controller);
            }
            installHooks();
        }

        private static synchronized void installHooks() {
            if (hooksInstalled) {
                return;
            }
            hooksInstalled = true;
            ServerLifecycleEvents.SERVER_STARTED.register(server -> {
                synchronized (Manager.class) {
                    savedData = server.overworld().getDataStorage().computeIfAbsent(SavedTickets.TYPE);
                    for (ServerLevel level : server.getAllLevels()) {
                        restoreLevel(server, level);
                    }
                }
            });
            ServerTickEvents.END_SERVER_TICK.register(server -> {
                synchronized (Manager.class) {
                    int age = TICK_AGE.getOrDefault(server, 0) + 1;
                    TICK_AGE.put(server, age);
                    if (age == 20) {
                        for (ServerLevel level : server.getAllLevels()) {
                            validateAll(server, level);
                        }
                    }
                }
            });
            ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
                synchronized (Manager.class) {
                    TICK_AGE.remove(server);
                    for (ServerLevel level : server.getAllLevels()) {
                        clearLevel(level);
                    }
                    savedData = null;
                }
            });
        }

        private static String controllerKey(TicketController controller, ServerLevel level) {
            return controller.id() + "|" + level.dimension().identifier();
        }

        private static void restoreLevel(MinecraftServer server, ServerLevel level) {
            if (savedData == null) {
                return;
            }
            for (TicketController controller : CONTROLLERS) {
                for (TicketEntry entry : savedData.entries()) {
                    if (!entry.controller().equals(controller.id().toString()) || !entry.dimension().equals(level.dimension().identifier().toString())) {
                        continue;
                    }
                    String ownerId = entry.owner();
                    Map<ServerLevel, Map<String, Map<Long, LongSet>>> byLevel = TICKETS.computeIfAbsent(controller, k -> new IdentityHashMap<>());
                    Map<String, Map<Long, LongSet>> byOwner = byLevel.computeIfAbsent(level, k -> new HashMap<>());
                    Map<Long, LongSet> sets = byOwner.computeIfAbsent(ownerId, k -> new HashMap<>());
                    for (long chunk : entry.normal()) {
                        LongSet set = sets.computeIfAbsent(0L, k -> new LongOpenHashSet());
                        if (set.add(chunk)) {
                            incrementVanilla(level, chunk, false);
                        }
                    }
                    for (long chunk : entry.spawning()) {
                        LongSet set = sets.computeIfAbsent(1L, k -> new LongOpenHashSet());
                        if (set.add(chunk)) {
                            incrementVanilla(level, chunk, true);
                        }
                    }
                }
            }
        }

        private static void validateAll(MinecraftServer server, ServerLevel level) {
            if (!server.isSameThread()) {
                server.execute(() -> validateAll(server, level));
                return;
            }
            for (TicketController controller : CONTROLLERS) {
                LoadingValidationCallback callback = controller.callback();
                if (callback != null) {
                    try {
                        callback.validateTickets(level, new TicketHelper(level, controller));
                    } catch (RuntimeException e) {
                        LOGGER.error("Ticket validation failed for {} in {}", controller.id(), level.dimension().identifier(), e);
                    }
                }
            }
        }

        static synchronized @Nullable Map<String, Map<Long, LongSet>> ticketsOf(TicketController controller, ServerLevel level) {
            Map<ServerLevel, Map<String, Map<Long, LongSet>>> byLevel = TICKETS.get(controller);
            return byLevel == null ? null : byLevel.get(level);
        }

        private static void syncSaved(TicketController controller, ServerLevel level, String ownerId, Map<Long, LongSet> sets) {
            if (savedData == null) {
                return;
            }
            String cKey = controllerKey(controller, level);
            TicketSet compact = toTicketSet(sets);
            if (compact == null) {
                savedData.remove(cKey, ownerId);
                return;
            }
            List<Long> normal = new ArrayList<>(compact.normal().size());
            for (long l : compact.normal()) normal.add(l);
            List<Long> spawning = new ArrayList<>(compact.naturalSpawning().size());
            for (long l : compact.naturalSpawning()) spawning.add(l);
            savedData.put(new TicketEntry(controller.id().toString(), level.dimension().identifier().toString(), ownerId, normal, spawning));
        }

        static boolean force(TicketController controller, ServerLevel level, Owner owner, long chunk, boolean add, boolean ticking) {
            if (!level.getServer().isSameThread()) {
                level.getServer().execute(() -> force(controller, level, owner, chunk, add, ticking));
                return true;
            }
            synchronized (Manager.class) {
                Map<ServerLevel, Map<String, Map<Long, LongSet>>> byLevel = TICKETS.computeIfAbsent(controller, k -> new IdentityHashMap<>());
                Map<String, Map<Long, LongSet>> byOwner = byLevel.computeIfAbsent(level, k -> new HashMap<>());
                Map<Long, LongSet> sets = byOwner.computeIfAbsent(owner.id, k -> new HashMap<>());
                LongSet target = sets.computeIfAbsent(ticking ? 1L : 0L, k -> new LongOpenHashSet());
                boolean already = target.contains(chunk);
                if (add && !already) {
                    LongSet other = sets.get(ticking ? 0L : 1L);
                    if (other != null && other.remove(chunk)) {
                        decrementVanilla(level, chunk, !ticking);
                    }
                    target.add(chunk);
                    incrementVanilla(level, chunk, ticking);
                    syncSaved(controller, level, owner.id, sets);
                    return true;
                } else if (!add && already) {
                    target.remove(chunk);
                    decrementVanilla(level, chunk, ticking);
                    cleanupOwner(controller, level, owner.id, byOwner, sets);
                    return true;
                } else if (!add) {
                    LongSet other = sets.get(ticking ? 0L : 1L);
                    if (other != null && other.remove(chunk)) {
                        decrementVanilla(level, chunk, !ticking);
                        cleanupOwner(controller, level, owner.id, byOwner, sets);
                        return true;
                    }
                }
                return already || !add;
            }
        }

        static void removeTicket(TicketController controller, ServerLevel level, Owner owner, long chunk, boolean ticking) {
            if (!level.getServer().isSameThread()) {
                level.getServer().execute(() -> removeTicket(controller, level, owner, chunk, ticking));
                return;
            }
            synchronized (Manager.class) {
                Map<ServerLevel, Map<String, Map<Long, LongSet>>> byLevel = TICKETS.get(controller);
                Map<String, Map<Long, LongSet>> byOwner = byLevel == null ? null : byLevel.get(level);
                Map<Long, LongSet> sets = byOwner == null ? null : byOwner.get(owner.id);
                if (sets == null) {
                    return;
                }
                LongSet set = sets.get(ticking ? 1L : 0L);
                if (set != null && set.remove(chunk)) {
                    decrementVanilla(level, chunk, ticking);
                }
                cleanupOwner(controller, level, owner.id, byOwner, sets);
            }
        }

        static void removeAll(TicketController controller, ServerLevel level, Owner owner) {
            if (!level.getServer().isSameThread()) {
                level.getServer().execute(() -> removeAll(controller, level, owner));
                return;
            }
            synchronized (Manager.class) {
                Map<ServerLevel, Map<String, Map<Long, LongSet>>> byLevel = TICKETS.get(controller);
                Map<String, Map<Long, LongSet>> byOwner = byLevel == null ? null : byLevel.get(level);
                Map<Long, LongSet> sets = byOwner == null ? null : byOwner.get(owner.id);
                if (sets == null) {
                    return;
                }
                for (Map.Entry<Long, LongSet> entry : new ArrayList<>(sets.entrySet())) {
                    boolean ticking = entry.getKey() == 1L;
                    for (long chunk : entry.getValue()) {
                        decrementVanilla(level, chunk, ticking);
                    }
                }
                byOwner.remove(owner.id);
                if (savedData != null) {
                    savedData.remove(controllerKey(controller, level), owner.id);
                }
            }
        }

        private static void cleanupOwner(TicketController controller, ServerLevel level, String ownerId,
              Map<String, Map<Long, LongSet>> byOwner, Map<Long, LongSet> sets) {
            sets.values().removeIf(LongSet::isEmpty);
            if (sets.isEmpty()) {
                byOwner.remove(ownerId);
            }
            syncSaved(controller, level, ownerId, sets);
        }

        private static void incrementVanilla(ServerLevel level, long chunk, boolean ticking) {
            Map<Long, Integer> counts = (ticking ? TICKING_COUNTS : NORMAL_COUNTS).computeIfAbsent(level, k -> new HashMap<>());
            int count = counts.merge(chunk, 1, Integer::sum);
            if (count == 1) {
                level.getChunkSource().addTicketWithRadius(ticking ? TICKING_TICKET : NORMAL_TICKET, new ChunkPos(ChunkPos.getX(chunk), ChunkPos.getZ(chunk)), 0);
            }
        }

        private static void decrementVanilla(ServerLevel level, long chunk, boolean ticking) {
            Map<Long, Integer> counts = (ticking ? TICKING_COUNTS : NORMAL_COUNTS).get(level);
            if (counts == null) {
                return;
            }
            Integer current = counts.get(chunk);
            if (current == null || current <= 0) {
                return;
            }
            if (current == 1) {
                counts.remove(chunk);
                level.getChunkSource().removeTicketWithRadius(ticking ? TICKING_TICKET : NORMAL_TICKET, new ChunkPos(ChunkPos.getX(chunk), ChunkPos.getZ(chunk)), 0);
            } else {
                counts.put(chunk, current - 1);
            }
        }

        private static void clearLevel(ServerLevel level) {
            NORMAL_COUNTS.remove(level);
            TICKING_COUNTS.remove(level);
            for (Map<ServerLevel, Map<String, Map<Long, LongSet>>> byLevel : TICKETS.values()) {
                byLevel.remove(level);
            }
        }
    }
}
