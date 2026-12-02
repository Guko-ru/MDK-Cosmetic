package com.mdk.cosmetic.city;

import javax.annotation.Nullable;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;

/** Resolves structure references without loading or generating the start chunk. */
public final class LoadedStructureStarts {
    private LoadedStructureStarts() {}

    @Nullable
    public static StructureStart get(ServerLevel level, ChunkAccess current, Structure structure, long key) {
        if (key == current.getPos().pack()) return current.getStartForStructure(structure);
        var pos = net.minecraft.world.level.ChunkPos.unpack(key);
        var cache = level.getChunkSource();
        ChunkAccess origin = cache.getChunkNow(pos.x(), pos.z());
        if (origin == null) {
            var holder = ((com.mdk.cosmetic.mixin.ForgeTracking)(Object)cache.chunkMap).mdk$visibleChunk(key);
            if (holder != null) origin = holder.getChunkIfPresent(ChunkStatus.STRUCTURE_STARTS);
        }
        return origin == null ? null : origin.getStartForStructure(structure);
    }
}
