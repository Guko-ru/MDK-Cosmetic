package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.client.eyes.BodyRig;
import com.mdk.cosmetic.client.eyes.ExternalSkinPose;
import com.mdk.cosmetic.client.eyes.SkinOverlays;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ModelPart.class)
abstract class BodyJointRenderMixin {
    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V",
            at = @At("HEAD"), cancellable = true)
    private void mdk$weldJoint(PoseStack pose, VertexConsumer vertices, int light, int overlay, int color,
                               CallbackInfo callback) {
        ModelPart self = (ModelPart) (Object) this;
        if (!self.visible) return;
        if (SkinOverlays.draw(self, pose, vertices, light, overlay, color)) callback.cancel();
        else BodyRig.weld(self);
    }

    @Inject(method = "translateAndRotate", at = @At("RETURN"))
    private void mdk$skinAttachment(PoseStack pose, CallbackInfo callback) {
        if (SkinOverlays.thirdPartyPresent()) ExternalSkinPose.partTransform((ModelPart) (Object) this, pose.last());
    }
}
