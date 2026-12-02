package com.mdk.cosmetic.platform;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.BlockEntity;

public interface PersistentData {
    String PLAYER_PERSISTED = "PlayerPersisted";

    CompoundTag mdk$getPersistentData();

    static CompoundTag of(Entity entity) {
        return ((PersistentData) entity).mdk$getPersistentData();
    }
    static CompoundTag of(BlockEntity blockEntity) {
        return ((PersistentData) blockEntity).mdk$getPersistentData();
    }

    static CompoundTag load(CompoundTag input) {
        return input.getCompound("MDKCosmeticData").isPresent()
                ? input.getCompoundOrEmpty("MDKCosmeticData").copy() : input.getCompoundOrEmpty("NeoForgeData").copy();
    }

    static void save(CompoundTag output, CompoundTag data) {
        if (!data.isEmpty()) output.put("MDKCosmeticData", data.copy());
    }

    static CompoundTag load(ValueInput input) {
        return input.read("MDKCosmeticData", CompoundTag.CODEC)
                .or(() -> input.read("NeoForgeData", CompoundTag.CODEC))
                .orElseGet(CompoundTag::new).copy();
    }

    static void save(ValueOutput output, CompoundTag data) {
        if (!data.isEmpty()) output.store("MDKCosmeticData", CompoundTag.CODEC, data.copy());
    }
}
