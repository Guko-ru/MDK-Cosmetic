package com.mdk.cosmetic.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mdk.cosmetic.client.HeldItemScale;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ItemRenderer.class)
abstract class HeldItemScaleMixin {
    @WrapMethod(method = "render(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IILnet/minecraft/client/resources/model/BakedModel;)V")
    private void mdkcosmetic$fitHand(ItemStack stack, ItemDisplayContext view, boolean left, PoseStack pose,
                                    MultiBufferSource buffers, int light, int overlay, BakedModel model, Operation<Void> original) {
        if (stack.isEmpty()) {
            original.call(stack, view, left, pose, buffers, light, overlay, model);
            return;
        }
        pose.pushPose();
        try {
            HeldItemScale.apply(stack, view, pose, model);
            original.call(stack, view, left, pose, buffers, light, overlay, model);
        } finally {
            pose.popPose();
        }
    }
}
