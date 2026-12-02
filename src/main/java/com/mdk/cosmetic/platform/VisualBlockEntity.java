package com.mdk.cosmetic.platform;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Keeps client visual packets separate from durable machine data and inventory state. */
public interface VisualBlockEntity {
    String UPDATE_MARKER = "MDKVisualUpdate";

    void handleUpdateTag(CompoundTag data, HolderLookup.Provider registries);

    static CompoundTag mark(CompoundTag data) {
        data.putBoolean(UPDATE_MARKER, true);
        return data;
    }

    static void receive(BlockEntity blockEntity, CompoundTag data, HolderLookup.Provider registries) {
        if (blockEntity instanceof VisualBlockEntity visuals) visuals.handleUpdateTag(data, registries);
        else blockEntity.loadWithComponents(LegacyValues.input(data, registries));
    }
}
