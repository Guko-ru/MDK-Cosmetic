package com.mdk.cosmetic.gametest.legacy.mixin;

import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Validation VM only: real OS cursor events must not overwrite the fixture's virtual mouse. */
@Mixin(MouseHandler.class)
public abstract class LegacyTestMouseMixin {
    private static boolean active(){return Boolean.getBoolean("mdkcosmetic.clientRegressions")||Boolean.getBoolean("mdkcosmetic.shardGuardValidation");}
    @Inject(method="onMove",at=@At("HEAD"),cancellable=true)
    private void mdk$virtualMove(long window,double x,double y,CallbackInfo ci){if(active()&&!LegacyClientContext.DISPATCHING_INPUT)ci.cancel();}
    @Inject(method="onPress",at=@At("HEAD"),cancellable=true)
    private void mdk$virtualPress(long window,int button,int action,int mods,CallbackInfo ci){if(active()&&!LegacyClientContext.DISPATCHING_INPUT)ci.cancel();}
}
