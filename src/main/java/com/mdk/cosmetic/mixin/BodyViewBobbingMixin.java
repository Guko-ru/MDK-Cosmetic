package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.client.eyes.BodyClient;
import com.mdk.cosmetic.client.eyes.BodyOrbitCamera;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class BodyViewBobbingMixin {
    @Inject(method = "extract", at = @At("HEAD"))
    private void mdk$updateOrbitAim(CallbackInfo info) {
        var player = Minecraft.getInstance().player;
        if (player != null) BodyOrbitCamera.preparePick(player);
    }

    @Inject(method = "bobView", at = @At("HEAD"), cancellable = true)
    private void mdk$replaceBob(net.minecraft.client.renderer.state.level.CameraRenderState state, PoseStack stack, CallbackInfo info) {
        var game = Minecraft.getInstance();
        if (game.player == null || game.getCameraEntity() != game.player || !BodyClient.cinematic(game.player)) return;
        var view = BodyClient.view();
        var camera = game.options.getCameraType();
        if (camera.isFirstPerson() || view.shoulder()) info.cancel();
    }
}
