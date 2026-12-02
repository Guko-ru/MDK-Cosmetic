package com.mdk.cosmetic.mixin.compat;

import com.mdk.cosmetic.client.CityClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "dev.ftb.mods.ftbchunks.client.FTBChunksClient", remap = false)
public abstract class FtbChunksHudMixin {
    @Inject(method = "renderHud(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void mdkcosmetic$hideFtbChunksInFog(CallbackInfo callback) {
        if (CityClient.mapsObscured()) callback.cancel();
    }
}
