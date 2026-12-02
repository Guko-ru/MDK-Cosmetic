package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.CollectorHelperEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
abstract class PhantomReachMixin {
    @Inject(method="isWithinBlockInteractionRange",at=@At("HEAD"),cancellable=true)
    private void mdkcosmetic$phantomReach(BlockPos pos,double padding,CallbackInfoReturnable<Boolean> result){
        if((Object)this instanceof ServerPlayer p && CollectorHelperEntities.canReachFromPhantom(p,pos))result.setReturnValue(true);
    }
    @Inject(method="isWithinEntityInteractionRange(Lnet/minecraft/world/phys/AABB;D)Z",at=@At("HEAD"),cancellable=true)
    private void mdkcosmetic$phantomEntityReach(net.minecraft.world.phys.AABB box,double padding,CallbackInfoReturnable<Boolean> result){
        if((Object)this instanceof ServerPlayer p && CollectorHelperEntities.canReachFromPhantom(p,box))result.setReturnValue(true);
    }
}
