package com.mdk.cosmetic.mixin.client;

import com.mdk.cosmetic.platform.Events;
import com.mdk.cosmetic.platform.client.ClientEvents;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogParameters;
import net.minecraft.client.renderer.FogRenderer;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FogRenderer.class)
public abstract class FogHooksMixin {
    @Inject(method = "computeFogColor", at = @At("RETURN"), cancellable = true)
    private static void mdk$fogColor(Camera camera, float partial, ClientLevel level, int renderDistance,
            float darken, CallbackInfoReturnable<Vector4f> result) {
        var color = result.getReturnValue();
        var event = Events.dispatch(new ClientEvents.ViewportEvent.ComputeFogColor(camera, partial, color.x, color.y, color.z));
        result.setReturnValue(new Vector4f(event.getRed(), event.getGreen(), event.getBlue(), color.w));
    }

    @Inject(method = "setupFog", at = @At("RETURN"), cancellable = true)
    private static void mdk$fog(Camera camera, FogRenderer.FogMode mode, Vector4f color, float viewDistance,
            boolean thick, float partial, CallbackInfoReturnable<FogParameters> result) {
        var fog = result.getReturnValue();
        var event = Events.dispatch(new ClientEvents.ViewportEvent.RenderFog(camera, mode, partial,
                fog.start(), fog.end(), fog.shape()));
        if (event.isCanceled()) result.setReturnValue(new FogParameters(event.getNearPlaneDistance(),
                event.getFarPlaneDistance(), event.shape(), fog.red(), fog.green(), fog.blue(), fog.alpha()));
    }
}
