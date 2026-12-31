package io.github.joelyeen.mekanismfabric.compat.events;

import io.github.joelyeen.mekanismfabric.compat.bus.Event;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.item.crafting.RecipeType;
import org.jspecify.annotations.Nullable;

/**
 * Fired when datapack data is sent to a player (login) or to all players after a successful datapack reload
 * (when {@code player} is null). {@link #sendRecipes(RecipeType)} records the recipe types listeners want synced;
 * recipe transport itself is handled natively by Fabric's official recipe synchronization (no custom gzip payload).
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

    public void sendRecipes(RecipeType<?> type) {
        if (type != null) {
            requestedRecipeTypes.add(Objects.requireNonNull(type));
        }
    }

    public Set<RecipeType<?>> getRequestedRecipeTypes() {
        return Collections.unmodifiableSet(requestedRecipeTypes);
    }
}
