package com.mdk.cosmetic.platform;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** Multiblock cleanup and storage drops that require the old block entity before vanilla destroys it. */
public interface LegacyBlockRemoval {
    void mdk$onBlockRemoved(BlockState previous, Level level, BlockPos pos, BlockState replacement, boolean moved);
}
