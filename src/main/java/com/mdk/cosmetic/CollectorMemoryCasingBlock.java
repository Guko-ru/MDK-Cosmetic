package com.mdk.cosmetic;

import net.minecraft.world.level.block.Block;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/** Structural shell and non-ticking external inventory port of the 5x5x5 Collector memory. */
public final class CollectorMemoryCasingBlock extends Block implements net.minecraft.world.level.block.EntityBlock, com.mdk.cosmetic.platform.LegacyBlockRemoval {
    @Override public net.minecraft.world.level.block.entity.BlockEntity newBlockEntity(BlockPos pos,BlockState state){return new CollectorMemoryPortBlockEntity(pos,state);}
    @Override public void mdk$onBlockRemoved(BlockState s,net.minecraft.world.level.Level l,BlockPos p,BlockState next,boolean moving){if(!s.is(next.getBlock()))CollectorResonanceData.invalidateNearby(l,p);}
    public CollectorMemoryCasingBlock(Properties properties){super(properties);}
    @Override public void animateTick(BlockState state,net.minecraft.world.level.Level level,BlockPos pos,net.minecraft.util.RandomSource random){CollectorResonanceData.ambient(level,pos,random,false);}
}
