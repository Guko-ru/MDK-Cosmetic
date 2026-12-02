package com.mdk.cosmetic.mixin.compat;

import com.mdk.cosmetic.client.CityClient;
import com.mdk.cosmetic.client.ProgressionMistClient;
import com.mdk.cosmetic.progression.ProgressionMist.Sight;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "com.seibel.distanthorizons.common.commonMixins.MixinVanillaFogCommon_neoforge", remap = false)
public abstract class DistantHorizonsFogMixin {
    @Inject(method = "cancelFog", at = @At("HEAD"), cancellable = true, require = 0)
    private static void mdkcosmetic$preserveGameplayFog(CallbackInfoReturnable<Boolean> callback) {
        if (CityClient.restrictsVisibility() || ProgressionMistClient.sight() != Sight.CLEAR) {
            callback.setReturnValue(false);
        }
    }
}
