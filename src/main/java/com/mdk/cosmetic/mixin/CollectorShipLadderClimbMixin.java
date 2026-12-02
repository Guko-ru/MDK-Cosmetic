package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.CollectorShipLadder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
abstract class CollectorShipLadderClimbMixin {
    @Shadow protected boolean jumping;
    @Inject(method="onClimbable",at=@At("RETURN"),cancellable=true)
    private void collectorRopeContact(CallbackInfoReturnable<Boolean> ci){
        if(!ci.getReturnValue() && CollectorShipLadder.contact((LivingEntity)(Object)this)!=null)ci.setReturnValue(true);
    }
    @Inject(method="handleOnClimbable",at=@At("RETURN"),cancellable=true)
    private void collectorRopeAscent(Vec3 requested,CallbackInfoReturnable<Vec3> ci){
        ci.setReturnValue(CollectorShipLadder.climbMotion((LivingEntity)(Object)this,ci.getReturnValue(),jumping));
    }
}
