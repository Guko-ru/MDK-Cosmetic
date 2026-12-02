package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.client.CollectorShipScreen;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
abstract class CollectorShipInputMixin {
    @Inject(method="keyPress",at=@At("HEAD"),cancellable=true)
    private void collectorLeaveHelm(long window,int action,net.minecraft.client.input.KeyEvent keyEvent,CallbackInfo result){
        int key = keyEvent.key(), scan = keyEvent.scancode();
        if(window==Minecraft.getInstance().getWindow().handle() && CollectorShipScreen.mechanismKey(key,action)){
            result.cancel();return;
        }
        if(window==Minecraft.getInstance().getWindow().handle() && key==GLFW.GLFW_KEY_ESCAPE
                && action==GLFW.GLFW_PRESS && CollectorShipScreen.steering()){
            CollectorShipScreen.leave();
            result.cancel();
        }
    }
}
