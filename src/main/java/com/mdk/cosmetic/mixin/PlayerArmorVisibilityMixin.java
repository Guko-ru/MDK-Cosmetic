package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.client.eyes.BodyClient;
import com.mdk.cosmetic.client.eyes.FirstPersonBody;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import com.mdk.cosmetic.client.EquipmentRenderData;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.client.model.HumanoidModel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(HumanoidArmorLayer.class)
abstract class PlayerArmorVisibilityMixin {
    @WrapWithCondition(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/renderer/entity/state/HumanoidRenderState;FF)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/layers/HumanoidArmorLayer;renderArmorPiece(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/EquipmentSlot;ILnet/minecraft/client/model/HumanoidModel;)V"))
    private boolean mdk$showWornArmor(HumanoidArmorLayer<?, ?, ?> layer, PoseStack pose, MultiBufferSource buffers,
                                     ItemStack stack, EquipmentSlot slot, int light, HumanoidModel<?> model,
                                     @Local(argsOnly = true) HumanoidRenderState state) {
        var actor = EquipmentRenderData.actor(state);
        return !BodyClient.hidesArmor(actor, slot) && (slot != EquipmentSlot.HEAD || !FirstPersonBody.drawing(actor));
    }
}
