package io.github.joelyeen.mekanismfabric.compat.events;

import io.github.joelyeen.mekanismfabric.compat.bus.Event;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.item.crafting.RecipeType;
import org.jspecify.annotations.Nullable;

/**
 * Fired when data pack data is sent to a player (or to everyone, when player is null): on login for that player and after a
 * successful {@code /reload} for all players. {@link #sendRecipes(RecipeType)} records the requested recipe types; the compat layer
 * syncs the matching recipes to the clients once the event has been posted (see {@code RecipeSync}).
 */
public class OnDatapackSyncEvent extends Event {

    private final PlayerList playerList;
    @Nullable
    private final ServerPlayer player;
    private final Set<RecipeType<?>> requestedRecipeTypes = new LinkedHashSet<>();

    public OnDatapackSyncEvent(PlayerList playerList, @Nullable ServerPlayer player) {
        this.playerList = playerList;
        this.player = player;
    }

    public PlayerList getPlayerList() {
        return playerList;
    }

    @Nullable
    public ServerPlayer getPlayer() {
        return player;
    }

    public Stream<ServerPlayer> getRelevantPlayers() {
        return player == null ? playerList.getPlayers().stream() : Stream.of(player);
    }

    /** Requests that the recipes of the given type are synced to the relevant clients (vanilla only syncs what its recipe book needs). */
    public void sendRecipes(RecipeType<?> type) {
        requestedRecipeTypes.add(type);
    }

    /** The recipe types requested via {@link #sendRecipes(RecipeType)} so far. */
    public Set<RecipeType<?>> getRequestedRecipeTypes() {
        return Collections.unmodifiableSet(requestedRecipeTypes);
    }
}
