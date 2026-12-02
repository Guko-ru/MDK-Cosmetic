package com.mdk.cosmetic.platform;

import com.mdk.cosmetic.mixin.RegistrySerializationContext;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import java.util.function.BiFunction;
import java.util.function.Supplier;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** Retains the existing NBT format and uses the dimension's registries for embedded stacks and states. */
public final class SavedDataTypes {
    private SavedDataTypes() {}

    public static <T extends SavedData & LegacySavedData> SavedDataType<T> create(
            String id, Supplier<T> constructor, BiFunction<CompoundTag, HolderLookup.Provider, T> reader) {
        Codec<T> codec = new Codec<>() {
            @Override
            public <V> DataResult<Pair<T, V>> decode(DynamicOps<V> ops, V input) {
                var registries = registries(ops);
                return CompoundTag.CODEC.decode(ops, input)
                        .map(decoded -> decoded.mapFirst(tag -> reader.apply(tag, registries)));
            }

            @Override
            public <V> DataResult<V> encode(T data, DynamicOps<V> ops, V prefix) {
                var registries = registries(ops);
                return CompoundTag.CODEC.encode(data.save(new CompoundTag(), registries), ops, prefix);
            }
        };
        return new SavedDataType<>(net.minecraft.resources.Identifier.withDefaultNamespace(id), constructor, codec, null);
    }

    private static HolderLookup.Provider registries(DynamicOps<?> ops) {
        if (!(ops instanceof RegistrySerializationContext context)) {
            throw new IllegalArgumentException("Collector saved data requires registry-aware serialization");
        }
        if (!(context.mdk$lookup() instanceof RegistrySerializationContext.ProviderAccess provider)) {
            throw new IllegalArgumentException("Collector saved data requires the dimension's registry provider");
        }
        return provider.mdk$provider();
    }

}
