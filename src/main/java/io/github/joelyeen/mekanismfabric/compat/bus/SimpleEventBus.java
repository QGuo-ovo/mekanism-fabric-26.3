package io.github.joelyeen.mekanismfabric.compat.bus;

import io.github.joelyeen.mekanismfabric.compat.registry.CompatBootstrap;
import java.lang.invoke.LambdaMetafactory;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * High-performance, thread-safe synchronous event bus used for both the game bus and the mod bus.
 * <ul>
 *     <li>Listeners live in an immutable priority-ordered snapshot (stable sort: HIGHEST first, then registration order).</li>
 *     <li>{@link SubscribeEvent} methods are bound once at registration into {@link Consumer} instances via
 *     {@link LambdaMetafactory} over {@link MethodHandle}s - steady-state {@code post} uses no reflection.</li>
 *     <li>Per-concrete-class dispatch lists are cached immutably and invalidated whenever a listener is added.</li>
 *     <li>Cancelled events skip listeners that did not request {@code receiveCanceled}, matching NeoForge semantics.</li>
 *     <li>Instance registration deduplicates per (bus, class) so a self-registering listener instance is never attached
 *     twice; annotated methods are scanned across the class hierarchy (most specific first).</li>
 *     <li>{@link #register(Object)} only attaches methods matching this bus's domain (mod-bus events on
 *     {@code CompatBootstrap.MOD_BUS}, game events on {@code NeoForge.EVENT_BUS}), so classes registered on both buses
 *     never fire a listener on the wrong bus.</li>
 *     <li>A listener throwing a RuntimeException or LinkageError is logged (rate-limited) and isolated: it never aborts
 *     dispatch of the remaining listeners on tick or mod-init chains. Errors such as OOM still propagate.</li>
 * </ul>
 */
public class SimpleEventBus implements IEventBus {

    private static final Logger LOGGER = LoggerFactory.getLogger("Mekanism/EventBus");

    /**
     * Mod-bus event types that do not implement {@link IModBusEvent} (declared in files outside this package's
     * ownership). Referenced by name and checked through the superclass chain so loading this bus never triggers
     * class loading of client-only or optional-mod classes.
     */
    private static final Set<String> NON_MARKER_MOD_BUS_EVENTS = Set.of(
            "io.github.joelyeen.mekanismfabric.compat.registry.RegisterEvent",
            "io.github.joelyeen.mekanismfabric.compat.registry.NewRegistryEvent",
            "io.github.joelyeen.mekanismfabric.compat.registry.NewDatapackRegistryEvent",
            "io.github.joelyeen.mekanismfabric.compat.capabilities.RegisterCapabilitiesEvent",
            "io.github.joelyeen.mekanismfabric.compat.network.RegisterPayloadHandlersEvent",
            "io.github.joelyeen.mekanismfabric.compat.datamaps.RegisterDataMapTypesEvent",
            "io.github.joelyeen.mekanismfabric.compat.config.ModConfigEvent",
            "io.github.joelyeen.mekanismfabric.compat.common.world.chunk.RegisterTicketControllersEvent",
            "io.github.joelyeen.mekanismfabric.compat.client.event.sound.SoundEngineLoadEvent"
    );

    private record Listener(EventPriority priority, Class<? extends Event> type, boolean receiveCanceled, Consumer<Event> consumer) {
    }

    private final Map<Listener, java.util.concurrent.atomic.AtomicLong> failureCounts = new ConcurrentHashMap<>();
    private final Object lock = new Object();
    private volatile List<Listener> listeners = List.of();
    private final Map<Class<? extends Event>, List<Listener>> dispatchCache = new ConcurrentHashMap<>();
    /** Class targets (or runtime class of instance targets) already registered on THIS bus. Guarded by lock. */
    private final Set<Class<?>> registeredOwners = Collections.newSetFromMap(new IdentityHashMap<>());
    private volatile boolean modBusChecked;
    private volatile boolean modBus;

