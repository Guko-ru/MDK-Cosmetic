package com.mdk.cosmetic.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mdk.cosmetic.client.EquipmentRenderData;
import com.mdk.cosmetic.client.eyes.BodyInteractions;
import com.mdk.cosmetic.client.eyes.FirstPersonBody;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ItemInHandLayer.class)
abstract class CollectorInteractionHandMixin {
    @WrapMethod(method = "renderArmWithItem")
    private void collectorRenderProp(LivingEntityRenderState state, BakedModel model, ItemStack stack, ItemDisplayContext view,
                                     HumanoidArm arm, PoseStack pose, MultiBufferSource buffers, int light, Operation<Void> original) {
        var actor = EquipmentRenderData.actor(state);
        if (actor != null) {
            var hand = actor.getMainArm() == arm ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
            if (FirstPersonBody.excludesItem(actor, hand)) return;
            var minecraft = Minecraft.getInstance();
            var visible = BodyInteractions.handItem(actor, stack, hand, minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(false));
            if (visible != stack) {
                stack = visible;
                model = visible.isEmpty() ? null : minecraft.getItemRenderer().getModel(visible, actor.level(), actor, actor.getId());
            }
        }
        original.call(state, model, stack, view, arm, pose, buffers, light);
    }
}
