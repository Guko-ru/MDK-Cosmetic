package com.mdk.cosmetic.mixin.client;

import com.mdk.cosmetic.client.EquipmentRenderData;
import com.mdk.cosmetic.platform.Events;
import com.mdk.cosmetic.platform.TriState;
import com.mdk.cosmetic.platform.client.ClientEvents;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderer.class)
public abstract class EntityNameHooksMixin {
    @Inject(method = "submitNameDisplay(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;I)V", at = @At("HEAD"), cancellable = true)
    private void mdk$name(EntityRenderState state, PoseStack pose, SubmitNodeCollector buffers, CameraRenderState camera, int light, CallbackInfo callback) {
        if (state instanceof LivingEntityRenderState living) {
            var actor = EquipmentRenderData.actor(living);
            if (actor != null && Events.dispatch(new ClientEvents.RenderNameTagEvent(actor)).decision() == TriState.FALSE) {
                callback.cancel();
            }
        }
    }
}
