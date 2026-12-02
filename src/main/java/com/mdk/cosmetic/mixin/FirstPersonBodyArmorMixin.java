package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.client.eyes.FirstPersonBody;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import com.mdk.cosmetic.client.EquipmentRenderData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HumanoidArmorLayer.class)
abstract class FirstPersonBodyArmorMixin {
    @Inject(method = "renderArmorPiece(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/EquipmentSlot;ILnet/minecraft/client/model/HumanoidModel;Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V",
            at = @At("HEAD"), cancellable = true)
    private void mdk$skipHelmet(PoseStack poses, MultiBufferSource buffers, ItemStack stack, EquipmentSlot slot,
                                int light, HumanoidModel<?> model, HumanoidRenderState state, CallbackInfo info) {
        if (slot == EquipmentSlot.HEAD && FirstPersonBody.drawing(EquipmentRenderData.actor(state))) info.cancel();
    }

    @Inject(method = "setPartVisibility", at = @At("TAIL"))
    private void mdk$maskArmorArms(HumanoidModel<?> model, EquipmentSlot slot, CallbackInfo info) {
        if (slot == EquipmentSlot.CHEST) FirstPersonBody.maskArms(model.leftArm, model.rightArm);
    }
}
