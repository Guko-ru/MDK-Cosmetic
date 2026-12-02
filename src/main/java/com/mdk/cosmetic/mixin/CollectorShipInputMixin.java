package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.client.CollectorShipScreen;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
abstract class CollectorShipInputMixin {
    @Inject(method="keyPress",at=@At("HEAD"),cancellable=true)
    private void collectorLeaveHelm(long window, int action, net.minecraft.client.input.KeyEvent input, CallbackInfo result){
        if(window==Minecraft.getInstance().getWindow().handle() && CollectorShipScreen.mechanismKey(input.key(),action)){
            result.cancel();return;
        }
        if(window==Minecraft.getInstance().getWindow().handle() && input.key()==com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE
                && action==1 && CollectorShipScreen.steering()){
            CollectorShipScreen.leave();
            result.cancel();
        }
    }
}
