package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.client.CollectorCannonPlayerAnimation;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HumanoidModel.class)
abstract class CollectorCannonPlayerModelMixin {
    @Inject(method="setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V",at=@At("TAIL"))
    private void collectorGunHandles(LivingEntity actor,float a,float b,float age,float yaw,float pitch,CallbackInfo ci){CollectorCannonPlayerAnimation.apply((HumanoidModel<?>)(Object)this,actor);}
}
