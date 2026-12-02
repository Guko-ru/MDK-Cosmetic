package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.client.CollectorRadial;
import net.minecraft.client.KeyboardHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
abstract class RadialKeyMixin {
    @Inject(method="keyPress",at=@At("HEAD"),cancellable=true)
    private void mdkcosmetic$wheelBinding(long window,int action,net.minecraft.client.input.KeyEvent keyEvent,CallbackInfo callback) {
        int key = keyEvent.key(), scan = keyEvent.scancode();
        if(CollectorRadial.handleKey(window,key,scan,action)) callback.cancel();
    }
}
