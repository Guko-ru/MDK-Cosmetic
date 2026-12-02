package com.mdk.cosmetic.gametest.legacy.mixin;

import com.mdk.cosmetic.gametest.BodyFrameTrace;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LocalPlayer.class)
abstract class BodyLowRateClientMixin {
    @Inject(method = "sendPosition", at = @At("HEAD"), cancellable = true)
    private void mdk$limitTestMovement(CallbackInfo callback) {
        var player = (LocalPlayer) (Object) this;
        if (!player.getGameProfile().getName().equals("BodyGuest")) return;
        boolean send = player.tickCount % 5 == 0;
        BodyFrameTrace.movementUpdate(send);
        if (!send) callback.cancel();
    }
}
