package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.platform.Events;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.piston.PistonStructureResolver;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PistonBaseBlock.class)
public abstract class PistonHooksMixin {
    @Inject(method = "triggerEvent", at = @At("HEAD"), cancellable = true)
    private void mdk$check(BlockState state, Level level, BlockPos pos, int operation, int parameter,
                           CallbackInfoReturnable<Boolean> callback) {
        if (level.isClientSide()) return;
        var direction = state.getValue(PistonBaseBlock.FACING);
        var push = new PistonStructureResolver(level, pos, direction, operation == 0);
        if (Events.dispatch(new Events.PistonEvent.Pre(level, pos, direction, push)).isCanceled()) callback.setReturnValue(false);
    }
}
