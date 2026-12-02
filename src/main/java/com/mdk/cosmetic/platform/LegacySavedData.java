package com.mdk.cosmetic.platform;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;

public interface LegacySavedData {
    CompoundTag save(CompoundTag data, HolderLookup.Provider registries);
}
