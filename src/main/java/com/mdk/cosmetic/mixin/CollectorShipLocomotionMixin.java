package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.client.CollectorShipPlayerAnimation;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** World-space hull travel must not count as the rider walking across their deck. */
@Mixin(LivingEntity.class)
abstract class CollectorShipLocomotionMixin {
    @Inject(method="calculateEntityAnimation",at=@At("HEAD"),cancellable=true)
    private void collectorDeckWalkAnimation(boolean includeVertical,CallbackInfo info){
        var actor=(LivingEntity)(Object)this;
        if(!actor.level().isClientSide())return;
        var relative=CollectorShipPlayerAnimation.movement(actor);
        if(relative==null)return;
        if(!(actor instanceof RemotePlayer))actor.walkAnimation.update(CollectorShipPlayerAnimation.walkTarget(relative,includeVertical),.4F,1F);
        info.cancel();
    }
}
