package com.mdk.cosmetic.mixin.client;

import com.mdk.cosmetic.platform.Events;
import com.mdk.cosmetic.platform.client.ClientEvents;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FogRenderer.class)
public abstract class FogHooksMixin {
    @Shadow private static float fogRed, fogGreen, fogBlue;

    @Inject(method = "setupColor", at = @At("RETURN"))
    private static void mdk$fogColor(Camera camera, float partial, ClientLevel level, int renderDistance,
            float darken, CallbackInfo ci) {
        var event = Events.dispatch(new ClientEvents.ViewportEvent.ComputeFogColor(camera, partial, fogRed, fogGreen, fogBlue));
        fogRed = event.getRed();
        fogGreen = event.getGreen();
        fogBlue = event.getBlue();
        RenderSystem.clearColor(fogRed, fogGreen, fogBlue, 0.0f);
    }

    @Inject(method = "setupFog", at = @At("RETURN"))
    private static void mdk$fog(Camera camera, FogRenderer.FogMode mode, float viewDistance, boolean thick,
            float partial, CallbackInfo ci) {
        var event = Events.dispatch(new ClientEvents.ViewportEvent.RenderFog(camera, mode, partial,
                RenderSystem.getShaderFogStart(), RenderSystem.getShaderFogEnd(), RenderSystem.getShaderFogShape()));
        if (event.isCanceled()) {
            RenderSystem.setShaderFogStart(event.getNearPlaneDistance());
            RenderSystem.setShaderFogEnd(event.getFarPlaneDistance());
            RenderSystem.setShaderFogShape(event.shape());
        }
    }
}

