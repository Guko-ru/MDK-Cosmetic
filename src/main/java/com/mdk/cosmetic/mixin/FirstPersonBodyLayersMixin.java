package com.mdk.cosmetic.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.mdk.cosmetic.client.eyes.FirstPersonBody;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import com.mdk.cosmetic.client.EquipmentRenderData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntityRenderer.class)
abstract class FirstPersonBodyLayersMixin {
    @WrapWithCondition(method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/layers/RenderLayer;submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/EntityRenderState;FF)V"))
    private boolean mdk$visibleLayers(RenderLayer<?, ?> layer, PoseStack poses, SubmitNodeCollector buffers, int light,
                                    EntityRenderState state, float yaw, float pitch) {
        return !FirstPersonBody.drawing(state instanceof EquipmentRenderData data ? data.mdk$getActor() : null) || layer instanceof HumanoidArmorLayer<?, ?, ?>
                || layer instanceof ItemInHandLayer<?, ?> && FirstPersonBody.keepsModelHands();
    }
}
