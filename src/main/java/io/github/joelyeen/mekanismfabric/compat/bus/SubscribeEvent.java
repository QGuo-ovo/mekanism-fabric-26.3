package io.github.joelyeen.mekanismfabric.compat.bus;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a method to be subscribed by {@link IEventBus#register(Object)}.
 * The method must accept exactly one {@link Event} parameter.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface SubscribeEvent {

    EventPriority priority() default EventPriority.NORMAL;

    /** When true, the listener is also invoked for events already cancelled by an earlier listener. */
    boolean receiveCanceled() default false;
}
