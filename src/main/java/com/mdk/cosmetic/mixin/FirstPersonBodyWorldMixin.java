package com.mdk.cosmetic.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mdk.cosmetic.client.eyes.FirstPersonBody;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LevelRenderer.class)
abstract class FirstPersonBodyWorldMixin {
    @WrapOperation(method = "collectVisibleEntities", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;isDetached()Z"))
    private boolean mdk$includeBody(Camera camera, Operation<Boolean> original) {
        return original.call(camera) || FirstPersonBody.showBody(camera);
    }

    @WrapMethod(method = "renderEntity")
    private void mdk$drawBody(Entity entity, double x, double y, double z, float partial,
                              PoseStack poses, MultiBufferSource buffers, Operation<Void> original) {
        var mc = Minecraft.getInstance();
        var camera = mc.gameRenderer.getMainCamera();
        if (entity != mc.player || !FirstPersonBody.showBody(camera) || FirstPersonBody.drawing(entity)) {
            original.call(entity, x, y, z, partial, poses, buffers);
            return;
        }
        FirstPersonBody.begin(mc.player);
        try {
            original.call(entity, x, y, z, partial, poses, buffers);
        } finally {
            FirstPersonBody.end();
        }
    }
}
