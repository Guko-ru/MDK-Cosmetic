package com.mdk.cosmetic.platform;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkAccess;

/** Publishes the raw tag or save source on a single native chunk serialization snapshot. */
public interface ChunkSerializationContext {
    void mdk$recordLoad(CompoundTag data);
    void mdk$recordSave(ServerLevel world, ChunkAccess chunk);
}
