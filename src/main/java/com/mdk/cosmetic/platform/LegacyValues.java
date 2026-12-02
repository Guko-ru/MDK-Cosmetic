package com.mdk.cosmetic.platform;

import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.MapLike;
import com.mojang.serialization.RecordBuilder;
import java.util.stream.Stream;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** Maps existing machine save fields to the native, registry-aware value API. */
public final class LegacyValues {
    private LegacyValues() {}

    private static final MapCodec<CompoundTag> FIELDS = new MapCodec<>() {
        @Override public <T> Stream<T> keys(DynamicOps<T> ops) {
            return Stream.empty();
        }

        @Override public <T> DataResult<CompoundTag> decode(DynamicOps<T> ops, MapLike<T> input) {
            var data = new CompoundTag();
            input.entries().forEach(pair -> ops.getStringValue(pair.getFirst()).result()
                    .ifPresent(key -> data.put(key, ops.convertTo(NbtOps.INSTANCE, pair.getSecond()))));
            return DataResult.success(data);
        }

        @Override public <T> RecordBuilder<T> encode(CompoundTag data, DynamicOps<T> ops, RecordBuilder<T> out) {
            for (var field : data.entrySet()) {
                out = out.add(field.getKey(), NbtOps.INSTANCE.convertTo(ops, field.getValue()));
            }
            return out;
        }
    };

    public static CompoundTag read(ValueInput input) {
        return input.read(FIELDS).orElseGet(CompoundTag::new);
    }

    public static void write(ValueOutput output, CompoundTag data) {
        output.store(FIELDS, data);
    }

    public static ValueInput input(CompoundTag data, HolderLookup.Provider registries) {
        return TagValueInput.create(ProblemReporter.DISCARDING, registries, data);
    }

    public static CompoundTag saveItems(CompoundTag data, NonNullList<ItemStack> items, HolderLookup.Provider registries) {
        var output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registries);
        ContainerHelper.saveAllItems(output, items);
        return data.merge(output.buildResult());
    }

    public static void loadItems(CompoundTag data, NonNullList<ItemStack> items, HolderLookup.Provider registries) {
        ContainerHelper.loadAllItems(input(data, registries), items);
    }
}
