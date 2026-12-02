package com.mdk.cosmetic.platform;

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

/** Preserve the stored tag schema and the world's registry context. */
public final class SavedDataTypes {
    private SavedDataTypes() {}

    public static <T extends SavedData & LegacySavedData> SavedDataType<T> create(
            String id, Supplier<T> constructor, BiFunction<CompoundTag, HolderLookup.Provider, T> reader) {
        Codec<T> codec = new Codec<>() {
            @Override public <V> DataResult<Pair<T, V>> decode(DynamicOps<V> ops, V input) {
                var lookup = registries(ops);
                if (lookup == null) return DataResult.error(() -> "Missing registry context for " + id);
                return CompoundTag.CODEC.decode(ops, input).map(decoded -> decoded.mapFirst(tag -> reader.apply(tag, lookup)));
            }

            @Override public <V> DataResult<V> encode(T data, DynamicOps<V> ops, V prefix) {
                var lookup = registries(ops);
                if (lookup == null) return DataResult.error(() -> "Missing registry context for " + id);
                return CompoundTag.CODEC.encode(data.save(new CompoundTag(), lookup), ops, prefix);
            }
        };
        return new SavedDataType<>(id, constructor, codec, null);
    }

    private static HolderLookup.Provider registries(DynamicOps<?> ops) {
        return ops instanceof RegistryOpsProvider scoped ? scoped.mdk$provider() : null;
    }
}
