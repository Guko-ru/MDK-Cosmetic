package com.mdk.cosmetic.gametest.legacy.mixin;

import com.mdk.cosmetic.client.eyes.DualCombatClient;
import com.mdk.cosmetic.combat.DualCombat;
import com.mdk.cosmetic.gametest.FirstPersonBodyReview;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = DualCombatClient.class, remap = false)
abstract class FirstPersonSwingReviewMixin {
    @Inject(method = "receive", at = @At("HEAD"))
    private static void mdk$accepted(DualCombat.Swing swing, CallbackInfo callback) {
        FirstPersonBodyReview.accepted(swing);
    }
}
