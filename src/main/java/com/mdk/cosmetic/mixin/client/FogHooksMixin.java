package com.mdk.cosmetic.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mdk.cosmetic.platform.Events;
import com.mdk.cosmetic.platform.client.ClientEvents;
import java.nio.ByteBuffer;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FogRenderer.class)
public abstract class FogHooksMixin {
    @Inject(method = "computeFogColor", at = @At("RETURN"), cancellable = true)
    private void mdk$fogColor(Camera camera, float partial, ClientLevel level, int renderDistance,
            float darken, CallbackInfoReturnable<Vector4f> result) {
        var color = result.getReturnValue();
        var event = Events.dispatch(new ClientEvents.ViewportEvent.ComputeFogColor(camera, partial, color.x, color.y, color.z));
        result.setReturnValue(new Vector4f(event.getRed(), event.getGreen(), event.getBlue(), color.w));
    }

    @WrapOperation(method = "setupFog", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/fog/FogRenderer;updateBuffer(Ljava/nio/ByteBuffer;ILorg/joml/Vector4f;FFFFFF)V"))
    private void mdk$fog(FogRenderer renderer, ByteBuffer buffer, int offset, Vector4f color,
            float start, float end, float renderStart, float renderEnd, float skyEnd, float cloudEnd,
            Operation<Void> update, Camera camera, int viewDistance, DeltaTracker delta, float darken, ClientLevel level) {
        float partial = delta.getGameTimeDeltaPartialTick(false);
        var terrain = Events.dispatch(new ClientEvents.ViewportEvent.RenderFog(camera, false, partial,
                end <= renderEnd ? start : renderStart, Math.min(end, renderEnd)));
        var sky = Events.dispatch(new ClientEvents.ViewportEvent.RenderFog(camera, true, partial,
                Math.min(start, renderStart), skyEnd));
        if (terrain.isCanceled()) {
            start = terrain.getNearPlaneDistance();
            end = terrain.getFarPlaneDistance();
            cloudEnd = Math.min(cloudEnd, end);
        }
        if (sky.isCanceled()) skyEnd = sky.getFarPlaneDistance();
        update.call(renderer, buffer, offset, color, start, end, renderStart, renderEnd, skyEnd, cloudEnd);
    }
}

