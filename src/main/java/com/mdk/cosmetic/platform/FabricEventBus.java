package com.mdk.cosmetic.platform;

import java.io.Serializable;
import java.lang.invoke.MethodType;
import java.lang.invoke.SerializedLambda;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/** Dispatches mod-owned events to the same typed listeners on either Fabric side. */
public final class FabricEventBus {
    @FunctionalInterface
    public interface Listener<E> extends Consumer<E>, Serializable {}

    private record Registration(int priority, boolean receiveCanceled, Consumer<Object> handler) {}
    private final Map<Class<?>, List<Registration>> listeners = new ConcurrentHashMap<>();

    public <E> void register(Class<E> type, Consumer<? super E> listener) {
        register(type, EventPriority.NORMAL.ordinal(), false, listener);
    }

    public <E> void register(Class<E> type, int priority, boolean receiveCanceled, Consumer<? super E> listener) {
        var registration = new Registration(priority, receiveCanceled, value -> listener.accept(type.cast(value)));
        listeners.compute(type, (key, previous) -> {
            var updated = previous == null ? new ArrayList<Registration>() : new ArrayList<>(previous);
            updated.add(registration);
            updated.sort(Comparator.comparingInt(Registration::priority).reversed());
            return List.copyOf(updated);
        });
    }

    public <E> void addListener(Listener<E> listener) {
        addListener(EventPriority.NORMAL, false, listener);
    }

    public <E> void addListener(EventPriority priority, Listener<E> listener) {
        addListener(priority, false, listener);
    }

    public <E> void addListener(EventPriority priority, boolean receiveCanceled, Listener<E> listener) {
        register(eventType(listener), priority.ordinal(), receiveCanceled, listener);
    }

    @SuppressWarnings("unchecked")
    private static <E> Class<E> eventType(Listener<E> listener) {
        try {
            var writeReplace = listener.getClass().getDeclaredMethod("writeReplace");
            writeReplace.setAccessible(true);
            var serialized = (SerializedLambda) writeReplace.invoke(listener);
            var signature = MethodType.fromMethodDescriptorString(
                    serialized.getInstantiatedMethodType(), listener.getClass().getClassLoader());
            return (Class<E>) signature.parameterType(0);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Could not infer a Fabric event listener type. Use register(Class, listener).", error);
        }
    }

    public <E> E post(E event) {
        for (var entry : listeners.getOrDefault(event.getClass(), List.of())) {
            if (entry.receiveCanceled() || !(event instanceof Events.Event cancelable) || !cancelable.isCanceled()) {
                entry.handler().accept(event);
            }
        }
        return event;
    }
}
