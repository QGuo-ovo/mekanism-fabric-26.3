package io.github.joelyeen.mekanismfabric.compat.common.world.chunk;

import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.Objects;

/** The chunks a ticket owner has forced, split by whether they also do natural spawning. */
public record TicketSet(LongSet normal, LongSet naturalSpawning) {

    public TicketSet {
        Objects.requireNonNull(normal, "normal");
        Objects.requireNonNull(naturalSpawning, "naturalSpawning");
    }
}
