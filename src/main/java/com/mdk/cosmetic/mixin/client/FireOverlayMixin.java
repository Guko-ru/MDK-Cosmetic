package com.mdk.cosmetic.mixin.client;

import com.mdk.cosmetic.platform.Events;
import com.mdk.cosmetic.platform.client.ClientEvents;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ScreenEffectRenderer.class)
public abstract class FireOverlayMixin {
    @Inject(method = "renderFire", at = @At("HEAD"), cancellable = true)
    private static void mdk$fire(CallbackInfo ci) {
        var type = ClientEvents.RenderBlockScreenEffectEvent.OverlayType.FIRE;
        if (Events.dispatch(new ClientEvents.RenderBlockScreenEffectEvent(type)).isCanceled()) ci.cancel();
    }
}

