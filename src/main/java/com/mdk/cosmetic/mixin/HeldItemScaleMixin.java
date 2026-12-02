package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.client.HeldItemScale;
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

@Mixin(ItemRenderer.class)
abstract class HeldItemScaleMixin {
    @Inject(method="renderItemModelRaw", at=@At(value="INVOKE", target="Lcom/mojang/blaze3d/vertex/PoseStack;translate(FFF)V", ordinal=0))
    private void mdkcosmetic$fitHand(ItemStack stack, ItemDisplayContext view, boolean left, PoseStack pose,
                                     MultiBufferSource buffers, int light, int overlay, BakedModel model, boolean renderFoil, float depth, CallbackInfo ci) {
        HeldItemScale.apply(stack, view, pose, model);
    }
}
