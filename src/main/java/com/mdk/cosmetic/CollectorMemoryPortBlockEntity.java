package com.mdk.cosmetic;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** A non-ticking port marker for consumers which require a block entity before querying capabilities.
 * No private inventory or duplicated storage exists here: every item operation resolves the real core. */
public final class CollectorMemoryPortBlockEntity extends BlockEntity {
    public CollectorMemoryPortBlockEntity(BlockPos pos,BlockState state){super(CollectorAutomationRegistry.MEMORY_PORT_BE.get(),pos,state);}
}
