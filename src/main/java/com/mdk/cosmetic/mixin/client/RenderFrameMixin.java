package com.mdk.cosmetic.mixin.client;

import com.mdk.cosmetic.platform.Events;
import com.mdk.cosmetic.platform.client.ClientEvents;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public abstract class RenderFrameMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void mdk$frame(CallbackInfo ci) {
        Events.dispatch(new ClientEvents.RenderFrameEvent.Pre(net.minecraft.client.Minecraft.getInstance().getDeltaTracker()));
    }
}

