package com.mdk.cosmetic.gametest.legacy.mixin;

import com.mdk.cosmetic.eyes.BodyNetwork;
import com.mdk.cosmetic.gametest.BodyStrikeTrace;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BodyNetwork.class)
abstract class BodyStrikeRelayMixin {
    @Inject(method = "relayStrike", at = @At("HEAD"))
    private static void mdktest$relayInput(ServerPlayer actor, BodyNetwork.Strike strike, CallbackInfo callback) {
        BodyStrikeTrace.relayInput(actor, strike);
    }

    @Inject(method = "relayStrike", at = @At("TAIL"))
    private static void mdktest$relayOutput(ServerPlayer actor, BodyNetwork.Strike strike, CallbackInfo callback) {
        BodyStrikeTrace.relayOutput(actor, strike);
    }
}
