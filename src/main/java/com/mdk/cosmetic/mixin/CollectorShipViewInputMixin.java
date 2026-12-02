package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.client.CollectorShipViewClient;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
abstract class CollectorShipViewInputMixin {
    @Inject(method="keyPress",at=@At("HEAD"),cancellable=true)
    private void collectorObserverPerspective(long window,int action,net.minecraft.client.input.KeyEvent keyEvent,CallbackInfo info){
        int key = keyEvent.key(), scan = keyEvent.scancode();
        var game=Minecraft.getInstance();
        if(window==game.getWindow().handle()&&com.mdk.cosmetic.client.CollectorCannonScreen.aiming()
                &&game.options.keyTogglePerspective.matches(keyEvent)){
            com.mdk.cosmetic.client.CollectorCannonScreen.lockPerspective();info.cancel();return;
        }
        if(window==game.getWindow().handle() && action==GLFW.GLFW_PRESS
                && game.options.keyTogglePerspective.matches(keyEvent) && CollectorShipViewClient.cycle())info.cancel();
    }
}
