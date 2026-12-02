package com.mdk.cosmetic.platform;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import java.util.function.BiFunction;
import java.util.function.Supplier;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** Reads the previous on-disk layout using the registry context supplied by the active world. */
public final class SavedDataTypes {
    private SavedDataTypes() {}

    public static <T extends SavedData & LegacySavedData> SavedDataType<T> create(
            String id, Supplier<T> constructor, BiFunction<CompoundTag, HolderLookup.Provider, T> reader) {
        Codec<T> codec = new Codec<>() {
            @Override public <O> DataResult<Pair<T, O>> decode(DynamicOps<O> ops, O input) {
                return CompoundTag.CODEC.decode(ops, input)
                        .map(result -> result.mapFirst(data -> reader.apply(data, registries(ops))));
            }

            @Override public <O> DataResult<O> encode(T input, DynamicOps<O> ops, O prefix) {
                return CompoundTag.CODEC.encode(input.save(new CompoundTag(), registries(ops)), ops, prefix);
            }
        };
        return new SavedDataType<>(Identifier.withDefaultNamespace(id), constructor, codec, null);
    }

    private static HolderLookup.Provider registries(DynamicOps<?> ops) {
        if (ops instanceof RegistryOps<?> registryOps
                && registryOps.lookupProvider instanceof RegistryOps.HolderLookupAdapter lookup) {
            return lookup.lookupProvider;
        }
        return RegistryAccess.EMPTY;
    }
}

