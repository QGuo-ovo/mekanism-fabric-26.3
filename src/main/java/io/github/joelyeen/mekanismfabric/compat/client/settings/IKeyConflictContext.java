package io.github.joelyeen.mekanismfabric.compat.client.settings;

/** Context that decides when a key mapping is active and whether two mappings conflict. */
public interface IKeyConflictContext {

    boolean isActive();

    boolean conflicts(IKeyConflictContext other);
}
