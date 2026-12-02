package com.mdk.cosmetic.gametest.legacy.mixin;

import com.mdk.cosmetic.gametest.FirstPersonBodyReview;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ItemRenderer.class, priority = 2000)
abstract class FirstPersonItemMeshReviewMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void mdk$observeMesh(ItemStack stack, ItemDisplayContext context, boolean left, PoseStack pose,
                                 MultiBufferSource buffers, int light, int overlay, BakedModel model, CallbackInfo info) {
        FirstPersonBodyReview.observeMesh(stack, context);
    }
}
