package com.mdk.cosmetic.gametest.legacy.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mdk.cosmetic.gametest.FirstPersonBodyReview;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.layers.PlayerItemInHandLayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = PlayerItemInHandLayer.class, priority = 2000)
abstract class FirstPersonGripReviewMixin {
    @WrapMethod(method = "renderArmWithItem")
    private void mdk$withGrip(LivingEntity actor, ItemStack stack, ItemDisplayContext context, HumanoidArm arm,
                              PoseStack pose, MultiBufferSource buffers, int light, Operation<Void> original) {
        FirstPersonBodyReview.withItemHand(actor, arm, stack, () -> original.call(actor, stack, context, arm, pose, buffers, light));
    }
}
