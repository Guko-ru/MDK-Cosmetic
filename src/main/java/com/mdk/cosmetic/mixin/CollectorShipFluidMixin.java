package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.CollectorShipWorkshop;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FlowingFluid.class)
abstract class CollectorShipFluidMixin {
    @Inject(method="canPassThrough",at=@At("HEAD"),cancellable=true)
    private void collectorKeepFlowOnDeck(BlockGetter level, Fluid fluid, BlockPos from, BlockState state, Direction face,
            BlockPos to, BlockState target, FluidState neighbor, CallbackInfoReturnable<Boolean> ci){
        if(CollectorShipWorkshop.blocksFluidSpread(level,from,to))ci.setReturnValue(false);
    }
}
