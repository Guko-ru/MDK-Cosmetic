package com.mdk.cosmetic.mixin.client;

import com.mdk.cosmetic.platform.Events;
import com.mdk.cosmetic.platform.client.ClientEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public abstract class MouseHooksMixin {
    @Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
    private void mdk$scroll(long window, double horizontal, double vertical, CallbackInfo ci) {
        var game = Minecraft.getInstance();
        if (window == game.getWindow().handle() && game.gui.screen() == null
                && Events.dispatch(new ClientEvents.InputEvent.MouseScrollingEvent(vertical)).isCanceled()) {
            ci.cancel();
        }
    }
}

