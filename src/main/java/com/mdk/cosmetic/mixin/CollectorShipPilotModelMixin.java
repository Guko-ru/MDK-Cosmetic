package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.client.CollectorShipPlayerAnimation;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HumanoidModel.class)
abstract class CollectorShipPilotModelMixin {
    @Inject(method="setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V",at=@At("TAIL"))
    private void collectorStandAtHelm(LivingEntity actor,float walk,float speed,float age,float headYaw,float headPitch,CallbackInfo info){
        CollectorShipPlayerAnimation.pose((HumanoidModel<?>)(Object)this,actor,age);
    }
}
