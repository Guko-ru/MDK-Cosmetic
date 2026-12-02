package com.mdk.cosmetic.gametest.legacy.mixin;

import com.mdk.cosmetic.eyes.BodyNetwork;
import com.mdk.cosmetic.gametest.BodyStrikeTrace;
import net.minecraft.client.player.AbstractClientPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "com.mdk.cosmetic.client.eyes.BodyMotionState")
abstract class BodyStrikeAcceptMixin {
    @Inject(method = "remoteStrike", at = @At("TAIL"))
    private static void mdktest$accept(AbstractClientPlayer actor, BodyNetwork.Strike strike, CallbackInfo callback) {
        BodyStrikeTrace.accept(actor, strike);
    }
}
