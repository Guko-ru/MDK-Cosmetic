package com.mdk.cosmetic.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.mdk.cosmetic.client.eyes.FirstPersonBody;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import com.mdk.cosmetic.client.EquipmentRenderData;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntityRenderer.class)
abstract class FirstPersonBodyLayersMixin {
    @WrapWithCondition(method = "render(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/layers/RenderLayer;render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/renderer/entity/state/EntityRenderState;FF)V"))
    private boolean mdk$visibleLayers(RenderLayer<?, ?> layer, PoseStack poses, MultiBufferSource buffers, int light,
                                    EntityRenderState state, float yaw, float pitch) {
        return !(state instanceof LivingEntityRenderState living) || !FirstPersonBody.drawing(EquipmentRenderData.actor(living)) || layer instanceof HumanoidArmorLayer<?, ?, ?>
                || layer instanceof ItemInHandLayer<?, ?> && FirstPersonBody.keepsModelHands();
    }
}
