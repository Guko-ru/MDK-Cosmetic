package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.CollectorHelperEntities;
import com.mdk.cosmetic.client.CollectorHelpersClient;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(Camera.class)
abstract class PhantomCameraMixin {
    @Shadow private Entity entity;
    @ModifyArg(method="alignWithEntity",at=@At(value="INVOKE",target="Lnet/minecraft/client/Camera;getMaxZoom(F)F"),index=0)
    private float mdkcosmetic$phantomDistance(float normal){return entity instanceof CollectorHelperEntities.Phantom?1.25F:normal;}
    @Redirect(method="alignWithEntity",at=@At(value="INVOKE",target="Lnet/minecraft/world/entity/Entity;getViewYRot(F)F"))
    private float mdkcosmetic$phantomYaw(Entity e,float partial){return e instanceof CollectorHelperEntities.Phantom?CollectorHelpersClient.cameraYaw(e.getYRot()):e.getViewYRot(partial);}
    @Redirect(method="alignWithEntity",at=@At(value="INVOKE",target="Lnet/minecraft/world/entity/Entity;getViewXRot(F)F"))
    private float mdkcosmetic$phantomPitch(Entity e,float partial){return e instanceof CollectorHelperEntities.Phantom?CollectorHelpersClient.cameraPitch(e.getXRot()):e.getViewXRot(partial);}
}
