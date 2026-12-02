package com.mdk.cosmetic.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mdk.cosmetic.client.EquipmentRenderData;
import com.mdk.cosmetic.client.eyes.FirstPersonBody;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LevelRenderer.class)
abstract class FirstPersonBodyWorldMixin {
    @WrapOperation(method = "extractVisibleEntities", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;isDetached()Z"))
    private boolean mdk$includeBody(Camera camera, Operation<Boolean> original) {
        return original.call(camera) || FirstPersonBody.showBody(camera);
    }

    @WrapOperation(method = "submitEntities", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;submit(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;Lnet/minecraft/client/renderer/state/level/CameraRenderState;DDDLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;)V"))
    private void mdk$drawBody(EntityRenderDispatcher dispatcher, EntityRenderState entity, CameraRenderState state,
            double x, double y, double z, PoseStack poses, SubmitNodeCollector queue, Operation<Void> original) {
        var mc = Minecraft.getInstance();
        var camera = mc.gameRenderer.getMainCamera();
        if (!(entity instanceof EquipmentRenderData data)) {
            original.call(dispatcher, entity, state, x, y, z, poses, queue);
            return;
        }
        var actor = data.mdk$getActor();
        boolean firstPerson = actor == mc.player && FirstPersonBody.showBody(camera);
        data.mdk$setFirstPerson(firstPerson);
        if (!firstPerson || FirstPersonBody.drawing(actor)) {
            original.call(dispatcher, entity, state, x, y, z, poses, queue);
            return;
        }
        FirstPersonBody.begin(mc.player);
        try {
            original.call(dispatcher, entity, state, x, y, z, poses, queue);
        } finally {
            FirstPersonBody.end();
        }
    }
}
