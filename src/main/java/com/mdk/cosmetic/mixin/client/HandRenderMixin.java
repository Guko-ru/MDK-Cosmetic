package com.mdk.cosmetic.mixin.client;

import com.mdk.cosmetic.platform.Events;
import com.mdk.cosmetic.platform.client.ClientEvents;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FirstPersonHandsAndItemsRenderer.class)
abstract class HandRenderMixin {
    @Inject(method = "submitArmWithItem", at = @At("HEAD"), cancellable = true)
    private void mdk$hand(PlayerRenderState state, FirstPersonHandsAndItemsRenderState hands, float partial,
            float pitch, InteractionHand hand, float swing, ItemStack stack, float equip, PoseStack pose,
            SubmitNodeCollector queue, int light, CallbackInfo ci) {
        if (Events.dispatch(new ClientEvents.RenderHandEvent(hand)).isCanceled()) ci.cancel();
    }
}
