package com.mdk.cosmetic.platform;

import java.util.function.Consumer;
import java.util.function.Predicate;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;

public final class CancellableListeners {
    private CancellableListeners() {}

    public static <E extends Event & ICancellableEvent> Consumer<E> listener(Predicate<E> callback) {
        return event -> {
            if (callback.test(event)) {
                event.setCanceled(true);
            }
        };
    }
}
