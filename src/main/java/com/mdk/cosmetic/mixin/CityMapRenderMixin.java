package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.client.CityClient;
import net.minecraft.client.renderer.MapRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MapRenderer.class)
public abstract class CityMapRenderMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void mdkcosmetic$obscureMap(CallbackInfo info) {
        if (CityClient.mapsObscured()) info.cancel();
    }
}
