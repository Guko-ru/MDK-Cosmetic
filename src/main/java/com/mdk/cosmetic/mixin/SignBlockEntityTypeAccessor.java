package com.mdk.cosmetic.mixin;

import java.util.Set;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(BlockEntityType.class)
public interface SignBlockEntityTypeAccessor {
    @Accessor("validBlocks")
    Set<Block> mdk$validBlocks();

    @Mutable
    @Accessor("validBlocks")
    void mdk$validBlocks(Set<Block> blocks);

}