    @Override
    public <T extends Event> void addListener(Class<T> eventType, Consumer<T> listener) {
        addListener(EventPriority.NORMAL, eventType, listener);
    }

    @Override
    public <T extends Event> void addListener(EventPriority priority, Class<T> eventType, Consumer<T> listener) {
        addListener(priority, eventType, false, listener);
    }

    /** Overload matching NeoForge's {@code addListener(priority, type, receiveCanceled, consumer)}. */
    public <T extends Event> void addListener(EventPriority priority, Class<T> eventType, boolean receiveCanceled, Consumer<T> listener) {
        Objects.requireNonNull(priority, "priority");
        Objects.requireNonNull(eventType, "eventType");
        Objects.requireNonNull(listener, "listener");
        add(new Listener(priority, eventType, receiveCanceled, event -> listener.accept(eventType.cast(event))));
    }

    @Override
    public void register(Object target) {
        Objects.requireNonNull(target, "target");
        boolean staticOnly = target instanceof Class<?>;
        Class<?> owner = staticOnly ? (Class<?>) target : target.getClass();
        synchronized (lock) {
            if (!registeredOwners.add(owner)) {
                return;
            }
        }

        boolean busIsMod = isModBus();
        Object instance = staticOnly ? null : target;
        List<Method> methods = collectHierarchyMethods(owner);
        List<Listener> toAdd = new ArrayList<>();
        Set<String> boundSignatures = new HashSet<>();
        for (Method method : methods) {
            if (method.isBridge() || method.isSynthetic()) {
                continue;
            }
            SubscribeEvent annotation = method.getAnnotation(SubscribeEvent.class);
            if (annotation == null) {
                continue;
            }
            boolean isStatic = Modifier.isStatic(method.getModifiers());
            if (isStatic != staticOnly) {
                continue;
            }
            String signatureKey = method.getName() + Arrays.toString(method.getParameterTypes());
            if (boundSignatures.contains(signatureKey)) {
                continue;
            }
            Class<?>[] params = method.getParameterTypes();
            if (params.length != 1 || !Event.class.isAssignableFrom(params[0])) {
                LOGGER.warn("Skipping invalid @SubscribeEvent method {}.{}: expected one Event parameter, found {} parameters",
                        owner.getName(), method.getName(), params.length);
                continue;
            }
            @SuppressWarnings("unchecked")
            Class<? extends Event> eventType = (Class<? extends Event>) params[0];
            if (isModBusEventType(eventType) != busIsMod) {
                continue;
            }
            try {
                method.setAccessible(true);
                Consumer<Event> consumer = toConsumer(method, instance);
                toAdd.add(new Listener(annotation.priority(), eventType, annotation.receiveCanceled(), consumer));
                boundSignatures.add(signatureKey);
            } catch (RuntimeException | LinkageError e) {
                LOGGER.warn("Could not register @SubscribeEvent method {}.{}: {}", owner.getName(), method.getName(), e.toString());
            }
        }
        if (!toAdd.isEmpty()) {
            addAll(toAdd);
        }
    }

    /** Walks superclass chain (most specific first) collecting declared methods in deterministic order. */
    private static List<Method> collectHierarchyMethods(Class<?> owner) {
        List<Method> result = new ArrayList<>();
        for (Class<?> current = owner; current != null && current != Object.class; current = current.getSuperclass()) {
            Method[] declared = current.getDeclaredMethods();
            Arrays.sort(declared, Comparator.comparing(Method::getName).thenComparingInt(Method::getParameterCount));
            result.addAll(List.of(declared));
        }
        return result;
    }

    /** Mod-bus event if marked {@link IModBusEvent} or one of the known non-marker mod-bus event types. */
    private static boolean isModBusEventType(Class<?> eventType) {
        if (IModBusEvent.class.isAssignableFrom(eventType)) {
            return true;
        }
        for (Class<?> current = eventType; current != null && current != Event.class; current = current.getSuperclass()) {
            if (NON_MARKER_MOD_BUS_EVENTS.contains(current.getName())) {
                return true;
            }
        }
        return false;
    }

