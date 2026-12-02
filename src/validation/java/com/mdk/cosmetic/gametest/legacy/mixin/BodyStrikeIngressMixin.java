package com.mdk.cosmetic.gametest.legacy.mixin;

import com.mdk.cosmetic.client.eyes.BodyClient;
import com.mdk.cosmetic.eyes.BodyNetwork;
import com.mdk.cosmetic.gametest.BodyStrikeTrace;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BodyClient.class)
abstract class BodyStrikeIngressMixin {
    @Inject(method = "receive(Lcom/mdk/cosmetic/eyes/BodyNetwork$Strike;)V", at = @At("HEAD"))
    private static void mdktest$ingress(BodyNetwork.Strike strike, CallbackInfo callback) {
        BodyStrikeTrace.ingress(strike);
    }
}
