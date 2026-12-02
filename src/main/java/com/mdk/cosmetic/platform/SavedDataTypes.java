package com.mdk.cosmetic.platform;

import java.util.function.BiFunction;
import java.util.function.Supplier;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** Retains the existing save names and tag format while using the native registry-aware codecs. */
public final class SavedDataTypes {
    private SavedDataTypes() {}

    public static <T extends SavedData & LegacySavedData> SavedDataType<T> create(
            String id, Supplier<T> constructor, BiFunction<CompoundTag, HolderLookup.Provider, T> reader) {
        return new SavedDataType<>(id, context -> constructor.get(), context -> {
            var registries = context.levelOrThrow().registryAccess();
            return CompoundTag.CODEC.xmap(tag -> reader.apply(tag, registries),
                    data -> data.save(new CompoundTag(), registries));
        }, null);
    }
}
