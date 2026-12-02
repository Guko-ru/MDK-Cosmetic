package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.client.eyes.FirstPersonBody;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.world.entity.EquipmentSlot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HumanoidArmorLayer.class)
abstract class FirstPersonBodyArmorMixin {
    @Inject(method = "setPartVisibility", at = @At("TAIL"))
    private void mdk$maskArmorArms(HumanoidModel<?> model, EquipmentSlot slot, CallbackInfo info) {
        if (slot == EquipmentSlot.CHEST) FirstPersonBody.maskArms(model.leftArm, model.rightArm);
    }
}