    /** Identity check against {@link CompatBootstrap#MOD_BUS} resolved lazily (never during construction). */
    private boolean isModBus() {
        if (modBusChecked) {
            return modBus;
        }
        try {
            IEventBus ref = CompatBootstrap.MOD_BUS;
            if (ref == null) {
                return false;
            }
            boolean value = ref == this;
            modBus = value;
            modBusChecked = true;
            return value;
        } catch (Throwable t) {
            return false;
        }
    }

    /** Binds the reflective method once to a direct LambdaMetafactory Consumer (checkcast + invoke). */
    @SuppressWarnings("unchecked")
    private static Consumer<Event> toConsumer(Method method, Object instance) {
        try {
            MethodHandles.Lookup lookup = MethodHandles.privateLookupIn(method.getDeclaringClass(), MethodHandles.lookup());
            MethodHandle handle = lookup.unreflect(method);
            if (instance != null) {
                handle = handle.bindTo(instance);
            }
            Class<?> paramType = method.getParameterTypes()[0];
            MethodType samType = MethodType.methodType(void.class, Object.class);
            MethodType instantiated = MethodType.methodType(void.class, paramType);
            return (Consumer<Event>) LambdaMetafactory.metafactory(
                    lookup, "accept", MethodType.methodType(Consumer.class), samType, handle, instantiated
            ).getTarget().invokeExact();
        } catch (Throwable t) {
            return event -> invokeFallback(method, instance, event);
        }
    }

    private static void invokeFallback(Method method, Object instance, Event event) {
        try {
            method.invoke(instance, event);
        } catch (Throwable t) {
            Throwable cause = t instanceof InvocationTargetException ite && ite.getCause() != null ? ite.getCause() : t;
            if (cause instanceof RuntimeException runtime) {
                throw runtime;
            }
            if (cause instanceof Error error) {
                throw error;
            }
            throw new RuntimeException(cause);
        }
    }

    @Override
    public <T extends Event> T post(T event) {
        Objects.requireNonNull(event, "event");
        List<Listener> dispatch = dispatchCache.computeIfAbsent(event.getClass(), this::computeDispatch);
        for (int i = 0; i < dispatch.size(); i++) {
            Listener listener = dispatch.get(i);
            if (event.canceled && !listener.receiveCanceled()) {
                continue;
            }
            try {
                listener.consumer().accept(event);
            } catch (RuntimeException | LinkageError t) {
                long count = failureCounts.computeIfAbsent(listener, k -> new java.util.concurrent.atomic.AtomicLong()).incrementAndGet();
                if (count <= 5 || count % 1000 == 0) {
                    LOGGER.error("Listener {} failed handling {} (occurrence #{}); continuing with remaining listeners",
                            listener.consumer().getClass().getName(), event.getClass().getName(), count, t);
                }
            }
        }
        return event;
    }

    /** Cached check so hot call sites can skip allocating events nobody listens to. */
    public boolean hasListeners(Class<? extends Event> eventClass) {
        return !dispatchCache.computeIfAbsent(eventClass, this::computeDispatch).isEmpty();
    }

    private List<Listener> computeDispatch(Class<? extends Event> eventClass) {
        List<Listener> snapshot = listeners;
        List<Listener> matched = new ArrayList<>();
        for (Listener listener : snapshot) {
            if (listener.type().isAssignableFrom(eventClass)) {
                matched.add(listener);
            }
        }
        return List.copyOf(matched);
    }

    private void add(Listener listener) {
        addAll(List.of(listener));
    }

    private void addAll(Collection<Listener> added) {
        synchronized (lock) {
            List<Listener> next = new ArrayList<>(listeners.size() + added.size());
            next.addAll(listeners);
            next.addAll(added);
            //Stable TimSort preserves registration order within equal priorities.
            next.sort(Comparator.comparing(Listener::priority));
            listeners = List.copyOf(next);
            dispatchCache.clear();
        }
    }
}
