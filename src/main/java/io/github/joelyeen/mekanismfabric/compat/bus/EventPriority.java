package io.github.joelyeen.mekanismfabric.compat.bus;

/**
 * Dispatch order of event listeners: {@link #HIGHEST} runs first and {@link #LOWEST} runs last.
 */
public enum EventPriority {
    HIGHEST,
    HIGH,
    NORMAL,
    LOW,
    LOWEST
}
