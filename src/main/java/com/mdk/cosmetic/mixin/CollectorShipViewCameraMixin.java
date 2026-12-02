package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.client.CollectorShipViewClient;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Runs after the normal deck offset, replacing the final view rather than teleporting the player. */
@Mixin(value=Camera.class,priority=900)
abstract class CollectorShipViewCameraMixin {
    @Shadow protected abstract void setPosition(Vec3 position);
    @Shadow protected abstract void setRotation(float yaw,float pitch);
    @Inject(method="setup",at=@At("TAIL"))
    private void collectorObserverView(Level level,Entity actor,boolean detached,boolean mirrored,float partial,CallbackInfo info){
        var frame=com.mdk.cosmetic.client.CollectorCannonScreen.cameraFrame(partial);
        if(frame==null)frame=CollectorShipViewClient.frame(partial);
        if(frame!=null){setPosition(frame.position());setRotation(frame.yaw(),frame.pitch());}
    }
}
