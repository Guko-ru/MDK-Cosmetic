package com.mdk.cosmetic.mixin.client;

import com.mdk.cosmetic.platform.Events;
import com.mdk.cosmetic.platform.client.ClientEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.InteractionHand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
public abstract class ClientInteractionMixin {
    @Inject(method = "setScreen", at = @At("HEAD"), cancellable = true)
    private void mdk$screenOpening(Screen screen, CallbackInfo ci) {
        if (Events.dispatch(new ClientEvents.ScreenEvent.Opening(screen)).isCanceled()) ci.cancel();
    }

    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void mdk$attack(CallbackInfoReturnable<Boolean> cir) {
        var event = Events.dispatch(new ClientEvents.InputEvent.InteractionKeyMappingTriggered(InteractionHand.MAIN_HAND, true, false));
        if (event.isCanceled()) {
            var player = ((Minecraft) (Object) this).player;
            if (event.shouldSwingHand() && player != null) player.swing(event.getHand());
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void mdk$use(CallbackInfo ci) {
        var event = Events.dispatch(new ClientEvents.InputEvent.InteractionKeyMappingTriggered(InteractionHand.MAIN_HAND, false, true));
        if (event.isCanceled()) {
            var player = ((Minecraft) (Object) this).player;
            if (event.shouldSwingHand() && player != null) player.swing(event.getHand());
            ci.cancel();
        }
    }
}

