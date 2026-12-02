package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.client.eyes.BodyRig;
import net.minecraft.client.model.HumanoidModel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HumanoidModel.class)
abstract class BodyArmorPoseMixin {
    @Inject(method = "copyPropertiesTo(Lnet/minecraft/client/model/HumanoidModel;)V", at = @At("TAIL"))
    private void mdk$copyJoints(HumanoidModel<?> target, CallbackInfo info) {
        var model = (HumanoidModel<?>) (Object) this;
        BodyRig.copyBend(model.rightArm, target.rightArm);
        BodyRig.copyBend(model.leftArm, target.leftArm);
        BodyRig.copyBend(model.rightLeg, target.rightLeg);
        BodyRig.copyBend(model.leftLeg, target.leftLeg);
        BodyRig.copySpine(model.body, target.body);
    }
}
