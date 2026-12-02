package com.mdk.cosmetic.mixin.compat;

import com.mdk.cosmetic.client.CityClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "journeymap.client.event.handlers.HudOverlayHandler", remap = false)
public abstract class JourneyMapHudMixin {
    @Inject(method = {
            "onRenderOverlay(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V",
            "renderWaypointDecos(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V"
    }, at = @At("HEAD"), cancellable = true, require = 0)
    private void mdkcosmetic$hideJourneyMapInFog(CallbackInfo callback) {
        if (CityClient.mapsObscured()) callback.cancel();
    }
}
