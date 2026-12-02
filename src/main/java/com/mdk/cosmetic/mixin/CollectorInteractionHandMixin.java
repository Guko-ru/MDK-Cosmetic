package com.mdk.cosmetic.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mdk.cosmetic.client.EquipmentRenderData;
import com.mdk.cosmetic.client.eyes.BodyInteractions;
import com.mdk.cosmetic.client.eyes.FirstPersonBody;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ItemInHandLayer.class)
abstract class CollectorInteractionHandMixin {
    @WrapMethod(method = "submitArmWithItem")
    private void collectorRenderProp(ArmedEntityRenderState state, ItemStackRenderState renderState, ItemStack shownStack,
                                     HumanoidArm arm, PoseStack pose, SubmitNodeCollector buffers, int light, Operation<Void> original) {
        var actor = EquipmentRenderData.actor(state);
        if (actor != null) {
            var hand = actor.getMainArm() == arm ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
            if (FirstPersonBody.excludesItem(actor, hand)) return;
            var minecraft = Minecraft.getInstance();
            var stack = actor.getItemInHand(hand);
            var visible = BodyInteractions.handItem(actor, stack, hand, minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(false));
            if (visible != stack) {
                if (visible.isEmpty()) return;
                renderState = new ItemStackRenderState();
                shownStack = visible;
                boolean left = arm == HumanoidArm.LEFT;
                var view = left ? ItemDisplayContext.THIRD_PERSON_LEFT_HAND : ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
                minecraft.getItemModelResolver().updateForLiving(renderState, visible, view, actor);
            }
        }
        original.call(state, renderState, shownStack, arm, pose, buffers, light);
    }
}

