package com.mdk.cosmetic.platform;

import net.minecraft.nbt.CompoundTag;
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
        return input.contains("MDKCosmeticData", 10)
                ? input.getCompound("MDKCosmeticData").copy() : input.getCompound("NeoForgeData").copy();
    }

    static void save(CompoundTag output, CompoundTag data) {
        if (!data.isEmpty()) output.put("MDKCosmeticData", data.copy());
    }
}
