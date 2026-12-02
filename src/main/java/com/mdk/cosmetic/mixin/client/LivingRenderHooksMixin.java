package com.mdk.cosmetic.mixin.client;

import com.mdk.cosmetic.platform.Events;
import com.mdk.cosmetic.platform.client.ClientEvents;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntityRenderer.class)
public abstract class LivingRenderHooksMixin<E extends LivingEntity, M extends EntityModel<E>> {
    private static final String RENDER = "render(Lnet/minecraft/world/entity/LivingEntity;FF"
            + "Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V";

    @SuppressWarnings("unchecked")
    @Inject(method = RENDER, at = @At("HEAD"))
    private void mdk$beginLiving(E entity, float yaw, float partialTick, PoseStack pose,
            MultiBufferSource buffers, int light, CallbackInfo ci) {
        Events.dispatch(new ClientEvents.RenderLivingEvent.Pre<>(entity, (LivingEntityRenderer<E, M>) (Object) this));
    }

    @SuppressWarnings("unchecked")
    @Inject(method = RENDER, at = @At("RETURN"))
    private void mdk$endLiving(E entity, float yaw, float partialTick, PoseStack pose,
            MultiBufferSource buffers, int light, CallbackInfo ci) {
        Events.dispatch(new ClientEvents.RenderLivingEvent.Post<>(entity, (LivingEntityRenderer<E, M>) (Object) this));
    }
}

