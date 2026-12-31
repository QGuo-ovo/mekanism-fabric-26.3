package io.github.joelyeen.mekanismfabric.compat.bus;

import io.github.joelyeen.mekanismfabric.compat.fml.Dist;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Declares a class whose static {@link SubscribeEvent} methods are event listeners.
 * Subscribers are registered explicitly through {@link AutoSubscribers}.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface EventBusSubscriber {

    String modid() default "";

    /** Sides this subscriber is active on; empty means both sides. */
    Dist[] value() default {};
}
