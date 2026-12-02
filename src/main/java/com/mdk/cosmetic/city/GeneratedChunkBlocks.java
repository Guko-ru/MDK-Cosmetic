package com.mdk.cosmetic.city;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.lighting.LightEngine;

/** Removes late terrain features before a newly generated chunk is published. */
public final class GeneratedChunkBlocks {
    private GeneratedChunkBlocks() {}

    public static void clear(LevelChunk chunk, BlockPos position, BlockState air) {
        var section = chunk.getSection(chunk.getSectionIndex(position.getY()));
        int x = position.getX() & 15;
        int y = position.getY();
        int z = position.getZ() & 15;
        var previous = section.getBlockState(x, y & 15, z);
        if (previous.isAir() || previous.hasBlockEntity()) return;
        // A live block update can make physics mods synchronously load neighbors that are still generating.
        section.setBlockState(x, y & 15, z, air);
        for (var heightmap : chunk.getHeightmaps()) heightmap.getValue().update(x, y, z, air);
        var lights = chunk.getLevel().getChunkSource().getLightEngine();
        if (section.hasOnlyAir()) lights.updateSectionStatus(position, true);
        if (LightEngine.hasDifferentLightProperties(chunk, position, previous, air)) {
            chunk.getSkyLightSources().update(chunk, x, y, z);
            lights.checkBlock(position.immutable());
        }
        chunk.setUnsaved(true);
    }
}
