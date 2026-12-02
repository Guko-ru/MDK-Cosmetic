package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.client.CollectorCannonScreen;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The operator walks around the breech, but the gun-mounted sight remains steady. */
@Mixin(GameRenderer.class)
abstract class CollectorCannonCameraEffectsMixin {
    @Inject(method="bobView",at=@At("HEAD"),cancellable=true)
    private void collectorSteadySight(net.minecraft.client.renderer.state.level.CameraRenderState camera, PoseStack pose, CallbackInfo info){
        if(CollectorCannonScreen.aiming() || com.mdk.cosmetic.client.CollectorShipViewClient.custom())info.cancel();
    }
}
