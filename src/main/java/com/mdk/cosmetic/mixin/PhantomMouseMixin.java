package com.mdk.cosmetic.mixin;

import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(MouseHandler.class)
abstract class PhantomMouseMixin {
    @Redirect(method="turnPlayer",at=@At(value="INVOKE",target="Lnet/minecraft/client/player/LocalPlayer;turn(DD)V"))
    private void mdkcosmetic$turnCamera(net.minecraft.client.player.LocalPlayer player,double x,double y){
        if(!com.mdk.cosmetic.client.CollectorRadial.move(x,y) && !com.mdk.cosmetic.client.CollectorHelpersClient.turn(x,y)
                && !com.mdk.cosmetic.client.eyes.BodyOrbitCamera.turn(player,x,y))player.turn(x,y);
    }
}
