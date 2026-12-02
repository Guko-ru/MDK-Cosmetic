package com.mdk.cosmetic.platform;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;

public interface ForgeBlockData {
    CompoundTag mdk$blockData();

    static CompoundTag of(BlockEntity entity) {
        return ((ForgeBlockData) entity).mdk$blockData();
    }
}
