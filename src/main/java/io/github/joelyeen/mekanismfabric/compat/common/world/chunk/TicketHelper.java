package io.github.joelyeen.mekanismfabric.compat.common.world.chunk;

import java.util.Collections;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.jspecify.annotations.Nullable;

/**
 * Lets a {@link LoadingValidationCallback} inspect and remove a controller's active tickets for a given server level.
 * For block owners, {@code ticking == true} targets natural-spawning (simulation) tickets and {@code false} targets normal tickets.
 */
public class TicketHelper {

    @Nullable
    private final ServerLevel level;
    @Nullable
    private final TicketController controller;

    public TicketHelper() {
        this(null, null);
    }

    public TicketHelper(@Nullable ServerLevel level, @Nullable TicketController controller) {
        this.level = level;
        this.controller = controller;
    }

    public Map<BlockPos, TicketSet> getBlockTickets() {
        return level != null && controller != null ? controller.blockTickets(level) : Collections.emptyMap();
    }

    public Map<UUID, TicketSet> getEntityTickets() {
        return level != null && controller != null ? controller.entityTickets(level) : Collections.emptyMap();
    }

    public void removeAllTickets(BlockPos owner) {
        if (level != null && controller != null) {
            controller.removeAllBlockTickets(level, owner);
        }
    }

    public void removeAllTickets(UUID owner) {
        if (level != null && controller != null) {
            controller.removeAllEntityTickets(level, owner);
        }
    }

    public void removeTicket(BlockPos owner, long chunk, boolean ticking) {
        if (level != null && controller != null) {
            controller.removeBlockTicket(level, owner, chunk, ticking);
        }
    }

    public void removeTicket(UUID owner, long chunk, boolean ticking) {
        if (level != null && controller != null) {
            controller.removeEntityTicket(level, owner, chunk, ticking);
        }
    }
}
