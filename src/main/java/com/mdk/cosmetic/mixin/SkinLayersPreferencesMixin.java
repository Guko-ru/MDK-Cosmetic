package com.mdk.cosmetic.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.mdk.cosmetic.client.eyes.BodyClient;
import net.minecraft.client.player.AbstractClientPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "dev.tr7zw.skinlayers.SkinUtil", remap = false)
abstract class SkinLayersPreferencesMixin {
    @Inject(method = "setup3dLayers(Lnet/minecraft/client/player/AbstractClientPlayer;Ldev/tr7zw/skinlayers/accessor/PlayerSettings;Z)Z",
            at = @At("HEAD"), cancellable = true, require = 0)
    private static void mdk$skinPreference(CallbackInfoReturnable<Boolean> result,
                                           @Local(argsOnly = true) AbstractClientPlayer player) {
        if (!BodyClient.skin3d(player)) result.setReturnValue(false);
    }
}
