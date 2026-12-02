package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.CollectorShipWorkshop;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Level.class)
abstract class CollectorShipBlockDirtyMixin {
    @Inject(method="setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z",
            at=@At("RETURN"))
    private void collectorBlockChanged(BlockPos position,BlockState state,int flags,int recursionLeft,
            CallbackInfoReturnable<Boolean> result){
        if(result.getReturnValueZ())CollectorShipWorkshop.changed((Level)(Object)this,position);
    }
}
