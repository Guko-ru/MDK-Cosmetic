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
    private void collectorObserverPerspective(long window,int key,int scan,int action,int modifiers,CallbackInfo info){
        var game=Minecraft.getInstance();
        if(window==game.getWindow().getWindow()&&com.mdk.cosmetic.client.CollectorCannonScreen.aiming()
                &&game.options.keyTogglePerspective.matches(key,scan)){
            com.mdk.cosmetic.client.CollectorCannonScreen.lockPerspective();info.cancel();return;
        }
        if(window==game.getWindow().getWindow() && action==GLFW.GLFW_PRESS
                && game.options.keyTogglePerspective.matches(key,scan) && CollectorShipViewClient.cycle())info.cancel();
    }
}
