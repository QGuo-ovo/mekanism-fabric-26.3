package io.github.joelyeen.mekanismfabric.compat.capabilities;

import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.Identifier;

/**
 * Identity of a capability: its name, exposed handler type and query context type. Instances are interned per kind so
 * callers may compare capabilities by identity.
 */
public abstract class BaseCapability<T, C> {

    private final Identifier name;
    private final Class<T> typeClass;
    private final Class<C> contextClass;

    protected BaseCapability(Identifier name, Class<T> typeClass, Class<C> contextClass) {
        this.name = Objects.requireNonNull(name, "name");
        this.typeClass = Objects.requireNonNull(typeClass, "typeClass");
        this.contextClass = Objects.requireNonNull(contextClass, "contextClass");
    }

    public Identifier name() {
        return name;
    }

    public Class<T> typeClass() {
        return typeClass;
    }

    public Class<C> contextClass() {
        return contextClass;
    }

    @SuppressWarnings("unchecked")
    static <CAP extends BaseCapability<T, C>, T, C> CAP intern(Map<Identifier, BaseCapability<?, ?>> registry, Identifier name, Class<T> typeClass,
          Class<C> contextClass, CapabilityFactory<CAP, T, C> factory) {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(typeClass, "typeClass");
        Objects.requireNonNull(contextClass, "contextClass");
        BaseCapability<?, ?> capability = registry.computeIfAbsent(name, key -> factory.create(key, typeClass, contextClass));
        if (capability.typeClass != typeClass || capability.contextClass != contextClass) {
            throw new IllegalStateException("Capability " + name + " already exists with type " + capability.typeClass.getName()
                                            + " and context " + capability.contextClass.getName());
        }
        return (CAP) capability;
    }

    static Map<Identifier, BaseCapability<?, ?>> newRegistry() {
        return new ConcurrentHashMap<>();
    }

    @FunctionalInterface
    interface CapabilityFactory<CAP, T, C> {

        CAP create(Identifier name, Class<T> typeClass, Class<C> contextClass);
    }

    @Override
    public String toString() {
        return getClass().getSimpleName() + "{" + name + "}";
    }
}
