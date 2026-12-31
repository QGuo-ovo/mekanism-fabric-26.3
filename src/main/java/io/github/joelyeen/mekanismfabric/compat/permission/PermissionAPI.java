package io.github.joelyeen.mekanismfabric.compat.permission;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.server.level.ServerPlayer;

/** Registry of permission nodes and resolver entry points. */
public final class PermissionAPI {

    private static final Map<String, PermissionNode<?>> NODES = new ConcurrentHashMap<>();

    private PermissionAPI() {
    }

    public static void registerNodes(Collection<PermissionNode<?>> nodes) {
        for (PermissionNode<?> node : nodes) {
            if (node != null) {
                NODES.put(node.getNodeName(), node);
            }
        }
    }

    public static Collection<PermissionNode<?>> getRegisteredNodes() {
        return List.copyOf(NODES.values());
    }

    public static <T> T getPermission(ServerPlayer player, PermissionNode<T> node, PermissionDynamicContext<?>... context) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(node, "node");
        return node.getDefaultResolver().resolve(player, player.getUUID(), context);
    }

    public static <T> T getOfflinePermission(UUID player, PermissionNode<T> node, PermissionDynamicContext<?>... context) {
        Objects.requireNonNull(player, "playerUUID");
        Objects.requireNonNull(node, "node");
        return node.getDefaultResolver().resolve(null, player, context);
    }
}
