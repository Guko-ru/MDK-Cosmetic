package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.client.eyes.BodyClient;
import com.mdk.cosmetic.client.eyes.BodyInteractions;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
abstract class BodyFirstPersonHandMixin {
    @WrapOperation(method = "renderHandsWithItems", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderArmWithItem(Lnet/minecraft/client/player/AbstractClientPlayer;FFLnet/minecraft/world/InteractionHand;FLnet/minecraft/world/item/ItemStack;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V"))
    private void mdk$firstPersonProp(ItemInHandRenderer renderer, AbstractClientPlayer player, float partial, float pitch,
                                    InteractionHand hand, float swing, ItemStack stack, float equipped, PoseStack poses,
                                    SubmitNodeCollector buffers, int light, Operation<Void> draw) {
        ItemStack visible = BodyInteractions.handItem(player, stack, hand, partial);
        draw.call(renderer, player, partial, pitch, hand, swing, visible, equipped, poses, buffers, light);
    }

    @Inject(method = "renderArmWithItem", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", ordinal = 0, shift = At.Shift.AFTER))
    private void mdk$firstPersonAction(AbstractClientPlayer player, float partial, float pitch, InteractionHand hand,
                                       float swing, ItemStack stack, float equipped, PoseStack poses,
                                       SubmitNodeCollector buffers, int light, CallbackInfo callback) {
        BodyClient.firstPersonHand(player, partial, hand, stack, poses);
    }
}
