package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.client.CustomArmorGeometryModel;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.Model;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Model.class)
public abstract class ArmorGeometryModelMixin {
    @Inject(method = "renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V",
            at = @At("HEAD"), cancellable = true)
    private void mdk$renderGeometry(PoseStack pose, VertexConsumer output, int light, int overlay, int color, CallbackInfo info) {
        if ((Object) this instanceof CustomArmorGeometryModel model) {
            model.renderGeometry(pose, output, light, overlay, color);
            info.cancel();
        }
    }
}
