package com.mdk.cosmetic.mixin.client;

import com.mdk.cosmetic.platform.Events;
import com.mdk.cosmetic.platform.client.ClientEvents;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.client.renderer.fog.FogData;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FogRenderer.class)
public abstract class FogHooksMixin {
    @Inject(method = "computeFogColor", at = @At("RETURN"))
    private void mdk$fogColor(Camera camera, float partial, ClientLevel level, int renderDistance,
            float darken, Vector4f color, CallbackInfo callback) {
        var event = Events.dispatch(new ClientEvents.ViewportEvent.ComputeFogColor(camera, partial, color.x, color.y, color.z));
        color.set(event.getRed(), event.getGreen(), event.getBlue(), color.w);
    }

    @Inject(method = "setupFog", at = @At("RETURN"))
    private void mdk$fog(Camera camera, int viewDistance, DeltaTracker delta, float darken, ClientLevel level,
            CallbackInfoReturnable<FogData> callback) {
        FogData fog = callback.getReturnValue();
        float partial = delta.getGameTimeDeltaPartialTick(false);
        boolean environmentFirst = fog.environmentalEnd <= fog.renderDistanceEnd;
        var terrain = Events.dispatch(new ClientEvents.ViewportEvent.RenderFog(camera, false, partial,
                environmentFirst ? fog.environmentalStart : fog.renderDistanceStart,
                Math.min(fog.environmentalEnd, fog.renderDistanceEnd)));
        var sky = Events.dispatch(new ClientEvents.ViewportEvent.RenderFog(camera, true, partial,
                Math.min(fog.environmentalStart, fog.renderDistanceStart), fog.skyEnd));
        if (terrain.isCanceled()) {
            fog.environmentalStart = terrain.getNearPlaneDistance();
            fog.environmentalEnd = terrain.getFarPlaneDistance();
            fog.cloudEnd = Math.min(fog.cloudEnd, fog.environmentalEnd);
        }
        if (sky.isCanceled()) fog.skyEnd = sky.getFarPlaneDistance();
    }
}

