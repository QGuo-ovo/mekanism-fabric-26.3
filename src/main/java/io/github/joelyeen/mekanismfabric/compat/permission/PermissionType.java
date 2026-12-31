package io.github.joelyeen.mekanismfabric.compat.permission;

/** Value class of a permission node. */
public interface PermissionType<T> {

    Class<T> type();
}
