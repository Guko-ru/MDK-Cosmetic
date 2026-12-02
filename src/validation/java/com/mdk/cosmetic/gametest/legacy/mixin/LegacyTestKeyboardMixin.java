package com.mdk.cosmetic.gametest.legacy.mixin;

import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import net.minecraft.client.KeyboardHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Native desktop key events must not change the fixture's explicitly controlled key state. */
@Mixin(KeyboardHandler.class)
abstract class LegacyTestKeyboardMixin {
    @Inject(method="keyPress",at=@At("HEAD"),cancellable=true)
    private void collectorTestKeys(long window,int key,int scan,int action,int modifiers,CallbackInfo result){
        if(Boolean.getBoolean("mdkcosmetic.clientRegressions") && !LegacyClientContext.DISPATCHING_INPUT)result.cancel();
    }
}
