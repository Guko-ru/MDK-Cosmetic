package com.mdk.cosmetic.platform;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** Preserves existing removal callbacks while the old block entity is still present. */
public interface LegacyBlockRemoval {
    void mdk$onRemoval(BlockState oldState, Level level, BlockPos pos, BlockState replacement, boolean moving);
}
