package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.client.CollectorShipRenderer;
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

@Mixin(Camera.class)
abstract class CollectorShipCameraMixin {
    @Shadow public abstract Vec3 position();
    @Shadow protected abstract void setPosition(Vec3 position);
    @Inject(method="setup",at=@At("TAIL"))
    private void collectorDeckCamera(Level level,Entity view,boolean detached,boolean mirror,float partial,CallbackInfo info){
        if(com.mdk.cosmetic.client.CollectorShipViewClient.custom() || com.mdk.cosmetic.client.CollectorCannonScreen.aiming())return;
        // The shoulder camera already anchors its boom to the rendered deck.
        boolean shoulder = detached && view instanceof net.minecraft.client.player.LocalPlayer player
                && com.mdk.cosmetic.client.eyes.BodyOrbitCamera.active(player);
        if (!shoulder) {
            Vec3 offset=CollectorShipRenderer.cameraOffset(view,partial);
            if(offset!=null)setPosition(position().add(offset));
        }
        setPosition(position().add(CollectorShipRenderer.impactOffset(view)));
    }
}
