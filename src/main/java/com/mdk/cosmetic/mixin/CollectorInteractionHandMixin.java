package com.mdk.cosmetic.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mdk.cosmetic.client.eyes.BodyInteractions;
import com.mdk.cosmetic.client.eyes.FirstPersonBody;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ItemInHandLayer.class)
abstract class CollectorInteractionHandMixin {
    private static final String RENDER = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V";

    @WrapOperation(method = RENDER, at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/LivingEntity;getMainHandItem()Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack collectorRenderMainProp(LivingEntity actor, Operation<ItemStack> original) {
        if (FirstPersonBody.excludesItem(actor, InteractionHand.MAIN_HAND)) return ItemStack.EMPTY;
        return BodyInteractions.handItem(actor, original.call(actor), InteractionHand.MAIN_HAND,
                Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false));
    }

    @WrapOperation(method = RENDER, at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/LivingEntity;getOffhandItem()Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack collectorRenderOffhandProp(LivingEntity actor, Operation<ItemStack> original) {
        if (FirstPersonBody.excludesItem(actor, InteractionHand.OFF_HAND)) return ItemStack.EMPTY;
        return BodyInteractions.handItem(actor, original.call(actor), InteractionHand.OFF_HAND,
                Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false));
    }
}
