package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.client.eyes.BodyCubeLookup;
import com.mdk.cosmetic.client.eyes.BodyRig;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ModelPart.Cube.class)
abstract class BodyCubeLookupMixin implements BodyCubeLookup {
    @Unique private BodyRig.CubeGeometry mdk$geometry;

    @Override public BodyRig.CubeGeometry mdk$cubeGeometry() { return mdk$geometry; }
    @Override public void mdk$setCubeGeometry(BodyRig.CubeGeometry geometry) { mdk$geometry = geometry; }

    @Inject(method = "compile", at = @At("HEAD"), cancellable = true)
    private void mdk$renderWeldedCube(PoseStack.Pose pose, VertexConsumer buffer, int light, int overlay, int color,
            CallbackInfo callback) {
        if (mdk$geometry != null) {
            mdk$geometry.render(pose, buffer, light, overlay, color);
            callback.cancel();
        }
    }
}
