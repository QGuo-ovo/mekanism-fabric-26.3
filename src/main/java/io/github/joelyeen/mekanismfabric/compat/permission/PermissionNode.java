package io.github.joelyeen.mekanismfabric.compat.permission;

import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import org.jspecify.annotations.Nullable;

/** A typed permission node with an optional set of dynamic context keys and a default resolver. */
public class PermissionNode<T> {

    @FunctionalInterface
    public interface PermissionResolver<T> {

        T resolve(@Nullable ServerPlayer player, UUID playerUUID, PermissionDynamicContext<?>... context);
    }

    private final String nodeName;
    private final PermissionType<T> type;
    private final PermissionResolver<T> defaultResolver;
    private final PermissionDynamicContextKey<?>[] dynamics;

    @SafeVarargs
    public PermissionNode(String modid, String nodeName, PermissionType<T> type, PermissionResolver<T> defaultResolver,
          PermissionDynamicContextKey<?>... dynamics) {
        this.nodeName = java.util.Objects.requireNonNull(modid, "modid") + "." + java.util.Objects.requireNonNull(nodeName, "nodeName");
        this.type = java.util.Objects.requireNonNull(type, "type");
        this.defaultResolver = java.util.Objects.requireNonNull(defaultResolver, "defaultResolver");
        this.dynamics = dynamics == null ? new PermissionDynamicContextKey<?>[0] : dynamics.clone();
    }

    public String getNodeName() {
        return nodeName;
    }

    public PermissionType<T> getType() {
        return type;
    }

    public PermissionResolver<T> getDefaultResolver() {
        return defaultResolver;
    }

    public PermissionDynamicContextKey<?>[] getDynamics() {
        return dynamics.clone();
    }
}
