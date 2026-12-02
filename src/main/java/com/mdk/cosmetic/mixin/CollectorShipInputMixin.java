package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.client.CollectorShipScreen;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
abstract class CollectorShipInputMixin {
    @Inject(method="keyPress",at=@At("HEAD"),cancellable=true)
    private void collectorLeaveHelm(long window, int action, KeyEvent key, CallbackInfo result){
        if(window==Minecraft.getInstance().getWindow().handle() && CollectorShipScreen.mechanismKey(key.key(),action)){
            result.cancel();return;
        }
        if(window==Minecraft.getInstance().getWindow().handle() && key.key()==com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE
                && action==com.mojang.blaze3d.platform.InputConstants.PRESS && CollectorShipScreen.steering()){
            CollectorShipScreen.leave();
            result.cancel();
        }
    }
}
