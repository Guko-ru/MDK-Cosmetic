package com.mdk.cosmetic.platform;

import java.util.function.Function;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Associates each deferred item or block factory with the pending registration key. */
public final class ContextualRegistrations {
    private ContextualRegistrations() {}

    public static <T> DeferredRegister<T> create(ResourceKey<? extends Registry<T>> key, String namespace) {
        return new DeferredRegister<T>(key, namespace) {
            @Override public <I extends T> DeferredHolder<T,I> register(String name, Function<ResourceLocation, ? extends I> factory) {
                return super.register(name, id -> {
                    var registry = key.equals(Registries.ITEM) ? BuiltInRegistries.ITEM
                            : key.equals(Registries.BLOCK) ? BuiltInRegistries.BLOCK : null;
                    try (var context = RegistryContext.enter(registry, id)) {
                        return factory.apply(id);
                    }
                });
            }
        };
    }

    public static DeferredRegister.Items items(String namespace) {
        return new DeferredRegister.Items(namespace) {
            @Override public <I extends Item> DeferredItem<I> register(String name, Function<ResourceLocation, ? extends I> factory) {
                return super.register(name, id -> {
                    try (var context = RegistryContext.enter(BuiltInRegistries.ITEM, id)) {
                        return factory.apply(id);
                    }
                });
            }
        };
    }

    public static DeferredRegister.Blocks blocks(String namespace) {
        return new DeferredRegister.Blocks(namespace) {
            @Override public <B extends Block> DeferredBlock<B> register(String name, Function<ResourceLocation, ? extends B> factory) {
                return super.register(name, id -> {
                    try (var context = RegistryContext.enter(BuiltInRegistries.BLOCK, id)) {
                        return factory.apply(id);
                    }
                });
            }
        };
    }
}
