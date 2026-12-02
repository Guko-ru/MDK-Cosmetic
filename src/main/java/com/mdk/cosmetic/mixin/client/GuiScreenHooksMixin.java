package com.mdk.cosmetic.mixin.client;

import com.mdk.cosmetic.platform.Events;
import com.mdk.cosmetic.platform.client.ClientEvents;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
abstract class GuiScreenHooksMixin {
    @Inject(method = "setScreen", at = @At("HEAD"), cancellable = true)
    private void mdk$screenOpening(Screen screen, CallbackInfo ci) {
        if (Events.dispatch(new ClientEvents.ScreenEvent.Opening(screen)).isCanceled()) ci.cancel();
    }
}
