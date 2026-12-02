package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.client.eyes.BodyOrbitCamera;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class BodyPickMixin {
    @Inject(method = "pick", at = @At("HEAD"))
    private void mdk$updateOrbitAim(float partial, CallbackInfo callback) {
        var player = Minecraft.getInstance().player;
        if (player != null) BodyOrbitCamera.preparePick(player);
    }
}
