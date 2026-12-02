package com.mdk.cosmetic.platform;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class BlockEntityPersistentData {
    private BlockEntityPersistentData() {}

    public static CompoundTag of(BlockEntity entity) {
        return entity.getPersistentData();
    }
}
