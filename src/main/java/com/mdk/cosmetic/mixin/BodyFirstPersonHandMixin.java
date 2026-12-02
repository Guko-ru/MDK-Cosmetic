package com.mdk.cosmetic.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mdk.cosmetic.client.eyes.BodyClient;
import com.mdk.cosmetic.client.eyes.BodyInteractions;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FirstPersonHandsAndItemsRenderer.class)
abstract class BodyFirstPersonHandMixin {
    @WrapMethod(method = "submitArmWithItem")
    private void mdk$firstPersonProp(PlayerRenderState state, FirstPersonHandsAndItemsRenderState hands,
            float partial, float pitch, InteractionHand hand, float swing, ItemStack stack, float equip,
            PoseStack pose, SubmitNodeCollector queue, int light, Operation<Void> draw) {
        var game = Minecraft.getInstance();
        var player = game.player;
        var visible = player == null ? stack : BodyInteractions.handItem(player, stack, hand, partial);
        if (visible == stack) {
            draw.call(state, hands, partial, pitch, hand, swing, stack, equip, pose, queue, light);
            return;
        }
        var arm = hand == InteractionHand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
        var context = arm == HumanoidArm.LEFT ? ItemDisplayContext.FIRST_PERSON_LEFT_HAND : ItemDisplayContext.FIRST_PERSON_RIGHT_HAND;
        var model = hand == InteractionHand.MAIN_HAND ? hands.mainHandRenderState : hands.offHandRenderState;
        var resolver = game.getItemModelResolver();
        int seed = player.getId() + context.ordinal();
        resolver.updateForTopItem(model, visible, context, player.level(), player, seed);
        try {
            draw.call(state, hands, partial, pitch, hand, swing, visible, equip, pose, queue, light);
        } finally {
            resolver.updateForTopItem(model, stack, context, player.level(), player, seed);
        }
    }

    @Inject(method = "submitArmWithItem", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", ordinal = 0, shift = At.Shift.AFTER))
    private void mdk$firstPersonAction(PlayerRenderState state, FirstPersonHandsAndItemsRenderState hands,
            float partial, float pitch, InteractionHand hand, float swing, ItemStack stack, float equip,
            PoseStack pose, SubmitNodeCollector queue, int light, CallbackInfo info) {
        var player = Minecraft.getInstance().player;
        if (player != null) BodyClient.firstPersonHand(player, partial, hand, stack, pose);
    }
}
