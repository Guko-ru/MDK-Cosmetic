package com.mdk.cosmetic.platform;

import java.util.function.Function;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Provides factory-created item, block and entity properties with their registration key. */
public final class ContextualRegister<R> extends DeferredRegister<R> {
    private ContextualRegister(ResourceKey<? extends Registry<R>> registry, String namespace) {
        super(registry, namespace);
    }

    public static <R> DeferredRegister<R> forKey(ResourceKey<? extends Registry<R>> registry, String namespace) {
        return new ContextualRegister<>(registry, namespace);
    }

    @Override
    public <T extends R> DeferredHolder<R, T> register(String name, Function<Identifier, ? extends T> factory) {
        return super.register(name, id -> {
            try (var context = RegistryContext.enter(getRegistry().get(), id)) {
                return factory.apply(id);
            }
        });
    }
}
