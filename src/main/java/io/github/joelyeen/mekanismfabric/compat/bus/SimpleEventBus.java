package io.github.joelyeen.mekanismfabric.compat.bus;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Simple synchronous {@link IEventBus}. Listeners run in priority order, and in registration order within a priority.
 * <p>
 * The first {@link #post(Event)} of a concrete event class filters the priority ordered listeners down to the ones that can
 * receive that class and caches the result, so steady state dispatch only walks the listeners that actually match. The cache is
 * dropped whenever a listener is added.
 */
public class SimpleEventBus implements IEventBus {

    private record Listener(EventPriority priority, Class<? extends Event> type, boolean receiveCanceled, Consumer<Event> consumer) {
    }

    private volatile List<Listener> listeners = List.of();
    /** Per concrete event class, the listeners matching it in (priority, registration order). Guarded by {@code this} for writes. */
    private final Map<Class<? extends Event>, List<Listener>> dispatchCache = new ConcurrentHashMap<>();

    @Override
    public <T extends Event> void addListener(Class<T> eventType, Consumer<T> listener) {
        addListener(EventPriority.NORMAL, eventType, listener);
    }

    @Override
    public <T extends Event> void addListener(EventPriority priority, Class<T> eventType, Consumer<T> listener) {
        Objects.requireNonNull(priority);
        Objects.requireNonNull(eventType);
        Objects.requireNonNull(listener);
        add(new Listener(priority, eventType, false, event -> listener.accept(eventType.cast(event))));
    }

    @Override
    @SuppressWarnings("unchecked")
    public void register(Object target) {
        boolean staticOnly = target instanceof Class<?>;
        Class<?> cls = staticOnly ? (Class<?>) target : target.getClass();
        for (Method method : cls.getDeclaredMethods()) {
            SubscribeEvent annotation = method.getAnnotation(SubscribeEvent.class);
            if (annotation == null) {
                continue;
            }
            boolean isStatic = Modifier.isStatic(method.getModifiers());
            if (isStatic != staticOnly) {
                continue;
            }
            Class<?>[] params = method.getParameterTypes();
            if (params.length != 1 || !Event.class.isAssignableFrom(params[0])) {
                throw new IllegalArgumentException("@SubscribeEvent method must take exactly one Event parameter: " + method);
            }
            method.setAccessible(true);
            Object instance = staticOnly ? null : target;
            add(new Listener(annotation.priority(), (Class<? extends Event>) params[0], annotation.receiveCanceled(), toConsumer(method, instance)));
        }
    }

    /**
     * Wraps a {@code @SubscribeEvent} method in a consumer, invoking it through a method handle instead of reflection. Exceptions
     * behave like the old {@code Method.invoke} path: runtime exceptions and errors propagate as-is, checked throwables are
     * wrapped in a {@link RuntimeException}.
     */
    private static Consumer<Event> toConsumer(Method method, Object instance) {
        try {
            MethodHandle handle = MethodHandles.lookup().unreflect(method);
            if (instance != null) {
                handle = handle.bindTo(instance);
            }
            MethodHandle target = handle.asType(MethodType.methodType(void.class, Event.class));
            return event -> {
                try {
                    target.invokeExact(event);
                } catch (RuntimeException | Error e) {
                    throw e;
                } catch (Throwable t) {
                    throw new RuntimeException(t);
                }
            };
        } catch (IllegalAccessException | RuntimeException | LinkageError e) {
            //Fall back to reflection if the method cannot be adapted to a method handle
            return event -> {
                try {
                    method.invoke(instance, event);
                } catch (InvocationTargetException ex) {
                    Throwable cause = ex.getCause();
                    if (cause instanceof RuntimeException runtime) {
                        throw runtime;
                    } else if (cause instanceof Error error) {
                        throw error;
                    }
                    throw new RuntimeException(cause);
                } catch (IllegalAccessException ex) {
                    throw new RuntimeException(ex);
                }
            };
        }
    }

    @Override
    public <T extends Event> T post(T event) {
        Class<? extends Event> eventClass = event.getClass();
        List<Listener> dispatch = dispatchCache.get(eventClass);
        if (dispatch == null) {
            dispatch = computeDispatch(eventClass);
        }
        for (Listener listener : dispatch) {
            if (!event.canceled || listener.receiveCanceled()) {
                listener.consumer().accept(event);
            }
        }
        return event;
    }

    /**
     * Whether any listener would receive the given concrete event class. Lets hot call sites skip allocating an event
     * object for classes nobody subscribes to (the answer is cached like the dispatch list).
     */
    public boolean hasListeners(Class<? extends Event> eventClass) {
        return !computeDispatch(eventClass).isEmpty();
    }

    private List<Listener> computeDispatch(Class<? extends Event> eventClass) {
        List<Listener> cached = dispatchCache.get(eventClass);
        if (cached != null) {
            return cached;
        }
        synchronized (this) {
            cached = dispatchCache.get(eventClass);
            if (cached == null) {
                List<Listener> matched = new ArrayList<>();
                for (Listener listener : listeners) {
                    if (listener.type().isAssignableFrom(eventClass)) {
                        matched.add(listener);
                    }
                }
                cached = List.copyOf(matched);
                dispatchCache.put(eventClass, cached);
            }
        }
        return cached;
    }

    private synchronized void add(Listener listener) {
        List<Listener> copy = new ArrayList<>(listeners);
        copy.add(listener);
        //List.sort is stable, so registration order is kept within a priority
        copy.sort(Comparator.comparing(Listener::priority));
        listeners = List.copyOf(copy);
        //The cached per event class dispatch lists are stale now
        dispatchCache.clear();
    }
}
