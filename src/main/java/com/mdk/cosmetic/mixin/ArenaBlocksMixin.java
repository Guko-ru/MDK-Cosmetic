package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.progression.ArenaProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Level.class)
abstract class ArenaBlocksMixin {
    @Inject(method="setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z",at=@At("HEAD"),cancellable=true)
    private void mdk$preserveArena(BlockPos at,BlockState state,int flags,int recursion,CallbackInfoReturnable<Boolean> result) {
        if((Object)this instanceof ServerLevel w && ArenaProtection.protects(w,at))result.setReturnValue(false);
    }
}